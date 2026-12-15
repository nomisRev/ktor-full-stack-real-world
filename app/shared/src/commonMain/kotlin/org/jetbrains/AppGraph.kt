package org.jetbrains

import io.ktor.client.HttpClient
import io.ktor.client.HttpClientConfig
import io.ktor.client.engine.HttpClientEngine
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.plugins.defaultRequest
import io.ktor.client.plugins.resources.Resources
import io.ktor.serialization.kotlinx.json.json
import kotlinx.serialization.json.Json
import org.jetbrains.auth.AuthRepository
import org.jetbrains.auth.SecureTokenStorage
import org.jetbrains.auth.TokenAuthRepository
import org.jetbrains.config.BuildConfig

/**
 * The app-scoped dependencies. Each platform entry point creates one, passes it to [App] and closes it when
 * the app goes away. View models are created per navigation destination from what this holds.
 *
 * @param authRepository the session of the app, see [AuthRepository].
 * @param baseUrl scheme, host and port of the backend; the default is set at build time, see the README.
 * @param engine the HTTP engine; `null` picks the default of the platform. Tests pass a `MockEngine`.
 */
class AppGraph(
    val authRepository: AuthRepository,
    baseUrl: String = BuildConfig.API_BASE_URL,
    engine: HttpClientEngine? = null,
) : AutoCloseable {
    /** A graph whose session is a token kept in [tokenStorage]. */
    constructor(
        tokenStorage: SecureTokenStorage,
        baseUrl: String = BuildConfig.API_BASE_URL,
        engine: HttpClientEngine? = null,
    ) : this(TokenAuthRepository(tokenStorage), baseUrl, engine)

    val client: HttpClient = run {
        val config: HttpClientConfig<*>.() -> Unit = {
            defaultRequest {
                url(baseUrl)
                authRepository.authenticate(headers)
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

    /** Restores the session at start-up. Never throws on failure. */
    suspend fun restoreSession() {
        authRepository.restoreSession(client)
    }

    /** Signs the user out. Throws when the session could not be ended; the user is then still signed in. */
    suspend fun signOut() {
        authRepository.signOut(client)
    }

    override fun close() {
        client.close()
    }
}
