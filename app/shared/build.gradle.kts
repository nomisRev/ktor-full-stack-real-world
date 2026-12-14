@file:OptIn(org.jetbrains.kotlin.gradle.plugin.mpp.KotlinNativeCacheApi::class)

import org.jetbrains.kotlin.gradle.ExperimentalWasmDsl
import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import org.jetbrains.kotlin.gradle.plugin.mpp.DisableCacheInKotlinVersion
import java.net.URI

plugins {
    id(libs.plugins.kotlin.multiplatform.get().pluginId)
    id(libs.plugins.kotlin.serialization.get().pluginId)
    id(libs.plugins.android.multiplatform.library.get().pluginId)
    alias(libs.plugins.compose.multiplatform)
    alias(libs.plugins.compose.compiler)
    alias(libs.plugins.buildconfig)
}

kotlin {
    listOf(
        iosArm64(),
        iosSimulatorArm64(),
    ).forEach { iosTarget ->
        iosTarget.binaries.framework {
            baseName = "Shared"
            isStatic = true
            disableNativeCache(
                version = DisableCacheInKotlinVersion.`2_4_0`,
                reason = "Work around Kotlin/Native cache generation failure for navigation-common 2.9.0-alpha15.",
                issueUrl = URI("https://kotl.in/disable-native-cache"),
            )
        }
    }

    jvm()

    js {
        browser()
        // Required by the Compose 1.12 `checkComposeUiTestConfigurationFor*` checks (CMP-4906).
        binaries.executable()
    }

    @OptIn(ExperimentalWasmDsl::class)
    wasmJs {
        browser()
        binaries.executable()
    }

    android {
        namespace = "org.jetbrains.shared"
        compileSdk = libs.versions.android.compileSdk.get().toInt()
        minSdk = libs.versions.android.minSdk.get().toInt()

        compilerOptions {
            jvmTarget = JvmTarget.JVM_11
        }
        androidResources {
            enable = true
        }
    }

    sourceSets {
        androidMain.dependencies {
            implementation(libs.ui.tooling.preview)
            implementation(libs.androidx.datastore.preferences)
            implementation(ktorLibs.client.android)
        }
        commonMain.dependencies {
            implementation(projects.conduitApi)

            implementation(libs.runtime)
            implementation(libs.foundation)
            implementation(libs.material)
            implementation(libs.material.icons.extended)
            implementation(libs.ui)
            implementation(libs.components.resources)
            implementation(libs.ui.tooling.preview)
            implementation(libs.androidx.lifecycle.viewmodel.compose)
            implementation(libs.androidx.lifecycle.runtime.compose)
            implementation(libs.kotlinx.datetime)
            implementation(libs.navigation.compose)
            implementation(ktorLibs.client.core)
            implementation(ktorLibs.client.resources)
            implementation(ktorLibs.client.contentNegotiation)
            implementation(ktorLibs.serialization.kotlinx.json)
        }
        commonTest.dependencies {
            implementation(libs.kotlin.test)
            implementation(libs.kotlinx.coroutines.test)
            implementation(ktorLibs.client.mock)
        }
        jvmMain.dependencies {
            implementation(ktorLibs.client.cio)
        }
        iosMain.dependencies {
            implementation(ktorLibs.client.darwin)
        }
        jsMain.dependencies {
            implementation(ktorLibs.client.js)
        }
        wasmJsMain.dependencies {
            implementation(ktorLibs.client.js)
        }
    }
}

dependencies {
    androidRuntimeClasspath(libs.ui.tooling)
}

// The API base URL: a default per platform for local development, replaced on every platform by
// `-Prealworld.apiBaseUrl=https://api.example.com` or the `REALWORLD_API_BASE_URL` environment variable.
buildConfig {
    packageName("org.jetbrains.config")
    useKotlinOutput()

    val override = providers.gradleProperty("realworld.apiBaseUrl")
        .orElse(providers.environmentVariable("REALWORLD_API_BASE_URL"))
        .map(String::trim)
        .orNull
        ?.takeIf(String::isNotEmpty)
    buildConfigField("API_BASE_URL", expect(override ?: "http://localhost:8080"))
    sourceSets.named("androidMain") {
        // The host machine as seen from the Android emulator.
        buildConfigField("API_BASE_URL", override ?: "http://10.0.2.2:8080")
    }
}
