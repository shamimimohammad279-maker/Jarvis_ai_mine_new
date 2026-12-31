package com.example.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import java.io.IOException

private val Context.jarvisDataStore by preferencesDataStore(name = "jarvis_local_settings")

class LocalPreferencesStore(private val context: Context) {

    private object Keys {
        val ENGINE_MODE = stringPreferencesKey("engine_mode")
        val CUSTOM_PRESET_ID = stringPreferencesKey("custom_preset_id")
        val CUSTOM_BASE_URL = stringPreferencesKey("custom_base_url")
        val CUSTOM_API_KEY = stringPreferencesKey("custom_api_key")
        val CUSTOM_MODEL = stringPreferencesKey("custom_model")
        val TEMPERATURE = floatPreferencesKey("temperature")
        val MAX_TOKENS = intPreferencesKey("max_tokens")
        val TOP_P = floatPreferencesKey("top_p")
        val STREAMING = booleanPreferencesKey("streaming_enabled")
        val THINKING_DEPTH = stringPreferencesKey("thinking_depth")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val DYNAMIC_COLOR = booleanPreferencesKey("dynamic_color")
        val HAPTIC = booleanPreferencesKey("haptic_feedback")
        val ENTER_TO_SEND = booleanPreferencesKey("enter_to_send")
        val SPEECH_LOCALE = stringPreferencesKey("speech_locale")
        val CONTINUOUS_VOICE = booleanPreferencesKey("continuous_voice")
        val AUTO_SPEAK = booleanPreferencesKey("auto_speak")
        val VOICE_SPEED = floatPreferencesKey("voice_speed")
        val VOICE_PITCH = floatPreferencesKey("voice_pitch")
        val PREFERRED_LANGUAGE = stringPreferencesKey("preferred_language")
        val PERSONA_NAME = stringPreferencesKey("persona_name")
        val SYSTEM_PROMPT = stringPreferencesKey("system_prompt")
    }

    val settingsFlow: Flow<LocalSettings> = context.jarvisDataStore.data
        .catch { e ->
            if (e is IOException) emit(androidx.datastore.preferences.core.emptyPreferences())
            else throw e
        }
        .map { prefs ->
            val engineRaw = prefs[Keys.ENGINE_MODE]
            val themeRaw = prefs[Keys.THEME_MODE]
            val depthRaw = prefs[Keys.THINKING_DEPTH]
            LocalSettings(
                engineMode = enumValues<AiEngineMode>().firstOrNull { it.name == engineRaw }
                    ?: AiEngineMode.FIREBASE_GEMINI,
                customPresetId = prefs[Keys.CUSTOM_PRESET_ID] ?: "openai",
                customBaseUrl = prefs[Keys.CUSTOM_BASE_URL] ?: "https://api.openai.com/v1",
                customApiKey = prefs[Keys.CUSTOM_API_KEY] ?: "",
                customModelName = prefs[Keys.CUSTOM_MODEL] ?: "gpt-4o-mini",
                temperature = prefs[Keys.TEMPERATURE] ?: 0.7f,
                maxTokens = prefs[Keys.MAX_TOKENS] ?: 2048,
                topP = prefs[Keys.TOP_P] ?: 0.95f,
                streamingEnabled = prefs[Keys.STREAMING] ?: true,
                thinkingDepth = enumValues<ThinkingDepth>().firstOrNull { it.name == depthRaw }
                    ?: ThinkingDepth.LOW,
                themeMode = enumValues<ThemeMode>().firstOrNull { it.name == themeRaw }
                    ?: ThemeMode.DARK,
                dynamicColor = prefs[Keys.DYNAMIC_COLOR] ?: false,
                hapticFeedback = prefs[Keys.HAPTIC] ?: true,
                enterToSend = prefs[Keys.ENTER_TO_SEND] ?: false,
                speechLocale = prefs[Keys.SPEECH_LOCALE] ?: "fa-IR",
                continuousVoice = prefs[Keys.CONTINUOUS_VOICE] ?: false,
                autoSpeak = prefs[Keys.AUTO_SPEAK] ?: false,
                voiceSpeed = prefs[Keys.VOICE_SPEED] ?: 1.0f,
                voicePitch = prefs[Keys.VOICE_PITCH] ?: 1.0f,
                preferredLanguage = prefs[Keys.PREFERRED_LANGUAGE] ?: "fa",
                personaName = prefs[Keys.PERSONA_NAME] ?: "جارویس",
                systemPrompt = prefs[Keys.SYSTEM_PROMPT]
                    ?: "تو جارویس هستی؛ یک دستیار هوشمند جامع، دقیق، خلاق و محترمانه. پاسخ‌ها را شفاف، ساختاریافته و به زبان کاربر (معمولاً فارسی روان) ارائه بده و هنگام ارائه کد، آن را داخل بلوک کد استاندارد قرار بده."
            )
        }

