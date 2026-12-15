package org.jetbrains.auth

import io.ktor.client.HttpClient
import io.ktor.http.HeadersBuilder
import kotlinx.coroutines.flow.StateFlow
import org.jetbrains.realworld.user.User

/**
 * The session of the app: whether the user is signed in, and how requests prove it to the backend.
 *
 * [TokenAuthRepository] holds a token; in a browser `CookieAuthRepository` relies on a session cookie.
 */
interface AuthRepository {
    val isAuthenticated: StateFlow<Boolean>

    /** Adds what identifies the session to the [headers] of a request to the backend. */
    fun authenticate(headers: HeadersBuilder)

    /**
     * Restores the session at start-up, asking the backend through [client] whether it is still valid.
     * Never throws, except for cancellation: any failure leaves the user signed out.
     */
    suspend fun restoreSession(client: HttpClient)

    /** Signs the user in with the [user] that a login or registration returned. */
    suspend fun signIn(user: User)

    /** Signs the user out. Throws when the session could not be ended; the user is then still signed in. */
    suspend fun signOut(client: HttpClient)
}
