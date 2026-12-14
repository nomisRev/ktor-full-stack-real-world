package org.jetbrains

import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.window.ComposeViewport
import io.ktor.client.engine.js.Js

@OptIn(ExperimentalComposeUiApi::class)
fun main() {
    // No token storage: the backend keeps the session in an HttpOnly cookie, which scripts cannot read.
    // The browser only sends that cookie to the backend, another origin, when asked to include credentials.
    val graph = AppGraph(
        tokenStorage = null,
        engine = Js.create { configureRequest { credentials = "include".toJsString() } },
    )
    ComposeViewport {
        App(graph)
    }
}
