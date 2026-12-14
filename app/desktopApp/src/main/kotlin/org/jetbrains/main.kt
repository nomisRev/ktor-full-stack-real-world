package org.jetbrains

import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import org.jetbrains.auth.DesktopSecureTokenStorage

fun main() {
    val graph = AppGraph(DesktopSecureTokenStorage())
    application {
        Window(
            onCloseRequest = {
                graph.close()
                exitApplication()
            },
            title = "RealWorld",
        ) {
            App(graph)
        }
    }
}
