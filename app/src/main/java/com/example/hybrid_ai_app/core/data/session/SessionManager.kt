package com.example.hybrid_ai_app.core.data.session

import android.util.Log
import com.example.hybrid_ai_app.core.data.EntitlementManager
import com.example.hybrid_ai_app.core.data.PreferencesManager
import com.example.hybrid_ai_app.core.di.ApplicationScope
import com.example.hybrid_ai_app.core.domain.repository.ActiveRunRepository
import com.example.hybrid_ai_app.core.domain.repository.UserRepository
import com.example.hybrid_ai_app.core.domain.repository.WorkoutPlanRepository
import com.example.hybrid_ai_app.core.util.JwtUtils
import com.example.hybrid_ai_app.core.util.TimeProvider
import com.example.hybrid_ai_app.home.presentation.workout.SessionLinks
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import javax.inject.Inject
import javax.inject.Singleton

private const val TAG = "SessionManager"

/** How long signing out waits for pending logs to reach the backend before giving up. */
internal const val SIGN_OUT_SYNC_TIMEOUT_MS = 10_000L

/**
 * The one place a session starts and ends.
 *
 * The local data is **not** wiped on sign-out or on an expired token: the app cannot restore a plan
 * or history from the server yet, so the same athlete would lose both (and a free user could not
 * generate another plan). Instead the app records which account owns the data and wipes only when a
 * **different** account signs in.
 */
@Singleton
class SessionManager @Inject constructor(
    private val preferencesManager: PreferencesManager,
    private val workoutPlanRepository: WorkoutPlanRepository,
    private val activeRunRepository: ActiveRunRepository,
    private val entitlementManager: EntitlementManager,
    private val sessionEvents: SessionEvents,
    private val cleaner: DeviceSessionCleaner,
    private val timeProvider: TimeProvider,
    private val userRepository: UserRepository,
    @ApplicationScope private val applicationScope: CoroutineScope,
) {

    suspend fun signIn(token: String) {
        val newOwner = JwtUtils.subject(token)
        val previousOwner = preferencesManager.getDataOwnerId()

        // The wipe comes BEFORE the new token is stored and before any sync, so the previous
        // account's pending logs can never be pushed under the new account's JWT. A missing owner
        // (an install upgrading to this version) is adopted, not wiped.
        if (previousOwner != null && newOwner != null && previousOwner != newOwner) {
            wipeLocalData()
        }
        if (newOwner == null) Log.d(TAG, "Token carries no account id; keeping the recorded owner")

        preferencesManager.saveToken(token)
        if (newOwner != null) preferencesManager.saveDataOwnerId(newOwner)
        sessionEvents.reset()

        // Off the caller's path: signing in must not wait for the network.
        applicationScope.launch { bestEffort { entitlementManager.refresh() } }
        applicationScope.launch { bestEffort { workoutPlanRepository.retryPendingSyncs() } }
    }

    /**
     * Runs to the end even if the caller is cancelled. A 401 during the sync below sends the app to
     * the auth screen, which cancels the Settings ViewModel; stopping there would leave a run
     * tracking and the Google account remembered.
     */
    suspend fun signOut(): Unit = withContext(NonCancellable) {
        // While the token still works, push what is pending: an account switch would lose it.
        bestEffort {
            withTimeoutOrNull(SIGN_OUT_SYNC_TIMEOUT_MS) { workoutPlanRepository.retryPendingSyncs() }
        }
        bestEffort { pauseRunningRun() }

        preferencesManager.clearToken()
        entitlementManager.clear()
        cleaner.clearCredentialState()
        // A pending notification route must not fire for the next login.
        SessionLinks.consume()
    }

    /**
     * Erases the account on the server and then everything on this device.
     *
     * The server goes first and a failure changes nothing, so the athlete can retry without having
     * lost a plan the server still holds. Once it succeeds the local wipe runs to the end even if
     * the caller is cancelled: leaving a token, a run tracking or an owner id behind would keep an
     * account that no longer exists alive on the device.
     */
    suspend fun deleteAccount(): Result<Unit> {
        val result = userRepository.deleteAccount()
        if (result.isFailure) return result

        withContext(NonCancellable) {
            // Wiping also clears the active workout and run rows, which stops both services.
            wipeLocalData()
            preferencesManager.clearDataOwnerId()
            preferencesManager.clearToken()
            cleaner.clearCredentialState()
            SessionLinks.consume()
        }
        return result
    }

    /** After a 401. The authenticator has already cleared the token; nothing local is touched. */
    suspend fun onSessionExpired() {
        entitlementManager.clear()
        SessionLinks.consume()
    }

    /** At cold start with a valid token: records the owner of data that predates this tracking. */
    suspend fun adoptOwnerIfMissing(token: String) {
        if (preferencesManager.getDataOwnerId() != null) return
        JwtUtils.subject(token)?.let { preferencesManager.saveDataOwnerId(it) }
    }

    private suspend fun wipeLocalData() {
        // Clearing the active workout and run rows is also what stops both foreground services:
        // each observes its row and stops itself when it is gone.
        workoutPlanRepository.clearAllLocalData()
        preferencesManager.clearUserScopedPreferences()
        cleaner.deleteAvatars()
        entitlementManager.clear()
    }

    /** Same write as the run screen's pause; the tracking service follows the row and stops GPS. */
    private suspend fun pauseRunningRun() {
        val run = activeRunRepository.get() ?: return
        if (run.isPaused) return
        activeRunRepository.pause(run.elapsedMs(timeProvider.nowMillis()))
    }

    private suspend fun bestEffort(block: suspend () -> Unit) {
        try {
            block()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "A best-effort session step failed", e)
        }
    }
}
