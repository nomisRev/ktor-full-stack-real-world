package org.jetbrains.auth

import io.ktor.client.HttpClient
import io.ktor.client.plugins.resources.get
import io.ktor.client.plugins.resources.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.http.ContentType
import io.ktor.http.contentType
import org.jetbrains.realworld.user.NewUser
import org.jetbrains.realworld.user.NewUserRequest
import org.jetbrains.realworld.user.UserLogin
import org.jetbrains.realworld.user.UserLoginRequest
import org.jetbrains.realworld.user.UsersResource
import io.ktor.http.HeadersBuilder
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.isSuccess
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.jetbrains.realworld.user.User
import org.jetbrains.realworld.user.UserResource

/**
 * Keeps the token the backend issued in [secureTokenStorage] and sends it in the `Authorization` header.
 *
 * @param client the client of the app, whose requests this repository authenticates.
 */
class TokenAuthRepository(
    private val client: HttpClient,
    private val secureTokenStorage: SecureTokenStorage,
) : AuthRepository {
    private val _token = MutableStateFlow<String?>(null)
    val token: StateFlow<String?> = _token.asStateFlow()

    val currentToken: String?
        get() = _token.value

    private val _isAuthenticated = MutableStateFlow(false)
    override val isAuthenticated: StateFlow<Boolean> = _isAuthenticated.asStateFlow()

    override fun authenticate(headers: HeadersBuilder) {
        currentToken?.let { headers.append(HttpHeaders.Authorization, "Token $it") }
    }

    /**
     * Without a stored token the backend is not asked. A 401 clears the stored token; any other failure
     * (e.g. an unreachable backend) leaves the user signed out while keeping the token for the next start.
     */
    override suspend fun restoreSession() {
        val authenticated = try {
            _token.value = secureTokenStorage.readToken()
            if (_token.value == null) {
                false
            } else {
                val status = client.get(UserResource()).status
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

    override suspend fun login(credentials: UserLogin): HttpResponse =
        client.post(UsersResource.Login(UsersResource())) {
            contentType(ContentType.Application.Json)
            setBody(UserLoginRequest(credentials))
        }

    override suspend fun register(newUser: NewUser): HttpResponse =
        client.post(UsersResource()) {
            contentType(ContentType.Application.Json)
            setBody(NewUserRequest(newUser))
        }

    override suspend fun signIn(user: User) {
        saveToken(requireNotNull(user.token) { "The backend did not return a token" })
    }

    /** Forgets the token. A token cannot be revoked, so the backend is not involved. */
    override suspend fun signOut() {
        clearToken()
    }

    suspend fun saveToken(token: String) {
        secureTokenStorage.saveToken(token)
        _token.value = token
        _isAuthenticated.value = true
    }

    suspend fun clearToken() {
        secureTokenStorage.clearToken()
        _token.value = null
        _isAuthenticated.value = false
    }
}
