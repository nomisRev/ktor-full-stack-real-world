package org.jetbrains

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.tooling.preview.Preview
import org.jetbrains.auth.InMemoryTokenStorage

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)

        val graph = (application as RealWorldApplication).graph
        withLocalNetworkAccess {
            setContent {
                App(graph)
            }
        }
    }
}

@Preview
@Composable
fun AppAndroidPreview() {
    App(remember { AppGraph(InMemoryTokenStorage()) })
}
