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
import org.jetbrains.realworld.user.NewUserRequest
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

class RegisterViewModelTest : MainDispatcherTest() {
    private val storage = FakeSecureTokenStorage()
    private lateinit var authRepository: TokenAuthRepository
    private val requests = mutableListOf<HttpRequestData>()

    private fun viewModel(
        handler: suspend MockRequestHandleScope.(HttpRequestData) -> HttpResponseData,
    ): RegisterViewModel {
        val graph = testGraph(storage) { request ->
            requests += request
            handler(request)
        }
        authRepository = graph.authRepository as TokenAuthRepository
        return RegisterViewModel(graph.client, graph.authRepository)
    }

    private suspend fun RegisterViewModel.awaitResult(): RegisterUiState =
        uiState.first { it !is RegisterUiState.Initial && it !is RegisterUiState.Loading }

    @Test
    fun initialStateIsInitial() {
        val viewModel = viewModel { error("No request expected") }

        assertEquals(RegisterUiState.Initial, viewModel.uiState.value)
    }

    @Test
    fun blankFieldsAreRejectedWithoutRequest() {
        val viewModel = viewModel { error("No request expected") }

        listOf(
            Triple("", "jake@jake.jake", "jakejake"),
            Triple("jake", " ", "jakejake"),
            Triple("jake", "jake@jake.jake", ""),
        ).forEach { (username, email, password) ->
            viewModel.register(username, email, password)
            assertEquals(RegisterUiState.Error("All fields are required"), viewModel.uiState.value)
        }
        assertTrue(requests.isEmpty())
        assertFalse(authRepository.isAuthenticated.value)
    }

    @Test
    fun successfulRegistrationStoresTokenAndNotifies() = runTest {
        val viewModel = viewModel { respondJson(UserResponse(testUser(token = "register-token")), HttpStatusCode.Created) }

        viewModel.register(username = "jake", email = "jake@jake.jake", password = "jakejake")

        assertEquals(RegisterUiState.Success("jake"), viewModel.awaitResult())
        assertEquals("register-token", storage.storedToken)
        assertEquals("register-token", authRepository.currentToken)
        assertTrue(authRepository.isAuthenticated.value)
    }

    @Test
    fun registrationPostsNewUserToUsersEndpoint() = runTest {
        val viewModel = viewModel { respondJson(UserResponse(testUser()), HttpStatusCode.Created) }

        viewModel.register(username = "jake", email = "jake@jake.jake", password = "jakejake")
        viewModel.awaitResult()

        val request = requests.single()
        assertEquals(HttpMethod.Post, request.method)
        assertEquals("/api/users", request.url.encodedPath)
        val sent = testJson.decodeFromString<NewUserRequest>(request.bodyText())
        assertEquals("jake", sent.user.username)
        assertEquals("jake@jake.jake", sent.user.email)
        assertEquals("jakejake", sent.user.password)
    }

    @Test
    fun serverErrorIsShownAndNothingIsStored() = runTest {
        val viewModel = viewModel {
            respondError(HttpStatusCode.UnprocessableEntity, "username has already been taken")
        }

        viewModel.register(username = "jake", email = "jake@jake.jake", password = "jakejake")

        assertEquals(RegisterUiState.Error("username has already been taken"), viewModel.awaitResult())
        assertNull(storage.storedToken)
        assertFalse(authRepository.isAuthenticated.value)
    }

    @Test
    fun networkErrorIsShownAndNothingIsStored() = runTest {
        val viewModel = viewModel { throw NetworkException("Connection refused") }

        viewModel.register(username = "jake", email = "jake@jake.jake", password = "jakejake")

        assertIs<RegisterUiState.Error>(viewModel.awaitResult())
        assertNull(storage.storedToken)
        assertFalse(authRepository.isAuthenticated.value)
    }
}
