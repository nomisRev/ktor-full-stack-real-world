package org.jetbrains.auth

import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.respondOk
import io.ktor.client.plugins.resources.Resources
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class AuthViewModelTest {
    private class InMemoryTokenStorage(var token: String?) : SecureTokenStorage {
        override suspend fun readToken(): String? = token
        override suspend fun saveToken(token: String) { this.token = token }
        override suspend fun clearToken() { token = null }
    }

    private fun client(engine: MockEngine) = HttpClient(engine) { install(Resources) }

    @Test
    fun unreachableBackendLeavesAppUnauthenticated() = runTest {
        val engine = MockEngine { throw IllegalStateException("Connection refused") }
        val storage = InMemoryTokenStorage("token")
        val viewModel = AuthViewModel(client(engine), AuthRepository(storage))

        viewModel.refreshAuthState()

        assertFalse(viewModel.isAuthenticated.value)
        assertEquals("token", storage.token)
    }

    @Test
    fun noRequestWithoutStoredToken() = runTest {
        val engine = MockEngine { respondOk() }
        val viewModel = AuthViewModel(client(engine), AuthRepository(InMemoryTokenStorage(null)))

        viewModel.refreshAuthState()

        assertFalse(viewModel.isAuthenticated.value)
        assertTrue(engine.requestHistory.isEmpty())
    }

    @Test
    fun unauthorizedClearsStoredToken() = runTest {
        val engine = MockEngine { respond("", HttpStatusCode.Unauthorized) }
        val storage = InMemoryTokenStorage("expired")
        val repository = AuthRepository(storage)
        val viewModel = AuthViewModel(client(engine), repository)

        viewModel.refreshAuthState()

        assertFalse(viewModel.isAuthenticated.value)
        assertNull(storage.token)
        assertNull(repository.currentToken)
    }

    @Test
    fun validTokenAuthenticates() = runTest {
        val engine = MockEngine { respondOk() }
        val viewModel = AuthViewModel(client(engine), AuthRepository(InMemoryTokenStorage("token")))

        viewModel.refreshAuthState()

        assertTrue(viewModel.isAuthenticated.value)
    }
}
