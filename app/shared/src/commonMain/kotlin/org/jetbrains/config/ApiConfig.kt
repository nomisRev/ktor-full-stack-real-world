package org.jetbrains.config

/**
 * Configuration of the RealWorld API the client talks to.
 *
 * The base URL is resolved once, in this order:
 * 1. a runtime override of the platform ([platformApiBaseUrlOverride]), e.g. a JVM system property;
 * 2. a build-time override (`-Prealworld.apiBaseUrl=...` or `REALWORLD_API_BASE_URL` when building);
 * 3. the default of the platform for local development ([PLATFORM_DEFAULT_API_BASE_URL]).
 */
object ApiConfig {
    /** Name of the Gradle property, JVM system property and environment variable used for overrides. */
    const val PROPERTY_NAME: String = "realworld.apiBaseUrl"
    const val ENV_NAME: String = "REALWORLD_API_BASE_URL"

    val baseUrl: String by lazy {
        resolveApiBaseUrl(
            runtimeOverride = platformApiBaseUrlOverride(),
            buildOverride = BuildConfig.API_BASE_URL,
            platformDefault = PLATFORM_DEFAULT_API_BASE_URL,
        )
    }
}

/** Picks the first non-blank candidate, falling back to [platformDefault]. */
internal fun resolveApiBaseUrl(
    runtimeOverride: String?,
    buildOverride: String?,
    platformDefault: String,
): String =
    listOf(runtimeOverride, buildOverride)
        .firstOrNull { !it.isNullOrBlank() }
        ?.trim()
        ?: platformDefault

/** Base URL used for local development on this platform when nothing overrides it. */
internal expect val PLATFORM_DEFAULT_API_BASE_URL: String

/** Base URL set at runtime on this platform, or `null` when the platform has no runtime override. */
internal expect fun platformApiBaseUrlOverride(): String?
