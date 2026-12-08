package dev.omniroute.jetbrains.acp

import dev.omniroute.jetbrains.api.OmniRouteClient
import dev.omniroute.jetbrains.settings.OmniRouteConfig
import java.io.PrintWriter
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.Paths

object AcpMain {
    @JvmStatic
    fun main(args: Array<String>) {
        val config = OmniRouteConfig(
            baseUrl = env("OMNIROUTE_BASE_URL", "http://localhost:20128/v1"),
            defaultModel = env("OMNIROUTE_MODEL", "auto"),
            requestTimeoutSeconds = env("OMNIROUTE_REQUEST_TIMEOUT_SECONDS", "60").toIntOrNull() ?: 60,
            maxAgentSteps = env("OMNIROUTE_MAX_AGENT_STEPS", "25").toIntOrNull() ?: 25,
            commandTimeoutSeconds = env("OMNIROUTE_COMMAND_TIMEOUT_SECONDS", "120").toIntOrNull() ?: 120,
            outputLimitChars = env("OMNIROUTE_OUTPUT_LIMIT_CHARS", "20000").toIntOrNull() ?: 20_000,
            autonomousMode = true,
            commandToolEnabled = env("OMNIROUTE_COMMAND_TOOL_ENABLED", "true").toBooleanStrictOrNull() ?: true,
        )
        val apiKey = readApiKey()
        if (apiKey.isNullOrBlank()) {
            System.err.println("OmniRoute ACP: no API key found; set OMNIROUTE_API_KEY or OMNIROUTE_API_KEY_FILE")
        }
        val server = AcpServer(
            config = config,
            api = OmniRouteClient(config, apiKey),
            input = System.`in`.bufferedReader(Charsets.UTF_8),
            output = PrintWriter(System.out, true, Charsets.UTF_8),
        )
        server.run()
    }

    private fun env(name: String, defaultValue: String): String = System.getenv(name)?.takeIf { it.isNotBlank() } ?: defaultValue

    private fun readApiKey(): String? {
        System.getenv("OMNIROUTE_API_KEY")?.takeIf { it.isNotBlank() }?.let { return it.trim() }
        val keyFile = env("OMNIROUTE_API_KEY_FILE", defaultKeyFile().toString())
        return try {
            Files.readString(Paths.get(keyFile)).trim().takeIf { it.isNotBlank() }
        } catch (error: Exception) {
            System.err.println("OmniRoute ACP: could not read API key file $keyFile: ${error.message}")
            null
        }
    }

    private fun defaultKeyFile(): Path = Paths.get(System.getProperty("user.home"), ".omniroute", "acp-api-key")
}
