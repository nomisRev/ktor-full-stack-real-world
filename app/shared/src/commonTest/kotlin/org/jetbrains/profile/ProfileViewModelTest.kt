package org.jetbrains.profile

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
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs

class ProfileViewModelTest : MainDispatcherTest() {
    private suspend fun ProfileViewModel.awaitResult() = uiState.first { it !is ProfileUiState.Loading }

    @Test
    fun loadsCurrentUser() = runTest {
        val user = testUser()
        val viewModel = ProfileViewModel(testHttpClient { request ->
            assertEquals("/api/user", request.url.encodedPath)
            respondJson(UserResponse(user))
        })

        viewModel.loadProfile()

        assertEquals(ProfileUiState.Success(user), viewModel.awaitResult())
    }

    @Test
    fun showsServerError() = runTest {
        val viewModel = ProfileViewModel(testHttpClient { respondError(HttpStatusCode.Unauthorized, "Unauthorized") })

        viewModel.loadProfile()

        assertEquals(ProfileUiState.Error("Unauthorized"), viewModel.awaitResult())
    }

    @Test
    fun showsNetworkError() = runTest {
        val viewModel = ProfileViewModel(testHttpClient { throw NetworkException() })

        viewModel.loadProfile()

        assertIs<ProfileUiState.Error>(viewModel.awaitResult())
    }
}
