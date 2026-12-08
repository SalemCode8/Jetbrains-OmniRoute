package dev.omniroute.jetbrains.agent.tools

import dev.omniroute.jetbrains.agent.AgentContext
import dev.omniroute.jetbrains.agent.AgentTool
import dev.omniroute.jetbrains.agent.ToolResult
import dev.omniroute.jetbrains.agent.booleanSchema
import dev.omniroute.jetbrains.agent.intSchema
import dev.omniroute.jetbrains.agent.limitChars
import dev.omniroute.jetbrains.agent.objectSchema
import dev.omniroute.jetbrains.agent.optionalBoolean
import dev.omniroute.jetbrains.agent.optionalInt
import dev.omniroute.jetbrains.agent.optionalString
import dev.omniroute.jetbrains.agent.requiredString
import dev.omniroute.jetbrains.agent.stringSchema
import dev.omniroute.jetbrains.util.FileSniffer
import dev.omniroute.jetbrains.util.IgnoredPaths
import kotlinx.serialization.json.JsonObject
import java.nio.charset.StandardCharsets
import java.nio.file.FileSystems
import java.nio.file.Files
import java.nio.file.Path

class SearchTextTool : AgentTool {
    override val name = "search_text"
    override val description = "Search for literal text in project files. Skips binary files, VCS metadata, dependencies, and build outputs."
    override val parameters: JsonObject = objectSchema(
        properties = mapOf(
            "query" to stringSchema("Literal text to search for."),
            "path" to stringSchema("File or directory relative to the project root. Defaults to the project root."),
            "glob" to stringSchema("Optional glob filter, for example **/*.kt."),
            "caseSensitive" to booleanSchema("Whether matching is case-sensitive. Defaults to false."),
            "maxResults" to intSchema("Maximum matches to return. Defaults to 100."),
        ),
        required = listOf("query"),
    )

    override suspend fun execute(arguments: JsonObject, context: AgentContext): ToolResult {
        val query = arguments.requiredString("query")
        val path = context.pathGuard.resolve(arguments.optionalString("path") ?: ".")
        if (!Files.exists(path)) return ToolResult.failure("Path does not exist: ${arguments.optionalString("path") ?: "."}")
        val matcher = arguments.optionalString("glob")?.let { FileSystems.getDefault().getPathMatcher("glob:$it") }
        val caseSensitive = arguments.optionalBoolean("caseSensitive") ?: false
        val maxResults = (arguments.optionalInt("maxResults") ?: 100).coerceIn(1, 1_000)
        val needle = if (caseSensitive) query else query.lowercase()
        val matches = mutableListOf<String>()

        if (Files.isRegularFile(path)) {
            searchFile(path, context, needle, caseSensitive, matcher, matches, maxResults)
        } else {
            searchDirectory(path, context, needle, caseSensitive, matcher, matches, maxResults)
        }

        if (matches.isEmpty()) return ToolResult.success("No matches found.")
        val body = matches.joinToString("\n")
        return ToolResult.success((body + if (matches.size >= maxResults) "\n… [result limit reached]" else "").limitChars(context.config.outputLimitChars))
    }

    private fun searchDirectory(directory: Path, context: AgentContext, needle: String, caseSensitive: Boolean, matcher: java.nio.file.PathMatcher?, matches: MutableList<String>, maxResults: Int) {
        if (matches.size >= maxResults) return
        Files.newDirectoryStream(directory).use { stream ->
            for (entry in stream) {
                if (matches.size >= maxResults) return
                val name = entry.fileName.toString()
                if (IgnoredPaths.isIgnored(name)) continue
                if (Files.isDirectory(entry)) {
                    searchDirectory(entry, context, needle, caseSensitive, matcher, matches, maxResults)
                } else {
                    searchFile(entry, context, needle, caseSensitive, matcher, matches, maxResults)
                }
            }
        }
    }

    private fun searchFile(path: Path, context: AgentContext, needle: String, caseSensitive: Boolean, matcher: java.nio.file.PathMatcher?, matches: MutableList<String>, maxResults: Int) {
        if (matches.size >= maxResults) return
        val relative = context.pathGuard.relativize(path)
        if (matcher != null && !matcher.matches(Path.of(relative))) return
        if (Files.size(path) > 2_000_000 || FileSniffer.isProbablyBinary(path)) return

        val lines = try {
            Files.readAllLines(path, StandardCharsets.UTF_8)
        } catch (_: Exception) {
            return
        }
        for ((index, line) in lines.withIndex()) {
            val haystack = if (caseSensitive) line else line.lowercase()
            if (haystack.contains(needle)) {
                matches += "$relative:${index + 1}: ${line.trim().take(300)}"
                if (matches.size >= maxResults) return
            }
        }
    }
}
