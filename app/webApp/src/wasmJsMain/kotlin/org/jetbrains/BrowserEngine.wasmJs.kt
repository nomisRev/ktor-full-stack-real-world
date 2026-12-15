package org.jetbrains

import io.ktor.client.engine.HttpClientEngine
import io.ktor.client.engine.js.Js

internal actual fun browserEngine(): HttpClientEngine =
    Js.create { configureRequest { credentials = "include".toJsString() } }
