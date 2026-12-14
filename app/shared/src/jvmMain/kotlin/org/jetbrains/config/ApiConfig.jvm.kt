package org.jetbrains.config

internal actual val PLATFORM_DEFAULT_API_BASE_URL: String = "http://localhost:8080"

/** `-Drealworld.apiBaseUrl=...` wins over the `REALWORLD_API_BASE_URL` environment variable. */
internal actual fun platformApiBaseUrlOverride(): String? =
    System.getProperty(ApiConfig.PROPERTY_NAME)?.takeIf { it.isNotBlank() }
        ?: System.getenv(ApiConfig.ENV_NAME)?.takeIf { it.isNotBlank() }
