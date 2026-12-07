package com.Lia.assistant

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.Lia.assistant.data.NovaAppState
import com.Lia.assistant.data.NovaOrbState
import com.Lia.assistant.forge.ForgeController
import com.Lia.assistant.license.AccessKeyManager
import com.Lia.assistant.ui.fx.ListeningEdgeGlowDialogHost
import com.Lia.assistant.ui.fx.rememberDeviceTilt
import com.Lia.assistant.ui.navigation.LiaBottomNavigation
import com.Lia.assistant.ui.navigation.NovaRoutes
import com.Lia.assistant.ui.navigation.registerAccessibilityDisclosureRoute
import com.Lia.assistant.ui.screens.chat.ChatScreen
import com.Lia.assistant.ui.screens.forge.ForgeScreen
import com.Lia.assistant.ui.screens.history.HistoryScreen
import com.Lia.assistant.ui.screens.home.HomeScreen
import com.Lia.assistant.ui.screens.onboarding.OnboardingScreen
import com.Lia.assistant.ui.screens.orbstyle.OrbStyleScreen
import com.Lia.assistant.ui.screens.personality.PersonalityScreen
import com.Lia.assistant.ui.screens.quickactions.QuickActionsScreen
import com.Lia.assistant.ui.screens.secondary.AboutScreen
import com.Lia.assistant.ui.screens.secondary.DebugScreen
import com.Lia.assistant.ui.screens.secondary.PermissionsScreen
import com.Lia.assistant.ui.screens.secondary.PrivacyScreen
import com.Lia.assistant.ui.screens.secondary.ProfileScreen
import com.Lia.assistant.ui.screens.settings.SettingsScreen
import com.Lia.assistant.ui.screens.splash.LiaSplash3D
import com.Lia.assistant.ui.screens.splash.SplashSession
import com.Lia.assistant.ui.screens.voice.VoiceScreen
import com.Lia.assistant.ui.theme.LocalBottomBarInset
import com.Lia.assistant.ui.theme.NovaTheme
import com.Lia.assistant.ui.theme.nightSky
import com.Lia.assistant.voice.VoiceForegroundService
import com.Lia.assistant.voice.VoiceSessionManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        handleForgeIntent(intent)

        setContent {
            val context = LocalContext.current
            val appState = remember { NovaAppState(context) }

            NovaTheme(
                mode = appState.themeMode,
                reducedMotion = appState.reducedMotion
            ) {
                NovaApp(appState = appState)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleForgeIntent(intent)
    }

    private fun handleForgeIntent(intent: Intent?) {
        if (intent?.getBooleanExtra(ForgeController.EXTRA_OPEN_FORGE, false) == true) {
            intent.removeExtra(ForgeController.EXTRA_OPEN_FORGE)
            ForgeController.requestOpen()
        }
    }
}

