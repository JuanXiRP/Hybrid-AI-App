package com.example.hybrid_ai_app.core.data.session

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

/**
 * "The session ended without the user asking", raised by the network layer.
 *
 * It must stay free of dependencies: OkHttp depends on it, so anything depending on a repository
 * would close a Hilt cycle (repository → UserApi → Retrofit → OkHttp → authenticator).
 *
 * A StateFlow rather than a SharedFlow so an expiry that happens while nobody is collecting (the
 * activity is not composed yet) is not lost.
 */
@Singleton
class SessionEvents @Inject constructor() {

    private val _expired = MutableStateFlow(false)
    val expired: StateFlow<Boolean> = _expired.asStateFlow()

    fun markExpired() {
        _expired.value = true
    }

    fun reset() {
        _expired.value = false
    }
}
