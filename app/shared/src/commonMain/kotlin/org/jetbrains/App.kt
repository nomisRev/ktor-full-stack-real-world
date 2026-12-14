package org.jetbrains

import androidx.compose.material.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import org.jetbrains.nav.RealWorldNavHost

/** The app. [graph] is created, and closed, by the platform entry point. */
@Composable
fun App(graph: AppGraph) {
    MaterialTheme {
        LaunchedEffect(graph) {
            graph.restoreSession()
        }

        RealWorldNavHost(graph)
    }
}
