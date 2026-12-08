package dev.omniroute.jetbrains.agent.tools

import dev.omniroute.jetbrains.agent.AgentContext
import dev.omniroute.jetbrains.agent.AgentTool
import dev.omniroute.jetbrains.agent.ToolResult
import dev.omniroute.jetbrains.agent.objectSchema
import dev.omniroute.jetbrains.agent.requiredString
import dev.omniroute.jetbrains.agent.stringSchema
import kotlinx.serialization.json.JsonObject
import java.nio.file.Files

class DeleteFileTool : AgentTool {
    override val name = "delete_file"
    override val description = "Delete a file inside the current project. Directories are not deleted by this tool."
    override val parameters: JsonObject = objectSchema(
        properties = mapOf(
            "path" to stringSchema("File path relative to the project root."),
        ),
        required = listOf("path"),
    )

    override suspend fun execute(arguments: JsonObject, context: AgentContext): ToolResult {
        val relativePath = arguments.requiredString("path")
        val path = context.pathGuard.resolve(relativePath)
        if (!Files.exists(path)) return ToolResult.failure("File does not exist: $relativePath")
        if (Files.isDirectory(path)) return ToolResult.failure("Refusing to delete a directory: $relativePath")

        val deleted = context.fileMutations.delete(path)
        if (!deleted) return ToolResult.failure("File could not be deleted: $relativePath")
        val journalPath = context.pathGuard.relativize(path)
        context.journal.record("deleted", journalPath)
        return ToolResult.success("Deleted $journalPath.")
    }
}
