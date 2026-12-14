package org.jetbrains

import android.app.Application
import org.jetbrains.auth.AndroidSecureTokenStorage

class RealWorldApplication : Application() {
    /** Lives as long as the process, so it survives configuration changes and is never closed. */
    val graph: AppGraph by lazy { AppGraph(AndroidSecureTokenStorage(this)) }
}
