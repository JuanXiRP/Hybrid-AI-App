package com.example.hybrid_ai_app.core.data.session

/**
 * The Context-bound side effects of ending a session, behind an interface so [SessionManager] is
 * JVM-testable.
 */
interface DeviceSessionCleaner {
    /** Makes Credential Manager forget the chosen Google account. */
    suspend fun clearCredentialState()

    /** Deletes the profile pictures this app stored. */
    fun deleteAvatars()
}
