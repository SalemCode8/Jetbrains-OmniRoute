package dev.omniroute.jetbrains.agent

import dev.omniroute.jetbrains.api.ChatCompletionRequest
import dev.omniroute.jetbrains.api.ChatMessage
import dev.omniroute.jetbrains.api.ChatStreamEvent
import dev.omniroute.jetbrains.api.OmniRouteApi
import dev.omniroute.jetbrains.api.ToolCallAssembler

class AgentLoop(
    private val api: OmniRouteApi,
    private val registry: AgentToolRegistry,
    private val context: AgentContext,
    private val maxSteps: Int,
) {
    suspend fun run(
        messages: MutableList<ChatMessage>,
        userText: String,
        model: String,
        thinkingLevel: String? = null,
        listener: (AgentEvent) -> Unit,
    ) {
        messages += ChatMessage(role = "user", content = userText)

        var step = 0
        while (step < maxSteps) {
            step++
            listener(AgentEvent.Status("Waiting for OmniRoute (step $step/$maxSteps)"))
            val assistantText = StringBuilder()
            val toolCalls = ToolCallAssembler()

            api.streamChat(
                ChatCompletionRequest(
                    model = model,
                    messages = messages.toList(),
                    tools = registry.definitions(),
                    reasoningEffort = thinkingLevel,
                ),
            ) { event ->
                when (event) {
                    is ChatStreamEvent.ContentDelta -> {
                        assistantText.append(event.text)
                        listener(AgentEvent.AssistantDelta(event.text))
                    }
                    is ChatStreamEvent.ToolCallDelta -> toolCalls.add(event.delta)
                    is ChatStreamEvent.Completed -> Unit
                }
            }

            val calls = toolCalls.build()
            messages += ChatMessage(
                role = "assistant",
                content = assistantText.toString().ifBlank { null },
                toolCalls = calls.ifEmpty { null },
            )

            if (calls.isEmpty()) {
                listener(AgentEvent.Finished)
                return
            }

            for (call in calls) {
                listener(AgentEvent.ToolStarted(call.function.name, call.function.arguments))
                val result = registry.execute(call, context)
                listener(AgentEvent.ToolFinished(call.function.name, result.ok, result.content))
                messages += ChatMessage(
                    role = "tool",
                    toolCallId = call.id,
                    name = call.function.name,
                    content = result.content,
                )
            }
        }

        listener(AgentEvent.Failed("Stopped after reaching max agent steps ($maxSteps)."))
    }
}
