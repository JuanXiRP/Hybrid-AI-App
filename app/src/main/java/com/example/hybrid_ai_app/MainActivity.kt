package com.example.hybrid_ai_app

import android.content.Intent
import android.content.res.Configuration
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.navigation.compose.rememberNavController
import com.example.hybrid_ai_app.core.data.EntitlementManager
import com.example.hybrid_ai_app.core.data.PreferencesManager
import com.example.hybrid_ai_app.core.data.session.SessionEvents
import com.example.hybrid_ai_app.core.data.session.SessionManager
import com.example.hybrid_ai_app.core.domain.repository.ActiveRunRepository
import com.example.hybrid_ai_app.core.domain.repository.WorkoutPlanRepository
import com.example.hybrid_ai_app.core.util.JwtUtils
import com.example.hybrid_ai_app.home.presentation.workout.SessionLinks
import com.example.hybrid_ai_app.navigation.RootNavGraph
import com.example.hybrid_ai_app.navigation.Screen
import com.example.hybrid_ai_app.tracking.LocationTrackingService
import com.example.hybrid_ai_app.ui.theme.HybridTrainingTheme
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.launch
import java.util.Locale
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    @Inject
    lateinit var preferencesManager: PreferencesManager

    @Inject
    lateinit var entitlementManager: EntitlementManager

    @Inject
    lateinit var workoutPlanRepository: WorkoutPlanRepository

    @Inject
    lateinit var activeRunRepository: ActiveRunRepository

    @Inject
    lateinit var sessionManager: SessionManager

    @Inject
    lateinit var sessionEvents: SessionEvents

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        openSessionIfRequested(intent)

        setContent {
            val currentLanguage by preferencesManager.languageFlow.collectAsState(initial = "en")
            val isDarkMode by preferencesManager.darkModeFlow.collectAsState(initial = false)

            val navController = rememberNavController()
            var startDestination by remember { mutableStateOf<String?>(null) }

            // Update the resources of the original Activity so the chosen language applies.
            val context = LocalContext.current
            // Read the system configuration through Compose rather than context.resources: it is
            // read here, OUTSIDE the provider below, so it is the real device configuration, and
            // Compose invalidates it on configuration changes. Keying the remember on it re-applies
            // the chosen language on top of any such change instead of reusing a stale copy.
            val baseConfiguration = LocalConfiguration.current
            val updatedConfiguration = remember(currentLanguage, baseConfiguration) {
                val locale = Locale(currentLanguage)
                Locale.setDefault(locale)

                val config = Configuration(baseConfiguration)
                config.setLocale(locale)
                config.setLayoutDirection(locale)

                @Suppress("DEPRECATION")
                context.resources.updateConfiguration(config, context.resources.displayMetrics)
                config
            }

            LaunchedEffect(Unit) {
                val token = preferencesManager.getToken()
                if (token.isNullOrEmpty() || JwtUtils.isExpired(token)) {
                    // Drop an expired/invalid token so we don't fire doomed requests
                    if (!token.isNullOrEmpty()) preferencesManager.clearToken()
                    entitlementManager.clear()
                    startDestination = Screen.Auth.route
                } else {
                    // Data created before the owner was tracked belongs to this session's account.
                    sessionManager.adoptOwnerIfMissing(token)

                    // Seed from the local cache so the trial banner and chat counter do not flash
                    // a wrong value on a cold start.
                    entitlementManager.loadFromCache()
                    startDestination = Screen.MainContainer.route

                    // Reconcile with the server OFF the startup path: the OkHttp timeout is 90s,
                    // and app launch must never wait on the network. A failed refresh keeps the
                    // cached value rather than locking the user out.
                    launch { entitlementManager.refresh() }

                    // Same reasoning for workouts that failed to reach the backend (offline, or a
                    // 402 that has since cleared): try them again, in the background.
                    launch { workoutPlanRepository.retryPendingSyncs() }

                    // A run that outlived its process (the app was swiped away or killed) is still
                    // in the database: bring its tracking back now, without waiting for the
                    // athlete to reopen the run screen.
                    launch {
                        if (activeRunRepository.get() != null) LocationTrackingService.restore(this@MainActivity)
                    }
                }
            }

            // A 401 for the current token sends the athlete back to the auth screen without a
            // restart. Waits for the start destination, since the NavHost must exist to navigate.
            val isNavigationReady = startDestination != null
            LaunchedEffect(isNavigationReady) {
                if (!isNavigationReady) return@LaunchedEffect
                sessionEvents.expired.collect { expired ->
                    if (expired) {
                        sessionManager.onSessionExpired()
                        if (navController.currentDestination?.route != Screen.Auth.route) {
                            navController.navigate(Screen.Auth.route) { popUpTo(0) { inclusive = true } }
                        }
                        sessionEvents.reset()
                    }
                }
            }

            CompositionLocalProvider(LocalConfiguration provides updatedConfiguration) {
                HybridTrainingTheme(darkTheme = isDarkMode) {
                    Surface(
                        modifier = Modifier.fillMaxSize(),
                        color = MaterialTheme.colorScheme.background,
                    ) {
                        if (startDestination == null) {
                            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                            }
                        } else {
                            RootNavGraph(
                                navController = navController,
                                startDestination = startDestination!!,
                            )
                        }
                    }
                }
            }
        }
    }

    // The workout notification opens the app through this intent. The app may already be running,
    // in which case it arrives here rather than in onCreate.
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        openSessionIfRequested(intent)
    }

    private fun openSessionIfRequested(intent: Intent?) {
        if (intent?.action != SessionLinks.ACTION_OPEN_SESSION) return
        val route = intent.getStringExtra(SessionLinks.EXTRA_ROUTE) ?: return
        SessionLinks.open(route)
    }
}
