package dev.omniroute.jetbrains.acp

import dev.omniroute.jetbrains.agent.AgentContext
import dev.omniroute.jetbrains.agent.AgentTool
import dev.omniroute.jetbrains.agent.ToolResult
import dev.omniroute.jetbrains.agent.objectSchema
import kotlinx.serialization.json.JsonObject

class AcpProjectContextTool : AgentTool {
    override val name = "get_project_context"
    override val description = "Get the ACP session project root and working directory."
    override val parameters: JsonObject = objectSchema(emptyMap())

    override suspend fun execute(arguments: JsonObject, context: AgentContext): ToolResult = ToolResult.success(
        buildString {
            append("projectRoot: ").append(context.projectRoot).append('\n')
            append("cwd: ").append(context.projectRoot).append('\n')
        },
    )
}
