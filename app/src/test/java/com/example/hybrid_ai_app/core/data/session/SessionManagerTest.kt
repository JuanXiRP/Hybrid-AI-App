package com.example.hybrid_ai_app.core.data.session

import com.example.hybrid_ai_app.core.data.EntitlementManager
import com.example.hybrid_ai_app.core.data.PreferencesManager
import com.example.hybrid_ai_app.core.domain.repository.ActiveRunRepository
import com.example.hybrid_ai_app.core.domain.repository.UserRepository
import com.example.hybrid_ai_app.core.domain.repository.WorkoutPlanRepository
import com.example.hybrid_ai_app.home.presentation.workout.SessionLinks
import com.example.hybrid_ai_app.testing.FIXED_TIMESTAMP
import com.example.hybrid_ai_app.testing.MockCleanupRule
import com.example.hybrid_ai_app.testing.TestIds
import com.example.hybrid_ai_app.testing.activeRun
import com.example.hybrid_ai_app.testing.jwt
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.coVerifyOrder
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test

private const val ELAPSED_MS = 90_000L

class SessionManagerTest {

    @get:Rule
    val mockCleanup = MockCleanupRule()

    private val preferences: PreferencesManager = mockk(relaxed = true)
    private val plans: WorkoutPlanRepository = mockk(relaxed = true)
    private val runs: ActiveRunRepository = mockk(relaxed = true)
    private val entitlements: EntitlementManager = mockk(relaxed = true)
    private val cleaner: DeviceSessionCleaner = mockk(relaxed = true)
    private val users: UserRepository = mockk()
    private val events = SessionEvents()
    private val applicationScopes = mutableListOf<CoroutineScope>()

    @Before
    fun setUp() {
        coEvery { runs.get() } returns null
        givenOwner(null)
    }

    @After
    fun tearDown() {
        applicationScopes.forEach { it.cancel() }
        SessionLinks.consume()
    }

    /** Runs on the test scheduler without being a child of the `runTest` scope. */
    private fun TestScope.applicationScope(): CoroutineScope = CoroutineScope(SupervisorJob() + StandardTestDispatcher(testScheduler)).also { applicationScopes += it }

    private fun TestScope.manager() = SessionManager(
        preferences,
        plans,
        runs,
        entitlements,
        events,
        cleaner,
        { FIXED_TIMESTAMP + ELAPSED_MS },
        users,
        applicationScope(),
    )

    private fun givenOwner(owner: String?) {
        coEvery { preferences.getDataOwnerId() } returns owner
    }

    private fun verifyNothingWiped() {
        coVerify(exactly = 0) { plans.clearAllLocalData() }
        coVerify(exactly = 0) { preferences.clearUserScopedPreferences() }
        verify(exactly = 0) { cleaner.deleteAvatars() }
    }

    // --- signIn ---

    @Test
    fun `the same account signing in again keeps its data`() = runTest {
        // Arrange
        val owner = TestIds.uniqueObjectId()
        val token = jwt(subject = owner)
        givenOwner(owner)

        // Act
        manager().signIn(token)
        advanceUntilIdle()

        // Assert
        verifyNothingWiped()
        coVerify(exactly = 1) { preferences.saveToken(token) }
    }

    @Test
    fun `a different account wipes before its token is stored or anything syncs`() = runTest {
        // Otherwise the previous account's pending logs could be pushed under the new JWT.
        // Arrange
        val newOwner = TestIds.uniqueObjectId()
        val token = jwt(subject = newOwner)
        givenOwner(TestIds.uniqueObjectId())
        events.markExpired()

        // Act
        manager().signIn(token)
        advanceUntilIdle()

        // Assert
        coVerifyOrder {
            plans.clearAllLocalData()
            preferences.clearUserScopedPreferences()
            cleaner.deleteAvatars()
            entitlements.clear()
            preferences.saveToken(token)
            preferences.saveDataOwnerId(newOwner)
            entitlements.refresh()
        }
        coVerifyOrder {
            preferences.saveToken(token)
            plans.retryPendingSyncs()
        }
        assertFalse(events.expired.value)
    }

    @Test
    fun `data with no recorded owner is adopted, not wiped`() = runTest {
        // Arrange
        val owner = TestIds.uniqueObjectId()

        // Act
        manager().signIn(jwt(subject = owner))
        advanceUntilIdle()

        // Assert
        verifyNothingWiped()
        coVerify(exactly = 1) { preferences.saveDataOwnerId(owner) }
    }

    @Test
    fun `an unreadable token wipes nothing and leaves the owner as it was`() = runTest {
        // Arrange
        givenOwner(TestIds.uniqueObjectId())
        val token = TestIds.uniqueToken()

        // Act
        manager().signIn(token)
        advanceUntilIdle()

        // Assert
        verifyNothingWiped()
        coVerify(exactly = 1) { preferences.saveToken(token) }
        coVerify(exactly = 0) { preferences.saveDataOwnerId(any()) }
    }

    @Test
    fun `a failing refresh after signing in is swallowed`() = runTest {
        // Arrange
        coEvery { entitlements.refresh() } throws IllegalStateException("offline")

        // Act
        manager().signIn(jwt())
        advanceUntilIdle()

        // Assert
        coVerify(exactly = 1) { plans.retryPendingSyncs() }
    }

    // --- signOut ---

