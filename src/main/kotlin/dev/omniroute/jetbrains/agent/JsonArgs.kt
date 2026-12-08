package dev.omniroute.jetbrains.agent

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonPrimitive

fun JsonObject.requiredString(name: String): String =
    this[name]?.jsonPrimitive?.content?.takeIf { it.isNotBlank() }
        ?: throw IllegalArgumentException("Missing required string argument: $name")

fun JsonObject.optionalString(name: String): String? =
    this[name]?.jsonPrimitive?.content?.takeIf { it.isNotBlank() }

fun JsonObject.optionalInt(name: String): Int? = this[name]?.jsonPrimitive?.intOrNull

fun JsonObject.optionalBoolean(name: String): Boolean? = this[name]?.jsonPrimitive?.booleanOrNull
