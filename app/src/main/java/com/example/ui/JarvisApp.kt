package com.example.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChatBubble
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.TouchApp
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.ai.JarvisAiEngine
import com.example.data.JarvisFirestoreRepository
import com.example.data.LocalPreferencesStore
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.ChatScreen
import com.example.ui.screens.ScreenControlScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.VoiceScreen
import com.example.ui.theme.JarvisTheme
import com.example.voice.JarvisVoiceManager
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth

private enum class JarvisTab(
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
) {
    CHAT("گفتگو", Icons.Filled.ChatBubble, Icons.Outlined.ChatBubbleOutline, "tab_chat"),
    VOICE("صوتی", Icons.Filled.GraphicEq, Icons.Outlined.GraphicEq, "tab_voice"),
    SCREEN("کنترل صفحه", Icons.Filled.TouchApp, Icons.Outlined.TouchApp, "tab_screen"),
    SETTINGS("تنظیمات", Icons.Filled.Settings, Icons.Outlined.Settings, "tab_settings")
}

@Composable
fun JarvisAppRoot() {
    val context = LocalContext.current
    val preferencesStore = remember(context) { LocalPreferencesStore(context.applicationContext) }
    val localSettings by preferencesStore.settingsFlow.collectAsStateWithLifecycle(
        initialValue = com.example.data.LocalSettings()
    )

    var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }
    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            currentUser = auth.currentUser
        }
        Firebase.auth.addAuthStateListener(listener)
        onDispose { Firebase.auth.removeAuthStateListener(listener) }
    }

    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        JarvisTheme(
            themeMode = localSettings.themeMode,
            dynamicColor = localSettings.dynamicColor
        ) {
            androidx.compose.animation.AnimatedContent(
                targetState = currentUser?.uid,
                transitionSpec = {
                    (androidx.compose.animation.fadeIn(
                        androidx.compose.animation.core.tween(320)
                    )) togetherWith androidx.compose.animation.fadeOut(
                        androidx.compose.animation.core.tween(240)
                    )
                },
                label = "auth_gate_transition"
            ) { uid ->
                if (uid == null) {
                    AuthScreen(onAuthSuccess = { currentUser = Firebase.auth.currentUser })
                } else {
                    key(uid) {
                        val vm: JarvisViewModel = viewModel(
                            key = uid,
                            factory = viewModelFactory {
                                initializer {
                                    val appCtx = context.applicationContext
                                    JarvisViewModel(
                                        appContext = appCtx,
                                        repository = JarvisFirestoreRepository(appCtx),
                                        preferencesStore = preferencesStore,
                                        aiEngine = JarvisAiEngine(),
                                        voiceManager = JarvisVoiceManager(appCtx)
                                    )
                                }
                            }
                        )
                        JarvisMainScaffold(
                            viewModel = vm,
                            onSignedOut = { currentUser = null }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun JarvisMainScaffold(
    viewModel: JarvisViewModel,
    onSignedOut: () -> Unit
) {
    var activeTab by rememberSaveable { mutableStateOf(JarvisTab.CHAT) }
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(viewModel) {
        viewModel.toastMessage.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    if (activeTab != JarvisTab.CHAT) {
        BackHandler { activeTab = JarvisTab.CHAT }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 680.dp

        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            containerColor = MaterialTheme.colorScheme.background,
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            bottomBar = {
                if (!useRail) {
                    NavigationBar(
                        containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
                        tonalElevation = 6.dp
                    ) {
                        JarvisTab.entries.forEach { tab ->
                            val selected = activeTab == tab
                            NavigationBarItem(
                                selected = selected,
                                onClick = { activeTab = tab },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = tab.label
                                    )
                                },
                                label = { Text(tab.label) },
                                modifier = Modifier.testTag(tab.testTag)
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useRail) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surface
                    ) {
                        JarvisTab.entries.forEach { tab ->
                            val selected = activeTab == tab
                            NavigationRailItem(
                                selected = selected,
                                onClick = { activeTab = tab },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = tab.label
                                    )
                                },
                                label = { Text(tab.label) },
                                modifier = Modifier.testTag(tab.testTag)
                            )
                        }
                    }
                }

                Box(modifier = Modifier.weight(1f)) {
                    androidx.compose.animation.AnimatedContent(
                        targetState = activeTab,
                        transitionSpec = {
                            (androidx.compose.animation.fadeIn(
                                androidx.compose.animation.core.tween(220)
                            ) + androidx.compose.animation.slideInVertically(
                                androidx.compose.animation.core.tween(240)
                            ) { it / 28 }) togetherWith androidx.compose.animation.fadeOut(
                                androidx.compose.animation.core.tween(160)
                            )
                        },
                        label = "tab_content_transition"
                    ) { tab ->
                        when (tab) {
                            JarvisTab.CHAT -> ChatScreen(
                                viewModel = viewModel,
                                onOpenSettings = { activeTab = JarvisTab.SETTINGS },
                                onOpenVoice = { activeTab = JarvisTab.VOICE }
                            )
                            JarvisTab.VOICE -> VoiceScreen(viewModel = viewModel)
                            JarvisTab.SCREEN -> ScreenControlScreen(
                                viewModel = viewModel,
                                onGoToChat = { activeTab = JarvisTab.CHAT }
                            )
                            JarvisTab.SETTINGS -> SettingsScreen(
                                viewModel = viewModel,
                                onSignedOut = onSignedOut
                            )
                        }
                    }
                }
            }
        }
    }
}
