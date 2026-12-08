package dev.omniroute.jetbrains.acp

import dev.omniroute.jetbrains.agent.AgentContext
import dev.omniroute.jetbrains.agent.AgentLoop
import dev.omniroute.jetbrains.agent.AgentToolRegistry
import dev.omniroute.jetbrains.agent.ChangeJournal
import dev.omniroute.jetbrains.agent.DirectFileMutations
import dev.omniroute.jetbrains.agent.tools.DeleteFileTool
import dev.omniroute.jetbrains.agent.tools.EditFileTool
import dev.omniroute.jetbrains.agent.tools.ListFilesTool
import dev.omniroute.jetbrains.agent.tools.ReadFileTool
import dev.omniroute.jetbrains.agent.tools.RunCommandTool
import dev.omniroute.jetbrains.agent.tools.SearchTextTool
import dev.omniroute.jetbrains.agent.tools.WriteFileTool
import dev.omniroute.jetbrains.api.ChatMessage
import dev.omniroute.jetbrains.api.OmniRouteApi
import dev.omniroute.jetbrains.settings.OmniRouteConfig
import dev.omniroute.jetbrains.util.ProjectPathGuard
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import java.io.BufferedReader
import java.io.Closeable
import java.io.PrintWriter
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.Paths
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

class AcpServer(
    private val config: OmniRouteConfig,
    private val api: OmniRouteApi,
    private val input: BufferedReader,
    private val output: PrintWriter,
    private val json: Json = AcpJson.json,
) : Closeable {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val sessions = ConcurrentHashMap<String, AcpSession>()

    fun run() {
        try {
            while (true) {
                val line = input.readLine() ?: break
                if (line.isBlank()) continue
                handleLine(line)
            }
        } finally {
            close()
        }
    }

    override fun close() {
        scope.cancel()
    }

    private fun handleLine(line: String) {
        val message = try {
            json.parseToJsonElement(line).jsonObject
        } catch (error: Exception) {
            sendError(null, -32700, "Parse error: ${error.message}")
            return
        }

        val method = message["method"]?.jsonPrimitive?.contentOrNull
        val id = message["id"]
        if (method == null) return

        if (id == null) {
            handleNotification(method, message["params"] as? JsonObject)
        } else {
            handleRequest(id, method, message["params"] as? JsonObject)
        }
    }

    private fun handleRequest(id: JsonElement, method: String, params: JsonObject?) {
        when (method) {
            "initialize" -> sendResult(id, initializeResult())
            "authenticate" -> sendResult(id, buildJsonObject {})
            "session/new" -> handleSessionNew(id, params)
            "session/set_config_option" -> handleSetConfigOption(id, params)
            "session/prompt" -> handlePrompt(id, params)
            else -> sendError(id, -32601, "Method not found: $method")
        }
    }

    private fun handleNotification(method: String, params: JsonObject?) {
        when (method) {
            "session/cancel" -> {
                val sessionId = params?.get("sessionId")?.jsonPrimitive?.contentOrNull ?: return
                sessions[sessionId]?.currentJob?.cancel()
            }
        }
    }

    private fun initializeResult(): JsonObject = buildJsonObject {
        put("protocolVersion", 1)
        put("agentCapabilities", buildJsonObject {
            put("loadSession", false)
            put("promptCapabilities", buildJsonObject {
                put("image", false)
                put("audio", false)
                put("embeddedContext", false)
            })
            put("mcpCapabilities", buildJsonObject {
                put("http", false)
                put("sse", false)
            })
        })
        put("agentInfo", buildJsonObject {
            put("name", "OmniRoute")
            put("version", "0.1.0")
        })
        put("authMethods", buildJsonArray {})
    }

    private fun handleSessionNew(id: JsonElement, params: JsonObject?) {
        val cwdValue = params?.get("cwd")?.jsonPrimitive?.contentOrNull
        if (cwdValue.isNullOrBlank()) {
            sendError(id, -32602, "session/new requires absolute cwd")
            return
        }
        val cwd = try {
            Paths.get(cwdValue).toAbsolutePath().normalize()
        } catch (error: Exception) {
            sendError(id, -32602, "Invalid cwd: ${error.message}")
            return
        }
        if (!cwd.isAbsolute || !Files.isDirectory(cwd)) {
            sendError(id, -32602, "cwd must be an existing absolute directory: $cwdValue")
            return
        }

        val sessionId = "sess_${UUID.randomUUID()}"
        val session = AcpSession(
            id = sessionId,
            cwd = cwd,
            model = config.defaultModel,
            availableModels = loadModels(),
            thinkingLevel = "default",
        )
        sessions[sessionId] = session
        sendResult(
            id,
            buildJsonObject {
                put("sessionId", sessionId)
                put("configOptions", configOptions(session))
            },
        )
    }

    private fun handleSetConfigOption(id: JsonElement, params: JsonObject?) {
        val sessionId = params?.get("sessionId")?.jsonPrimitive?.contentOrNull
        val session = sessionId?.let { sessions[it] }
        if (session == null) {
            sendError(id, -32602, "Unknown sessionId: $sessionId")
            return
        }
        val configId = params?.get("configId")?.jsonPrimitive?.contentOrNull
        val value = params?.get("value")?.jsonPrimitive?.contentOrNull
        when (configId) {
            "model" -> {
                if (value.isNullOrBlank() || value !in session.availableModels) {
                    sendError(id, -32602, "Unknown model: $value")
                    return
                }
                session.model = value
            }
            "thought_level" -> {
                if (value !in THINKING_LEVELS) {
                    sendError(id, -32602, "Unknown thinking level: $value")
                    return
                }
                session.thinkingLevel = value!!
            }
            else -> {
                sendError(id, -32602, "Unsupported configId: $configId")
                return
            }
        }
        sendResult(id, buildJsonObject { put("configOptions", configOptions(session)) })
    }

    private fun handlePrompt(id: JsonElement, params: JsonObject?) {
        val sessionId = params?.get("sessionId")?.jsonPrimitive?.contentOrNull
        val session = sessionId?.let { sessions[it] }
        if (session == null) {
            sendError(id, -32602, "Unknown sessionId: $sessionId")
            return
        }
        if (session.currentJob?.isActive == true) {
            sendError(id, -32600, "Session already has an active prompt")
            return
        }
        val promptText = extractPromptText(params?.get("prompt"))
        if (promptText.isBlank()) {
            sendError(id, -32602, "session/prompt requires at least one text content block")
            return
        }

        val job = scope.launch(start = CoroutineStart.LAZY) {
            try {
                ensureSystemMessage(session)
                val mapper = AcpEventMapper(session.id, ::sendSessionUpdate)
                val guard = ProjectPathGuard(session.cwd)
                val context = AgentContext(
                    project = null,
                    projectRoot = session.cwd,
                    pathGuard = guard,
                    journal = session.journal,
                    config = config,
                    fileMutations = DirectFileMutations(),
                )
                val registry = AgentToolRegistry(
                    listOf(
                        ListFilesTool(),
                        ReadFileTool(),
                        SearchTextTool(),
                        WriteFileTool(),
                        EditFileTool(),
                        DeleteFileTool(),
                        RunCommandTool(),
                        AcpProjectContextTool(),
                    ),
                )
                AgentLoop(
                    api = api,
                    registry = registry,
                    context = context,
                    maxSteps = config.maxAgentSteps,
                ).run(
                    session.messages,
                    promptText,
                    session.model,
                    session.thinkingLevel.takeUnless { it == "default" },
                    mapper::handle,
                )
                sendResult(id, buildJsonObject { put("stopReason", mapper.stopReason) })
            } catch (cancelled: CancellationException) {
                sendResult(id, buildJsonObject { put("stopReason", "cancelled") })
                throw cancelled
            } catch (error: Throwable) {
                sendError(id, -32603, error.message ?: error.javaClass.simpleName)
            } finally {
                session.currentJob = null
            }
        }
        session.currentJob = job
        job.start()
    }

    private fun extractPromptText(prompt: JsonElement?): String {
        val blocks = prompt as? kotlinx.serialization.json.JsonArray ?: return ""
        return blocks.mapNotNull { block ->
            val obj = block as? JsonObject ?: return@mapNotNull null
            when (obj["type"]?.jsonPrimitive?.contentOrNull) {
                "text" -> obj["text"]?.jsonPrimitive?.contentOrNull
                "resource_link" -> {
                    val name = obj["name"]?.jsonPrimitive?.contentOrNull
                    val uri = obj["uri"]?.jsonPrimitive?.contentOrNull
                    listOfNotNull(name, uri).joinToString(" ").takeIf { it.isNotBlank() }?.let { "[resource_link: $it]" }
                }
                "resource" -> {
                    val resource = obj["resource"] as? JsonObject
                    resource?.get("text")?.jsonPrimitive?.contentOrNull
                }
                else -> null
            }
        }.joinToString("\n")
    }

    private fun loadModels(): List<String> {
        val fetched = runCatching { runBlocking { api.listModels() } }
            .getOrElse { listOf(config.defaultModel) }
        return (listOf(config.defaultModel) + fetched).distinct()
    }

    private fun configOptions(session: AcpSession): JsonElement = buildJsonArray {
        add(
            buildJsonObject {
                put("id", "model")
                put("name", "Model")
                put("category", "model")
                put("type", "select")
                put("currentValue", session.model)
                put("options", buildJsonArray {
                    session.availableModels.forEach { model ->
                        add(
                            buildJsonObject {
                                put("value", model)
                                put("name", model)
                                put("_meta", airReasoningMeta())
                            },
                        )
                    }
                })
            },
        )
        add(
            buildJsonObject {
                put("id", "thought_level")
                put("name", "Thinking")
                put("category", "thought_level")
                put("type", "select")
                put("currentValue", session.thinkingLevel)
                put("options", buildJsonArray {
                    THINKING_LEVELS.forEach { level ->
                        add(
                            buildJsonObject {
                                put("value", level)
                                put("name", level.replaceFirstChar { it.uppercase() })
                            },
                        )
                    }
                })
            },
        )
    }

    private fun airReasoningMeta(): JsonObject = buildJsonObject {
        put("jetbrains", buildJsonObject {
            put("air", buildJsonObject {
                put("version", 1)
                put("reasoningEfforts", buildJsonObject {
                    put("values", buildJsonArray {
                        add(JsonPrimitive("low"))
                        add(JsonPrimitive("medium"))
                        add(JsonPrimitive("high"))
                    })
                    put("recommended", "medium")
                })
            })
        })
    }

    private fun ensureSystemMessage(session: AcpSession) {
        if (session.messages.firstOrNull()?.role == "system") return
        session.messages.add(
            0,
            ChatMessage(
                role = "system",
                content = """
You are OmniRoute Agent running through the Agent Client Protocol in a JetBrains IDE.

Project root: ${session.cwd}

Use the provided tools to inspect the project, make focused code changes, and run commands when useful. Work autonomously until the user's request is complete.

Rules:
- All file paths must stay inside the project root.
- Read relevant files before editing them.
- Prefer edit_file for small exact changes; use write_file only when creating a file or replacing most of it.
- Run commands only when they help implement or verify the task.
- Never print API keys, tokens, passwords, or private credentials.
- Keep final answers concise and mention changed files plus verification results.
""".trimIndent(),
            ),
        )
    }

    private fun sendSessionUpdate(sessionId: String, update: JsonObject) {
        sendNotification(
            "session/update",
            buildJsonObject {
                put("sessionId", sessionId)
                put("update", update)
            },
        )
    }

    private fun sendResult(id: JsonElement, result: JsonElement) {
        sendMessage(
            buildJsonObject {
                put("jsonrpc", "2.0")
                put("id", id)
                put("result", result)
            },
        )
    }

    private fun sendError(id: JsonElement?, code: Int, message: String) {
        sendMessage(
            buildJsonObject {
                put("jsonrpc", "2.0")
                if (id != null) put("id", id) else put("id", JsonPrimitive(null as String?))
                put("error", buildJsonObject {
                    put("code", code)
                    put("message", message)
                })
            },
        )
    }

    private fun sendNotification(method: String, params: JsonObject) {
        sendMessage(
            buildJsonObject {
                put("jsonrpc", "2.0")
                put("method", method)
                put("params", params)
            },
        )
    }

    private fun sendMessage(message: JsonObject) {
        val encoded = json.encodeToString(JsonObject.serializer(), message)
        synchronized(output) {
            output.println(encoded)
            output.flush()
        }
    }

    private class AcpSession(
        val id: String,
        val cwd: Path,
        var model: String,
        var availableModels: List<String>,
        var thinkingLevel: String,
        val journal: ChangeJournal = ChangeJournal(),
        val messages: MutableList<ChatMessage> = mutableListOf(),
        var currentJob: Job? = null,
    )

    private companion object {
        val THINKING_LEVELS = listOf("default", "low", "medium", "high")
    }
}
