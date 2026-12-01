package com.example.hybrid_ai_app.core.data.remote

import com.example.hybrid_ai_app.core.data.PreferencesManager
import com.example.hybrid_ai_app.core.data.session.SessionEvents
import com.example.hybrid_ai_app.testing.MockCleanupRule
import com.example.hybrid_ai_app.testing.TestIds
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.net.HttpURLConnection

/**
 * What happens when the backend answers 401.
 *
 * There is no refresh endpoint yet, so the authenticator never retries. It ends the session only
 * when the rejected request carried the token that is still stored: a 401 without a token (a wrong
 * password) and a late one for an older token must change nothing.
 */
class TokenAuthenticatorTest {

    @get:Rule
    val mockCleanup = MockCleanupRule()

    private val preferencesManager: PreferencesManager = mockk(relaxed = true)
    private val sessionEvents = SessionEvents()
    private val authenticator = TokenAuthenticator(preferencesManager, sessionEvents)

    private fun unauthorized(sentToken: String?): Response {
        val request = Request.Builder().url("https://example.test/")
        sentToken?.let { request.header("Authorization", "Bearer $it") }
        return Response.Builder()
            .request(request.build())
            .protocol(Protocol.HTTP_1_1)
            .code(HttpURLConnection.HTTP_UNAUTHORIZED)
            .message("Unauthorized")
            .build()
    }

    @Test
    fun `a 401 for the stored token clears it and announces the expiry`() {
        // Arrange
        val token = TestIds.uniqueToken()
        every { preferencesManager.getTokenSync() } returns token

        // Act
        val retry = authenticator.authenticate(route = null, response = unauthorized(token))

        // Assert
        verify(exactly = 1) { preferencesManager.clearTokenSync() }
        assertTrue(sessionEvents.expired.value)
        assertNull("no retry is attempted without a fresh credential", retry)
    }

    @Test
    fun `a 401 for a request sent without a token changes nothing`() {
        // A wrong password and an unverified Google email both answer 401.
        // Arrange
        every { preferencesManager.getTokenSync() } returns TestIds.uniqueToken()

        // Act
        val retry = authenticator.authenticate(route = null, response = unauthorized(sentToken = null))

        // Assert
        verify(exactly = 0) { preferencesManager.clearTokenSync() }
        assertFalse(sessionEvents.expired.value)
        assertNull(retry)
    }

    @Test
    fun `a late 401 for an older token does not sign out a fresh login`() {
        // Arrange
        every { preferencesManager.getTokenSync() } returns TestIds.uniqueToken()

        // Act
        val retry = authenticator.authenticate(route = null, response = unauthorized(TestIds.uniqueToken()))

        // Assert
        verify(exactly = 0) { preferencesManager.clearTokenSync() }
        assertFalse(sessionEvents.expired.value)
        assertNull(retry)
    }

    @Test
    fun `resetting the events clears the expiry`() {
        // Arrange
        sessionEvents.markExpired()

        // Act
        sessionEvents.reset()

        // Assert
        assertFalse(sessionEvents.expired.value)
    }
}
