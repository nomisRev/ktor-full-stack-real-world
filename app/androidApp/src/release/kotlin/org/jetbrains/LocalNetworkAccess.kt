package org.jetbrains

import androidx.activity.ComponentActivity

/** Release builds talk to a remote backend and need no local network access. */
internal fun ComponentActivity.withLocalNetworkAccess(block: () -> Unit) = block()
