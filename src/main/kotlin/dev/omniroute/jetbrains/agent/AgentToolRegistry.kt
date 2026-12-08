package dev.omniroute.jetbrains.agent

import dev.omniroute.jetbrains.api.FunctionCall
import dev.omniroute.jetbrains.api.FunctionDefinition
import dev.omniroute.jetbrains.api.ToolCall
import dev.omniroute.jetbrains.api.ToolDefinition
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject

class AgentToolRegistry(
    tools: List<AgentTool>,
    private val json: Json = Json { ignoreUnknownKeys = true },
) {
    private val toolsByName = tools.associateBy { it.name }

    fun definitions(): List<ToolDefinition> = toolsByName.values.map { tool ->
        ToolDefinition(
            function = FunctionDefinition(
                name = tool.name,
                description = tool.description,
                parameters = tool.parameters,
            ),
        )
    }

    suspend fun execute(call: ToolCall, context: AgentContext): ToolResult {
        val tool = toolsByName[call.function.name]
            ?: return ToolResult.failure("Unknown tool: ${call.function.name}")
        val arguments = try {
            json.parseToJsonElement(call.function.arguments.ifBlank { "{}" }) as JsonObject
        } catch (error: Exception) {
            return ToolResult.failure("Invalid JSON arguments for ${call.function.name}: ${error.message}")
        }
        return try {
            tool.execute(arguments, context)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Throwable) {
            ToolResult.failure("${call.function.name} failed: ${error.message ?: error.javaClass.simpleName}")
        }
    }
}
