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
import org.jetbrains.testGraph
import org.jetbrains.testUser
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

private const val VALID_TOKEN = "valid-token"

/**
 * Exercises the authentication flow end to end, through the real [org.jetbrains.AppGraph], against a fake
 * backend: `/api/user` only answers 200 when the request carries `Authorization: Token valid-token`.
 */
class AuthFlowTest : MainDispatcherTest() {
    private val storage = FakeSecureTokenStorage()
    private val requests = mutableListOf<HttpRequestData>()
    private var networkDown = false

    private val graph = testGraph(storage) { request ->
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
    private val authRepository = graph.authRepository as TokenAuthRepository

    // What the nav host creates for the login and register destinations.
    private fun loginViewModel() = LoginViewModel(graph.client, authRepository)
    private fun registerViewModel() = RegisterViewModel(graph.client, authRepository)

    @Test
    fun startsSignedOut() {
        assertFalse(authRepository.isAuthenticated.value)
    }

    @Test
    fun restoreWithoutPersistedTokenStaysSignedOutWithoutRequest() = runTest {
        graph.restoreSession()

        assertFalse(authRepository.isAuthenticated.value)
        assertTrue(requests.isEmpty())
    }

    @Test
    fun restoreWithValidPersistedTokenSignsIn() = runTest {
        storage.storedToken = VALID_TOKEN

        graph.restoreSession()

        assertTrue(authRepository.isAuthenticated.value)
        assertEquals(VALID_TOKEN, authRepository.currentToken)
        val request = requests.single()
        assertEquals("/api/user", request.url.encodedPath)
        assertEquals("Token $VALID_TOKEN", request.headers[HttpHeaders.Authorization])
    }

    @Test
    fun restoreWithRejectedTokenSignsOutAndForgetsTheToken() = runTest {
        storage.storedToken = "expired-token"

        graph.restoreSession()

        assertFalse(authRepository.isAuthenticated.value)
        assertNull(storage.storedToken)
        assertNull(authRepository.currentToken)
    }

    @Test
    fun restoreWhenBackendIsUnreachableStaysSignedOutAndKeepsTheToken() = runTest {
        storage.storedToken = VALID_TOKEN
        networkDown = true

        graph.restoreSession()

        assertFalse(authRepository.isAuthenticated.value)
        assertEquals(VALID_TOKEN, storage.storedToken)
    }

    @Test
    fun loginSignsIn() = runTest {
        loginViewModel().login("jake@jake.jake", "jakejake")

        authRepository.isAuthenticated.first { it }
        assertEquals(VALID_TOKEN, storage.storedToken)
    }

    @Test
    fun registerSignsIn() = runTest {
        registerViewModel().register("jake", "jake@jake.jake", "jakejake")

        authRepository.isAuthenticated.first { it }
        assertEquals(VALID_TOKEN, storage.storedToken)
    }

    @Test
    fun failedLoginDoesNotSignIn() = runTest {
        networkDown = true
        val viewModel = loginViewModel()

        viewModel.login("jake@jake.jake", "jakejake")
        viewModel.uiState.first { it is LoginUiState.Error }

        assertFalse(authRepository.isAuthenticated.value)
    }

    @Test
    fun aNewLoginViewModelStartsWithAnEmptyForm() = runTest {
        val first = loginViewModel()
        first.login("jake@jake.jake", "jakejake")
        first.uiState.first { it is LoginUiState.Success }

        // The nav host creates a new view model each time the login screen is opened.
        assertEquals(LoginUiState.Initial, loginViewModel().uiState.value)
    }

    @Test
    fun logoutClearsTokenAndSignsOut() = runTest {
        storage.storedToken = VALID_TOKEN
        graph.restoreSession()
        assertTrue(authRepository.isAuthenticated.value)

        authRepository.clearToken()

        assertFalse(authRepository.isAuthenticated.value)
        assertNull(storage.storedToken)
        assertNull(authRepository.currentToken)
        assertEquals(1, storage.clearCount)
    }

    @Test
    fun authorizationHeaderIsSentAfterLoginAndAbsentAfterLogout() = runTest {
        loginViewModel().login("jake@jake.jake", "jakejake")
        authRepository.isAuthenticated.first { it }

        graph.restoreSession()
        assertEquals("Token $VALID_TOKEN", requests.last().headers[HttpHeaders.Authorization])
        assertTrue(authRepository.isAuthenticated.value)

        authRepository.clearToken()
        val requestsBeforeRestore = requests.size

        graph.restoreSession()
        assertEquals(requestsBeforeRestore, requests.size)
        assertFalse(authRepository.isAuthenticated.value)
    }
}
