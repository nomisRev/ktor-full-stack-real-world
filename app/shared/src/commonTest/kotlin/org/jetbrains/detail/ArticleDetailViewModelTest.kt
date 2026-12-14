package org.jetbrains.detail

import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.jetbrains.MainDispatcherTest
import org.jetbrains.NetworkException
import org.jetbrains.realworld.article.SingleArticleResponse
import org.jetbrains.respondError
import org.jetbrains.respondJson
import org.jetbrains.testArticle
import org.jetbrains.testHttpClient
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs

class ArticleDetailViewModelTest : MainDispatcherTest() {
    private suspend fun ArticleDetailViewModel.awaitResult() = uiState.first { it !is ArticleDetailUiState.Loading }

    @Test
    fun loadsArticleBySlug() = runTest {
        val article = testArticle("my-slug")
        val viewModel = ArticleDetailViewModel(testHttpClient { request ->
            assertEquals("/api/articles/my-slug", request.url.encodedPath)
            respondJson(SingleArticleResponse(article))
        })

        viewModel.loadArticle("my-slug")

        assertEquals(ArticleDetailUiState.Success(article), viewModel.awaitResult())
    }

    @Test
    fun showsErrorWhenArticleIsMissing() = runTest {
        val viewModel = ArticleDetailViewModel(testHttpClient { respondError(HttpStatusCode.NotFound, "article not found") })

        viewModel.loadArticle("missing")

        assertIs<ArticleDetailUiState.Error>(viewModel.awaitResult())
    }

    @Test
    fun showsNetworkError() = runTest {
        val viewModel = ArticleDetailViewModel(testHttpClient { throw NetworkException() })

        viewModel.loadArticle("my-slug")

        assertIs<ArticleDetailUiState.Error>(viewModel.awaitResult())
    }
}
