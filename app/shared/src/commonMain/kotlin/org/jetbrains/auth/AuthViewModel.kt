package org.jetbrains.auth

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.ktor.client.HttpClient
import io.ktor.client.plugins.resources.get
import io.ktor.http.HttpStatusCode
import io.ktor.http.isSuccess
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.jetbrains.realworld.user.UserResource

class AuthViewModel(
    private val client: HttpClient,
    private val authRepository: AuthRepository,
) : ViewModel() {
    private val _isAuthenticated = MutableStateFlow(false)
    val isAuthenticated: StateFlow<Boolean> = _isAuthenticated.asStateFlow()

    val loginViewModel by lazy {
        LoginViewModel(client, authRepository) {
            _isAuthenticated.value = true
        }
    }

    val registerViewModel by lazy {
        RegisterViewModel(client, authRepository) {
            _isAuthenticated.value = true
        }
    }

    /**
     * Restores the persisted session at start-up.
     *
     * Never throws (except for cancellation): when no token is stored no request is made, a 401 clears the
     * stored token, and any other failure (e.g. an unreachable backend) leaves the app unauthenticated.
     */
    suspend fun refreshAuthState() {
        val authenticated = try {
            authRepository.loadPersistedToken()
            if (authRepository.currentToken == null) {
                false
            } else {
                val status = client.get(UserResource()).status
                if (status == HttpStatusCode.Unauthorized) authRepository.clearToken()
                status.isSuccess()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            false
        }
        _isAuthenticated.value = authenticated
    }

    fun logout() {
        viewModelScope.launch {
            authRepository.clearToken()
            _isAuthenticated.value = false
        }
    }
}
