package org.jetbrains

import androidx.compose.ui.window.ComposeUIViewController
import org.jetbrains.auth.KeychainSecureTokenStorage
import platform.UIKit.UIViewController

fun MainViewController(): UIViewController {
    // Lives as long as the process: iOS gives the app no reliable moment to close it.
    val graph = AppGraph(KeychainSecureTokenStorage())
    return ComposeUIViewController { App(graph) }
}