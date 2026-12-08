package dev.omniroute.jetbrains.agent.tools

import dev.omniroute.jetbrains.agent.AgentContext
import dev.omniroute.jetbrains.agent.AgentTool
import dev.omniroute.jetbrains.agent.ToolResult
import dev.omniroute.jetbrains.agent.intSchema
import dev.omniroute.jetbrains.agent.objectSchema
import dev.omniroute.jetbrains.agent.optionalInt
import dev.omniroute.jetbrains.agent.optionalString
import dev.omniroute.jetbrains.agent.requiredString
import dev.omniroute.jetbrains.agent.stringSchema
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.job
import kotlinx.serialization.json.JsonObject
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.nio.charset.StandardCharsets
import java.util.concurrent.TimeUnit

class RunCommandTool : AgentTool {
    override val name = "run_command"
    override val description = "Run a shell command from the current project root or a project subdirectory. The command runs with the IDE user's OS permissions."
    override val parameters: JsonObject = objectSchema(
        properties = mapOf(
            "command" to stringSchema("Shell command to run."),
            "cwd" to stringSchema("Working directory relative to the project root. Defaults to the project root."),
            "timeoutSeconds" to intSchema("Timeout in seconds. Defaults to the configured command timeout."),
        ),
        required = listOf("command"),
    )

    override suspend fun execute(arguments: JsonObject, context: AgentContext): ToolResult {
        if (!context.config.commandToolEnabled) return ToolResult.failure("The run_command tool is disabled in OmniRoute settings.")
        val command = arguments.requiredString("command")
        val workingDirectory = context.pathGuard.resolve(arguments.optionalString("cwd") ?: ".")
        val timeoutSeconds = (arguments.optionalInt("timeoutSeconds") ?: context.config.commandTimeoutSeconds).coerceIn(1, 3_600)
        val maxBytes = (context.config.outputLimitChars * 4).coerceAtLeast(8_192)

        val process = ProcessBuilder(shellCommand(command))
            .directory(workingDirectory.toFile())
            .redirectErrorStream(true)
            .start()
        val drainer = StreamDrainer(process.inputStream, maxBytes)
        drainer.start()
        val coroutineJob = currentCoroutineContext().job
        coroutineJob.invokeOnCompletion {
            if (process.isAlive) process.destroyForcibly()
        }

        val finished = try {
            process.waitFor(timeoutSeconds.toLong(), TimeUnit.SECONDS)
        } catch (error: InterruptedException) {
            Thread.currentThread().interrupt()
            process.destroyForcibly()
            throw CancellationException("Command interrupted")
        }
        if (!finished) {
            process.destroyForcibly()
            process.waitFor(5, TimeUnit.SECONDS)
        }
        drainer.join(5_000)

        val exitCode = if (process.isAlive) null else process.exitValue()
        val output = drainer.text()
        val status = buildString {
            append("command: ").append(command).append('\n')
            append("cwd: ").append(workingDirectory).append('\n')
            append("exitCode: ").append(exitCode?.toString() ?: "unknown").append('\n')
            if (!finished) append("timedOut: true after ").append(timeoutSeconds).append("s\n")
            if (drainer.truncated) append("outputTruncated: true\n")
            append("output:\n").append(output.ifBlank { "<empty>" })
        }
        return if (finished && exitCode == 0) ToolResult.success(status) else ToolResult.failure(status)
    }

    private fun shellCommand(command: String): List<String> {
        val os = System.getProperty("os.name").lowercase()
        return if (os.contains("windows")) listOf("cmd.exe", "/c", command) else listOf("/bin/sh", "-c", command)
    }

    private class StreamDrainer(
        private val input: InputStream,
        private val maxBytes: Int,
    ) : Thread() {
        private val output = ByteArrayOutputStream()
        @Volatile var truncated: Boolean = false

        override fun run() {
            input.use { stream ->
                val buffer = ByteArray(8_192)
                while (true) {
                    val read = stream.read(buffer)
                    if (read < 0) break
                    val remaining = maxBytes - output.size()
                    if (remaining > 0) {
                        val accepted = minOf(read, remaining)
                        output.write(buffer, 0, accepted)
                        if (accepted < read) truncated = true
                    } else {
                        truncated = true
                    }
                }
            }
        }

        fun text(): String = String(output.toByteArray(), StandardCharsets.UTF_8)
    }
}