    suspend fun update(transform: (LocalSettings) -> LocalSettings) {
        context.jarvisDataStore.edit { prefs ->
            val current = LocalSettings(
                engineMode = enumValues<AiEngineMode>().firstOrNull { it.name == prefs[Keys.ENGINE_MODE] }
                    ?: AiEngineMode.FIREBASE_GEMINI,
                customPresetId = prefs[Keys.CUSTOM_PRESET_ID] ?: "openai",
                customBaseUrl = prefs[Keys.CUSTOM_BASE_URL] ?: "https://api.openai.com/v1",
                customApiKey = prefs[Keys.CUSTOM_API_KEY] ?: "",
                customModelName = prefs[Keys.CUSTOM_MODEL] ?: "gpt-4o-mini",
                temperature = prefs[Keys.TEMPERATURE] ?: 0.7f,
                maxTokens = prefs[Keys.MAX_TOKENS] ?: 2048,
                topP = prefs[Keys.TOP_P] ?: 0.95f,
                streamingEnabled = prefs[Keys.STREAMING] ?: true,
                thinkingDepth = enumValues<ThinkingDepth>().firstOrNull { it.name == prefs[Keys.THINKING_DEPTH] }
                    ?: ThinkingDepth.LOW,
                themeMode = enumValues<ThemeMode>().firstOrNull { it.name == prefs[Keys.THEME_MODE] }
                    ?: ThemeMode.DARK,
                dynamicColor = prefs[Keys.DYNAMIC_COLOR] ?: false,
                hapticFeedback = prefs[Keys.HAPTIC] ?: true,
                enterToSend = prefs[Keys.ENTER_TO_SEND] ?: false,
                speechLocale = prefs[Keys.SPEECH_LOCALE] ?: "fa-IR",
                continuousVoice = prefs[Keys.CONTINUOUS_VOICE] ?: false,
                autoSpeak = prefs[Keys.AUTO_SPEAK] ?: false,
                voiceSpeed = prefs[Keys.VOICE_SPEED] ?: 1.0f,
                voicePitch = prefs[Keys.VOICE_PITCH] ?: 1.0f,
                preferredLanguage = prefs[Keys.PREFERRED_LANGUAGE] ?: "fa",
                personaName = prefs[Keys.PERSONA_NAME] ?: "جارویس",
                systemPrompt = prefs[Keys.SYSTEM_PROMPT]
                    ?: "تو جارویس هستی؛ یک دستیار هوشمند جامع، دقیق، خلاق و محترمانه. پاسخ‌ها را شفاف، ساختاریافته و به زبان کاربر (معمولاً فارسی روان) ارائه بده و هنگام ارائه کد، آن را داخل بلوک کد استاندارد قرار بده."
            )
            val next = transform(current)
            prefs[Keys.ENGINE_MODE] = next.engineMode.name
            prefs[Keys.CUSTOM_PRESET_ID] = next.customPresetId
            prefs[Keys.CUSTOM_BASE_URL] = next.customBaseUrl.trim()
            prefs[Keys.CUSTOM_API_KEY] = next.customApiKey.trim()
            prefs[Keys.CUSTOM_MODEL] = next.customModelName.trim()
            prefs[Keys.TEMPERATURE] = next.temperature.coerceIn(0f, 2f)
            prefs[Keys.MAX_TOKENS] = next.maxTokens.coerceIn(128, 16384)
            prefs[Keys.TOP_P] = next.topP.coerceIn(0.1f, 1f)
            prefs[Keys.STREAMING] = next.streamingEnabled
            prefs[Keys.THINKING_DEPTH] = next.thinkingDepth.name
            prefs[Keys.THEME_MODE] = next.themeMode.name
            prefs[Keys.DYNAMIC_COLOR] = next.dynamicColor
            prefs[Keys.HAPTIC] = next.hapticFeedback
            prefs[Keys.ENTER_TO_SEND] = next.enterToSend
            prefs[Keys.SPEECH_LOCALE] = next.speechLocale
            prefs[Keys.CONTINUOUS_VOICE] = next.continuousVoice
            prefs[Keys.AUTO_SPEAK] = next.autoSpeak
            prefs[Keys.VOICE_SPEED] = next.voiceSpeed.coerceIn(0.5f, 2.0f)
            prefs[Keys.VOICE_PITCH] = next.voicePitch.coerceIn(0.5f, 2.0f)
            prefs[Keys.PREFERRED_LANGUAGE] = next.preferredLanguage
            prefs[Keys.PERSONA_NAME] = next.personaName.take(80)
            prefs[Keys.SYSTEM_PROMPT] = next.systemPrompt.take(4000)
        }
    }

    suspend fun clearCustomApiKey() {
        context.jarvisDataStore.edit { it.remove(Keys.CUSTOM_API_KEY) }
    }

    suspend fun resetDefaults() {
        context.jarvisDataStore.edit { it.clear() }
    }
}
