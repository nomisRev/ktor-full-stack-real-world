package org.jetbrains.auth

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** The session of the app: the token sent to the backend, and whether the user is signed in. */
class AuthRepository(private val secureTokenStorage: SecureTokenStorage) {
    private val _token = MutableStateFlow<String?>(null)
    val token: StateFlow<String?> = _token.asStateFlow()

    val currentToken: String?
        get() = _token.value

    private val _isAuthenticated = MutableStateFlow(false)
    val isAuthenticated: StateFlow<Boolean> = _isAuthenticated.asStateFlow()

    /**
     * Restores the persisted session at start-up: loads the stored token, then signs the user in when
     * [isTokenValid], which is called with the token already in place, says the backend accepts it.
     */
    suspend fun restoreSession(isTokenValid: suspend () -> Boolean) {
        _token.value = secureTokenStorage.readToken()
        _isAuthenticated.value = isTokenValid()
    }

    /** Persists the [token] the backend issued on login or registration, and signs the user in. */
    suspend fun saveToken(token: String) {
        secureTokenStorage.saveToken(token)
        _token.value = token
        _isAuthenticated.value = true
    }

    /** Signs the user out and forgets the token. */
    suspend fun clearToken() {
        secureTokenStorage.clearToken()
        _token.value = null
        _isAuthenticated.value = false
    }
}
