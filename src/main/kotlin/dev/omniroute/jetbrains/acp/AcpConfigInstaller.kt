package dev.omniroute.jetbrains.acp

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put
import java.nio.file.Files
import java.nio.file.Path
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

data class AcpAgentEntry(
    val command: String,
    val args: List<String>,
    val env: Map<String, String>,
)

class AcpConfigInstaller(
    private val json: Json = Json {
        ignoreUnknownKeys = true
        prettyPrint = true
    },
) {
    fun install(configFile: Path, entry: AcpAgentEntry, agentName: String = "OmniRoute"): Path? {
        Files.createDirectories(configFile.parent)
        val backup = if (Files.exists(configFile)) backup(configFile) else null
        val root = if (Files.exists(configFile)) {
            json.parseToJsonElement(Files.readString(configFile)).jsonObject.toMutableMap()
        } else {
            mutableMapOf()
        }

        val agentServers = (root["agent_servers"] as? JsonObject)?.toMutableMap() ?: mutableMapOf()
        agentServers[agentName] = buildJsonObject {
            put("command", entry.command)
            put("args", buildJsonArray { entry.args.forEach { add(JsonPrimitive(it)) } })
            put("env", buildJsonObject { entry.env.forEach { (name, value) -> put(name, value) } })
        }
        root["agent_servers"] = JsonObject(agentServers)

        Files.writeString(configFile, json.encodeToString(JsonObject.serializer(), JsonObject(root)))
        return backup
    }

    private fun backup(configFile: Path): Path {
        val timestamp = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss"))
        val backup = configFile.resolveSibling("${configFile.fileName}.bak-$timestamp")
        Files.copy(configFile, backup)
        return backup
    }
}
