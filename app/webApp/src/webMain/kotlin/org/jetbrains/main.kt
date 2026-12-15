package org.jetbrains

import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.window.ComposeViewport
import io.ktor.client.engine.HttpClientEngine
import org.jetbrains.auth.CookieAuthRepository

/**
 * An engine that sends the session cookie to the backend. The backend is another origin, and the browser
 * only sends cookies there when asked to include credentials.
 */
internal expect fun browserEngine(): HttpClientEngine

@OptIn(ExperimentalComposeUiApi::class)
fun main() {
    // No token: the backend keeps the session in an HttpOnly cookie, which scripts cannot read.
    val graph = AppGraph(::CookieAuthRepository, engine = browserEngine())
    ComposeViewport {
        App(graph)
    }
}
