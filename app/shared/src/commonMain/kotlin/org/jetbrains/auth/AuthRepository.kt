package org.jetbrains.auth

import io.ktor.client.statement.HttpResponse
import io.ktor.http.HeadersBuilder
import kotlinx.coroutines.flow.StateFlow
import org.jetbrains.realworld.user.NewUser
import org.jetbrains.realworld.user.User
import org.jetbrains.realworld.user.UserLogin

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
     * Restores the session at start-up, asking the backend whether it is still valid.
     * Never throws, except for cancellation: any failure leaves the user signed out.
     */
    suspend fun restoreSession()

    /** Asks the backend to sign in with [credentials]. On success, pass the user it answers with to [signIn]. */
    suspend fun login(credentials: UserLogin): HttpResponse

    /** Asks the backend to register [newUser]. On success, pass the user it answers with to [signIn]. */
    suspend fun register(newUser: NewUser): HttpResponse

    /** Signs the user in with the [user] that [login] or [register] returned. */
    suspend fun signIn(user: User)

    /** Signs the user out. Throws when the session could not be ended; the user is then still signed in. */
    suspend fun signOut()
}
