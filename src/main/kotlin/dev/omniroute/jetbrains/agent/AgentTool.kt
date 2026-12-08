package dev.omniroute.jetbrains.agent

import kotlinx.serialization.json.JsonObject

interface AgentTool {
    val name: String
    val description: String
    val parameters: JsonObject

    suspend fun execute(arguments: JsonObject, context: AgentContext): ToolResult
}
