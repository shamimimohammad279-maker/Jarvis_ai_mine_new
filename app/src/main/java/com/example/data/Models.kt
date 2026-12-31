package com.example.data

import android.graphics.Bitmap
import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class AiEngineMode(val labelFa: String) {
    FIREBASE_GEMINI("Gemini داخلی (پیش‌فرض)"),
    CUSTOM_OPENAI("API سفارشی (OpenAI / سازگار)")
}

enum class ThemeMode(val labelFa: String) {
    DARK("تاریک جارویس"),
    LIGHT("روشن"),
    SYSTEM("هماهنگ با سیستم")
}

enum class ThinkingDepth(val labelFa: String) {
    LOW("سریع (Low)"),
    MEDIUM("متوازن (Medium)"),
    HIGH("عمیق (High)")
}

data class CustomApiPreset(
    val id: String,
    val title: String,
    val baseUrl: String,
    val defaultModel: String
)

val DEFAULT_API_PRESETS = listOf(
    CustomApiPreset("openai", "OpenAI", "https://api.openai.com/v1", "gpt-4o-mini"),
    CustomApiPreset("openrouter", "OpenRouter", "https://openrouter.ai/api/v1", "google/gemini-2.5-flash"),
    CustomApiPreset("deepseek", "DeepSeek", "https://api.deepseek.com/v1", "deepseek-chat"),
    CustomApiPreset("groq", "Groq", "https://api.groq.com/openai/v1", "llama-3.3-70b-versatile"),
    CustomApiPreset("custom", "سفارشی", "https://api.openai.com/v1", "gpt-4o")
)

data class LocalSettings(
    val engineMode: AiEngineMode = AiEngineMode.FIREBASE_GEMINI,
    val customPresetId: String = "openai",
    val customBaseUrl: String = "https://api.openai.com/v1",
    val customApiKey: String = "",
    val customModelName: String = "gpt-4o-mini",
    val temperature: Float = 0.7f,
    val maxTokens: Int = 2048,
    val topP: Float = 0.95f,
    val streamingEnabled: Boolean = true,
    val thinkingDepth: ThinkingDepth = ThinkingDepth.LOW,
    val themeMode: ThemeMode = ThemeMode.DARK,
    val dynamicColor: Boolean = false,
    val hapticFeedback: Boolean = true,
    val enterToSend: Boolean = false,
    val speechLocale: String = "fa-IR",
    val continuousVoice: Boolean = false,
    val autoSpeak: Boolean = false,
    val voiceSpeed: Float = 1.0f,
    val voicePitch: Float = 1.0f,
    val preferredLanguage: String = "fa",
    val personaName: String = "جارویس",
    val systemPrompt: String = "تو جارویس هستی؛ یک دستیار هوشمند جامع، دقیق، خلاق و محترمانه. پاسخ‌ها را شفاف، ساختاریافته و به زبان کاربر (معمولاً فارسی روان) ارائه بده و هنگام ارائه کد، آن را داخل بلوک کد استاندارد قرار بده."
)

data class AttachedFile(
    val name: String,
    val mimeType: String,
    val sizeBytes: Long,
    val rawBytes: ByteArray? = null,
    val textContent: String? = null,
    val previewBitmap: Bitmap? = null
)

data class ScreenActionStep(
    val action: String, // "tap_text", "tap_xy", "swipe", "scroll_down", "scroll_up", "type_text", "global", "open_app"
    val target: String = "",
    val x: Float = 0f,
    val y: Float = 0f,
    val x2: Float = 0f,
    val y2: Float = 0f,
    val reason: String = ""
)

data class ScreenActionPlan(
    val summary: String,
    val steps: List<ScreenActionStep>
)

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "",
    val email: String = "",
    val personaName: String = "جارویس",
    val systemPrompt: String = "تو جارویس هستی؛ یک دستیار هوشمند جامع، دقیق و محترمانه.",
    val preferredLanguage: String = "fa",
    val voiceSpeed: Double = 1.0,
    val voicePitch: Double = 1.0,
    val autoSpeak: Boolean = false,
    val thinkingDepth: String = "LOW",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class Conversation(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "گفتگوی جدید",
    val modelLabel: String = "gemini-4-hydrogen",
    val lastMessagePreview: String = "",
    val messageCount: Long = 0L,
    val pinned: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ChatMessage(
    @DocumentId val id: String = "",
    val userId: String = "",
    val conversationId: String = "",
    val role: String = "user",
    val text: String = "",
    val attachmentName: String? = null,
    val attachmentMime: String? = null,
    val providerTag: String = "gemini-4-hydrogen",
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class QuickPrompt(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val instruction: String = "",
    val category: String = "chat",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ScreenActionLog(
    @DocumentId val id: String = "",
    val userId: String = "",
    val actionType: String = "tap",
    val summary: String = "",
    val succeeded: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null
)
