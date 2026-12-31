package com.example.voice

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Log
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale
import java.util.UUID

private const val TAG = "JarvisVoice"

data class VoiceUiState(
    val listening: Boolean = false,
    val speaking: Boolean = false,
    val rmsLevel: Float = 0f,
    val partialTranscript: String = "",
    val lastError: String? = null,
    val ttsReady: Boolean = false
)

class JarvisVoiceManager(private val context: Context) {

    private var speechRecognizer: SpeechRecognizer? = null
    private var tts: TextToSpeech? = null
    private var onFinalTranscript: ((String) -> Unit)? = null
    private var onSpeakCompleted: (() -> Unit)? = null

    private val _state = MutableStateFlow(VoiceUiState())
    val state: StateFlow<VoiceUiState> = _state.asStateFlow()

    init {
        initTts()
    }

    private fun initTts() {
        try {
            tts = TextToSpeech(context.applicationContext) { status ->
                val ready = status == TextToSpeech.SUCCESS
                _state.value = _state.value.copy(ttsReady = ready)
                if (ready) {
                    tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                        override fun onStart(utteranceId: String?) {
                            _state.value = _state.value.copy(speaking = true)
                        }

                        override fun onDone(utteranceId: String?) {
                            _state.value = _state.value.copy(speaking = false)
                            onSpeakCompleted?.invoke()
                        }

                        @Deprecated("Deprecated in Java")
                        override fun onError(utteranceId: String?) {
                            _state.value = _state.value.copy(speaking = false)
                        }
                    })
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "TTS initialization error", e)
        }
    }

    fun startListening(localeTag: String = "fa-IR", onResult: (String) -> Unit) {
        stopSpeaking()
        if (!SpeechRecognizer.isRecognitionAvailable(context)) {
            _state.value = _state.value.copy(
                listening = false,
                lastError = "سرویس تشخیص گفتار در این دستگاه در دسترس نیست."
            )
            return
        }
        onFinalTranscript = onResult
        try {
            speechRecognizer?.destroy()
            speechRecognizer = SpeechRecognizer.createSpeechRecognizer(context).apply {
                setRecognitionListener(object : RecognitionListener {
                    override fun onReadyForSpeech(params: Bundle?) {
                        _state.value = _state.value.copy(
                            listening = true,
                            partialTranscript = "",
                            lastError = null
                        )
                    }

                    override fun onBeginningOfSpeech() {}

                    override fun onRmsChanged(rmsdB: Float) {
                        val normalized = ((rmsdB + 2f) / 12f).coerceIn(0f, 1f)
                        _state.value = _state.value.copy(rmsLevel = normalized)
                    }

                    override fun onBufferReceived(buffer: ByteArray?) {}

                    override fun onEndOfSpeech() {
                        _state.value = _state.value.copy(listening = false, rmsLevel = 0f)
                    }

                    override fun onError(error: Int) {
                        val msg = when (error) {
                            SpeechRecognizer.ERROR_NO_MATCH -> "صدایی تشخیص داده نشد."
                            SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "مهلت صحبت تمام شد."
                            SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "مجوز میکروفون لازم است."
                            SpeechRecognizer.ERROR_NETWORK -> "خطای شبکه در تشخیص گفتار."
                            else -> "خطا در دریافت صدا (کد $error)"
                        }
                        _state.value = _state.value.copy(
                            listening = false,
                            rmsLevel = 0f,
                            lastError = msg
                        )
                    }

                    override fun onResults(results: Bundle?) {
                        val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        val text = matches?.firstOrNull().orEmpty().trim()
                        _state.value = _state.value.copy(
                            listening = false,
                            rmsLevel = 0f,
                            partialTranscript = text
                        )
                        if (text.isNotEmpty()) {
                            onFinalTranscript?.invoke(text)
                        }
                    }

                    override fun onPartialResults(partialResults: Bundle?) {
                        val text = partialResults
                            ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                            ?.firstOrNull()
                            .orEmpty()
                        if (text.isNotEmpty()) {
                            _state.value = _state.value.copy(partialTranscript = text)
                        }
                    }

                    override fun onEvent(eventType: Int, params: Bundle?) {}
                })
            }

            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, localeTag)
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
            }
            speechRecognizer?.startListening(intent)
        } catch (e: Exception) {
            Log.e(TAG, "SpeechRecognizer start failed", e)
            _state.value = _state.value.copy(
                listening = false,
                lastError = "خطا در فعال‌سازی میکروفون: ${e.localizedMessage}"
            )
        }
    }

    fun stopListening() {
        try {
            speechRecognizer?.stopListening()
        } catch (_: Exception) {
        }
        _state.value = _state.value.copy(listening = false, rmsLevel = 0f)
    }

    fun speak(
        text: String,
        rate: Float = 1.0f,
        pitch: Float = 1.0f,
        preferredLocale: String = "fa-IR",
        onDone: (() -> Unit)? = null
    ) {
        val cleanText = stripMarkdownForSpeech(text)
        if (cleanText.isBlank()) {
            onDone?.invoke()
            return
        }
        val engine = tts ?: run {
            onDone?.invoke()
            return
        }
        onSpeakCompleted = onDone
        val containsPersian = cleanText.any { it in '\u0600'..'\u06FF' }
        val targetLocale = if (containsPersian) {
            Locale.forLanguageTag("fa-IR")
        } else if (preferredLocale.startsWith("fa")) {
            Locale.forLanguageTag("fa-IR")
        } else {
            Locale.US
        }
        val availability = engine.isLanguageAvailable(targetLocale)
        if (availability >= TextToSpeech.LANG_AVAILABLE) {
            engine.language = targetLocale
        } else {
            engine.language = Locale.US
        }
        engine.setSpeechRate(rate.coerceIn(0.5f, 2.0f))
        engine.setPitch(pitch.coerceIn(0.5f, 2.0f))
        engine.speak(cleanText.take(3500), TextToSpeech.QUEUE_FLUSH, null, UUID.randomUUID().toString())
        _state.value = _state.value.copy(speaking = true)
    }

    fun stopSpeaking() {
        try {
            tts?.stop()
        } catch (_: Exception) {
        }
        _state.value = _state.value.copy(speaking = false)
    }

    fun clearError() {
        _state.value = _state.value.copy(lastError = null)
    }

    fun release() {
        stopListening()
        stopSpeaking()
        try {
            speechRecognizer?.destroy()
        } catch (_: Exception) {
        }
        try {
            tts?.shutdown()
        } catch (_: Exception) {
        }
        speechRecognizer = null
        tts = null
    }

    private fun stripMarkdownForSpeech(input: String): String {
        return input
            .replace(Regex("```[\\s\\S]*?```"), " بلوک کد. ")
            .replace(Regex("`([^`]+)`"), "$1")
            .replace(Regex("[#*_~>]+"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
    }
}
