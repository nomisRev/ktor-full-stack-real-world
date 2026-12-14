package org.jetbrains

import io.ktor.client.HttpClient
import io.ktor.client.HttpClientConfig
import io.ktor.client.engine.HttpClientEngine
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.plugins.defaultRequest
import io.ktor.client.plugins.resources.Resources
import io.ktor.client.plugins.resources.get
import io.ktor.client.plugins.resources.post
import io.ktor.client.request.header
import io.ktor.http.HttpHeaders
import io.ktor.http.isSuccess
import io.ktor.serialization.kotlinx.json.json
import kotlinx.serialization.json.Json
import org.jetbrains.auth.AuthRepository
import org.jetbrains.auth.SecureTokenStorage
import org.jetbrains.config.BuildConfig
import org.jetbrains.realworld.user.SESSION_COOKIE_HEADER
import org.jetbrains.realworld.user.UserResource
import org.jetbrains.realworld.user.UsersResource

/**
 * The app-scoped dependencies. Each platform entry point creates one, passes it to [App] and closes it when
 * the app goes away. View models are created per navigation destination from what this holds.
 *
 * @param tokenStorage where the token is kept; `null` in a browser, which keeps the session in an `HttpOnly`
 * cookie instead. The [engine] must then send cookies to the backend.
 * @param baseUrl scheme, host and port of the backend; the default is set at build time, see the README.
 * @param engine the HTTP engine; `null` picks the default of the platform. Tests pass a `MockEngine`.
 */
class AppGraph(
    tokenStorage: SecureTokenStorage?,
    baseUrl: String = BuildConfig.API_BASE_URL,
    engine: HttpClientEngine? = null,
) : AutoCloseable {
    val authRepository = AuthRepository(tokenStorage)

    val client: HttpClient = run {
        val config: HttpClientConfig<*>.() -> Unit = {
            defaultRequest {
                url(baseUrl)
                authRepository.currentToken?.let { header(HttpHeaders.Authorization, "Token $it") }
                if (authRepository.usesSessionCookie) header(SESSION_COOKIE_HEADER, "1")
            }
            install(ContentNegotiation) {
                json(Json {
                    ignoreUnknownKeys = true
                    isLenient = true
                })
            }
            install(Resources)
        }
        if (engine == null) HttpClient(config) else HttpClient(engine, config)
    }

    /** Loads the persisted token and asks the backend whether it is still valid. Never throws on failure. */
    suspend fun restoreSession() {
        authRepository.restoreSession { client.get(UserResource()).status }
    }

    /**
     * Signs the user out. A cookie session is ended by the backend first; if that fails this throws and the
     * user stays signed in, because the cookie would sign them in again at the next start.
     */
    suspend fun signOut() {
        if (authRepository.usesSessionCookie) {
            val response = client.post(UsersResource.Logout(UsersResource()))
            check(response.status.isSuccess()) { "Signing out failed: ${response.status}" }
        }
        authRepository.clearToken()
    }

    override fun close() {
        client.close()
    }
}
