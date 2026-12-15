package org.jetbrains.auth

import io.ktor.client.HttpClient
import io.ktor.client.plugins.resources.get
import io.ktor.client.plugins.resources.post
import io.ktor.http.HeadersBuilder
import io.ktor.http.isSuccess
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.jetbrains.realworld.user.SESSION_COOKIE_HEADER
import org.jetbrains.realworld.user.User
import org.jetbrains.realworld.user.UserResource
import org.jetbrains.realworld.user.UsersResource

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

    /** Opts every request in to the cookie session; the backend ignores the cookie without this header. */
    override fun authenticate(headers: HeadersBuilder) {
        headers.append(SESSION_COOKIE_HEADER, "1")
    }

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

    /** The backend has already set the cookie. */
    override suspend fun signIn(user: User) {
        _isAuthenticated.value = true
    }

    /** Ends the session on the backend, which also expires the cookie. */
    override suspend fun signOut() {
        val response = client.post(UsersResource.Logout(UsersResource()))
        check(response.status.isSuccess()) { "Signing out failed: ${response.status}" }
        _isAuthenticated.value = false
    }
}
