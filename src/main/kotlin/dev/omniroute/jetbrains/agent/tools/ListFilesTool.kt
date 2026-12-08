package dev.omniroute.jetbrains.agent.tools

import dev.omniroute.jetbrains.agent.AgentContext
import dev.omniroute.jetbrains.agent.AgentTool
import dev.omniroute.jetbrains.agent.ToolResult
import dev.omniroute.jetbrains.agent.intSchema
import dev.omniroute.jetbrains.agent.limitChars
import dev.omniroute.jetbrains.agent.objectSchema
import dev.omniroute.jetbrains.agent.optionalInt
import dev.omniroute.jetbrains.agent.optionalString
import dev.omniroute.jetbrains.agent.stringSchema
import dev.omniroute.jetbrains.util.IgnoredPaths
import kotlinx.serialization.json.JsonObject
import java.nio.file.FileSystems
import java.nio.file.Files
import java.nio.file.Path

class ListFilesTool : AgentTool {
    override val name = "list_files"
    override val description = "List files and directories inside the current project. Paths are relative to the project root."
    override val parameters: JsonObject = objectSchema(
        properties = mapOf(
            "path" to stringSchema("Directory or file path relative to the project root. Defaults to the project root."),
            "glob" to stringSchema("Optional glob filter, for example **/*.kt or src/**/*.xml."),
            "maxResults" to intSchema("Maximum number of entries to return. Defaults to 500."),
        ),
    )

    override suspend fun execute(arguments: JsonObject, context: AgentContext): ToolResult {
        val path = context.pathGuard.resolve(arguments.optionalString("path") ?: ".")
        if (!Files.exists(path)) return ToolResult.failure("Path does not exist: ${arguments.optionalString("path") ?: "."}")
        val matcher = arguments.optionalString("glob")?.let { FileSystems.getDefault().getPathMatcher("glob:$it") }
        val maxResults = (arguments.optionalInt("maxResults") ?: 500).coerceIn(1, 5_000)
        val results = mutableListOf<String>()

        if (Files.isRegularFile(path)) {
            val relative = context.pathGuard.relativize(path)
            if (matcher == null || matcher.matches(Path.of(relative))) results += relative
        } else {
            walk(path, context, matcher, results, maxResults)
        }

        if (results.isEmpty()) return ToolResult.success("No files found.")
        val truncated = results.size >= maxResults
        val body = results.sorted().joinToString("\n")
        return ToolResult.success((body + if (truncated) "\n… [result limit reached]" else "").limitChars(context.config.outputLimitChars))
    }

    private fun walk(directory: Path, context: AgentContext, matcher: java.nio.file.PathMatcher?, results: MutableList<String>, maxResults: Int) {
        if (results.size >= maxResults) return
        Files.newDirectoryStream(directory).use { stream ->
            for (entry in stream.sortedBy { it.fileName.toString() }) {
                if (results.size >= maxResults) return
                val name = entry.fileName.toString()
                if (IgnoredPaths.isIgnored(name)) continue
                val relative = context.pathGuard.relativize(entry)
                if (Files.isDirectory(entry)) {
                    if (matcher == null || matcher.matches(Path.of(relative))) results += "$relative/"
                    walk(entry, context, matcher, results, maxResults)
                } else if (matcher == null || matcher.matches(Path.of(relative))) {
                    results += relative
                }
            }
        }
    }
}
