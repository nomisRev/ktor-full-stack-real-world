package org.jetbrains

import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.respondOk
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.test.runTest
import org.jetbrains.auth.InMemoryTokenStorage
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class RestoreSessionTest {
    @Test
    fun unreachableBackendLeavesAppSignedOutAndKeepsToken() = runTest {
        val storage = InMemoryTokenStorage("token")
        val graph = AppGraph(storage, engine = MockEngine { throw IllegalStateException("Connection refused") })

        graph.restoreSession()

        assertFalse(graph.authRepository.isAuthenticated.value)
        assertEquals("token", storage.readToken())
    }

    @Test
    fun noRequestWithoutStoredToken() = runTest {
        val engine = MockEngine { respondOk() }
        val graph = AppGraph(InMemoryTokenStorage(), engine = engine)

        graph.restoreSession()

        assertFalse(graph.authRepository.isAuthenticated.value)
        assertTrue(engine.requestHistory.isEmpty())
    }

    @Test
    fun unauthorizedClearsStoredToken() = runTest {
        val storage = InMemoryTokenStorage("expired")
        val graph = AppGraph(storage, engine = MockEngine { respond("", HttpStatusCode.Unauthorized) })

        graph.restoreSession()

        assertFalse(graph.authRepository.isAuthenticated.value)
        assertNull(storage.readToken())
        assertNull(graph.authRepository.currentToken)
    }

    @Test
    fun validTokenSignsInAndIsSentToTheBackend() = runTest {
        val engine = MockEngine { respondOk() }
        val graph = AppGraph(InMemoryTokenStorage("token"), engine = engine)

        graph.restoreSession()

        assertTrue(graph.authRepository.isAuthenticated.value)
        assertEquals("Token token", engine.requestHistory.single().headers[HttpHeaders.Authorization])
    }
}
