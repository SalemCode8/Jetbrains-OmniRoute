package dev.omniroute.jetbrains.api

import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class ChatCompletionRequestSerializationTest {
    private val json = Json {
        encodeDefaults = true
        explicitNulls = false
    }

    @Test
    fun `serializes reasoning effort with snake case key`() {
        val encoded = json.encodeToString(
            ChatCompletionRequest(
                model = "k3",
                messages = listOf(ChatMessage(role = "user", content = "hi")),
                reasoningEffort = "high",
            ),
        )

        assertTrue(encoded.contains("\"reasoning_effort\":\"high\""))
    }

    @Test
    fun `omits reasoning effort when null`() {
        val encoded = json.encodeToString(
            ChatCompletionRequest(
                model = "k3",
                messages = listOf(ChatMessage(role = "user", content = "hi")),
            ),
        )

        assertFalse(encoded.contains("reasoning_effort"))
    }
}
