package org.jetbrains

import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.respondOk
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.test.runTest
import org.jetbrains.auth.CookieAuthRepository
import org.jetbrains.realworld.user.NewUser
import org.jetbrains.realworld.user.User
import org.jetbrains.realworld.user.UserLogin
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** The app in a browser: no token, the session lives in a cookie the app cannot see. */
class CookieSessionTest {
    private val user = User(email = "jake@jake.jake", username = "jake")

    @Test
    fun requestsCarryNoToken() = runTest {
        val engine = MockEngine { respondOk() }
        val graph = AppGraph(::CookieAuthRepository, engine = engine)

        graph.restoreSession()

        val request = engine.requestHistory.single()
        assertNull(request.headers[HttpHeaders.Authorization])
    }

    @Test
    fun startUpAsksTheBackendWhetherThereIsASession() = runTest {
        val graph = AppGraph(::CookieAuthRepository, engine = MockEngine { respondOk() })

        graph.restoreSession()

        assertTrue(graph.authRepository.isAuthenticated.value)
    }

    @Test
    fun startUpWithoutASessionLeavesTheUserSignedOut() = runTest {
        val graph = AppGraph(::CookieAuthRepository, engine = MockEngine { respond("", HttpStatusCode.Unauthorized) })

        graph.restoreSession()

        assertFalse(graph.authRepository.isAuthenticated.value)
    }

    @Test
    fun signingInNeedsNoToken() = runTest {
        val graph = AppGraph(::CookieAuthRepository, engine = MockEngine { respondOk() })

        graph.authRepository.signIn(user)

        assertTrue(graph.authRepository.isAuthenticated.value)
    }

    @Test
    fun signingOutEndsTheSessionOnTheBackend() = runTest {
        val engine = MockEngine { respond("", HttpStatusCode.NoContent) }
        val graph = AppGraph(::CookieAuthRepository, engine = engine)
        graph.authRepository.signIn(user)

        graph.signOut()

        val request = engine.requestHistory.single()
        assertEquals(HttpMethod.Delete, request.method)
        assertEquals("/api/session", request.url.encodedPath)
        assertFalse(graph.authRepository.isAuthenticated.value)
    }

    @Test
    fun aFailedSignOutLeavesTheUserSignedIn() = runTest {
        val graph = AppGraph(::CookieAuthRepository, engine = MockEngine { respond("", HttpStatusCode.InternalServerError) })
        graph.authRepository.signIn(user)

        assertFailsWith<IllegalStateException> { graph.signOut() }

        assertTrue(graph.authRepository.isAuthenticated.value)
    }

    @Test
    fun loginAndRegistrationUseTheSessionEndpoints() = runTest {
        val engine = MockEngine { respondOk() }
        val graph = AppGraph(::CookieAuthRepository, engine = engine)

        graph.authRepository.login(UserLogin("jake@jake.jake", "jakejake"))
        graph.authRepository.register(NewUser("jake", "jake@jake.jake", "jakejake"))

        assertEquals(listOf("/api/session", "/api/session/register"), engine.requestHistory.map { it.url.encodedPath })
        assertTrue(engine.requestHistory.all { it.method == HttpMethod.Post })
    }
}
