package dev.omniroute.jetbrains.agent.tools

import dev.omniroute.jetbrains.agent.AgentContext
import dev.omniroute.jetbrains.agent.AgentTool
import dev.omniroute.jetbrains.agent.ToolResult
import dev.omniroute.jetbrains.agent.objectSchema
import dev.omniroute.jetbrains.agent.requiredString
import dev.omniroute.jetbrains.agent.stringSchema
import kotlinx.serialization.json.JsonObject
import java.nio.file.Files

class WriteFileTool : AgentTool {
    override val name = "write_file"
    override val description = "Create or replace a UTF-8 text file inside the current project."
    override val parameters: JsonObject = objectSchema(
        properties = mapOf(
            "path" to stringSchema("File path relative to the project root."),
            "content" to stringSchema("Complete file content to write."),
        ),
        required = listOf("path", "content"),
    )

    override suspend fun execute(arguments: JsonObject, context: AgentContext): ToolResult {
        val relativePath = arguments.requiredString("path")
        val path = context.pathGuard.resolve(relativePath)
        if (Files.isDirectory(path)) return ToolResult.failure("Cannot write to a directory: $relativePath")
        val content = arguments.requiredString("content")
        if (content.toByteArray(Charsets.UTF_8).size > 5_000_000) return ToolResult.failure("Refusing to write file larger than 5 MB: $relativePath")

        val existed = Files.exists(path)
        context.fileMutations.writeText(path, content)
        val journalPath = context.pathGuard.relativize(path)
        context.journal.record(if (existed) "modified" else "created", journalPath)
        return ToolResult.success("Wrote $journalPath (${content.length} characters).")
    }
}
