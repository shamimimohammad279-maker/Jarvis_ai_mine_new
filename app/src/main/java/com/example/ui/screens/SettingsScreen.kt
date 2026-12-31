package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Logout
import androidx.compose.material.icons.outlined.AccountCircle
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Psychology
import androidx.compose.material.icons.outlined.RecordVoiceOver
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material.icons.outlined.SettingsAccessibility
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.agent.JarvisAccessibilityService
import com.example.core.signOutGoogle
import com.example.data.AiEngineMode
import com.example.data.DEFAULT_API_PRESETS
import com.example.data.ThemeMode
import com.example.data.ThinkingDepth
import com.example.ui.ConnectionTestState
import com.example.ui.JarvisViewModel
import com.example.ui.theme.EmeraldOnline
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import kotlin.math.roundToInt

@Composable
fun SettingsScreen(
    viewModel: JarvisViewModel,
    onSignedOut: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val testState by viewModel.connectionTestState.collectAsStateWithLifecycle()
    val prompts by viewModel.quickPrompts.collectAsStateWithLifecycle()
    val agentState by JarvisAccessibilityService.state.collectAsStateWithLifecycle()

    val currentUser = Firebase.auth.currentUser
    var showKey by rememberSaveable { mutableStateOf(false) }
    var newPromptTitle by rememberSaveable { mutableStateOf("") }
    var newPromptBody by rememberSaveable { mutableStateOf("") }
    var newPromptCat by rememberSaveable { mutableStateOf("chat") }

    var hasMic by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    val micPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted -> hasMic = granted }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text(
            text = "تنظیمات گسترده جارویس",
            style = MaterialTheme.typography.headlineMedium,
            color = MaterialTheme.colorScheme.onBackground
        )

        // 1. Google Account Section
        SettingsSectionCard(icon = Icons.Outlined.AccountCircle, title = "حساب گوگل و همگام‌سازی ابری") {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(
                        Icons.Outlined.AccountCircle,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(10.dp)
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = currentUser?.displayName ?: "کاربر گوگل",
                        style = MaterialTheme.typography.titleMedium
                    )
                    Text(
                        text = currentUser?.email.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = EmeraldOnline.copy(alpha = 0.16f)
                ) {
                    Text(
                        text = "متصل",
                        style = MaterialTheme.typography.labelSmall,
                        color = EmeraldOnline,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }
            OutlinedButton(
                onClick = {
                    signOutGoogle(credentialManager, scope, onSignOutComplete = onSignedOut)
                },
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("sign_out_button")
            ) {
                Icon(Icons.AutoMirrored.Outlined.Logout, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text("خروج / تغییر حساب گوگل")
            }
        }

        // 2. AI Engine & Custom API Section
        SettingsSectionCard(icon = Icons.Outlined.Key, title = "موتور هوش مصنوعی و API سفارشی") {
            Text(
                text = "حالت پیش‌فرض بدون نیاز به کلید از Gemini داخلی استفاده می‌کند. برای مدل‌های دیگر کلید و آدرس API خودتان را تنظیم کنید (فقط روی همین دستگاه ذخیره می‌شود).",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                AiEngineMode.entries.forEach { mode ->
                    FilterChip(
                        selected = settings.engineMode == mode,
                        onClick = { viewModel.updateSettings { it.copy(engineMode = mode) } },
                        label = { Text(mode.labelFa) },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            if (settings.engineMode == AiEngineMode.CUSTOM_OPENAI) {
                Text(
                    text = "انتخاب سریع سرویس‌دهنده:",
                    style = MaterialTheme.typography.labelLarge
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(DEFAULT_API_PRESETS) { preset ->
                        FilterChip(
                            selected = settings.customPresetId == preset.id,
                            onClick = {
                                viewModel.updateSettings {
                                    it.copy(
                                        customPresetId = preset.id,
                                        customBaseUrl = preset.baseUrl,
                                        customModelName = preset.defaultModel
                                    )
                                }
                            },
                            label = { Text(preset.title) }
                        )
                    }
                }

                OutlinedTextField(
                    value = settings.customBaseUrl,
                    onValueChange = { url -> viewModel.updateSettings { it.copy(customBaseUrl = url) } },
                    label = { Text("Base URL (HTTPS)") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("custom_api_url_input")
                )
                OutlinedTextField(
                    value = settings.customApiKey,
                    onValueChange = { key -> viewModel.updateSettings { it.copy(customApiKey = key) } },
                    label = { Text("API Key (ذخیره کاملاً محلی)") },
                    singleLine = true,
                    visualTransformation = if (showKey) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = {
                        IconButton(onClick = { showKey = !showKey }) {
                            Icon(
                                if (showKey) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                                contentDescription = "نمایش کلید"
                            )
                        }
                    },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("custom_api_key_input")
                )
                OutlinedTextField(
                    value = settings.customModelName,
                    onValueChange = { model -> viewModel.updateSettings { it.copy(customModelName = model) } },
                    label = { Text("نام مدل (مثلاً gpt-4o یا deepseek-chat)") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("custom_api_model_input")
                )

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = { viewModel.testCustomApiConnection() },
                        enabled = testState !is ConnectionTestState.Testing,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("test_api_connection_button")
                    ) {
                        if (testState is ConnectionTestState.Testing) {
                            CircularProgressIndicator(
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.size(18.dp)
                            )
                        } else {
                            Text("تست اتصال API")
                        }
                    }
                    OutlinedButton(
                        onClick = { viewModel.clearCustomApiKey() },
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text("پاک کردن کلید")
                    }
                }

                when (val ts = testState) {
                    is ConnectionTestState.Success -> {
                        Text(
                            text = "اتصال موفق بود! تاخیر: ${ts.latencyMs}ms",
                            style = MaterialTheme.typography.bodySmall,
                            color = EmeraldOnline
                        )
                    }
                    is ConnectionTestState.Error -> {
                        Text(
                            text = ts.message,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                    else -> Unit
                }
            } else {
                Text(
                    text = "عمق استدلال Gemini داخلی:",
                    style = MaterialTheme.typography.labelLarge
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ThinkingDepth.entries.forEach { depth ->
                        FilterChip(
                            selected = settings.thinkingDepth == depth,
                            onClick = { viewModel.updateSettings { it.copy(thinkingDepth = depth) } },
                            label = { Text(depth.labelFa) }
                        )
                    }
                }
            }

            // Shared Model Parameters
            LabeledSlider(
                label = "خلاقیت (Temperature)",
                valueText = String.format("%.2f", settings.temperature),
                value = settings.temperature,
                range = 0f..1.5f
            ) { v -> viewModel.updateSettings { it.copy(temperature = v) } }

            LabeledSlider(
                label = "حداکثر توکن پاسخ (Max Tokens)",
                valueText = settings.maxTokens.toString(),
                value = settings.maxTokens.toFloat(),
                range = 256f..8192f
            ) { v -> viewModel.updateSettings { it.copy(maxTokens = (v / 128).roundToInt() * 128) } }

            LabeledSlider(
                label = "Top-P",
                valueText = String.format("%.2f", settings.topP),
                value = settings.topP,
                range = 0.1f..1.0f
            ) { v -> viewModel.updateSettings { it.copy(topP = v) } }

            SettingSwitchRow(
                title = "نمایش زنده پاسخ (Streaming)",
                subtitle = "نمایش کلمه‌به‌کلمه متن برای سرعت بیشتر",
                checked = settings.streamingEnabled
            ) { checked -> viewModel.updateSettings { it.copy(streamingEnabled = checked) } }
        }

        // 3. Persona & System Prompt
        SettingsSectionCard(icon = Icons.Outlined.Psychology, title = "شخصیت و دستور سیستمی") {
            OutlinedTextField(
                value = settings.personaName,
                onValueChange = { name -> viewModel.updateSettings { it.copy(personaName = name) } },
                label = { Text("نام دستیار") },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = settings.systemPrompt,
                onValueChange = { sys -> viewModel.updateSettings { it.copy(systemPrompt = sys) } },
                label = { Text("دستور سیستمی (System Prompt)") },
                minLines = 3,
                maxLines = 6,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            )
            Text("زبان پیش‌فرض پاسخ:", style = MaterialTheme.typography.labelLarge)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("fa" to "فارسی", "en" to "English", "auto" to "خودکار").forEach { (code, lbl) ->
                    FilterChip(
                        selected = settings.preferredLanguage == code,
                        onClick = { viewModel.updateSettings { it.copy(preferredLanguage = code) } },
                        label = { Text(lbl) }
                    )
                }
            }
        }

        // 4. Quick Prompts Manager
        SettingsSectionCard(icon = Icons.Outlined.AutoAwesome, title = "دستورات سریع ابری") {
            OutlinedTextField(
                value = newPromptTitle,
                onValueChange = { newPromptTitle = it },
                label = { Text("عنوان میانبر") },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = newPromptBody,
                onValueChange = { newPromptBody = it },
                label = { Text("متن دستور") },
                maxLines = 3,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            )
            Button(
                onClick = {
                    viewModel.saveQuickPrompt(newPromptTitle, newPromptBody, newPromptCat)
                    newPromptTitle = ""
                    newPromptBody = ""
                },
                enabled = newPromptTitle.isNotBlank() && newPromptBody.isNotBlank(),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("افزودن دستور سریع")
            }
            prompts.forEach { p ->
                Surface(
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.65f),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(start = 12.dp, top = 6.dp, bottom = 6.dp, end = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(p.title, style = MaterialTheme.typography.labelLarge)
                            Text(
                                p.instruction,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1
                            )
                        }
                        IconButton(onClick = { viewModel.deleteQuickPrompt(p.id) }) {
                            Icon(
                                Icons.Outlined.Delete,
                                contentDescription = "حذف دستور",
                                tint = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                }
            }
        }

        // 5. Voice & TTS Settings
        SettingsSectionCard(icon = Icons.Outlined.RecordVoiceOver, title = "تنظیمات صدا و گفتگو") {
            SettingSwitchRow(
                title = "خواندن خودکار پاسخ‌ها",
                subtitle = "جارویس پاسخ‌های جدید چت را بلند می‌خواند",
                checked = settings.autoSpeak
            ) { checked -> viewModel.updateSettings { it.copy(autoSpeak = checked) } }

            SettingSwitchRow(
                title = "مکالمه صوتی پیوسته",
                subtitle = "در تب صوتی پس از پاسخ دوباره گوش می‌دهد",
                checked = settings.continuousVoice
            ) { checked -> viewModel.updateSettings { it.copy(continuousVoice = checked) } }

            LabeledSlider(
                label = "سرعت گفتار",
                valueText = String.format("%.1fx", settings.voiceSpeed),
                value = settings.voiceSpeed,
                range = 0.6f..1.8f
            ) { v -> viewModel.updateSettings { it.copy(voiceSpeed = v) } }

            LabeledSlider(
                label = "زیر و بمی صدا (Pitch)",
                valueText = String.format("%.1f", settings.voicePitch),
                value = settings.voicePitch,
                range = 0.6f..1.6f
            ) { v -> viewModel.updateSettings { it.copy(voicePitch = v) } }

            OutlinedButton(
                onClick = {
                    val sample = if (settings.speechLocale.startsWith("fa"))
                        "سلام! من جارویس هستم و صدای من فعال است."
                    else "Hello! I am Jarvis, your voice interface is online."
                    viewModel.voiceManager.speak(
                        sample,
                        rate = settings.voiceSpeed,
                        pitch = settings.voicePitch,
                        preferredLocale = settings.speechLocale
                    )
                },
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("تست صدای جارویس")
            }
        }

        // 6. Appearance & UX
        SettingsSectionCard(icon = Icons.Outlined.Palette, title = "ظاهر و تجربه کاربری") {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ThemeMode.entries.forEach { mode ->
                    FilterChip(
                        selected = settings.themeMode == mode,
                        onClick = { viewModel.updateSettings { it.copy(themeMode = mode) } },
                        label = { Text(mode.labelFa) }
                    )
                }
            }
            SettingSwitchRow(
                title = "رنگ‌های پویا (Material You)",
                subtitle = "هماهنگ با تصویر زمینه در اندروید ۱۲+",
                checked = settings.dynamicColor
            ) { checked -> viewModel.updateSettings { it.copy(dynamicColor = checked) } }

            SettingSwitchRow(
                title = "بازخورد لرزشی (Haptic)",
                subtitle = "لرزش ظریف هنگام ارسال و لمس دکمه‌ها",
                checked = settings.hapticFeedback
            ) { checked -> viewModel.updateSettings { it.copy(hapticFeedback = checked) } }

            SettingSwitchRow(
                title = "ارسال پیام با دکمه Enter",
                subtitle = "مناسب برای کیبورد سخت‌افزاری یا تبلت",
                checked = settings.enterToSend
            ) { checked -> viewModel.updateSettings { it.copy(enterToSend = checked) } }
        }

        // 7. Permissions & Security
        SettingsSectionCard(icon = Icons.Outlined.Security, title = "مجوزها و حریم خصوصی") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Outlined.Mic, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Text("میکروفون: ${if (hasMic) "مجاز" else "نیاز به اجازه"}")
                }
                if (!hasMic) {
                    TextButton(onClick = { micPermLauncher.launch(Manifest.permission.RECORD_AUDIO) }) {
                        Text("فعال‌سازی")
                    }
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        Icons.Outlined.SettingsAccessibility,
                        contentDescription = null,
                        tint = if (agentState.connected) EmeraldOnline else MaterialTheme.colorScheme.secondary
                    )
                    Text("کنترل صفحه: ${if (agentState.connected) "فعال" else "غیرفعال"}")
                }
                TextButton(onClick = { JarvisAccessibilityService.openAccessibilitySettings(context) }) {
                    Text("تنظیمات")
                }
            }
            TextButton(
                onClick = { viewModel.resetLocalDefaults() },
                modifier = Modifier.align(Alignment.End)
            ) {
                Text("بازنشانی تنظیمات محلی", color = MaterialTheme.colorScheme.error)
            }
        }

        Spacer(modifier = Modifier.height(18.dp))
    }
}

@Composable
private fun SettingsSectionCard(
    icon: ImageVector,
    title: String,
    content: @Composable ColumnScope.() -> Unit
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.85f),
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.55f), RoundedCornerShape(18.dp))
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            }
            content()
        }
    }
}

@Composable
private fun SettingSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.labelLarge)
            Text(
                subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun LabeledSlider(
    label: String,
    valueText: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit
) {
    Column {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(label, style = MaterialTheme.typography.labelLarge)
            Text(
                valueText,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary
            )
        }
        Slider(
            value = value,
            onValueChange = onValueChange,
            valueRange = range
        )
    }
}
