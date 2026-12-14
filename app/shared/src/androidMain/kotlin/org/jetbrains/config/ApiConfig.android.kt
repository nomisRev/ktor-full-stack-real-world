package org.jetbrains.config

/** The Android emulator reaches the host machine's loopback interface through 10.0.2.2. */
internal actual val PLATFORM_DEFAULT_API_BASE_URL: String = "http://10.0.2.2:8080"

/** Android apps have no environment to read; use the build-time override instead. */
internal actual fun platformApiBaseUrlOverride(): String? = null
