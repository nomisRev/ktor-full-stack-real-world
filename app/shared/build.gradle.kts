@file:OptIn(org.jetbrains.kotlin.gradle.plugin.mpp.KotlinNativeCacheApi::class)

import org.jetbrains.kotlin.gradle.ExperimentalWasmDsl
import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import org.jetbrains.kotlin.gradle.targets.native.tasks.KotlinNativeSimulatorTest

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
        }
        // The Keychain refuses a process without an application identifier, which a test binary lacks.
        iosTarget.binaries.getTest("DEBUG").linkerOpts(
            "-sectcreate", "__TEXT", "__entitlements",
            layout.projectDirectory.file("src/iosTest/keychain-test.entitlements").asFile.absolutePath,
        )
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
        compileSdk {
            version = release(libs.versions.android.compileSdk.get().toInt()) {
                minorApiLevel = libs.versions.android.compileSdkMinor.get().toInt()
            }
        }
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
            implementation(libs.java.keyring)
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

// The Keychain is not available to a standalone test process, so run the iOS tests on a booted simulator.
tasks.withType<KotlinNativeSimulatorTest>().configureEach {
    standalone.set(false)
    doFirst {
        // Boots the device if needed, and waits until it is ready.
        val exitCode = ProcessBuilder("xcrun", "simctl", "bootstatus", device.get(), "-b").inheritIO().start().waitFor()
        check(exitCode == 0) { "Unable to boot the iOS simulator '${device.get()}'" }
    }
}
