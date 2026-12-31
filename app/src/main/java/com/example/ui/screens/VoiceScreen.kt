package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.outlined.VolumeOff
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ui.JarvisViewModel
import com.example.ui.StreamState
import com.example.ui.components.JarvisHudBackground
import com.example.ui.components.JarvisOrb
import com.example.ui.theme.SpaceGroteskFontFamily
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

@Composable
fun VoiceScreen(viewModel: JarvisViewModel) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val voiceState by viewModel.voiceManager.state.collectAsStateWithLifecycle()
    val streamState by viewModel.streamState.collectAsStateWithLifecycle()
    val replyPreview by viewModel.voiceReplyPreview.collectAsStateWithLifecycle()

    var lastSpokenInput by remember { mutableStateOf("") }

    fun triggerListen() {
        viewModel.voiceManager.startListening(settings.speechLocale) { text ->
            lastSpokenInput = text
            viewModel.sendMessage(
                rawPrompt = text,
                speakWhenDone = true,
                onSpokenDone = {
                    if (settings.continuousVoice) {
                        triggerListen()
                    }
                }
            )
        }
    }

    val micLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) triggerListen()
    }

    fun toggleVoice() {
        if (settings.hapticFeedback) haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        when {
            voiceState.listening -> viewModel.voiceManager.stopListening()
            voiceState.speaking -> viewModel.voiceManager.stopSpeaking()
            else -> {
                val granted = ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.RECORD_AUDIO
                ) == PackageManager.PERMISSION_GRANTED
                if (granted) triggerListen()
                else micLauncher.launch(Manifest.permission.RECORD_AUDIO)
            }
        }
    }

    val isThinking = streamState is StreamState.Thinking || streamState is StreamState.Streaming
    val statusBadge = when {
        voiceState.listening -> "LISTENING" to "در حال شنیدن صدای شما…"
        isThinking -> "PROCESSING" to "${settings.personaName} در حال پردازش…"
        voiceState.speaking -> "SPEAKING" to "${settings.personaName} در حال پاسخ صوتی…"
        else -> "STANDBY" to "برای گفتگو روی هسته یا میکروفون بزنید"
    }

    val phaseTransition = rememberInfiniteTransition(label = "wave_phase")
    val wavePhase by phaseTransition.animateFloat(
        initialValue = 0f,
        targetValue = (2 * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1500, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "phase"
    )

    val quickVoiceActions = listOf(
        "خلاصه امروز" to "امروز یک برنامه سه‌گانه سریع و کاربردی برای بهره‌وری بیشتر به من پیشنهاد بده.",
        "وضعیت هوای ذهن" to "یک نکته کوتاه انگیزشی به سبک جارویس به من بگو.",
        "ایده کدنویسی" to "یک ایده پروژه جالب اندروید با هوش مصنوعی معرفی کن.",
        "آموزش کوتاه" to "در سه جمله بگو چطور پرامپت بهتری بنویسم."
    )

    JarvisHudBackground(intense = voiceState.listening || voiceState.speaking || isThinking) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 18.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Telemetry Header Pill
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.72f),
                modifier = Modifier.border(
                    1.dp,
                    (if (voiceState.speaking) MaterialTheme.colorScheme.secondary
                    else MaterialTheme.colorScheme.primary).copy(alpha = 0.45f),
                    RoundedCornerShape(999.dp)
                )
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(
                                when {
                                    voiceState.speaking -> MaterialTheme.colorScheme.secondary
                                    voiceState.listening || isThinking -> MaterialTheme.colorScheme.primary
                                    else -> MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)
                                }
                            )
                    )
                    Text(
                        text = "VOICE CORE • ${statusBadge.first}",
                        fontFamily = SpaceGroteskFontFamily,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (voiceState.speaking) MaterialTheme.colorScheme.secondary
                        else MaterialTheme.colorScheme.primary
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            AnimatedContent(
                targetState = statusBadge.second,
                transitionSpec = { (fadeIn() + slideInVertically { it / 3 }) togetherWith fadeOut() },
                label = "status_text"
            ) { label ->
                Text(
                    text = label,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center
                )
            }

            Spacer(modifier = Modifier.height(14.dp))

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                FilterChip(
                    selected = settings.speechLocale == "fa-IR",
                    onClick = { viewModel.updateSettings { it.copy(speechLocale = "fa-IR") } },
                    label = { Text("فارسی (FA)") }
                )
                FilterChip(
                    selected = settings.speechLocale == "en-US",
                    onClick = { viewModel.updateSettings { it.copy(speechLocale = "en-US") } },
                    label = { Text("English (EN)") }
                )
            }

            Spacer(modifier = Modifier.height(20.dp))

            // Tappable Interactive Holographic Orb
            JarvisOrb(
                size = 248.dp,
                active = isThinking,
                listening = voiceState.listening,
                speaking = voiceState.speaking,
                rmsLevel = voiceState.rmsLevel,
                modifier = Modifier
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = { toggleVoice() }
                    )
                    .testTag("voice_orb_button")
            )

            Spacer(modifier = Modifier.height(16.dp))

            // 18-bar Mirrored Fluid Waveform Visualizer
            val barColor = if (voiceState.speaking) MaterialTheme.colorScheme.secondary
            else MaterialTheme.colorScheme.primary
            val mutedColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.55f)
            Canvas(
                modifier = Modifier
                    .fillMaxWidth(0.86f)
                    .height(52.dp)
            ) {
                val barCount = 19
                val gap = size.width / (barCount * 2f)
                val barW = (size.width - gap * (barCount - 1)) / barCount
                val midY = size.height / 2f
                val centerIdx = (barCount - 1) / 2f

                for (i in 0 until barCount) {
                    val distFactor = 1f - (abs(i - centerIdx) / (centerIdx + 1f))
                    val wave = (sin(wavePhase + i * 0.55f) + 1f) / 2f
                    val level = when {
                        voiceState.listening -> (0.18f + (voiceState.rmsLevel * 0.82f) * (0.45f + 0.55f * wave)) * (0.4f + 0.6f * distFactor)
                        voiceState.speaking -> (0.22f + 0.68f * wave) * (0.35f + 0.65f * distFactor)
                        isThinking -> (0.15f + 0.40f * wave) * (0.5f + 0.5f * distFactor)
                        else -> (0.08f + 0.10f * wave) * (0.5f + 0.5f * distFactor)
                    }
                    val bh = (size.height * level).coerceAtLeast(6f)
                    val x = i * (barW + gap)
                    drawRoundRect(
                        color = if (voiceState.listening || voiceState.speaking || isThinking)
                            barColor.copy(alpha = 0.45f + 0.55f * distFactor)
                        else mutedColor,
                        topLeft = Offset(x, midY - bh / 2f),
                        size = Size(barW, bh),
                        cornerRadius = CornerRadius(barW / 2f, barW / 2f)
                    )
                }
            }

            Spacer(modifier = Modifier.height(18.dp))

            // Primary Voice Control Deck
            Row(
                horizontalArrangement = Arrangement.spacedBy(18.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = { viewModel.voiceManager.stopSpeaking() },
                    modifier = Modifier
                        .size(56.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.9f))
                        .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f), CircleShape)
                        .testTag("voice_mute_button")
                ) {
                    Icon(
                        Icons.Outlined.VolumeOff,
                        contentDescription = "توقف پخش صوت",
                        tint = MaterialTheme.colorScheme.onSurface
                    )
                }

                Button(
                    onClick = { toggleVoice() },
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = when {
                            voiceState.listening -> MaterialTheme.colorScheme.secondary
                            voiceState.speaking -> MaterialTheme.colorScheme.error
                            else -> MaterialTheme.colorScheme.primary
                        }
                    ),
                    modifier = Modifier
                        .size(84.dp)
                        .testTag("voice_listen_button")
                ) {
                    Icon(
                        imageVector = if (voiceState.listening || voiceState.speaking) Icons.Default.Stop
                        else Icons.Default.Mic,
                        contentDescription = if (voiceState.listening) "توقف ضبط" else "شروع صحبت",
                        modifier = Modifier.size(34.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(20.dp))

            // Animated User Transcript Card
            AnimatedVisibility(
                visible = voiceState.partialTranscript.isNotBlank() || lastSpokenInput.isNotBlank(),
                enter = fadeIn() + slideInVertically { it / 2 },
                exit = fadeOut()
            ) {
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f),
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 10.dp)
                        .border(
                            1.dp,
                            MaterialTheme.colorScheme.primary.copy(alpha = 0.35f),
                            RoundedCornerShape(18.dp)
                        )
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Text(
                            text = "شما گفتید:",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = if (voiceState.listening && voiceState.partialTranscript.isNotBlank())
                                voiceState.partialTranscript else lastSpokenInput,
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                }
            }

            // Animated Jarvis Spoken Response Card
            AnimatedVisibility(
                visible = replyPreview.isNotBlank(),
                enter = fadeIn() + slideInVertically { it / 2 },
                exit = fadeOut()
            ) {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.85f),
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 10.dp)
                        .border(
                            1.dp,
                            MaterialTheme.colorScheme.secondary.copy(alpha = 0.35f),
                            RoundedCornerShape(18.dp)
                        )
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Text(
                            text = "${settings.personaName}:",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.secondary
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = replyPreview,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }

            voiceState.lastError?.let { err ->
                Text(
                    text = err,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(bottom = 10.dp)
                )
            }

            // Quick one-tap voice commands
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(vertical = 4.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                items(quickVoiceActions) { (title, prompt) ->
                    AssistChip(
                        onClick = {
                            lastSpokenInput = prompt
                            viewModel.sendMessage(
                                rawPrompt = prompt,
                                speakWhenDone = true,
                                onSpokenDone = {
                                    if (settings.continuousVoice) triggerListen()
                                }
                            )
                        },
                        label = { Text(title, style = MaterialTheme.typography.labelMedium) },
                        leadingIcon = {
                            Icon(
                                Icons.Default.AutoAwesome,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(16.dp)
                            )
                        },
                        shape = RoundedCornerShape(14.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Continuous Conversation Toggle
            Surface(
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.72f),
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(
                        1.dp,
                        MaterialTheme.colorScheme.outline.copy(alpha = 0.45f),
                        RoundedCornerShape(18.dp)
                    )
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "گفتگوی صوتی پیوسته (Hands-Free)",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Medium
                        )
                        Text(
                            text = "پس از پایان پاسخ جارویس، به‌صورت خودکار دوباره گوش می‌دهد",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = settings.continuousVoice,
                        onCheckedChange = { enabled ->
                            viewModel.updateSettings { it.copy(continuousVoice = enabled) }
                        }
                    )
                }
            }
            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}
