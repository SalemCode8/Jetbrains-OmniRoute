package dev.omniroute.jetbrains.agent.tools

import dev.omniroute.jetbrains.agent.AgentContext
import dev.omniroute.jetbrains.agent.AgentTool
import dev.omniroute.jetbrains.agent.ToolResult
import dev.omniroute.jetbrains.agent.booleanSchema
import dev.omniroute.jetbrains.agent.objectSchema
import dev.omniroute.jetbrains.agent.optionalBoolean
import dev.omniroute.jetbrains.agent.requiredString
import dev.omniroute.jetbrains.agent.stringSchema
import dev.omniroute.jetbrains.util.FileSniffer
import kotlinx.serialization.json.JsonObject
import java.nio.charset.StandardCharsets
import java.nio.file.Files

class EditFileTool : AgentTool {
    override val name = "edit_file"
    override val description = "Replace exact text in a project file. By default oldText must occur exactly once."
    override val parameters: JsonObject = objectSchema(
        properties = mapOf(
            "path" to stringSchema("File path relative to the project root."),
            "oldText" to stringSchema("Exact text to replace."),
            "newText" to stringSchema("Replacement text."),
            "replaceAll" to booleanSchema("Replace every occurrence instead of requiring one occurrence. Defaults to false."),
        ),
        required = listOf("path", "oldText", "newText"),
    )

    override suspend fun execute(arguments: JsonObject, context: AgentContext): ToolResult {
        val relativePath = arguments.requiredString("path")
        val path = context.pathGuard.resolve(relativePath)
        if (!Files.isRegularFile(path)) return ToolResult.failure("File does not exist: $relativePath")
        if (Files.size(path) > 2_000_000) return ToolResult.failure("Refusing to edit file larger than 2 MB: $relativePath")
        if (FileSniffer.isProbablyBinary(path)) return ToolResult.failure("Refusing to edit binary file: $relativePath")

        val oldText = arguments.requiredString("oldText")
        val newText = arguments.requiredString("newText")
        val replaceAll = arguments.optionalBoolean("replaceAll") ?: false
        val original = Files.readString(path, StandardCharsets.UTF_8)
        val occurrences = countOccurrences(original, oldText)
        if (occurrences == 0) return ToolResult.failure("oldText was not found in $relativePath")
        if (!replaceAll && occurrences != 1) return ToolResult.failure("oldText occurs $occurrences times in $relativePath; set replaceAll=true or provide more context")

        val updated = if (replaceAll) original.replace(oldText, newText) else original.replaceFirst(oldText, newText)
        context.fileMutations.writeText(path, updated)
        val journalPath = context.pathGuard.relativize(path)
        context.journal.record("modified", journalPath)
        return ToolResult.success("Edited $journalPath ($occurrences replacement${if (occurrences == 1) "" else "s"}).")
    }

    private fun countOccurrences(text: String, needle: String): Int {
        var count = 0
        var index = 0
        while (index <= text.length) {
            val found = text.indexOf(needle, index)
            if (found < 0) break
            count++
            index = found + needle.length
        }
        return count
    }
}
