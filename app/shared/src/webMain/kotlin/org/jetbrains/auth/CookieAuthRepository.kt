package org.jetbrains.auth

import io.ktor.client.HttpClient
import io.ktor.client.plugins.resources.get
import io.ktor.client.plugins.resources.delete
import io.ktor.client.plugins.resources.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.http.ContentType
import io.ktor.http.contentType
import org.jetbrains.realworld.user.NewUser
import org.jetbrains.realworld.user.NewUserRequest
import org.jetbrains.realworld.user.UserLogin
import org.jetbrains.realworld.user.UserLoginRequest
import org.jetbrains.realworld.user.SessionResource
import io.ktor.http.HeadersBuilder
import io.ktor.http.isSuccess
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.jetbrains.realworld.user.User
import org.jetbrains.realworld.user.UserResource

/**
 * The session of the app in a browser. The backend keeps the session and sets an `HttpOnly` cookie that
 * this code can neither read nor remove, so there is no token here. The HTTP engine must send cookies to the
 * backend.
 *
 * @param client the client of the app, whose requests this repository authenticates.
 */
class CookieAuthRepository(private val client: HttpClient) : AuthRepository {
    private val _isAuthenticated = MutableStateFlow(false)
    override val isAuthenticated: StateFlow<Boolean> = _isAuthenticated.asStateFlow()

    /** Nothing to add: the browser attaches the session cookie itself. */
    override fun authenticate(headers: HeadersBuilder) = Unit

    /** Only the backend knows whether the browser holds a session cookie, so it is always asked. */
    override suspend fun restoreSession() {
        _isAuthenticated.value = try {
            client.get(UserResource()).status.isSuccess()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            false
        }
    }

    override suspend fun login(credentials: UserLogin): HttpResponse =
        client.post(SessionResource()) {
            contentType(ContentType.Application.Json)
            setBody(UserLoginRequest(credentials))
        }

    override suspend fun register(newUser: NewUser): HttpResponse =
        client.post(SessionResource.Register()) {
            contentType(ContentType.Application.Json)
            setBody(NewUserRequest(newUser))
        }

    /** The backend has already set the cookie. */
    override suspend fun signIn(user: User) {
        _isAuthenticated.value = true
    }

    /** Ends the session on the backend, which also expires the cookie. */
    override suspend fun signOut() {
        val response = client.delete(SessionResource())
        check(response.status.isSuccess()) { "Signing out failed: ${response.status}" }
        _isAuthenticated.value = false
    }
}