@Composable
fun NovaApp(appState: NovaAppState) {
    val ctx = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val ioScope = rememberCoroutineScope()
    val navController = rememberNavController()

    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route
    val showBottomBar = currentRoute in NovaRoutes.BOTTOM_BAR_ROUTES

    val orbState by VoiceSessionManager.state.collectAsState()
    val pendingOpenForge by ForgeController.pendingOpen.collectAsState()
    val tilt by rememberDeviceTilt()

    var splashDone by remember { mutableStateOf(SplashSession.played) }

    // Initial + foreground resume license check (no-op in Play flavor)
    DisposableEffect(lifecycleOwner, ctx) {
        AccessKeyManager.refreshInfo(ctx)
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                ioScope.launch(Dispatchers.IO) {
                    AccessKeyManager.liveCheck(ctx) {
                        VoiceForegroundService.stop(ctx)
                    }
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(pendingOpenForge) {
        if (pendingOpenForge) {
            ForgeController.consumePendingOpen()
            if (currentRoute != NovaRoutes.FORGE) {
                navController.navigate(NovaRoutes.FORGE) {
                    launchSingleTop = true
                }
            }
        }
    }

    val navBarBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val bottomInset = if (showBottomBar) 96.dp + navBarBottom else 0.dp
    val startDestination = remember(appState.isLoaded) {
        if (appState.hasOnboarded) NovaRoutes.HOME else NovaRoutes.ONBOARDING
    }

    // Keep start screen synced once preferences finish initial load before user interacts
    LaunchedEffect(appState.isLoaded, appState.hasOnboarded) {
        if (appState.isLoaded && appState.hasOnboarded && currentRoute == NovaRoutes.ONBOARDING) {
            navController.navigate(NovaRoutes.HOME) {
                popUpTo(NovaRoutes.ONBOARDING) { inclusive = true }
                launchSingleTop = true
            }
        }
    }

    CompositionLocalProvider(LocalBottomBarInset provides bottomInset) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .nightSky(
                    state = if (currentRoute == NovaRoutes.FORGE) NovaOrbState.THINKING else orbState,
                    tiltX = tilt.x,
                    tiltY = tilt.y
                )
        ) {
            Scaffold(
                containerColor = Color.Transparent,
                contentWindowInsets = WindowInsets(0, 0, 0, 0)
            ) { _ ->
                NavHost(
                    navController = navController,
                    startDestination = startDestination,
                    modifier = Modifier.fillMaxSize()
                ) {
                    composable(NovaRoutes.ONBOARDING) {
                        OnboardingScreen(
                            appState = appState,
                            onFinish = {
                                appState.applyHasOnboarded(true)
                                navController.navigate(NovaRoutes.HOME) {
                                    popUpTo(NovaRoutes.ONBOARDING) { inclusive = true }
                                    launchSingleTop = true
                                }
                            }
                        )
                    }

                    composable(NovaRoutes.HOME) {
                        HomeScreen(
                            appState = appState,
                            onOpenVoice = {
                                navController.navigate(NovaRoutes.VOICE) { launchSingleTop = true }
                            },
                            onOpenChat = {
                                navController.navigate(NovaRoutes.CHAT) { launchSingleTop = true }
                            },
                            onOpenProfile = {
                                navController.navigate(NovaRoutes.PROFILE) { launchSingleTop = true }
                            },
                            onOpenQuickActions = {
                                navController.navigate(NovaRoutes.QUICK_ACTIONS) { launchSingleTop = true }
                            },
                            onRunForgePrompt = { prompt ->
                                ForgeController.start(ctx, prompt, openScreen = true)
                            }
                        )
                    }

                    composable(
                        route = NovaRoutes.CHAT_WITH_ID,
                        arguments = listOf(
                            navArgument("convId") {
                                type = NavType.StringType
                                nullable = true
                                defaultValue = null
                            }
                        )
                    ) { entry ->
                        val convId = entry.arguments?.getString("convId")
                        ChatScreen(
                            appState = appState,
                            initialConversationId = convId,
                            onBack = { navController.popBackStack() },
                            onOpenForge = {
                                navController.navigate(NovaRoutes.FORGE) { launchSingleTop = true }
                            }
                        )
                    }

                    composable(NovaRoutes.CHAT) {
                        ChatScreen(
                            appState = appState,
                            initialConversationId = null,
                            onBack = { navController.popBackStack() },
                            onOpenForge = {
                                navController.navigate(NovaRoutes.FORGE) { launchSingleTop = true }
                            }
                        )
                    }

                    composable(NovaRoutes.HISTORY) {
                        HistoryScreen(
                            appState = appState,
                            onOpenConversation = { id ->
                                navController.navigate(NovaRoutes.chatRoute(id))
                            },
                            onStartChat = {
                                navController.navigate(NovaRoutes.CHAT) { launchSingleTop = true }
                            }
                        )
                    }

                    composable(NovaRoutes.SETTINGS) {
                        SettingsScreen(
                            appState = appState,
                            onNavigate = { route ->
                                navController.navigate(route) { launchSingleTop = true }
                            }
                        )
                    }

                    composable(NovaRoutes.VOICE) {
                        VoiceScreen(
                            appState = appState,
                            onClose = { navController.popBackStack() },
                            onOpenSettings = {
                                navController.navigate(NovaRoutes.SETTINGS) { launchSingleTop = true }
                            }
                        )
                    }

                    composable(NovaRoutes.QUICK_ACTIONS) {
                        QuickActionsScreen(
                            appState = appState,
                            onBack = { navController.popBackStack() },
                            onOpenVoice = {
                                navController.navigate(NovaRoutes.VOICE) { launchSingleTop = true }
                            },
                            onOpenChat = {
                                navController.navigate(NovaRoutes.CHAT) { launchSingleTop = true }
                            },
                            onOpenForge = {
                                navController.navigate(NovaRoutes.FORGE) { launchSingleTop = true }
                            }
                        )
                    }

                    composable(NovaRoutes.PROFILE) {
                        ProfileScreen(
                            appState = appState,
                            onBack = { navController.popBackStack() }
                        )
                    }

                    composable(NovaRoutes.PERSONALITY) {
                        PersonalityScreen(
                            appState = appState,
                            onBack = { navController.popBackStack() }
                        )
                    }

                    composable(NovaRoutes.ORB_STYLE) {
                        OrbStyleScreen(
                            appState = appState,
                            onBack = { navController.popBackStack() }
                        )
                    }

                    composable(NovaRoutes.PRIVACY) {
                        PrivacyScreen(
                            appState = appState,
                            onBack = { navController.popBackStack() }
                        )
                    }

                    composable(NovaRoutes.PERMISSIONS) {
                        PermissionsScreen(
                            onBack = { navController.popBackStack() }
                        )
                    }

                    composable(NovaRoutes.ABOUT) {
                        AboutScreen(
                            appState = appState,
                            onBack = { navController.popBackStack() }
                        )
                    }

                    composable(NovaRoutes.DEBUG) {
                        DebugScreen(
                            onBack = { navController.popBackStack() }
                        )
                    }

                    composable(NovaRoutes.FORGE) {
                        ForgeScreen(
                            onBack = { navController.popBackStack() }
                        )
                    }

                    registerAccessibilityDisclosureRoute(navController)
                }
            }

            if (showBottomBar) {
                LiaBottomNavigation(
                    currentRoute = currentRoute,
                    onNavigate = { route ->
                        if (currentRoute != route) {
                            navController.navigate(route) {
                                popUpTo(NovaRoutes.HOME) { saveState = true }
                                launchSingleTop = true
                                restoreState = true
                            }
                        }
                    },
                    onOpenVoice = {
                        navController.navigate(NovaRoutes.VOICE) { launchSingleTop = true }
                    },
                    modifier = Modifier.align(Alignment.BottomCenter)
                )
            }

            if (!splashDone) {
                LiaSplash3D(
                    assistantName = appState.assistantName,
                    onFinished = { splashDone = true }
                )
            }

            ListeningEdgeGlowDialogHost()
        }
    }
}
