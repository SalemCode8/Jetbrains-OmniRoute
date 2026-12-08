package dev.omniroute.jetbrains.agent.tools

import dev.omniroute.jetbrains.agent.AgentContext
import dev.omniroute.jetbrains.agent.AgentTool
import dev.omniroute.jetbrains.agent.ToolResult
import dev.omniroute.jetbrains.agent.intSchema
import dev.omniroute.jetbrains.agent.limitChars
import dev.omniroute.jetbrains.agent.objectSchema
import dev.omniroute.jetbrains.agent.optionalInt
import dev.omniroute.jetbrains.agent.requiredString
import dev.omniroute.jetbrains.agent.stringSchema
import dev.omniroute.jetbrains.util.FileSniffer
import kotlinx.serialization.json.JsonObject
import java.nio.charset.StandardCharsets
import java.nio.file.Files

class ReadFileTool : AgentTool {
    override val name = "read_file"
    override val description = "Read a UTF-8 text file inside the current project. Returns numbered lines."
    override val parameters: JsonObject = objectSchema(
        properties = mapOf(
            "path" to stringSchema("File path relative to the project root."),
            "startLine" to intSchema("First line to read, 1-based. Defaults to 1."),
            "endLine" to intSchema("Last line to read, inclusive. Defaults to 2000 lines after startLine."),
        ),
        required = listOf("path"),
    )

    override suspend fun execute(arguments: JsonObject, context: AgentContext): ToolResult {
        val path = context.pathGuard.resolve(arguments.requiredString("path"))
        if (!Files.isRegularFile(path)) return ToolResult.failure("File does not exist: ${arguments.requiredString("path")}")
        if (FileSniffer.isProbablyBinary(path)) return ToolResult.failure("Refusing to read binary file: ${arguments.requiredString("path")}")

        val startLine = (arguments.optionalInt("startLine") ?: 1).coerceAtLeast(1)
        val defaultEnd = startLine + 1_999
        val endLine = (arguments.optionalInt("endLine") ?: defaultEnd).coerceAtLeast(startLine)
        val output = StringBuilder()
        var lineNumber = 0
        var included = 0

        Files.newBufferedReader(path, StandardCharsets.UTF_8).use { reader ->
            while (true) {
                val line = reader.readLine() ?: break
                lineNumber++
                if (lineNumber < startLine) continue
                if (lineNumber > endLine) break
                output.append(lineNumber).append(": ").append(line).append('\n')
                included++
            }
        }

        if (included == 0) return ToolResult.success("No lines found in requested range. File has $lineNumber lines.")
        return ToolResult.success(output.toString().limitChars(context.config.outputLimitChars))
    }
}
