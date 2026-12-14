package org.jetbrains

import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import org.jetbrains.auth.DesktopSecureTokenStorage
import org.jetbrains.auth.InMemoryTokenStorage

fun main() {
    // Without a credential store the token is kept in memory only, never in a file.
    val keyring = DesktopSecureTokenStorage.createOrNull()
    val graph = AppGraph(keyring ?: InMemoryTokenStorage())
    val startupWarning = if (keyring == null) {
        "No system credential store was found. You will be signed out when the app closes."
    } else {
        null
    }

    application {
        Window(
            onCloseRequest = {
                graph.close()
                keyring?.close()
                exitApplication()
            },
            title = "RealWorld",
        ) {
            App(graph, startupWarning)
        }
    }
}
