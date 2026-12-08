package dev.omniroute.jetbrains.api

import kotlinx.serialization.json.Json

sealed interface ChatStreamEvent {
    data class ContentDelta(val text: String) : ChatStreamEvent
    data class ToolCallDelta(val delta: ChunkToolCall) : ChatStreamEvent
    data class Completed(val finishReason: String?) : ChatStreamEvent
}

class ChatCompletionsStreamParser(
    private val json: Json = Json { ignoreUnknownKeys = true },
) {
    fun parseLine(line: String): List<ChatStreamEvent> {
        if (line.isBlank() || line.startsWith(":")) return emptyList()
        if (!line.startsWith("data:")) return emptyList()

        val data = line.removePrefix("data:").trim()
        if (data == "[DONE]") return listOf(ChatStreamEvent.Completed(null))

        val chunk = try {
            json.decodeFromString<ChatCompletionChunk>(data)
        } catch (error: Exception) {
            throw OmniRouteException("Malformed OmniRoute stream chunk: ${error.message}", error)
        }

        val events = mutableListOf<ChatStreamEvent>()
        for (choice in chunk.choices) {
            choice.delta.content?.let { events += ChatStreamEvent.ContentDelta(it) }
            choice.delta.toolCalls?.forEach { events += ChatStreamEvent.ToolCallDelta(it) }
            if (choice.finishReason != null) events += ChatStreamEvent.Completed(choice.finishReason)
        }
        return events
    }
}
