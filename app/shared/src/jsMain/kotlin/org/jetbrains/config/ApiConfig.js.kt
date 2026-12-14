package org.jetbrains.config

/** The browser runs on the same machine as the backend during local development. */
internal actual val PLATFORM_DEFAULT_API_BASE_URL: String = "http://localhost:8080"

/** A browser bundle is configured at build time; there is no runtime override. */
internal actual fun platformApiBaseUrlOverride(): String? = null
