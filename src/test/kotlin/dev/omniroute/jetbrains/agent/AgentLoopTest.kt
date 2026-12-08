package dev.omniroute.jetbrains.agent

import dev.omniroute.jetbrains.api.ChatCompletionRequest
import dev.omniroute.jetbrains.api.ChatMessage
import dev.omniroute.jetbrains.api.ChatStreamEvent
import dev.omniroute.jetbrains.api.ChunkFunction
import dev.omniroute.jetbrains.api.ChunkToolCall
import dev.omniroute.jetbrains.api.OmniRouteApi
import dev.omniroute.jetbrains.settings.OmniRouteConfig
import dev.omniroute.jetbrains.util.ProjectPathGuard
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonObject
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Path

class AgentLoopTest {
    @TempDir
    lateinit var root: Path

    @Test
    fun `runs tool call then completes`() = runTest {
        val api = FakeApi()
        var executed = 0
        val tool = object : AgentTool {
            override val name = "fake_tool"
            override val description = "Fake tool"
            override val parameters: JsonObject = objectSchema(emptyMap())
            override suspend fun execute(arguments: JsonObject, context: AgentContext): ToolResult {
                executed++
                return ToolResult.success("tool result")
            }
        }
        val context = AgentContext(
            project = null,
            projectRoot = root,
            pathGuard = ProjectPathGuard(root),
            journal = ChangeJournal(),
            config = OmniRouteConfig(),
            fileMutations = DirectFileMutations(),
        )
        val loop = AgentLoop(api, AgentToolRegistry(listOf(tool)), context, maxSteps = 3)
        val messages = mutableListOf<ChatMessage>(ChatMessage(role = "system", content = "system"))
        val events = mutableListOf<AgentEvent>()

        loop.run(messages, "do it", "auto", "high", events::add)

        assertEquals(1, executed)
        assertEquals(2, api.calls)
        assertTrue(events.any { it is AgentEvent.ToolStarted })
        assertTrue(events.any { it is AgentEvent.ToolFinished })
        assertTrue(events.any { it is AgentEvent.Finished })
        assertEquals(listOf("system", "user", "assistant", "tool", "assistant"), messages.map { it.role })
        assertEquals("tool result", messages[3].content)
        assertTrue(api.requests.all { it.reasoningEffort == "high" })
    }

    private class FakeApi : OmniRouteApi {
        var calls = 0
        val requests = mutableListOf<ChatCompletionRequest>()

        override suspend fun listModels(): List<String> = listOf("auto")

        override suspend fun streamChat(request: ChatCompletionRequest, onEvent: suspend (ChatStreamEvent) -> Unit) {
            calls++
            requests += request
            if (calls == 1) {
                onEvent(
                    ChatStreamEvent.ToolCallDelta(
                        ChunkToolCall(
                            index = 0,
                            id = "call_1",
                            type = "function",
                            function = ChunkFunction(name = "fake_tool", arguments = "{}"),
                        ),
                    ),
                )
            } else {
                onEvent(ChatStreamEvent.ContentDelta("done"))
            }
        }
    }
}
