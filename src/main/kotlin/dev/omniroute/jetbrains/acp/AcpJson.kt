package dev.omniroute.jetbrains.acp

import kotlinx.serialization.json.Json

object AcpJson {
    val json: Json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        explicitNulls = false
    }
}
