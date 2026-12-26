package com.Lia.assistant.ui.navigation

import android.net.Uri
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.Lia.assistant.data.ChatMessage
import com.Lia.assistant.data.ConversationRecord
import com.Lia.assistant.data.NovaAppState
import com.Lia.assistant.forge.ForgeController
import com.Lia.assistant.ui.screens.actions.QuickActionsScreen
import com.Lia.assistant.ui.screens.chat.ChatScreen
import com.Lia.assistant.ui.screens.forge.ForgeScreen
import com.Lia.assistant.ui.screens.history.HistoryScreen
import com.Lia.assistant.ui.screens.home.HomeScreen
import com.Lia.assistant.ui.screens.onboarding.OnboardingScreen
import com.Lia.assistant.ui.screens.sketch.SketchScreen
import com.Lia.assistant.ui.screens.settings.AboutScreen
import com.Lia.assistant.ui.screens.settings.DebugScreen
import com.Lia.assistant.ui.screens.settings.OrbStyleScreen
import com.Lia.assistant.ui.screens.settings.PermissionsScreen
import com.Lia.assistant.ui.screens.settings.PersonalityScreen
import com.Lia.assistant.ui.screens.settings.PrivacyScreen
import com.Lia.assistant.ui.screens.settings.ProfileScreen
import com.Lia.assistant.ui.screens.settings.SettingsScreen
import com.Lia.assistant.ui.screens.voice.VoiceScreen
import com.Lia.assistant.ui.fx.ListeningEdgeGlowBorder
import com.Lia.assistant.ui.theme.LocalBottomBarInset
import com.Lia.assistant.voice.PromptDeliveryController
import com.Lia.assistant.voice.VoiceSessionManager

object LiaRoutes {
    const val ONBOARDING = "onboarding"
    const val HOME = "home"
    const val CHAT = "chat"
    const val CHAT_WITH_ID = "chat?id={id}&prompt={prompt}&mode={mode}"
    const val HISTORY = "history"
    const val SETTINGS = "settings"
    const val VOICE = "voice"
    const val QUICK_ACTIONS = "quick_actions"
    const val PROFILE = "profile"
    const val PERSONALITY = "personality"
    const val ORB_STYLE = "orb_style"
    const val PRIVACY = "privacy"
    const val PERMISSIONS = "permissions"
    const val ABOUT = "about"
    const val DEBUG = "debug"
    const val FORGE = "forge"
    const val SKETCH = "sketch"
    const val COMMAND_CENTER = "command_center"
    const val YAADEIN = "yaadein"
    const val BACKUP = "backup"
}

