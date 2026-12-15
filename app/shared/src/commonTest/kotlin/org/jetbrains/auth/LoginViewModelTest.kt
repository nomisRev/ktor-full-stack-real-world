package org.jetbrains.auth

import io.ktor.client.engine.mock.MockRequestHandleScope
import io.ktor.client.request.HttpRequestData
import io.ktor.client.request.HttpResponseData
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.jetbrains.MainDispatcherTest
import org.jetbrains.NetworkException
import org.jetbrains.bodyText
import org.jetbrains.realworld.user.UserLoginRequest
import org.jetbrains.realworld.user.UserResponse
import org.jetbrains.respondError
import org.jetbrains.respondJson
import org.jetbrains.testGraph
import org.jetbrains.testJson
import org.jetbrains.testUser
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

class LoginViewModelTest : MainDispatcherTest() {
    private val storage = FakeSecureTokenStorage()
    private lateinit var authRepository: TokenAuthRepository
    private val requests = mutableListOf<HttpRequestData>()

    private fun viewModel(
        handler: suspend MockRequestHandleScope.(HttpRequestData) -> HttpResponseData,
    ): LoginViewModel {
        val graph = testGraph(storage) { request ->
            requests += request
            handler(request)
        }
        authRepository = graph.authRepository as TokenAuthRepository
        return LoginViewModel(graph.client, graph.authRepository)
    }

    private suspend fun LoginViewModel.awaitResult(): LoginUiState =
        uiState.first { it !is LoginUiState.Initial && it !is LoginUiState.Loading }

    @Test
    fun initialStateIsInitial() {
        val viewModel = viewModel { error("No request expected") }

        assertEquals(LoginUiState.Initial, viewModel.uiState.value)
    }

    @Test
    fun blankEmailIsRejectedWithoutRequest() {
        val viewModel = viewModel { error("No request expected") }

        viewModel.login(email = " ", password = "secret")

        assertEquals(LoginUiState.Error("Email and password are required"), viewModel.uiState.value)
        assertTrue(requests.isEmpty())
        assertFalse(authRepository.isAuthenticated.value)
    }

    @Test
    fun blankPasswordIsRejectedWithoutRequest() {
        val viewModel = viewModel { error("No request expected") }

        viewModel.login(email = "jake@jake.jake", password = "")

        assertEquals(LoginUiState.Error("Email and password are required"), viewModel.uiState.value)
        assertTrue(requests.isEmpty())
    }

    @Test
    fun successfulLoginStoresTokenAndNotifies() = runTest {
        val viewModel = viewModel { respondJson(UserResponse(testUser(token = "login-token"))) }

        viewModel.login(email = "jake@jake.jake", password = "jakejake")

        assertEquals(LoginUiState.Success("jake"), viewModel.awaitResult())
        assertEquals("login-token", storage.storedToken)
        assertEquals("login-token", authRepository.currentToken)
        assertTrue(authRepository.isAuthenticated.value)
    }

    @Test
    fun loginPostsCredentialsToLoginEndpoint() = runTest {
        val viewModel = viewModel { respondJson(UserResponse(testUser())) }

        viewModel.login(email = "jake@jake.jake", password = "jakejake")
        viewModel.awaitResult()

        val request = requests.single()
        assertEquals(HttpMethod.Post, request.method)
        assertEquals("/api/users/login", request.url.encodedPath)
        val sent = testJson.decodeFromString<UserLoginRequest>(request.bodyText())
        assertEquals("jake@jake.jake", sent.user.email)
        assertEquals("jakejake", sent.user.password)
    }

    @Test
    fun serverErrorIsShownAndNothingIsStored() = runTest {
        val viewModel = viewModel {
            respondError(HttpStatusCode.Unauthorized, "email or password is invalid")
        }

        viewModel.login(email = "jake@jake.jake", password = "wrong")

        assertEquals(LoginUiState.Error("email or password is invalid"), viewModel.awaitResult())
        assertNull(storage.storedToken)
        assertNull(authRepository.currentToken)
        assertFalse(authRepository.isAuthenticated.value)
    }

    @Test
    fun multipleServerErrorsAreJoined() = runTest {
        val viewModel = viewModel {
            respondError(HttpStatusCode.UnprocessableEntity, "email can't be blank", "password is too short")
        }

        viewModel.login(email = "jake@jake.jake", password = "x")

        assertEquals(
            LoginUiState.Error("email can't be blank; password is too short"),
            viewModel.awaitResult(),
        )
    }

    @Test
    fun networkErrorIsShownAndNothingIsStored() = runTest {
        val viewModel = viewModel { throw NetworkException("Connection refused") }

        viewModel.login(email = "jake@jake.jake", password = "jakejake")

        assertIs<LoginUiState.Error>(viewModel.awaitResult())
        assertNull(storage.storedToken)
        assertFalse(authRepository.isAuthenticated.value)
    }

    @Test
    fun successWithoutTokenIsAnError() = runTest {
        val viewModel = viewModel { respondJson(UserResponse(testUser(token = null))) }

        viewModel.login(email = "jake@jake.jake", password = "jakejake")

        assertIs<LoginUiState.Error>(viewModel.awaitResult())
        assertNull(storage.storedToken)
        assertFalse(authRepository.isAuthenticated.value)
    }
}
