package org.jetbrains.auth

import io.ktor.http.HttpStatusCode
import io.ktor.http.isSuccess
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * The session of the app: the token sent to the backend, and whether the user is signed in.
 *
 * @param secureTokenStorage where the token is kept. `null` in a browser, where the session lives in an
 * `HttpOnly` cookie that the backend sets and this code can neither read nor remove: there is no token then.
 */
class AuthRepository(private val secureTokenStorage: SecureTokenStorage?) {
    /** Whether the browser holds the session in a cookie, instead of this app holding a token. */
    val usesSessionCookie: Boolean
        get() = secureTokenStorage == null

    private val _token = MutableStateFlow<String?>(null)
    val token: StateFlow<String?> = _token.asStateFlow()

    val currentToken: String?
        get() = _token.value

    private val _isAuthenticated = MutableStateFlow(false)
    val isAuthenticated: StateFlow<Boolean> = _isAuthenticated.asStateFlow()

    /**
     * Restores the persisted session at start-up. [checkToken] asks the backend about the stored token,
     * which is already in place when it is called, or about the session cookie.
     *
     * Never throws, except for cancellation: without a stored token or cookie session [checkToken] is not called, a 401 clears
     * the stored token, and any other failure (e.g. an unreachable backend) leaves the user signed out
     * while keeping the token for the next start.
     */
    suspend fun restoreSession(checkToken: suspend () -> HttpStatusCode) {
        val authenticated = try {
            _token.value = secureTokenStorage?.readToken()
            if (_token.value == null && !usesSessionCookie) {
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

    /**
     * Signs the user in after a login or registration, and persists the [token] the backend issued.
     * With a cookie session the backend sends no token and there is nothing to persist.
     */
    suspend fun saveToken(token: String?) {
        if (secureTokenStorage != null) {
            val issued = requireNotNull(token) { "The backend did not return a token" }
            secureTokenStorage.saveToken(issued)
            _token.value = issued
        }
        _isAuthenticated.value = true
    }

    /** Signs the user out and forgets the token. A cookie session is ended by `AppGraph.signOut`. */
    suspend fun clearToken() {
        secureTokenStorage?.clearToken()
        _token.value = null
        _isAuthenticated.value = false
    }
}
