package org.jetbrains

import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockRequestHandleScope
import io.ktor.client.engine.mock.respond
import io.ktor.client.request.HttpRequestData
import io.ktor.client.request.HttpResponseData
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.OutgoingContent
import io.ktor.http.content.TextContent
import io.ktor.http.headersOf
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.serialization.json.Json
import org.jetbrains.auth.FakeSecureTokenStorage
import org.jetbrains.auth.SecureTokenStorage
import org.jetbrains.realworld.error.GenericErrorModel
import kotlin.test.AfterTest
import kotlin.test.BeforeTest

val testJson = Json {
    ignoreUnknownKeys = true
    isLenient = true
}

/**
 * Builds the real [AppGraph] on top of a [MockEngine], so tests run against the client configuration the app
 * uses: base URL, `Authorization: Token …` header taken from its auth repository, JSON and Resources.
 */
fun testGraph(
    tokenStorage: SecureTokenStorage = FakeSecureTokenStorage(),
    handler: suspend MockRequestHandleScope.(HttpRequestData) -> HttpResponseData,
): AppGraph = AppGraph(tokenStorage, engine = MockEngine(handler))

/** The [HttpClient] of a [testGraph], for tests that do not care about the session. */
fun testHttpClient(
    handler: suspend MockRequestHandleScope.(HttpRequestData) -> HttpResponseData,
): HttpClient = testGraph(handler = handler).client

inline fun <reified T> MockRequestHandleScope.respondJson(
    body: T,
    status: HttpStatusCode = HttpStatusCode.OK,
): HttpResponseData = respond(
    content = testJson.encodeToString(body),
    status = status,
    headers = headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString()),
)

fun MockRequestHandleScope.respondError(
    status: HttpStatusCode,
    vararg messages: String,
): HttpResponseData = respondJson(GenericErrorModel(messages.toList()), status)

/** Reads the JSON body that the client sent. */
fun HttpRequestData.bodyText(): String = when (val content = body) {
    is TextContent -> content.text
    is OutgoingContent.ByteArrayContent -> content.bytes().decodeToString()
    else -> error("Unexpected request body type: ${content::class}")
}

/** Simulates a backend that cannot be reached. */
class NetworkException(message: String = "Connection refused") : Exception(message)

/**
 * `viewModelScope` runs on `Dispatchers.Main`, which is not available in unit tests.
 * Extend this class to replace it with a test dispatcher.
 */
@OptIn(ExperimentalCoroutinesApi::class)
abstract class MainDispatcherTest {
    @BeforeTest
    fun setMainDispatcher() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
    }

    @AfterTest
    fun resetMainDispatcher() {
        Dispatchers.resetMain()
    }
}
