package com.example.ui

import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.agent.JarvisAccessibilityService
import com.example.ai.FileAttachmentHelper
import com.example.ai.JarvisAiEngine
import com.example.data.AiEngineMode
import com.example.data.AttachedFile
import com.example.data.ChatMessage
import com.example.data.Conversation
import com.example.data.JarvisFirestoreRepository
import com.example.data.LocalPreferencesStore
import com.example.data.LocalSettings
import com.example.data.QuickPrompt
import com.example.data.ScreenActionLog
import com.example.voice.JarvisVoiceManager
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

private const val TAG = "JarvisViewModel"

sealed interface StreamState {
    data object Idle : StreamState
    data object Thinking : StreamState
    data class Streaming(val text: String) : StreamState
    data class Error(val message: String) : StreamState
}

sealed interface ConnectionTestState {
    data object Idle : ConnectionTestState
    data object Testing : ConnectionTestState
    data class Success(val latencyMs: Long) : ConnectionTestState
    data class Error(val message: String) : ConnectionTestState
}

sealed interface ScreenAgentRunState {
    data object Idle : ScreenAgentRunState
    data object Running : ScreenAgentRunState
    data class Result(val summary: String, val stepsExecuted: Int, val succeeded: Boolean) : ScreenAgentRunState
}

class JarvisViewModel(
    private val appContext: Context,
    private val repository: JarvisFirestoreRepository,
    private val preferencesStore: LocalPreferencesStore,
    private val aiEngine: JarvisAiEngine,
    val voiceManager: JarvisVoiceManager
) : ViewModel() {

    val settings: StateFlow<LocalSettings> = preferencesStore.settingsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), LocalSettings())

    private val _activeConversationId = MutableStateFlow<String?>(null)
    val activeConversationId: StateFlow<String?> = _activeConversationId.asStateFlow()

    private val _streamState = MutableStateFlow<StreamState>(StreamState.Idle)
    val streamState: StateFlow<StreamState> = _streamState.asStateFlow()

    private val _attachment = MutableStateFlow<AttachedFile?>(null)
    val attachment: StateFlow<AttachedFile?> = _attachment.asStateFlow()

    private val _connectionTestState = MutableStateFlow<ConnectionTestState>(ConnectionTestState.Idle)
    val connectionTestState: StateFlow<ConnectionTestState> = _connectionTestState.asStateFlow()

    private val _screenRunState = MutableStateFlow<ScreenAgentRunState>(ScreenAgentRunState.Idle)
    val screenRunState: StateFlow<ScreenAgentRunState> = _screenRunState.asStateFlow()

    private val _voiceReplyPreview = MutableStateFlow("")
    val voiceReplyPreview: StateFlow<String> = _voiceReplyPreview.asStateFlow()

    private val _toastMessage = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val toastMessage: SharedFlow<String> = _toastMessage.asSharedFlow()

    private var activeGenerationJob: Job? = null

    val conversations: StateFlow<List<Conversation>> = repository.observeConversations()
        .map { it }
        .catch { error ->
            val fsError = findFirestoreError(error)
            if (fsError == null && error is CancellationException) throw error
            Log.e(TAG, "Observe conversations failed", fsError ?: error)
            _toastMessage.tryEmit(fsError?.message ?: "خطا در بارگذاری گفتگوها")
            emit(emptyList())
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    @OptIn(ExperimentalCoroutinesApi::class)
    val messages: StateFlow<List<ChatMessage>> = _activeConversationId
        .flatMapLatest { convId ->
            if (convId.isNullOrBlank()) flowOf(emptyList())
            else repository.observeMessages(convId)
                .catch { error ->
                    val fsError = findFirestoreError(error)
                    if (fsError == null && error is CancellationException) throw error
                    Log.e(TAG, "Observe messages failed", fsError ?: error)
                    emit(emptyList())
                }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val quickPrompts: StateFlow<List<QuickPrompt>> = repository.observePrompts()
        .catch { error ->
            val fsError = findFirestoreError(error)
            if (fsError == null && error is CancellationException) throw error
            emit(emptyList())
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val screenLogs: StateFlow<List<ScreenActionLog>> = repository.observeScreenLogs()
        .catch { error ->
            val fsError = findFirestoreError(error)
            if (fsError == null && error is CancellationException) throw error
            emit(emptyList())
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    init {
        viewModelScope.launch {
            val user = Firebase.auth.currentUser
            if (user != null) {
                repository.syncUserProfile(
                    displayName = user.displayName ?: "کاربر جارویس",
                    email = user.email.orEmpty(),
                    settings = settings.value
                )
            }
        }
    }

    fun selectConversation(conversationId: String?) {
        _activeConversationId.value = conversationId
        _streamState.value = StreamState.Idle
    }

    fun startNewChat() {
        stopGeneration()
        _activeConversationId.value = null
        _attachment.value = null
        _streamState.value = StreamState.Idle
    }

    fun attachUri(uri: Uri) {
        viewModelScope.launch {
            val result = FileAttachmentHelper.loadFromUri(appContext, uri)
            result.onSuccess { file ->
                _attachment.value = file
                _toastMessage.tryEmit("فایل «${file.name}» پیوست شد.")
            }.onFailure { err ->
                _toastMessage.tryEmit(err.localizedMessage ?: "خطا در خواندن فایل")
            }
        }
    }

    fun clearAttachment() {
        _attachment.value = null
    }

    fun attachCurrentScreenshot() {
        val service = JarvisAccessibilityService.instance
        if (service == null) {
            _toastMessage.tryEmit("ابتدا سرویس دسترسی جارویس را فعال کنید.")
            return
        }
        viewModelScope.launch {
            val bmp = service.captureScreenshotBitmap()
            if (bmp != null) {
                _attachment.value = FileAttachmentHelper.fromBitmap(bmp, "screen_capture.jpg")
                _toastMessage.tryEmit("تصویر صفحه‌نمایش پیوست شد!")
            } else {
                _toastMessage.tryEmit("گرفتن اسکرین‌شات در این نسخه اندروید یا شبیه‌ساز در دسترس نبود.")
            }
        }
    }

    fun sendMessage(rawPrompt: String, speakWhenDone: Boolean = false, onSpokenDone: (() -> Unit)? = null) {
        val currentAttachment = _attachment.value
        val prompt = rawPrompt.trim()
        if (prompt.isEmpty() && currentAttachment == null) return
        if (_streamState.value is StreamState.Thinking || _streamState.value is StreamState.Streaming) return

        val cfg = settings.value
        val providerLabel = when (cfg.engineMode) {
            AiEngineMode.FIREBASE_GEMINI -> "gemini-4-hydrogen"
            AiEngineMode.CUSTOM_OPENAI -> cfg.customModelName.ifBlank { "custom-api" }
        }

        activeGenerationJob = viewModelScope.launch {
            _streamState.value = StreamState.Thinking
            try {
                val convId = _activeConversationId.value ?: run {
                    val autoTitle = prompt.ifBlank { currentAttachment?.name ?: "تحلیل فایل" }
                        .replace("\n", " ")
                        .take(38)
                    val created = repository.createConversation(autoTitle, providerLabel)
                    created.getOrElse { err ->
                        _streamState.value = StreamState.Error(err.localizedMessage ?: "خطا در ایجاد گفتگو")
                        return@launch
                    }.also { newId ->
                        _activeConversationId.value = newId
                    }
                }

                val historySnapshot = messages.value
                _attachment.value = null

                val savedPrompt = prompt.ifBlank { "این فایل را بررسی و تحلیل کن." }
                repository.addMessage(
                    conversationId = convId,
                    role = "user",
                    text = savedPrompt,
                    providerTag = "user",
                    attachmentName = currentAttachment?.name,
                    attachmentMime = currentAttachment?.mimeType
                )

                val fullReply = aiEngine.streamReply(
                    settings = cfg,
                    history = historySnapshot,
                    userPrompt = savedPrompt,
                    attachment = currentAttachment,
                    onDelta = { partial ->
                        _streamState.value = StreamState.Streaming(partial)
                        if (speakWhenDone) _voiceReplyPreview.value = partial
                    }
                )

                if (fullReply.isBlank()) {
                    _streamState.value = StreamState.Error("مدل پاسخی برنگرداند.")
                    return@launch
                }

                repository.addMessage(
                    conversationId = convId,
                    role = "model",
                    text = fullReply,
                    providerTag = providerLabel
                )
                repository.updateConversationMeta(
                    conversationId = convId,
                    modelLabel = providerLabel,
                    lastPreview = fullReply.replace("\n", " ").take(120),
                    messageCount = (historySnapshot.size + 2).toLong()
                )
                _streamState.value = StreamState.Idle
                if (speakWhenDone) _voiceReplyPreview.value = fullReply

                if (speakWhenDone || cfg.autoSpeak) {
                    voiceManager.speak(
                        text = fullReply,
                        rate = cfg.voiceSpeed,
                        pitch = cfg.voicePitch,
                        preferredLocale = cfg.speechLocale,
                        onDone = onSpokenDone
                    )
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "AI generation timed out", e)
                _streamState.value = StreamState.Error("زمان پاسخ‌گویی به پایان رسید. لطفاً دوباره تلاش کنید.")
            } catch (e: CancellationException) {
                _streamState.value = StreamState.Idle
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "AI generation failed", e)
                _streamState.value = StreamState.Error(e.localizedMessage ?: "خطا در دریافت پاسخ از هوش مصنوعی.")
            }
        }
    }

    fun regenerateLastReply() {
        val lastUser = messages.value.lastOrNull { it.role == "user" } ?: return
        sendMessage(lastUser.text)
    }

    fun stopGeneration() {
        activeGenerationJob?.cancel()
        activeGenerationJob = null
        _streamState.value = StreamState.Idle
    }

    fun togglePin(conversation: Conversation) {
        viewModelScope.launch {
            repository.updateConversationMeta(conversation.id, pinned = !conversation.pinned)
        }
    }

    fun deleteConversation(conversationId: String) {
        viewModelScope.launch {
            repository.deleteConversation(conversationId)
            if (_activeConversationId.value == conversationId) {
                _activeConversationId.value = null
            }
        }
    }

    fun saveQuickPrompt(title: String, instruction: String, category: String) {
        if (title.isBlank() || instruction.isBlank()) return
        viewModelScope.launch {
            repository.addPrompt(title, instruction, category)
                .onSuccess { _toastMessage.tryEmit("دستور سریع ذخیره شد.") }
                .onFailure { _toastMessage.tryEmit(it.localizedMessage ?: "خطا در ذخیره") }
        }
    }

    fun deleteQuickPrompt(promptId: String) {
        viewModelScope.launch { repository.deletePrompt(promptId) }
    }

    fun updateSettings(transform: (LocalSettings) -> LocalSettings) {
        viewModelScope.launch {
            val previous = settings.value
            val updated = transform(previous)
            preferencesStore.update(transform)
            val profileChanged = previous.personaName != updated.personaName ||
                previous.systemPrompt != updated.systemPrompt ||
                previous.preferredLanguage != updated.preferredLanguage ||
                previous.voiceSpeed != updated.voiceSpeed ||
                previous.voicePitch != updated.voicePitch ||
                previous.autoSpeak != updated.autoSpeak ||
                previous.thinkingDepth != updated.thinkingDepth
            val user = Firebase.auth.currentUser
            if (user != null && profileChanged) {
                repository.syncUserProfile(
                    displayName = user.displayName ?: "کاربر جارویس",
                    email = user.email.orEmpty(),
                    settings = updated
                )
            }
        }
    }

    fun clearCustomApiKey() {
        viewModelScope.launch {
            preferencesStore.clearCustomApiKey()
            _toastMessage.tryEmit("کلید API سفارشی از دستگاه پاک شد.")
        }
    }

    fun resetLocalDefaults() {
        viewModelScope.launch {
            preferencesStore.resetDefaults()
            _toastMessage.tryEmit("تنظیمات محلی بازنشانی شد.")
        }
    }

    fun testCustomApiConnection() {
        viewModelScope.launch {
            _connectionTestState.value = ConnectionTestState.Testing
            val res = aiEngine.testCustomConnection(settings.value)
            _connectionTestState.value = res.fold(
                onSuccess = { ms -> ConnectionTestState.Success(ms) },
                onFailure = { err -> ConnectionTestState.Error(err.localizedMessage ?: "اتصال برقرار نشد.") }
            )
        }
    }

    fun runScreenCommand(command: String) {
        val service = JarvisAccessibilityService.instance
        if (service == null) {
            _screenRunState.value = ScreenAgentRunState.Result(
                summary = "ابتدا سرویس دسترسی جارویس را در تنظیمات اندروید فعال کنید.",
                stepsExecuted = 0,
                succeeded = false
            )
            return
        }
        viewModelScope.launch {
            _screenRunState.value = ScreenAgentRunState.Running
            try {
                val tree = service.nodesAsPromptSummary()
                val shot = service.captureScreenshotBitmap()
                val plan = aiEngine.planScreenActions(command, tree, shot)
                var okCount = 0
                for (step in plan.steps) {
                    val (ok, desc) = service.executeStep(step)
                    if (ok) okCount++
                    repository.logScreenAction(
                        actionType = when (step.action) {
                            "tap_text", "tap_xy" -> "tap"
                            "scroll_down", "scroll_up" -> "scroll"
                            "type_text" -> "type"
                            "swipe" -> "swipe"
                            "open_app" -> "open_app"
                            else -> "global"
                        },
                        summary = desc,
                        succeeded = ok
                    )
                }
                _screenRunState.value = ScreenAgentRunState.Result(
                    summary = plan.summary,
                    stepsExecuted = plan.steps.size,
                    succeeded = okCount > 0 || plan.steps.isEmpty()
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Screen command execution failed", e)
                _screenRunState.value = ScreenAgentRunState.Result(
                    summary = e.localizedMessage ?: "خطا در برنامه‌ریزی یا اجرای دستور.",
                    stepsExecuted = 0,
                    succeeded = false
                )
            }
        }
    }

    fun runQuickScreenAction(label: String, actionType: String, block: suspend (JarvisAccessibilityService) -> Boolean) {
        val service = JarvisAccessibilityService.instance
        if (service == null) {
            _toastMessage.tryEmit("سرویس دسترسی جارویس غیرفعال است.")
            return
        }
        viewModelScope.launch {
            val ok = block(service)
            repository.logScreenAction(actionType, label, ok)
            _toastMessage.tryEmit(if (ok) "اجرا شد: $label" else "ناموفق: $label")
        }
    }

    fun analyzeScreenInChat() {
        val service = JarvisAccessibilityService.instance
        if (service == null) {
            _toastMessage.tryEmit("ابتدا سرویس دسترسی جارویس را فعال کنید.")
            return
        }
        viewModelScope.launch {
            val shot = service.captureScreenshotBitmap()
            val tree = service.nodesAsPromptSummary()
            if (shot != null) {
                _attachment.value = FileAttachmentHelper.fromBitmap(shot, "screen_capture.jpg")
                sendMessage("تصویر صفحه‌نمایش فعلی من و عناصر زیر را تحلیل کن و بگو چطور می‌توانم کارم را سریع‌تر انجام دهم:\n$tree")
            } else {
                sendMessage("بر اساس درخت عناصر صفحه‌نمایش فعلی من توضیح بده الان در چه صفحه‌ای هستم:\n$tree")
            }
        }
    }

    private fun findFirestoreError(error: Throwable): FirebaseFirestoreException? =
        generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()

    override fun onCleared() {
        super.onCleared()
        activeGenerationJob?.cancel()
        voiceManager.release()
    }
}
