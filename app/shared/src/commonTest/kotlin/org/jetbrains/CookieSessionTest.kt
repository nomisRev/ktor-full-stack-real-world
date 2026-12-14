package org.jetbrains

import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.respondOk
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.test.runTest
import org.jetbrains.auth.InMemoryTokenStorage
import org.jetbrains.realworld.user.SESSION_COOKIE_HEADER
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** The browser mode of the app: no token storage, the session lives in a cookie the app cannot see. */
class CookieSessionTest {
    @Test
    fun everyRequestOptsInToTheCookieSessionAndCarriesNoToken() = runTest {
        val engine = MockEngine { respondOk() }
        val graph = AppGraph(tokenStorage = null, engine = engine)

        graph.restoreSession()

        val request = engine.requestHistory.single()
        assertEquals("1", request.headers[SESSION_COOKIE_HEADER])
        assertNull(request.headers[HttpHeaders.Authorization])
    }

    @Test
    fun aTokenClientDoesNotOptIn() = runTest {
        val engine = MockEngine { respondOk() }
        val graph = AppGraph(InMemoryTokenStorage("token"), engine = engine)

        graph.restoreSession()

        assertNull(engine.requestHistory.single().headers[SESSION_COOKIE_HEADER])
    }

    @Test
    fun startUpAsksTheBackendWhetherThereIsASession() = runTest {
        val graph = AppGraph(tokenStorage = null, engine = MockEngine { respondOk() })

        graph.restoreSession()

        assertTrue(graph.authRepository.isAuthenticated.value)
    }

    @Test
    fun startUpWithoutASessionLeavesTheUserSignedOut() = runTest {
        val graph = AppGraph(tokenStorage = null, engine = MockEngine { respond("", HttpStatusCode.Unauthorized) })

        graph.restoreSession()

        assertFalse(graph.authRepository.isAuthenticated.value)
    }

    @Test
    fun signingInKeepsNoToken() = runTest {
        val graph = AppGraph(tokenStorage = null, engine = MockEngine { respondOk() })

        graph.authRepository.saveToken(null)

        assertTrue(graph.authRepository.isAuthenticated.value)
        assertNull(graph.authRepository.currentToken)
    }

    @Test
    fun signingOutEndsTheSessionOnTheBackend() = runTest {
        val engine = MockEngine { respond("", HttpStatusCode.NoContent) }
        val graph = AppGraph(tokenStorage = null, engine = engine)
        graph.authRepository.saveToken(null)

        graph.signOut()

        val request = engine.requestHistory.single()
        assertEquals(HttpMethod.Post, request.method)
        assertEquals("/api/users/logout", request.url.encodedPath)
        assertFalse(graph.authRepository.isAuthenticated.value)
    }

    @Test
    fun aFailedSignOutLeavesTheUserSignedIn() = runTest {
        val graph = AppGraph(tokenStorage = null, engine = MockEngine { respond("", HttpStatusCode.InternalServerError) })
        graph.authRepository.saveToken(null)

        assertFailsWith<IllegalStateException> { graph.signOut() }

        assertTrue(graph.authRepository.isAuthenticated.value)
    }

    @Test
    fun aTokenClientSignsOutWithoutCallingTheBackend() = runTest {
        val engine = MockEngine { respondOk() }
        val storage = InMemoryTokenStorage("token")
        val graph = AppGraph(storage, engine = engine)

        graph.signOut()

        assertTrue(engine.requestHistory.isEmpty())
        assertNull(storage.readToken())
    }
}
