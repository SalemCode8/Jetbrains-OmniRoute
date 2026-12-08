package dev.omniroute.jetbrains.acp

import dev.omniroute.jetbrains.api.ChatCompletionRequest
import dev.omniroute.jetbrains.api.ChatStreamEvent
import dev.omniroute.jetbrains.api.OmniRouteApi
import dev.omniroute.jetbrains.settings.OmniRouteConfig
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.PipedInputStream
import java.io.PipedOutputStream
import java.io.PrintWriter
import java.io.StringWriter
import java.nio.file.Path
import kotlin.concurrent.thread

class AcpServerTest {
    @TempDir
    lateinit var root: Path

    @Test
    fun `initializes creates session and completes prompt`() {
        val harness = Harness(FakeApi())
        harness.start()

        harness.send("""{"jsonrpc":"2.0","id":1,"method":"initialize","params":{"protocolVersion":1,"clientCapabilities":{}}}""")
        harness.awaitOutput("\"protocolVersion\":1")

        harness.send("""{"jsonrpc":"2.0","id":2,"method":"session/new","params":{"cwd":"${root.toString().replace("\\", "\\\\")}","mcpServers":[]}}""")
        val sessionId = harness.awaitSessionId()

        harness.send("""{"jsonrpc":"2.0","id":3,"method":"session/prompt","params":{"sessionId":"$sessionId","prompt":[{"type":"text","text":"say hi"}]}}""")
        harness.awaitOutput("agent_message_chunk")
        harness.awaitOutput("\"stopReason\":\"end_turn\"")
        harness.close()
    }

    @Test
    fun `session new returns model config options`() {
        val harness = Harness(CapturingApi())
        harness.start()

        harness.send("""{"jsonrpc":"2.0","id":1,"method":"initialize","params":{"protocolVersion":1,"clientCapabilities":{}}}""")
        harness.send("""{"jsonrpc":"2.0","id":2,"method":"session/new","params":{"cwd":"${root.toString().replace("\\", "\\\\")}","mcpServers":[]}}""")

        harness.awaitOutput("\"category\":\"model\"")
        harness.awaitOutput("\"currentValue\":\"auto\"")
        harness.awaitOutput("\"value\":\"k3\"")
        harness.awaitOutput("\"category\":\"thought_level\"")
        harness.awaitOutput("\"currentValue\":\"default\"")
        harness.awaitOutput("\"reasoningEfforts\"")
        harness.close()
    }

    @Test
    fun `set config option changes prompt model`() {
        val api = CapturingApi()
        val harness = Harness(api)
        harness.start()

        harness.send("""{"jsonrpc":"2.0","id":1,"method":"initialize","params":{"protocolVersion":1,"clientCapabilities":{}}}""")
        harness.send("""{"jsonrpc":"2.0","id":2,"method":"session/new","params":{"cwd":"${root.toString().replace("\\", "\\\\")}","mcpServers":[]}}""")
        val sessionId = harness.awaitSessionId()
        harness.send("""{"jsonrpc":"2.0","id":3,"method":"session/set_config_option","params":{"sessionId":"$sessionId","configId":"model","value":"k3"}}""")
        harness.awaitOutput("\"currentValue\":\"k3\"")
        harness.send("""{"jsonrpc":"2.0","id":4,"method":"session/prompt","params":{"sessionId":"$sessionId","prompt":[{"type":"text","text":"say hi"}]}}""")
        harness.awaitOutput("\"stopReason\":\"end_turn\"")

        assertTrue(api.lastModel == "k3")
        assertTrue(api.lastReasoningEffort == null)
        harness.close()
    }

    @Test
    fun `set thought level changes prompt reasoning effort`() {
        val api = CapturingApi()
        val harness = Harness(api)
        harness.start()

        harness.send("""{"jsonrpc":"2.0","id":1,"method":"initialize","params":{"protocolVersion":1,"clientCapabilities":{}}}""")
        harness.send("""{"jsonrpc":"2.0","id":2,"method":"session/new","params":{"cwd":"${root.toString().replace("\\", "\\\\")}","mcpServers":[]}}""")
        val sessionId = harness.awaitSessionId()
        harness.send("""{"jsonrpc":"2.0","id":3,"method":"session/set_config_option","params":{"sessionId":"$sessionId","configId":"thought_level","value":"high"}}""")
        harness.awaitOutput("\"currentValue\":\"high\"")
        harness.send("""{"jsonrpc":"2.0","id":4,"method":"session/prompt","params":{"sessionId":"$sessionId","prompt":[{"type":"text","text":"think"}]}}""")
        harness.awaitOutput("\"stopReason\":\"end_turn\"")

        assertTrue(api.lastReasoningEffort == "high")
        harness.close()
    }

    @Test
    fun `set config option rejects unknown model`() {
        val harness = Harness(CapturingApi())
        harness.start()

        harness.send("""{"jsonrpc":"2.0","id":1,"method":"initialize","params":{"protocolVersion":1,"clientCapabilities":{}}}""")
        harness.send("""{"jsonrpc":"2.0","id":2,"method":"session/new","params":{"cwd":"${root.toString().replace("\\", "\\\\")}","mcpServers":[]}}""")
        val sessionId = harness.awaitSessionId()
        harness.send("""{"jsonrpc":"2.0","id":3,"method":"session/set_config_option","params":{"sessionId":"$sessionId","configId":"model","value":"missing"}}""")
        harness.awaitOutput("\"code\":-32602")
        harness.send("""{"jsonrpc":"2.0","id":4,"method":"session/set_config_option","params":{"sessionId":"$sessionId","configId":"thought_level","value":"extreme"}}""")

        harness.awaitOutput("\"code\":-32602")
        harness.close()
    }

