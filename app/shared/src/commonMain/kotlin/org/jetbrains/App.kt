package org.jetbrains

import androidx.compose.material.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import org.jetbrains.nav.RealWorldNavHost

/**
 * The app. [graph] is created, and closed, by the platform entry point.
 *
 * @param startupWarning shown once in a snackbar, for a problem the platform found while it built the [graph].
 */
@Composable
fun App(graph: AppGraph, startupWarning: String? = null) {
    MaterialTheme {
        LaunchedEffect(graph) {
            graph.restoreSession()
        }

        RealWorldNavHost(graph, startupWarning)
    }
}
