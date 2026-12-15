package org.jetbrains

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material.SnackbarDuration
import androidx.compose.material.SnackbarHost
import androidx.compose.material.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import org.jetbrains.auth.DesktopSecureTokenStorage
import org.jetbrains.auth.InMemoryTokenStorage

fun main() {
    // Without a credential store the token is kept in memory only, never in a file.
    val keyring = DesktopSecureTokenStorage.createOrNull()
    val graph = AppGraph(keyring ?: InMemoryTokenStorage())

    application {
        Window(
            onCloseRequest = {
                graph.close()
                keyring?.close()
                exitApplication()
            },
            title = "RealWorld",
        ) {
            Box(Modifier.fillMaxSize()) {
                App(graph)
                if (keyring == null) {
                    MissingKeyringWarning(Modifier.align(Alignment.BottomCenter))
                }
            }
        }
    }
}

/** Shown once, on top of the app. */
@Composable
private fun MissingKeyringWarning(modifier: Modifier = Modifier) {
    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(Unit) {
        snackbarHostState.showSnackbar(
            "No system credential store was found. You will be signed out when the app closes.",
            duration = SnackbarDuration.Long,
        )
    }
    SnackbarHost(snackbarHostState, modifier)
}
