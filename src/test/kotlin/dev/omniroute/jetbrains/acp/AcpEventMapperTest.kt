package dev.omniroute.jetbrains.acp

import dev.omniroute.jetbrains.agent.AgentEvent
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class AcpEventMapperTest {
    @Test
    fun `maps assistant and tool events`() {
        val updates = mutableListOf<JsonObject>()
        val mapper = AcpEventMapper("sess_1") { _, update -> updates += update }

        mapper.handle(AgentEvent.AssistantDelta("Hello"))
        mapper.handle(AgentEvent.ToolStarted("read_file", "{\"path\":\"README.md\"}"))
        mapper.handle(AgentEvent.ToolFinished("read_file", true, "file body"))
        mapper.handle(AgentEvent.Finished)

        assertEquals("agent_message_chunk", updates[0]["sessionUpdate"]!!.jsonPrimitive.content)
        assertEquals("Hello", updates[0]["content"]!!.jsonObject["text"]!!.jsonPrimitive.content)
        assertEquals("tool_call", updates[1]["sessionUpdate"]!!.jsonPrimitive.content)
        assertEquals("read", updates[1]["kind"]!!.jsonPrimitive.content)
        assertEquals("tool_call_update", updates[2]["sessionUpdate"]!!.jsonPrimitive.content)
        assertEquals("completed", updates[2]["status"]!!.jsonPrimitive.content)
        assertEquals(
            "file body",
            updates[2]["content"]!!.jsonArray[0].jsonObject["content"]!!.jsonObject["text"]!!.jsonPrimitive.content,
        )
        assertEquals("end_turn", mapper.stopReason)
    }

    @Test
    fun `maps failure to max turn requests`() {
        val mapper = AcpEventMapper("sess_1") { _, _ -> }

        mapper.handle(AgentEvent.Failed("Stopped after reaching max agent steps"))

        assertEquals("max_turn_requests", mapper.stopReason)
    }
}