    @Test
    fun `signing out pushes pending logs, pauses the run and clears the credentials`() = runTest {
        // Arrange
        val run = activeRun(startedAt = FIXED_TIMESTAMP)
        coEvery { runs.get() } returns run
        SessionLinks.open(SessionLinks.routeFor(run))

        // Act
        manager().signOut()

        // Assert
        coVerifyOrder {
            plans.retryPendingSyncs()
            runs.pause(ELAPSED_MS)
            preferences.clearToken()
        }
        coVerify(exactly = 1) { entitlements.clear() }
        coVerify(exactly = 1) { cleaner.clearCredentialState() }
        assertNull(SessionLinks.pending.value)
        coVerify(exactly = 0) { plans.clearAllLocalData() }
    }

    @Test
    fun `a paused run is not paused again`() = runTest {
        // Arrange
        coEvery { runs.get() } returns activeRun(resumedAt = null)

        // Act
        manager().signOut()

        // Assert
        coVerify(exactly = 0) { runs.pause(any()) }
    }

    @Test
    fun `without a run there is nothing to pause`() = runTest {
        // Arrange, Act
        manager().signOut()

        // Assert
        coVerify(exactly = 0) { runs.pause(any()) }
        coVerify(exactly = 1) { preferences.clearToken() }
    }

    @Test
    fun `a sync that never returns does not block signing out`() = runTest {
        // Arrange
        coEvery { plans.retryPendingSyncs() } coAnswers { awaitCancellation() }

        // Act
        manager().signOut()

        // Assert
        assertEquals(SIGN_OUT_SYNC_TIMEOUT_MS, currentTime)
        coVerify(exactly = 1) { preferences.clearToken() }
    }

    @Test
    fun `a failing sync does not block signing out`() = runTest {
        // Arrange
        coEvery { plans.retryPendingSyncs() } throws IllegalStateException("database is locked")

        // Act
        manager().signOut()

        // Assert
        coVerify(exactly = 1) { preferences.clearToken() }
    }

    @Test
    fun `signing out finishes even if the caller is cancelled during the sync`() = runTest {
        // Arrange
        val release = CompletableDeferred<Unit>()
        coEvery { plans.retryPendingSyncs() } coAnswers { release.await() }
        val manager = manager()
        val caller = launch { manager.signOut() }
        runCurrent()

        // Act
        caller.cancel()
        release.complete(Unit)
        advanceUntilIdle()

        // Assert
        coVerify(exactly = 1) { preferences.clearToken() }
        coVerify(exactly = 1) { cleaner.clearCredentialState() }
    }

    // --- deleteAccount ---

    @Test
    fun `deleting the account wipes the device only after the server confirmed`() = runTest {
        // Arrange
        coEvery { users.deleteAccount() } returns Result.success(Unit)

        // Act
        val result = manager().deleteAccount()

        // Assert
        assertTrue(result.isSuccess)
        coVerifyOrder {
            users.deleteAccount()
            plans.clearAllLocalData()
            preferences.clearUserScopedPreferences()
            cleaner.deleteAvatars()
            entitlements.clear()
            preferences.clearDataOwnerId()
            preferences.clearToken()
            cleaner.clearCredentialState()
        }
    }

    @Test
    fun `a failed deletion leaves the account and the device exactly as they were`() = runTest {
        // Arrange
        val failure = Exception("HTTP 500")
        coEvery { users.deleteAccount() } returns Result.failure(failure)

        // Act
        val result = manager().deleteAccount()

        // Assert
        assertEquals(failure, result.exceptionOrNull())
        verifyNothingWiped()
        coVerify(exactly = 0) { preferences.clearToken() }
        coVerify(exactly = 0) { preferences.clearDataOwnerId() }
        coVerify(exactly = 0) { cleaner.clearCredentialState() }
    }

    @Test
    fun `a deleted account is wiped even if the caller is cancelled while it finishes`() = runTest {
        // Arrange
        val release = CompletableDeferred<Unit>()
        coEvery { users.deleteAccount() } returns Result.success(Unit)
        coEvery { plans.clearAllLocalData() } coAnswers { release.await() }
        val manager = manager()
        val caller = launch { manager.deleteAccount() }
        runCurrent()

        // Act
        caller.cancel()
        release.complete(Unit)
        advanceUntilIdle()

        // Assert
        coVerify(exactly = 1) { preferences.clearToken() }
        coVerify(exactly = 1) { cleaner.clearCredentialState() }
    }

    // --- expiry and adoption ---

    @Test
    fun `an expired session neither wipes nor pauses`() = runTest {
        // Arrange
        val run = activeRun()
        coEvery { runs.get() } returns run
        SessionLinks.open(SessionLinks.routeFor(run))

        // Act
        manager().onSessionExpired()

        // Assert
        verifyNothingWiped()
        coVerify(exactly = 0) { runs.pause(any()) }
        coVerify(exactly = 1) { entitlements.clear() }
        assertNull(SessionLinks.pending.value)
    }

    @Test
    fun `the owner is adopted at start only when none is recorded`() = runTest {
        // Arrange
        val owner = TestIds.uniqueObjectId()

        // Act
        manager().adoptOwnerIfMissing(jwt(subject = owner))

        // Assert
        coVerify(exactly = 1) { preferences.saveDataOwnerId(owner) }
    }

    @Test
    fun `a recorded owner is never overwritten at start`() = runTest {
        // Arrange
        givenOwner(TestIds.uniqueObjectId())

        // Act
        manager().adoptOwnerIfMissing(jwt())

        // Assert
        coVerify(exactly = 0) { preferences.saveDataOwnerId(any()) }
    }

    @Test
    fun `an unreadable token records no owner at start`() = runTest {
        // Arrange, Act
        manager().adoptOwnerIfMissing(TestIds.uniqueToken())

        // Assert
        coVerify(exactly = 0) { preferences.saveDataOwnerId(any()) }
    }
}
