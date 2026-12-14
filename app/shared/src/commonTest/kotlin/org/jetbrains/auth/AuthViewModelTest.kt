package org.jetbrains.auth

import io.ktor.client.request.HttpRequestData
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.jetbrains.MainDispatcherTest
import org.jetbrains.NetworkException
import org.jetbrains.realworld.user.UserResponse
import org.jetbrains.respondError
import org.jetbrains.respondJson
import org.jetbrains.testHttpClient
import org.jetbrains.testUser
import kotlin.test.Ignore
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

private const val VALID_TOKEN = "valid-token"

/**
 * Exercises the authentication flow end to end against a fake backend:
 * `/api/user` only answers 200 when the request carries `Authorization: Token valid-token`.
 */
class AuthViewModelTest : MainDispatcherTest() {
    private val storage = FakeSecureTokenStorage()
    private val authRepository = AuthRepository(storage)
    private val requests = mutableListOf<HttpRequestData>()
    private var networkDown = false

    private val client = testHttpClient(authRepository) { request ->
        requests += request
        if (networkDown) throw NetworkException()
        val authorized = request.headers[HttpHeaders.Authorization] == "Token $VALID_TOKEN"
        when {
            request.url.encodedPath == "/api/user" && authorized ->
                respondJson(UserResponse(testUser(token = VALID_TOKEN)))

            request.url.encodedPath == "/api/user" ->
                respondError(HttpStatusCode.Unauthorized, "Unauthorized")

            request.url.encodedPath == "/api/users/login" ->
                respondJson(UserResponse(testUser(token = VALID_TOKEN)))

            request.url.encodedPath == "/api/users" && request.method == HttpMethod.Post ->
                respondJson(UserResponse(testUser(token = VALID_TOKEN)), HttpStatusCode.Created)

            else -> respondError(HttpStatusCode.NotFound, "Not found")
        }
    }

    private val viewModel = AuthViewModel(client, authRepository)

    @Test
    fun startsUnauthenticated() {
        assertFalse(viewModel.isAuthenticated.value)
    }

    @Test
    fun refreshWithoutPersistedTokenStaysUnauthenticated() = runTest {
        viewModel.refreshAuthState()

        assertFalse(viewModel.isAuthenticated.value)
        assertNull(requests.single().headers[HttpHeaders.Authorization])
    }

    @Test
    fun refreshWithValidPersistedTokenAuthenticates() = runTest {
        storage.storedToken = VALID_TOKEN

        viewModel.refreshAuthState()

        assertTrue(viewModel.isAuthenticated.value)
        assertEquals(VALID_TOKEN, authRepository.currentToken)
        val request = requests.single()
        assertEquals("/api/user", request.url.encodedPath)
        assertEquals("Token $VALID_TOKEN", request.headers[HttpHeaders.Authorization])
    }

    @Test
    fun refreshWithRejectedTokenIsUnauthenticated() = runTest {
        storage.storedToken = "expired-token"

        viewModel.refreshAuthState()

        assertFalse(viewModel.isAuthenticated.value)
    }

    @Ignore // Fails until #52: refreshAuthState() lets the network exception escape and crashes start-up.
    @Test
    fun refreshWhenBackendIsUnreachableStaysUnauthenticated() = runTest {
        storage.storedToken = VALID_TOKEN
        networkDown = true

        viewModel.refreshAuthState()

        assertFalse(viewModel.isAuthenticated.value)
    }

    @Test
    fun loginAuthenticates() = runTest {
        viewModel.loginViewModel.login("jake@jake.jake", "jakejake")

        viewModel.isAuthenticated.first { it }
        assertEquals(VALID_TOKEN, storage.storedToken)
    }

    @Test
    fun registerAuthenticates() = runTest {
        viewModel.registerViewModel.register("jake", "jake@jake.jake", "jakejake")

        viewModel.isAuthenticated.first { it }
        assertEquals(VALID_TOKEN, storage.storedToken)
    }

    @Test
    fun failedLoginDoesNotAuthenticate() = runTest {
        networkDown = true

        viewModel.loginViewModel.login("jake@jake.jake", "jakejake")
        viewModel.loginViewModel.uiState.first { it is LoginUiState.Error }

        assertFalse(viewModel.isAuthenticated.value)
    }

    @Test
    fun logoutClearsTokenAndUnauthenticates() = runTest {
        storage.storedToken = VALID_TOKEN
        viewModel.refreshAuthState()
        assertTrue(viewModel.isAuthenticated.value)

        viewModel.logout()
        viewModel.isAuthenticated.first { !it }

        assertNull(storage.storedToken)
        assertNull(authRepository.currentToken)
        assertEquals(1, storage.clearCount)
    }

    @Test
    fun authorizationHeaderIsSentAfterLoginAndAbsentAfterLogout() = runTest {
        viewModel.loginViewModel.login("jake@jake.jake", "jakejake")
        viewModel.isAuthenticated.first { it }

        viewModel.refreshAuthState()
        assertEquals("Token $VALID_TOKEN", requests.last().headers[HttpHeaders.Authorization])
        assertTrue(viewModel.isAuthenticated.value)

        viewModel.logout()
        viewModel.isAuthenticated.first { !it }

        viewModel.refreshAuthState()
        assertNull(requests.last().headers[HttpHeaders.Authorization])
        assertFalse(viewModel.isAuthenticated.value)
    }
}
