package org.jetbrains.auth

import io.ktor.http.HttpStatusCode
import io.ktor.http.isSuccess
import kotlinx.coroutines.CancellationException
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
     * Restores the persisted session at start-up. [checkToken] asks the backend about the stored token,
     * which is already in place when it is called.
     *
     * Never throws, except for cancellation: without a stored token [checkToken] is not called, a 401 clears
     * the stored token, and any other failure (e.g. an unreachable backend) leaves the user signed out
     * while keeping the token for the next start.
     */
    suspend fun restoreSession(checkToken: suspend () -> HttpStatusCode) {
        val authenticated = try {
            _token.value = secureTokenStorage.readToken()
            if (_token.value == null) {
                false
            } else {
                val status = checkToken()
                if (status == HttpStatusCode.Unauthorized) clearToken()
                status.isSuccess()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            false
        }
        _isAuthenticated.value = authenticated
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
