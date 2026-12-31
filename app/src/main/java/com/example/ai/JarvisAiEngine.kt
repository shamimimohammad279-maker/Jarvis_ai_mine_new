package com.example.ai

import android.graphics.Bitmap
import android.util.Base64
import android.util.Log
import com.example.data.AiEngineMode
import com.example.data.AttachedFile
import com.example.data.ChatMessage
import com.example.data.LocalSettings
import com.example.data.ScreenActionPlan
import com.example.data.ScreenActionStep
import com.example.data.ThinkingDepth
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.util.concurrent.TimeUnit

private const val TAG = "JarvisAiEngine"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L
private const val PRIMARY_MODEL = "gemini-4-hydrogen"
private const val FALLBACK_MODEL = "gemini-3.5-flash-lite"

private val TRANSIENT_HTTP_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_PHRASES = listOf(
    "unavailable", "overloaded", "high demand", "resource exhausted",
    "resource_exhausted", "quota", "rate limit", "too many requests", "deadline exceeded"
)

class JarvisAiEngine {

    private val httpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(60, TimeUnit.SECONDS)
            .writeTimeout(30, TimeUnit.SECONDS)
            .build()
    }

    private fun mapThinkingLevel(depth: ThinkingDepth): ThinkingLevel = when (depth) {
        ThinkingDepth.LOW -> ThinkingLevel.LOW
        ThinkingDepth.MEDIUM -> ThinkingLevel.MEDIUM
        ThinkingDepth.HIGH -> ThinkingLevel.HIGH
    }

    private fun createGeminiModel(
        modelName: String,
        thinkingLevel: ThinkingLevel,
        systemPrompt: String,
        temperature: Float,
        maxTokens: Int
    ): GenerativeModel = Firebase.ai.generativeModel(
        modelName = modelName,
        generationConfig = generationConfig {
            this.temperature = temperature.coerceIn(0f, 2f)
            this.maxOutputTokens = maxTokens.coerceIn(256, 8192)
            this.thinkingConfig = thinkingConfig {
                this.thinkingLevel = thinkingLevel
            }
        },
        systemInstruction = content("system") {
            text(systemPrompt)
        }
    )

    private fun isTransientFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) return true
        if (e is ServerException) {
            val msg = e.message.orEmpty().lowercase()
            if ("app check" in msg || NON_TRANSIENT_HTTP_REGEX.containsMatchIn(msg)) return false
            return TRANSIENT_HTTP_REGEX.containsMatchIn(msg) || TRANSIENT_PHRASES.any { it in msg }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        block: suspend (GenerativeModel) -> T
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primary) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out; falling back to $FALLBACK_MODEL", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientFailure(e)) throw e
            Log.w(TAG, "Primary model hit transient error; falling back to $FALLBACK_MODEL", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback) }
    }

    suspend fun streamReply(
        settings: LocalSettings,
        history: List<ChatMessage>,
        userPrompt: String,
        attachment: AttachedFile?,
        onDelta: (String) -> Unit
    ): String {
        return when (settings.engineMode) {
            AiEngineMode.FIREBASE_GEMINI -> streamFirebaseGemini(settings, history, userPrompt, attachment, onDelta)
            AiEngineMode.CUSTOM_OPENAI -> streamCustomOpenAi(settings, history, userPrompt, attachment, onDelta)
        }
    }

    private suspend fun streamFirebaseGemini(
        settings: LocalSettings,
        history: List<ChatMessage>,
        userPrompt: String,
        attachment: AttachedFile?,
        onDelta: (String) -> Unit
    ): String {
        val sysPrompt = buildSystemPrompt(settings)
        val primary = createGeminiModel(
            modelName = PRIMARY_MODEL,
            thinkingLevel = mapThinkingLevel(settings.thinkingDepth),
            systemPrompt = sysPrompt,
            temperature = settings.temperature,
            maxTokens = settings.maxTokens
        )
        val fallback = createGeminiModel(
            modelName = FALLBACK_MODEL,
            thinkingLevel = ThinkingLevel.MINIMAL,
            systemPrompt = sysPrompt,
            temperature = settings.temperature,
            maxTokens = settings.maxTokens
        )

        val geminiHistory: List<Content> = history
            .takeLast(20)
            .filter { it.role == "user" || it.role == "model" }
            .filter { it.text.isNotBlank() }
            .map { msg -> content(msg.role) { text(msg.text) } }

        val userContent = content("user") {
            if (attachment != null) {
                when {
                    attachment.textContent != null -> {
                        text("فایل پیوست: ${attachment.name}\n\n```\n${attachment.textContent}\n```\n")
                    }
                    attachment.previewBitmap != null -> {
                        image(attachment.previewBitmap)
                    }
                    attachment.rawBytes != null -> {
                        inlineData(attachment.rawBytes, attachment.mimeType)
                    }
                }
            }
            text(userPrompt.ifBlank { "لطفاً این فایل را با دقت تحلیل و استدلال کن." })
        }

        return runWithFallback(primary, fallback) { model ->
            val chat = model.startChat(history = geminiHistory)
            val buffer = StringBuilder()
            if (settings.streamingEnabled) {
                chat.sendMessageStream(userContent).collect { chunk ->
                    val delta = chunk.text
                    if (!delta.isNullOrEmpty()) {
                        buffer.append(delta)
                        onDelta(buffer.toString())
                    }
                }
            } else {
                val response = chat.sendMessage(userContent)
                val full = response.text.orEmpty()
                if (full.isNotEmpty()) {
                    buffer.append(full)
                    onDelta(full)
                }
            }
            buffer.toString()
        }
    }

    private suspend fun streamCustomOpenAi(
        settings: LocalSettings,
        history: List<ChatMessage>,
        userPrompt: String,
        attachment: AttachedFile?,
        onDelta: (String) -> Unit
    ): String = withContext(Dispatchers.IO) {
        val baseUrl = settings.customBaseUrl.trim().trimEnd('/')
        require(baseUrl.startsWith("https://")) {
            "آدرس API سفارشی باید با https:// شروع شود."
        }
        require(settings.customApiKey.isNotBlank()) {
            "لطفاً کلید API سفارشی را در بخش تنظیمات وارد کنید."
        }
        val endpoint = if (baseUrl.endsWith("/chat/completions")) baseUrl else "$baseUrl/chat/completions"

        val messages = JSONArray().apply {
            put(JSONObject().put("role", "system").put("content", buildSystemPrompt(settings)))
            history.takeLast(18).filter { it.text.isNotBlank() }.forEach { msg ->
                val role = if (msg.role == "model") "assistant" else "user"
                put(JSONObject().put("role", role).put("content", msg.text))
            }
            val finalUserText = buildString {
                if (attachment?.textContent != null) {
                    append("Attached file: ${attachment.name}\n```\n${attachment.textContent.take(50_000)}\n```\n\n")
                } else if (attachment != null && !attachment.mimeType.startsWith("image/")) {
                    append("Attached binary file: ${attachment.name} (${attachment.mimeType}, ${attachment.sizeBytes} bytes).\n\n")
                }
                append(userPrompt.ifBlank { "Please analyze this file." })
            }
            if (attachment?.rawBytes != null && attachment.mimeType.startsWith("image/")) {
                val b64 = Base64.encodeToString(attachment.rawBytes, Base64.NO_WRAP)
                val contentParts = JSONArray().apply {
                    put(JSONObject().put("type", "text").put("text", finalUserText))
                    put(
                        JSONObject().put("type", "image_url").put(
                            "image_url",
                            JSONObject().put("url", "data:${attachment.mimeType};base64,$b64")
                        )
                    )
                }
                put(JSONObject().put("role", "user").put("content", contentParts))
            } else {
                put(JSONObject().put("role", "user").put("content", finalUserText))
            }
        }

        val bodyJson = JSONObject().apply {
            put("model", settings.customModelName.ifBlank { "gpt-4o-mini" })
            put("messages", messages)
            put("temperature", settings.temperature.toDouble())
            put("max_tokens", settings.maxTokens)
            put("top_p", settings.topP.toDouble())
            put("stream", settings.streamingEnabled)
        }

        val request = Request.Builder()
            .url(endpoint)
            .addHeader("Authorization", "Bearer ${settings.customApiKey.trim()}")
            .addHeader("Content-Type", "application/json")
            .post(bodyJson.toString().toRequestBody("application/json".toMediaType()))
            .build()

        httpClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                val errBody = response.body?.string().orEmpty().take(300)
                throw IllegalStateException("خطای API (${response.code}): ${errBody.ifBlank { response.message }}")
            }
            val body = response.body ?: throw IllegalStateException("پاسخ خالی از سرور دریافت شد.")
            if (!settings.streamingEnabled) {
                val json = JSONObject(body.string())
                val text = json.optJSONArray("choices")
                    ?.optJSONObject(0)
                    ?.optJSONObject("message")
                    ?.optString("content")
                    .orEmpty()
                if (text.isNotEmpty()) onDelta(text)
                return@withContext text
            }

            val accumulated = StringBuilder()
            BufferedReader(InputStreamReader(body.byteStream(), Charsets.UTF_8)).use { reader ->
                while (true) {
                    currentCoroutineContext().ensureActive()
                    val line = reader.readLine() ?: break
                    if (!line.startsWith("data:")) continue
                    val data = line.removePrefix("data:").trim()
                    if (data == "[DONE]") break
                    if (data.isBlank()) continue
                    val chunkJson = try {
                        JSONObject(data)
                    } catch (_: Exception) {
                        continue
                    }
                    val delta = chunkJson.optJSONArray("choices")
                        ?.optJSONObject(0)
                        ?.optJSONObject("delta")
                        ?.optString("content")
                        .orEmpty()
                    if (delta.isNotEmpty()) {
                        accumulated.append(delta)
                        onDelta(accumulated.toString())
                    }
                }
            }
            accumulated.toString()
        }
    }

    suspend fun testCustomConnection(settings: LocalSettings): Result<Long> = withContext(Dispatchers.IO) {
        val start = System.currentTimeMillis()
        try {
            val baseUrl = settings.customBaseUrl.trim().trimEnd('/')
            require(baseUrl.startsWith("https://")) { "آدرس باید با https:// شروع شود." }
            require(settings.customApiKey.isNotBlank()) { "کلید API خالی است." }
            val endpoint = if (baseUrl.endsWith("/chat/completions")) baseUrl else "$baseUrl/chat/completions"
            val payload = JSONObject().apply {
                put("model", settings.customModelName.ifBlank { "gpt-4o-mini" })
                put("messages", JSONArray().put(JSONObject().put("role", "user").put("content", "ping")))
                put("max_tokens", 8)
                put("stream", false)
            }
            val request = Request.Builder()
                .url(endpoint)
                .addHeader("Authorization", "Bearer ${settings.customApiKey.trim()}")
                .addHeader("Content-Type", "application/json")
                .post(payload.toString().toRequestBody("application/json".toMediaType()))
                .build()
            httpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    val err = response.body?.string().orEmpty().take(200)
                    return@withContext Result.failure(
                        IllegalStateException("HTTP ${response.code}: ${err.ifBlank { response.message }}")
                    )
                }
                Result.success(System.currentTimeMillis() - start)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun planScreenActions(
        userCommand: String,
        screenTreeSummary: String,
        screenshot: Bitmap?
    ): ScreenActionPlan {
        val stepSchema = Schema.obj(
            properties = mapOf(
                "action" to Schema.enumeration(
                    values = listOf("tap_text", "tap_xy", "scroll_down", "scroll_up", "type_text", "global", "open_app"),
                    description = "Accessibility action type"
                ),
                "target" to Schema.string(description = "Text to tap, text to type, app name to open, or global action: back, home, recents, notifications, screenshot"),
                "x" to Schema.double(description = "Normalized X coordinate 0..1 when action is tap_xy"),
                "y" to Schema.double(description = "Normalized Y coordinate 0..1 when action is tap_xy"),
                "reason" to Schema.string(description = "Brief Persian explanation of why this step is taken")
            ),
            optionalProperties = listOf("target", "x", "y", "reason")
        )
        val planSchema = Schema.obj(
            properties = mapOf(
                "summary" to Schema.string(description = "Short Persian summary of the executed plan"),
                "steps" to Schema.array(items = stepSchema, description = "Ordered sequence of safe UI actions")
            )
        )
        val configFor = { level: ThinkingLevel ->
            generationConfig {
                responseMimeType = "application/json"
                responseSchema = planSchema
                maxOutputTokens = 4096
                thinkingConfig = thinkingConfig { thinkingLevel = level }
            }
        }
        val primary = Firebase.ai.generativeModel(
            modelName = PRIMARY_MODEL,
            generationConfig = configFor(ThinkingLevel.LOW)
        )
        val fallback = Firebase.ai.generativeModel(
            modelName = FALLBACK_MODEL,
            generationConfig = configFor(ThinkingLevel.MINIMAL)
        )
        val prompt = content("user") {
            if (screenshot != null) image(screenshot)
            text(
                """
                You are Jarvis Android Accessibility Agent.
                Create the shortest safe JSON plan of UI actions for the user command below.
                Only use elements visible in the screen tree or screenshot.
                Respond with Persian summary and reasons.
                
                User Command: $userCommand
                
                Screen Elements:
                ${screenTreeSummary.take(6000)}
                """.trimIndent()
            )
        }
        val rawJson = runWithFallback(primary, fallback) { model ->
            val buf = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                buf.append(chunk.text.orEmpty())
            }
            buf.toString()
        }
        val json = JSONObject(rawJson)
        val summary = json.optString("summary", "برنامه اجرا آماده شد.")
        val stepsArr = json.optJSONArray("steps") ?: JSONArray()
        val steps = buildList {
            for (i in 0 until stepsArr.length()) {
                val obj = stepsArr.optJSONObject(i) ?: continue
                add(
                    ScreenActionStep(
                        action = obj.optString("action", "tap_text"),
                        target = obj.optString("target", ""),
                        x = obj.optDouble("x", 0.5).toFloat().coerceIn(0f, 1f),
                        y = obj.optDouble("y", 0.5).toFloat().coerceIn(0f, 1f),
                        reason = obj.optString("reason", "")
                    )
                )
            }
        }
        return ScreenActionPlan(summary = summary, steps = steps)
    }

    private fun buildSystemPrompt(settings: LocalSettings): String = buildString {
        append("نام تو «${settings.personaName.ifBlank { "جارویس" }}» است.\n")
        append(settings.systemPrompt)
        when (settings.preferredLanguage) {
            "fa" -> append("\nهمیشه با فارسی روان، دقیق و طبیعی پاسخ بده (مگر کاربر زبان دیگری بخواهد).")
            "en" -> append("\nAlways reply in clear, concise English unless asked otherwise.")
            else -> append("\nReply in the same language the user uses.")
        }
    }
}
