package dev.omniroute.jetbrains.acp

import dev.omniroute.jetbrains.agent.AgentEvent
import dev.omniroute.jetbrains.agent.limitChars
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.util.UUID

class AcpEventMapper(
    private val sessionId: String,
    private val sendUpdate: (String, JsonObject) -> Unit,
) {
    private val messageId = "msg_${UUID.randomUUID()}"
    private var toolCounter = 0
    private var lastToolCallId: String? = null
    var stopReason: String = "end_turn"
        private set

    fun handle(event: AgentEvent) {
        when (event) {
            is AgentEvent.Status -> Unit
            is AgentEvent.AssistantDelta -> sendUpdate(
                sessionId,
                buildJsonObject {
                    put("sessionUpdate", "agent_message_chunk")
                    put("messageId", messageId)
                    put("content", textContent(event.text))
                },
            )
            is AgentEvent.ToolStarted -> {
                toolCounter++
                val toolCallId = "tool_${sessionId}_$toolCounter"
                lastToolCallId = toolCallId
                sendUpdate(
                    sessionId,
                    buildJsonObject {
                        put("sessionUpdate", "tool_call")
                        put("toolCallId", toolCallId)
                        put("title", event.name)
                        put("name", event.name)
                        put("kind", toolKind(event.name))
                        put("status", "in_progress")
                        put("rawInput", event.arguments)
                    },
                )
            }
            is AgentEvent.ToolFinished -> {
                val toolCallId = lastToolCallId ?: "tool_${sessionId}_$toolCounter"
                sendUpdate(
                    sessionId,
                    buildJsonObject {
                        put("sessionUpdate", "tool_call_update")
                        put("toolCallId", toolCallId)
                        put("status", if (event.ok) "completed" else "failed")
                        put("content", buildJsonArray {
                            add(
                                buildJsonObject {
                                    put("type", "content")
                                    put("content", textContent(event.content.limitChars(4_000)))
                                },
                            )
                        })
                    },
                )
            }
            is AgentEvent.Failed -> {
                stopReason = "max_turn_requests"
                sendUpdate(
                    sessionId,
                    buildJsonObject {
                        put("sessionUpdate", "agent_message_chunk")
                        put("messageId", messageId)
                        put("content", textContent("\n${event.message}\n"))
                    },
                )
            }
            AgentEvent.Stopped -> stopReason = "cancelled"
            AgentEvent.Finished -> Unit
        }
    }

    private fun toolKind(name: String): String = when (name) {
        "read_file", "list_files", "get_project_context" -> "read"
        "search_text" -> "search"
        "write_file", "edit_file" -> "edit"
        "delete_file" -> "delete"
        "run_command" -> "execute"
        else -> "other"
    }
}

internal fun textContent(text: String): JsonObject = buildJsonObject {
    put("type", "text")
    put("text", text)
}
