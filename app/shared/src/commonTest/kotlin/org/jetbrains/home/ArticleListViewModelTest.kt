package org.jetbrains.home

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

class ArticleListViewModelTest : MainDispatcherTest() {
    private suspend fun ArticleListViewModel.awaitResult() = uiState.first { it !is ArticleListUiState.Loading }

    @Test
    fun loadsArticles() = runTest {
        val articles = listOf(testArticleWithoutBody("a"), testArticleWithoutBody("b"))
        val viewModel = ArticleListViewModel(testHttpClient { request ->
            assertEquals("/api/articles", request.url.encodedPath)
            assertEquals("20", request.url.parameters["limit"])
            assertEquals("0", request.url.parameters["offset"])
            respondJson(MultipleArticlesResponse(articles, articles.size))
        })

        viewModel.loadArticles()

        assertEquals(ArticleListUiState.Success(articles), viewModel.awaitResult())
    }

    @Test
    fun showsServerError() = runTest {
        val viewModel = ArticleListViewModel(testHttpClient { respondError(HttpStatusCode.InternalServerError, "boom") })

        viewModel.loadArticles()

        assertEquals(ArticleListUiState.Error("boom"), viewModel.awaitResult())
    }

    @Test
    fun showsNetworkError() = runTest {
        val viewModel = ArticleListViewModel(testHttpClient { throw NetworkException() })

        viewModel.loadArticles()

        assertIs<ArticleListUiState.Error>(viewModel.awaitResult())
    }
}
