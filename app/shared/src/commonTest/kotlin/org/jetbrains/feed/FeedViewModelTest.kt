package org.jetbrains.feed

import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.jetbrains.MainDispatcherTest
import org.jetbrains.NetworkException
import org.jetbrains.realworld.article.MultipleArticlesResponse
import org.jetbrains.respondError
import org.jetbrains.respondJson
import org.jetbrains.testArticleWithoutBody
import org.jetbrains.testHttpClient
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs

class FeedViewModelTest : MainDispatcherTest() {
    private suspend fun FeedViewModel.awaitResult() = uiState.first { it !is FeedUiState.Loading }

    @Test
    fun loadsFeed() = runTest {
        val articles = listOf(testArticleWithoutBody())
        val viewModel = FeedViewModel(testHttpClient { request ->
            assertEquals("/api/articles/feed", request.url.encodedPath)
            assertEquals("20", request.url.parameters["limit"])
            assertEquals("0", request.url.parameters["offset"])
            respondJson(MultipleArticlesResponse(articles, articles.size))
        })

        viewModel.loadFeed()

        assertEquals(FeedUiState.Success(articles), viewModel.awaitResult())
    }

    @Test
    fun showsServerError() = runTest {
        val viewModel = FeedViewModel(testHttpClient { respondError(HttpStatusCode.Unauthorized, "missing authorization credentials") })

        viewModel.loadFeed()

        assertEquals(FeedUiState.Error("missing authorization credentials"), viewModel.awaitResult())
    }

    @Test
    fun showsNetworkError() = runTest {
        val viewModel = FeedViewModel(testHttpClient { throw NetworkException() })

        viewModel.loadFeed()

        assertIs<FeedUiState.Error>(viewModel.awaitResult())
    }
}