    @Test
    fun `api failure is internal error not auth required`() {
        val harness = Harness(ThrowingApi())
        harness.start()

        harness.send("""{"jsonrpc":"2.0","id":1,"method":"initialize","params":{"protocolVersion":1,"clientCapabilities":{}}}""")
        harness.send("""{"jsonrpc":"2.0","id":2,"method":"session/new","params":{"cwd":"${root.toString().replace("\\", "\\\\")}","mcpServers":[]}}""")
        val sessionId = harness.awaitSessionId()
        harness.send("""{"jsonrpc":"2.0","id":3,"method":"session/prompt","params":{"sessionId":"$sessionId","prompt":[{"type":"text","text":"fail"}]}}""")
        harness.awaitOutput("\"code\":-32603")
        assertTrue(!harness.outputContains("\"code\":-32000"))
        harness.close()
    }

    @Test
    fun `cancel stops active prompt`() {
        val harness = Harness(StreamingApi())
        harness.start()

        harness.send("""{"jsonrpc":"2.0","id":1,"method":"initialize","params":{"protocolVersion":1,"clientCapabilities":{}}}""")
        harness.send("""{"jsonrpc":"2.0","id":2,"method":"session/new","params":{"cwd":"${root.toString().replace("\\", "\\\\")}","mcpServers":[]}}""")
        val sessionId = harness.awaitSessionId()
        harness.send("""{"jsonrpc":"2.0","id":3,"method":"session/prompt","params":{"sessionId":"$sessionId","prompt":[{"type":"text","text":"run"}]}}""")
        harness.awaitOutput("agent_message_chunk")
        harness.send("""{"jsonrpc":"2.0","method":"session/cancel","params":{"sessionId":"$sessionId"}}""")
        harness.awaitOutput("\"stopReason\":\"cancelled\"")
        harness.close()
    }

    private class Harness(private val api: OmniRouteApi) {
        private val serverInput = PipedInputStream()
        private val clientOutput = PipedOutputStream(serverInput)
        private val output = StringWriter()
        private val server = AcpServer(
            config = OmniRouteConfig(maxAgentSteps = 2),
            api = api,
            input = BufferedReader(InputStreamReader(serverInput, Charsets.UTF_8)),
            output = PrintWriter(output, true),
        )
        private var thread: Thread? = null

        fun start() {
            thread = thread { server.run() }
        }

        fun send(json: String) {
            clientOutput.write((json + "\n").toByteArray(Charsets.UTF_8))
            clientOutput.flush()
        }

        fun awaitSessionId(): String {
            awaitOutput("\"sessionId\":\"")
            val match = Regex("\\\"sessionId\\\":\\\"([^\\\"]+)\\\"").find(output.toString())
            return match?.groupValues?.get(1) ?: error("No sessionId in output: $output")
        }

        fun outputContains(needle: String): Boolean = output.toString().contains(needle)

        fun awaitOutput(needle: String, timeoutMs: Long = 5_000) {
            val deadline = System.currentTimeMillis() + timeoutMs
            while (System.currentTimeMillis() < deadline) {
                if (output.toString().contains(needle)) return
                Thread.sleep(25)
            }
            error("Timed out waiting for '$needle'. Output:\n$output")
        }

        fun close() {
            runCatching { clientOutput.close() }
            thread?.join(5_000)
        }
    }

    private class FakeApi : OmniRouteApi {
        override suspend fun listModels(): List<String> = listOf("auto")

        override suspend fun streamChat(request: ChatCompletionRequest, onEvent: suspend (ChatStreamEvent) -> Unit) {
            onEvent(ChatStreamEvent.ContentDelta("hello from fake"))
        }
    }

    private class CapturingApi : OmniRouteApi {
        var lastModel: String? = null
        var lastReasoningEffort: String? = null

        override suspend fun listModels(): List<String> = listOf("auto", "k3")

        override suspend fun streamChat(request: ChatCompletionRequest, onEvent: suspend (ChatStreamEvent) -> Unit) {
            lastModel = request.model
            lastReasoningEffort = request.reasoningEffort
            onEvent(ChatStreamEvent.ContentDelta("captured"))
        }
    }

    private class ThrowingApi : OmniRouteApi {
        override suspend fun listModels(): List<String> = listOf("auto")

        override suspend fun streamChat(request: ChatCompletionRequest, onEvent: suspend (ChatStreamEvent) -> Unit) {
            error("OmniRoute chat failed: HTTP 401")
        }
    }

    private class StreamingApi : OmniRouteApi {
        override suspend fun listModels(): List<String> = listOf("auto")

        override suspend fun streamChat(request: ChatCompletionRequest, onEvent: suspend (ChatStreamEvent) -> Unit) {
            while (currentCoroutineContext().isActive) {
                onEvent(ChatStreamEvent.ContentDelta("chunk"))
                delay(50)
            }
        }
    }
}
