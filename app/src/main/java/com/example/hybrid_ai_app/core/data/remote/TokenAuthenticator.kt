package com.example.hybrid_ai_app.core.data.remote

import com.example.hybrid_ai_app.core.data.PreferencesManager
import com.example.hybrid_ai_app.core.data.session.SessionEvents
import okhttp3.Authenticator
import okhttp3.Request
import okhttp3.Response
import okhttp3.Route

/**
 * Reacts to a 401 from the backend. There is no refresh-token endpoint yet, so a 401 on a request
 * that carried the **current** token means it is expired or invalid: we clear it, announce the
 * expiry (which sends the user to the auth screen) and return null so OkHttp stops retrying.
 *
 * Two 401s must change nothing: one for a request sent without a token (a wrong password, an
 * unverified Google email), and a late one for an older token that would otherwise sign out a user
 * who has just logged in again.
 *
 * When the backend gains a refresh endpoint, this is where the token would be rotated and the
 * failed request retried with the new credential.
 */
class TokenAuthenticator(
    private val preferencesManager: PreferencesManager,
    private val sessionEvents: SessionEvents,
) : Authenticator {

    override fun authenticate(route: Route?, response: Response): Request? {
        // `response.request` is the request after the application interceptors, so it carries
        // the header the auth interceptor added.
        val sent = response.request.header("Authorization")?.removePrefix("Bearer ")?.trim()
        val current = preferencesManager.getTokenSync()
        if (!sent.isNullOrEmpty() && sent == current) {
            preferencesManager.clearTokenSync()
            sessionEvents.markExpired()
        }
        return null
    }
}
