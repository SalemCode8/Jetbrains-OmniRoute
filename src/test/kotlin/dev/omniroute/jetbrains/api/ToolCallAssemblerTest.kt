package dev.omniroute.jetbrains.api

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class ToolCallAssemblerTest {
    @Test
    fun `assembles streamed tool call`() {
        val assembler = ToolCallAssembler()

        assembler.add(ChunkToolCall(index = 0, id = "call_1", type = "function", function = ChunkFunction(name = "read_file")))
        assembler.add(ChunkToolCall(index = 0, function = ChunkFunction(arguments = "{\"path\":")))
        assembler.add(ChunkToolCall(index = 0, function = ChunkFunction(arguments = "\"README.md\"}")))

        val calls = assembler.build()
        assertEquals(1, calls.size)
        assertEquals("call_1", calls[0].id)
        assertEquals("read_file", calls[0].function.name)
        assertEquals("{\"path\":\"README.md\"}", calls[0].function.arguments)
    }

    @Test
    fun `keeps multiple tool calls ordered`() {
        val assembler = ToolCallAssembler()

        assembler.add(ChunkToolCall(index = 1, id = "call_2", function = ChunkFunction(name = "second", arguments = "{}")))
        assembler.add(ChunkToolCall(index = 0, id = "call_1", function = ChunkFunction(name = "first", arguments = "{}")))

        assertEquals(listOf("first", "second"), assembler.build().map { it.function.name })
    }
}
