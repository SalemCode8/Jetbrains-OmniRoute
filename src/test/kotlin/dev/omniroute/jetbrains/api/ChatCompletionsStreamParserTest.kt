package dev.omniroute.jetbrains.api

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test

class ChatCompletionsStreamParserTest {
    private val parser = ChatCompletionsStreamParser()

    @Test
    fun `parses content delta`() {
        val events = parser.parseLine("data: {\"choices\":[{\"index\":0,\"delta\":{\"role\":\"assistant\",\"content\":\"Hello\"}}]}")

        assertEquals(listOf(ChatStreamEvent.ContentDelta("Hello")), events)
    }

    @Test
    fun `parses tool call delta`() {
        val events = parser.parseLine(
            "data: {\"choices\":[{\"index\":0,\"delta\":{\"tool_calls\":[{\"index\":0,\"id\":\"call_1\",\"type\":\"function\",\"function\":{\"name\":\"read_file\",\"arguments\":\"{\\\"path\\\"\"}}]}}]}",
        )

        val event = events.single() as ChatStreamEvent.ToolCallDelta
        assertEquals("call_1", event.delta.id)
        assertEquals("read_file", event.delta.function?.name)
        assertEquals("{\"path\"", event.delta.function?.arguments)
    }

    @Test
    fun `parses done marker`() {
        assertEquals(listOf(ChatStreamEvent.Completed(null)), parser.parseLine("data: [DONE]"))
    }

    @Test
    fun `ignores comments and blank lines`() {
        assertEquals(emptyList<ChatStreamEvent>(), parser.parseLine(": keep-alive"))
        assertEquals(emptyList<ChatStreamEvent>(), parser.parseLine(""))
    }

    @Test
    fun `rejects malformed chunk`() {
        assertThrows(OmniRouteException::class.java) {
            parser.parseLine("data: {not-json}")
        }
    }
}
