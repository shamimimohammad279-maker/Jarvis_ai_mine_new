package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.Apps
import androidx.compose.material.icons.outlined.ArrowDownward
import androidx.compose.material.icons.outlined.ArrowUpward
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Screenshot
import androidx.compose.material.icons.outlined.SettingsAccessibility
import androidx.compose.material.icons.outlined.TouchApp
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.agent.JarvisAccessibilityService
import com.example.ui.JarvisViewModel
import com.example.ui.ScreenAgentRunState
import com.example.ui.theme.EmeraldOnline

@Composable
fun ScreenControlScreen(
    viewModel: JarvisViewModel,
    onGoToChat: () -> Unit
) {
    val context = LocalContext.current
    val agentState by JarvisAccessibilityService.state.collectAsStateWithLifecycle()
    val runState by viewModel.screenRunState.collectAsStateWithLifecycle()
    val logs by viewModel.screenLogs.collectAsStateWithLifecycle()

    var commandText by rememberSaveable { mutableStateOf("") }
    var appToOpen by rememberSaveable { mutableStateOf("") }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text(
            text = "کنترل و بینایی صفحه‌نمایش",
            style = MaterialTheme.typography.headlineMedium,
            color = MaterialTheme.colorScheme.onBackground
        )
        Text(
            text = "پس از نصب APK و فعال‌سازی سرویس دسترسی، جارویس صفحه را می‌بیند، تحلیل می‌کند و لمس/اسکرول/تایپ انجام می‌دهد.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        // Status Card
        Surface(
            color = if (agentState.connected) EmeraldOnline.copy(alpha = 0.12f)
            else MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f),
            shape = RoundedCornerShape(18.dp),
            modifier = Modifier
                .fillMaxWidth()
                .border(
                    1.dp,
                    if (agentState.connected) EmeraldOnline.copy(alpha = 0.5f)
                    else MaterialTheme.colorScheme.secondary.copy(alpha = 0.5f),
                    RoundedCornerShape(18.dp)
                )
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = if (agentState.connected) Icons.Default.CheckCircle
                        else Icons.Outlined.WarningAmber,
                        contentDescription = null,
                        tint = if (agentState.connected) EmeraldOnline else MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.size(28.dp)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (agentState.connected) "سرویس دسترسی فعال است"
                            else "سرویس دسترسی غیرفعال است",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = agentState.lastStatus,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                if (agentState.currentPackage.isNotBlank()) {
                    Text(
                        text = "برنامه فعال: ${agentState.currentPackage}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(
                        onClick = { JarvisAccessibilityService.openAccessibilitySettings(context) },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("open_accessibility_settings_button")
                    ) {
                        Icon(
                            Icons.Outlined.SettingsAccessibility,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(if (agentState.connected) "مدیریت مجوز" else "فعال‌سازی دسترسی")
                    }
                    OutlinedButton(
                        onClick = {
                            JarvisAccessibilityService.instance?.refreshScreenNodes()
                        },
                        enabled = agentState.connected,
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(
                            Icons.Outlined.Refresh,
                            contentDescription = "بازخوانی صفحه",
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }

        // Natural Language AI Screen Command
        Surface(
            color = MaterialTheme.colorScheme.surfaceVariant,
            shape = RoundedCornerShape(18.dp),
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f), RoundedCornerShape(18.dp))
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        Icons.Outlined.TouchApp,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = "فرمان هوشمند کنترل صفحه",
                        style = MaterialTheme.typography.titleMedium
                    )
                }
                OutlinedTextField(
                    value = commandText,
                    onValueChange = { commandText = it },
                    placeholder = { Text("مثال: اسکرول کن پایین، تنظیمات را باز کن، روی دکمه ارسال بزن…") },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("screen_command_input")
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = {
                            viewModel.runScreenCommand(commandText)
                        },
                        enabled = commandText.isNotBlank() && runState !is ScreenAgentRunState.Running,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("run_screen_command_button")
                    ) {
                        if (runState is ScreenAgentRunState.Running) {
                            CircularProgressIndicator(
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.size(18.dp)
                            )
                        } else {
                            Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("اجرای هوشمند")
                        }
                    }
                    FilledTonalButton(
                        onClick = {
                            viewModel.analyzeScreenInChat()
                            onGoToChat()
                        },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.testTag("analyze_screen_button")
                    ) {
                        Icon(Icons.Outlined.Visibility, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("تحلیل صفحه")
                    }
                }
                when (val s = runState) {
                    is ScreenAgentRunState.Result -> {
                        Surface(
                            color = if (s.succeeded) EmeraldOnline.copy(alpha = 0.14f)
                            else MaterialTheme.colorScheme.error.copy(alpha = 0.14f),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "${s.summary} (${s.stepsExecuted} مرحله)",
                                style = MaterialTheme.typography.bodySmall,
                                color = if (s.succeeded) EmeraldOnline else MaterialTheme.colorScheme.error,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    }
                    else -> Unit
                }
            }
        }

        // Quick manual controls
        Text(
            text = "ابزارهای دستی سریع",
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onBackground
        )
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                QuickActionBtn(
                    icon = Icons.AutoMirrored.Filled.ArrowBack,
                    label = "بازگشت",
                    enabled = agentState.connected,
                    modifier = Modifier.weight(1f)
                ) {
                    viewModel.runQuickScreenAction("بازگشت", "global") { it.performNamedGlobal("back") }
                }
                QuickActionBtn(
                    icon = Icons.Outlined.Home,
                    label = "خانه",
                    enabled = agentState.connected,
                    modifier = Modifier.weight(1f)
                ) {
                    viewModel.runQuickScreenAction("صفحه خانه", "global") { it.performNamedGlobal("home") }
                }
                QuickActionBtn(
                    icon = Icons.Outlined.Notifications,
                    label = "اعلان‌ها",
                    enabled = agentState.connected,
                    modifier = Modifier.weight(1f)
                ) {
                    viewModel.runQuickScreenAction("اعلان‌ها", "global") { it.performNamedGlobal("notifications") }
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                QuickActionBtn(
                    icon = Icons.Outlined.ArrowDownward,
                    label = "اسکرول پایین",
                    enabled = agentState.connected,
                    modifier = Modifier.weight(1f)
                ) {
                    viewModel.runQuickScreenAction("اسکرول به پایین", "scroll") { it.scrollScreen(down = true) }
                }
                QuickActionBtn(
                    icon = Icons.Outlined.ArrowUpward,
                    label = "اسکرول بالا",
                    enabled = agentState.connected,
                    modifier = Modifier.weight(1f)
                ) {
                    viewModel.runQuickScreenAction("اسکرول به بالا", "scroll") { it.scrollScreen(down = false) }
                }
                QuickActionBtn(
                    icon = Icons.Outlined.Screenshot,
                    label = "اسکرین‌شات",
                    enabled = agentState.connected,
                    modifier = Modifier.weight(1f)
                ) {
                    viewModel.runQuickScreenAction("گرفتن اسکرین‌شات", "capture") {
                        it.performNamedGlobal("screenshot")
                    }
                }
            }
        }

        // Open App launcher helper
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedTextField(
                value = appToOpen,
                onValueChange = { appToOpen = it },
                placeholder = { Text("نام برنامه (مثلاً Chrome یا Settings)") },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.weight(1f)
            )
            Button(
                onClick = {
                    val name = appToOpen.trim()
                    if (name.isNotBlank()) {
                        viewModel.runQuickScreenAction("باز کردن $name", "open_app") {
                            JarvisAccessibilityService.openAppByName(context, name)
                        }
                    }
                },
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.height(52.dp)
            ) {
                Icon(Icons.Outlined.Apps, contentDescription = "باز کردن برنامه", modifier = Modifier.size(20.dp))
            }
        }

        // Detected UI elements preview
        if (agentState.nodesPreview.isNotEmpty()) {
            Text(
                text = "عناصر شناسایی‌شده روی صفحه (${agentState.nodeCount})",
                style = MaterialTheme.typography.titleMedium
            )
            Surface(
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    agentState.nodesPreview.take(10).forEach { node ->
                        val title = node.text.ifBlank { node.contentDescription }.ifBlank { node.viewId }
                        Text(
                            text = "• ${node.className}: $title (${node.centerX}, ${node.centerY})",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }

        // Firestore Action Logs
        Text(
            text = "گزارش اجراهای اخیر (ابری)",
            style = MaterialTheme.typography.titleMedium
        )
        if (logs.isEmpty()) {
            Text(
                text = "هنوز فرمانی اجرا نشده است.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                logs.take(12).forEach { log ->
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Spacer(
                                modifier = Modifier
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(
                                        if (log.succeeded) EmeraldOnline else MaterialTheme.colorScheme.error
                                    )
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = log.summary,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = log.actionType,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }
        Spacer(modifier = Modifier.height(16.dp))
    }
}

@Composable
private fun QuickActionBtn(
    icon: ImageVector,
    label: String,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    FilledTonalButton(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(14.dp),
        colors = ButtonDefaults.filledTonalButtonColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant
        ),
        modifier = modifier.height(54.dp)
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Icon(icon, contentDescription = label, modifier = Modifier.size(18.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
