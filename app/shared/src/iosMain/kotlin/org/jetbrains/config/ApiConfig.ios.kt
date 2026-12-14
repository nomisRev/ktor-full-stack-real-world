package org.jetbrains.config

import platform.Foundation.NSProcessInfo

/** The iOS simulator shares the host machine's network, so localhost reaches the backend. */
internal actual val PLATFORM_DEFAULT_API_BASE_URL: String = "http://localhost:8080"

/** Reads `REALWORLD_API_BASE_URL` from the process environment, e.g. set in the Xcode scheme. */
internal actual fun platformApiBaseUrlOverride(): String? =
    (NSProcessInfo.processInfo.environment[ApiConfig.ENV_NAME] as? String)?.takeIf { it.isNotBlank() }
