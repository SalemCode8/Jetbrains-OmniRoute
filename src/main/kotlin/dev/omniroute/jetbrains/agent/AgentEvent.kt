package dev.omniroute.jetbrains.agent

sealed interface AgentEvent {
    data class Status(val message: String) : AgentEvent
    data class AssistantDelta(val text: String) : AgentEvent
    data class ToolStarted(val name: String, val arguments: String) : AgentEvent
    data class ToolFinished(val name: String, val ok: Boolean, val content: String) : AgentEvent
    data class Failed(val message: String) : AgentEvent
    data object Stopped : AgentEvent
    data object Finished : AgentEvent
}
