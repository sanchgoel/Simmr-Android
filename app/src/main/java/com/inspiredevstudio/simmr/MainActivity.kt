package com.inspiredevstudio.simmr

import android.content.Context
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.scale
import androidx.compose.ui.unit.sp
import com.inspiredevstudio.simmr.core.designsystem.theme.SimmrColors
import com.inspiredevstudio.simmr.core.designsystem.theme.SimmrTextStyles
import com.inspiredevstudio.simmr.core.designsystem.theme.SimmrTheme
import com.inspiredevstudio.simmr.core.model.AppConstants
import com.inspiredevstudio.simmr.core.model.CookingSession
import com.inspiredevstudio.simmr.core.model.CookingSessionStatus
import com.inspiredevstudio.simmr.core.data.CookingSessionStore
import com.inspiredevstudio.simmr.core.data.FirebaseAuthenticationManager
import com.inspiredevstudio.simmr.core.data.FirestoreSyncManager
import com.inspiredevstudio.simmr.feature.cooking.CookingScreen
import com.inspiredevstudio.simmr.feature.auth.GoogleLoginRoute
import com.inspiredevstudio.simmr.feature.home.HomeRoute
import com.inspiredevstudio.simmr.feature.onboarding.data.OnboardingStatus
import com.inspiredevstudio.simmr.feature.onboarding.ui.OnboardingRoute
import com.inspiredevstudio.simmr.feature.recipe.RecipeOverviewScreen
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeoutOrNull

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT),
        )
        val sessionStore = CookingSessionStore(this)
        setContent {
            SimmrTheme {
                SimmrApp(
                    context = applicationContext,
                    sessionStore = sessionStore,
                    webClientId = getString(R.string.default_web_client_id),
                )
            }
        }
    }
}

private sealed interface AppScreen {
    data object Home : AppScreen
    data class Overview(val session: CookingSession) : AppScreen
    data class Cooking(val session: CookingSession) : AppScreen
}

@Composable
private fun SimmrApp(
    context: Context,
    sessionStore: CookingSessionStore,
    webClientId: String,
) {
    val authenticationManager = remember { FirebaseAuthenticationManager.instance }
    val currentUser by authenticationManager.currentUser.collectAsState()
    val syncManager = remember(context) { FirestoreSyncManager.getInstance(context) }
    val appState = remember(context) {
        context.getSharedPreferences("simmr_app_state", Context.MODE_PRIVATE)
    }
    var launchAnimationComplete by remember { mutableStateOf(false) }
    var bootstrapComplete by remember { mutableStateOf(false) }
    var onboardingComplete by remember { mutableStateOf(OnboardingStatus.isComplete(context)) }
    var hasSeenLoginPrompt by remember {
        mutableStateOf(appState.getBoolean("has_seen_login_prompt", false))
    }
    var screen by remember { mutableStateOf<AppScreen>(AppScreen.Home) }

    LaunchedEffect(Unit) {
        if (authenticationManager.hasRestoredUser()) {
            withTimeoutOrNull(10_000) { syncManager.restoreThenSyncCurrentUser() }
            onboardingComplete = OnboardingStatus.isComplete(context)
        }
        sessionStore.active()?.let { screen = AppScreen.Cooking(it) }
        bootstrapComplete = true
    }

    AnimatedContent(
        targetState = launchAnimationComplete && bootstrapComplete,
        modifier = Modifier.fillMaxSize(),
        transitionSpec = { fadeIn(tween(AppUiConstants.ROOT_FADE_MS)) togetherWith fadeOut(tween(AppUiConstants.ROOT_FADE_MS)) },
        label = "root",
    ) { launched ->
        if (!launched) LaunchScreen { launchAnimationComplete = true }
        else if (!onboardingComplete) OnboardingRoute(onComplete = { onboardingComplete = true })
        else if (currentUser == null && !hasSeenLoginPrompt) GoogleLoginRoute(
            webClientId = webClientId,
            authenticationManager = authenticationManager,
            onComplete = {
                hasSeenLoginPrompt = true
                appState.edit().putBoolean("has_seen_login_prompt", true).apply()
            },
        )
        else AnimatedContent(
            targetState = screen,
            modifier = Modifier.fillMaxSize(),
            transitionSpec = { fadeIn(tween(AppUiConstants.NAV_FADE_MS)) togetherWith fadeOut(tween(AppUiConstants.NAV_FADE_MS)) },
            label = "navigation",
        ) { destination ->
            when (destination) {
                AppScreen.Home -> HomeRoute(
                    sessionStore = sessionStore,
                    authenticationManager = authenticationManager,
                    webClientId = webClientId,
                    onOpenSession = { session ->
                        screen = when (session.status) {
                            CookingSessionStatus.ACTIVE, CookingSessionStatus.PAUSED ->
                                AppScreen.Cooking(session)
                            CookingSessionStatus.NOT_STARTED, CookingSessionStatus.COMPLETED ->
                                AppScreen.Overview(session)
                        }
                    },
                )
                is AppScreen.Overview -> RecipeOverviewScreen(destination.session.recipe, { screen = AppScreen.Home }) { scaled ->
                    val cookingSession = destination.session.restarted().copy(
                        recipe = scaled,
                        servings = scaled.servings,
                        timerRemainingSeconds = scaled.steps.firstOrNull()?.timerSeconds ?: 0,
                    )
                    sessionStore.save(cookingSession)
                    screen = AppScreen.Cooking(cookingSession)
                }
                is AppScreen.Cooking -> CookingScreen(
                    session = destination.session,
                    sessionStore = sessionStore,
                    onBack = { screen = AppScreen.Home },
                    onFinish = { screen = AppScreen.Home },
                )
            }
        }
    }
    BackHandler(
        enabled = launchAnimationComplete && bootstrapComplete && onboardingComplete && screen is AppScreen.Overview,
    ) {
        screen = when (val current = screen) {
            is AppScreen.Cooking -> AppScreen.Home
            is AppScreen.Overview -> AppScreen.Home
            AppScreen.Home -> AppScreen.Home
        }
    }
}

@Composable
private fun LaunchScreen(onComplete: () -> Unit) {
    var count by remember { mutableIntStateOf(1) }
    var revealed by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        revealed = true
        delay(AppUiConstants.LAUNCH_SETTLE_MS)
        for (next in 2..AppConstants.APP_NAME.length) {
            count = next
            delay(AppUiConstants.LETTER_STAGGER_MS)
        }
        delay(AppUiConstants.LAUNCH_HOLD_MS)
        onComplete()
    }
    Box(Modifier.fillMaxSize().background(SimmrColors.CreamBackground), contentAlignment = Alignment.Center) {
        Text(
            AppConstants.APP_NAME.take(count),
            style = SimmrTextStyles.LargeTitle.copy(fontSize = AppUiConstants.SPLASH_FONT_SIZE.sp),
            color = SimmrColors.Coral,
            modifier = Modifier.scale(if (revealed) 1f else .5f).alpha(if (revealed) 1f else 0f),
        )
    }
}

private object AppUiConstants {
    const val ROOT_FADE_MS = 300
    const val NAV_FADE_MS = 200
    const val LAUNCH_SETTLE_MS = 550L
    const val LETTER_STAGGER_MS = 130L
    const val LAUNCH_HOLD_MS = 300L
    const val SPLASH_FONT_SIZE = 64
}