@Composable
fun NovaApp(appState: NovaAppState) {
    val navController = rememberNavController()
    val backStack by navController.currentBackStackEntryAsState()
    val currentRoute = backStack?.destination?.route?.substringBefore("?")

    val orbState by VoiceSessionManager.state.collectAsStateWithLifecycle()
    val voiceActive by VoiceSessionManager.isActive.collectAsStateWithLifecycle()
    val amplitude by VoiceSessionManager.amplitude.collectAsStateWithLifecycle()
    val pendingOpenForge by ForgeController.pendingOpen.collectAsStateWithLifecycle()
    val pendingPrompt by PromptDeliveryController.pending.collectAsStateWithLifecycle()

    val showBottomBar = currentRoute in setOf(
        LiaRoutes.HOME,
        LiaRoutes.CHAT,
        LiaRoutes.YAADEIN,
        LiaRoutes.HISTORY,
        LiaRoutes.SETTINGS
    )

    // Consume pending Forge open requests from Voice tool calls or notifications
    LaunchedEffect(pendingOpenForge) {
        if (pendingOpenForge) {
            ForgeController.consumePendingOpen()
            navController.navigate(LiaRoutes.FORGE) {
                launchSingleTop = true
            }
        }
    }

    // Consume generated prompts sent from Voice mode directly into Chat
    LaunchedEffect(pendingPrompt) {
        val delivered = pendingPrompt ?: return@LaunchedEffect
        val now = System.currentTimeMillis()
        appState.applyUpsertConversation(
            ConversationRecord(
                id = delivered.conversationId,
                title = delivered.title.take(40),
                preview = delivered.promptText.take(72),
                updatedAtMs = now,
                mode = "CHAT",
                messages = listOf(
                    ChatMessage(
                        text = "Prompt तैयार है (${delivered.title}):",
                        isUser = false,
                        timestampMs = now
                    ),
                    ChatMessage(
                        text = delivered.promptText,
                        isUser = false,
                        timestampMs = now + 1
                    )
                )
            )
        )
        PromptDeliveryController.consume()
        navController.navigate("chat?id=${delivered.conversationId}") {
            launchSingleTop = true
        }
    }

    val startDest = if (appState.hasOnboarded) LiaRoutes.HOME else LiaRoutes.ONBOARDING

    CompositionLocalProvider(LocalBottomBarInset provides if (showBottomBar) 88.dp else 0.dp) {
        Box(modifier = Modifier.fillMaxSize()) {
            NavHost(
                navController = navController,
                startDestination = startDest,
                modifier = Modifier.fillMaxSize()
            ) {
                composable(LiaRoutes.ONBOARDING) {
                    OnboardingScreen(
                        assistantName = appState.assistantName,
                        onFinish = {
                            appState.applyHasOnboarded(true)
                            navController.navigate(LiaRoutes.HOME) {
                                popUpTo(LiaRoutes.ONBOARDING) { inclusive = true }
                            }
                        }
                    )
                }

                composable(LiaRoutes.HOME) {
                    HomeScreen(
                        appState = appState,
                        onOpenVoice = { navController.navigate(LiaRoutes.VOICE) { launchSingleTop = true } },
                        onOpenChat = { prompt ->
                            if (prompt.isNullOrBlank()) {
                                navController.navigate(LiaRoutes.CHAT) { launchSingleTop = true }
                            } else {
                                val encoded = Uri.encode(prompt)
                                navController.navigate("chat?prompt=$encoded")
                            }
                        },
                        onOpenWrite = {
                            navController.navigate("chat?mode=write")
                        },
                        onOpenSketch = { navController.navigate(LiaRoutes.SKETCH) { launchSingleTop = true } },
                        onOpenProfile = { navController.navigate(LiaRoutes.PROFILE) },
                        onOpenQuickActions = { navController.navigate(LiaRoutes.QUICK_ACTIONS) },
                        onOpenSettings = { navController.navigate(LiaRoutes.SETTINGS) { launchSingleTop = true } }
                    )
                }

                composable(LiaRoutes.SKETCH) {
                    SketchScreen(onBack = { navController.popBackStack() })
                }

                composable(
                    route = LiaRoutes.CHAT_WITH_ID,
                    arguments = listOf(
                        navArgument("id") {
                            type = NavType.StringType
                            nullable = true
                            defaultValue = null
                        },
                        navArgument("prompt") {
                            type = NavType.StringType
                            nullable = true
                            defaultValue = null
                        },
                        navArgument("mode") {
                            type = NavType.StringType
                            nullable = true
                            defaultValue = null
                        }
                    )
                ) { entry ->
                    ChatScreen(
                        appState = appState,
                        onBack = { navController.popBackStack() },
                        onOpenForge = { navController.navigate(LiaRoutes.FORGE) { launchSingleTop = true } },
                        initialConversationId = entry.arguments?.getString("id"),
                        initialPrompt = entry.arguments?.getString("prompt"),
                        initialMode = entry.arguments?.getString("mode")
                    )
                }

                composable(LiaRoutes.HISTORY) {
                    HistoryScreen(
                        appState = appState,
                        onOpenChat = { id ->
                            if (id == null) navController.navigate(LiaRoutes.CHAT)
                            else navController.navigate("chat?id=$id")
                        }
                    )
                }

                composable(LiaRoutes.QUICK_ACTIONS) {
                    QuickActionsScreen(
                        onBack = { navController.popBackStack() },
                        onOpenVoice = { navController.navigate(LiaRoutes.VOICE) },
                        onOpenChat = { navController.navigate(LiaRoutes.CHAT) },
                        onOpenForge = { navController.navigate(LiaRoutes.FORGE) },
                        onOpenPermissions = { navController.navigate(LiaRoutes.PERMISSIONS) },
                        onOpenCommandCenter = { navController.navigate(LiaRoutes.COMMAND_CENTER) }
                    )
                }

                composable(LiaRoutes.VOICE) {
                    VoiceScreen(
                        appState = appState,
                        onClose = { navController.popBackStack() },
                        onOpenSettings = { navController.navigate(LiaRoutes.SETTINGS) }
                    )
                }

                composable(LiaRoutes.SETTINGS) {
                    SettingsScreen(
                        appState = appState,
                        onOpenProfile = { navController.navigate(LiaRoutes.PROFILE) },
                        onOpenPersonality = { navController.navigate(LiaRoutes.PERSONALITY) },
                        onOpenOrbStyle = { navController.navigate(LiaRoutes.ORB_STYLE) },
                        onOpenPermissions = { navController.navigate(LiaRoutes.PERMISSIONS) },
                        onOpenPrivacy = { navController.navigate(LiaRoutes.PRIVACY) },
                        onOpenAbout = { navController.navigate(LiaRoutes.ABOUT) },
                        onOpenDebug = { navController.navigate(LiaRoutes.DEBUG) },
                        onOpenForge = { navController.navigate(LiaRoutes.FORGE) },
                        onOpenCommandCenter = { navController.navigate(LiaRoutes.COMMAND_CENTER) },
                        onOpenAccessibilityDisclosure = {
                            navController.navigate(FlavorRoutes.ACCESSIBILITY_DISCLOSURE)
                        },
                        onBack = { navController.popBackStack() },
                        onOpenBackup = { navController.navigate(LiaRoutes.BACKUP) { launchSingleTop = true } },
                        onOpenYaadein = { navController.navigate(LiaRoutes.YAADEIN) { launchSingleTop = true } },
                        onOpenHistory = { navController.navigate(LiaRoutes.HISTORY) { launchSingleTop = true } }
                    )
                }

                composable(LiaRoutes.YAADEIN) {
                    com.Lia.assistant.ui.screens.yaadein.YaadeinScreen(
                        appState = appState,
                        onOpenMenu = { navController.navigate(LiaRoutes.SETTINGS) { launchSingleTop = true } },
                        onOpenBell = { navController.navigate(LiaRoutes.QUICK_ACTIONS) { launchSingleTop = true } },
                        onOpenBackup = { navController.navigate(LiaRoutes.BACKUP) { launchSingleTop = true } },
                        onOpenHistory = { navController.navigate(LiaRoutes.HISTORY) { launchSingleTop = true } },
                        onRunPromptInChat = { prompt ->
                            val encoded = Uri.encode(prompt)
                            navController.navigate("chat?prompt=$encoded")
                        }
                    )
                }

                composable(LiaRoutes.BACKUP) {
                    com.Lia.assistant.ui.screens.yaadein.BackupRestoreScreen(
                        appState = appState,
                        onBack = { navController.popBackStack() },
                        onOpenBell = { navController.navigate(LiaRoutes.QUICK_ACTIONS) { launchSingleTop = true } }
                    )
                }

                composable(LiaRoutes.PERSONALITY) {
                    PersonalityScreen(appState = appState, onBack = { navController.popBackStack() })
                }

                composable(LiaRoutes.ORB_STYLE) {
                    OrbStyleScreen(appState = appState, onBack = { navController.popBackStack() })
                }

                composable(LiaRoutes.PERMISSIONS) {
                    PermissionsScreen(onBack = { navController.popBackStack() })
                }

                composable(LiaRoutes.PROFILE) {
                    ProfileScreen(appState = appState, onBack = { navController.popBackStack() })
                }

                composable(LiaRoutes.PRIVACY) {
                    PrivacyScreen(assistantName = appState.assistantName, onBack = { navController.popBackStack() })
                }

                composable(LiaRoutes.ABOUT) {
                    AboutScreen(appState = appState, onBack = { navController.popBackStack() })
                }

                composable(LiaRoutes.DEBUG) {
                    DebugScreen(onBack = { navController.popBackStack() })
                }

                composable(LiaRoutes.FORGE) {
                    ForgeScreen(
                        onBack = { navController.popBackStack() },
                        onOpenSettings = { navController.navigate(LiaRoutes.SETTINGS) }
                    )
                }

                composable(LiaRoutes.COMMAND_CENTER) {
                    com.Lia.assistant.ui.screens.command.CommandCenterScreen(
                        appState = appState,
                        onBack = { navController.popBackStack() },
                        onRunPromptInChat = { prompt ->
                            val encoded = Uri.encode(prompt)
                            navController.navigate("chat?prompt=$encoded")
                        }
                    )
                }

                // Flavor-only route (registers disclosure screen in direct; no-op in play)
                registerAccessibilityDisclosureRoute(onBack = { navController.popBackStack() })
            }

            if (showBottomBar) {
                LiaBottomNavigation(
                    currentRoute = currentRoute,
                    orbState = orbState,
                    orbStyle = appState.orbStyle,
                    amplitude = amplitude,
                    assistantName = appState.assistantName,
                    onNavigate = { route ->
                        navController.navigate(route) {
                            popUpTo(LiaRoutes.HOME) { saveState = true }
                            launchSingleTop = true
                            restoreState = true
                        }
                    },
                    onOpenVoice = {
                        navController.navigate(LiaRoutes.VOICE) { launchSingleTop = true }
                    },
                    modifier = Modifier.align(Alignment.BottomCenter)
                )
            }

            if (voiceActive && currentRoute != LiaRoutes.VOICE) {
                ListeningEdgeGlowBorder(
                    state = orbState,
                    active = true,
                    amplitude = amplitude
                )
            }
        }
    }
}
