package com.adam.xai_client.data.remote.dto

import com.adam.xai_client.domain.model.ChatModelSettings
import com.adam.xai_client.domain.model.ReasoningEffort
import com.adam.xai_client.domain.model.reasoningEffortOptions
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ChatCompletionDtoTest {
    @Test
    fun `Grok 4 7 exposes and encodes all four supported reasoning levels`() {
        val model = "grok-4.7-latest"
        val levels = model.reasoningEffortOptions()
        val requestValues = levels.map { effort ->
            responsesRequestDto(
                model = model,
                messages = listOf(ApiChatMessage(role = "user", content = "Hello")),
                stream = true,
                settings = ChatModelSettings(reasoningEffort = effort)
            ).reasoning?.effort
        }

        assertEquals(listOf("low", "medium", "high", "xhigh"), requestValues)
        assertEquals(listOf(ReasoningEffort.LOW, ReasoningEffort.HIGH), "grok-3-mini".reasoningEffortOptions())
    }

    @Test
    fun `final chat completions chunk retains billed cost without choices`() {
        val chunk = Json.decodeFromString<ChatCompletionResponseDto>(
            """{"choices":[],"usage":{"prompt_tokens":12,"cost_in_usd_ticks":3000000000}}"""
        )

        assertTrue(chunk.choices.isEmpty())
        assertEquals(3_000_000_000L, chunk.usage?.asDomain()?.costInUsdTicks)
    }

    @Test
    fun `responses distinguish a free request from missing cost`() {
        val completed = Json.decodeFromString<ResponsesStreamEventDto>(
            """{"type":"response.completed","response":{"usage":{"input_tokens":12,"cost_in_usd_ticks":0}}}"""
        )
        val withoutCost = Json.decodeFromString<ResponsesUsageDto>("""{"input_tokens":12}""")

        assertEquals(0L, completed.response?.usage?.asDomain()?.costInUsdTicks)
        assertNull(withoutCost.asDomain().costInUsdTicks)
    }

    @Test
    fun `chat completions request skips messages without api content`() {
        val request = chatCompletionRequestDto(
            model = "grok-test",
            messages = listOf(
                ApiChatMessage(role = "user", content = "Hello"),
                ApiChatMessage(role = "assistant", content = "", reasoningContent = "thinking"),
                ApiChatMessage(role = "user", content = "", attachments = emptyList())
            ),
            stream = false,
            settings = ChatModelSettings()
        )

        assertEquals(1, request.messages.size)
        assertEquals("user", request.messages.single().role)
    }

    @Test
    fun `chat completions request serializes text messages as content arrays`() {
        val request = chatCompletionRequestDto(
            model = "grok-test",
            messages = listOf(
                ApiChatMessage(role = "user", content = "Hello")
            ),
            stream = false,
            settings = ChatModelSettings()
        )

        val content = request.messages.single().content
        assertTrue(content is JsonArray)
        val block = (content as JsonArray).single() as JsonObject
        assertEquals("\"text\"", block["type"].toString())
        assertEquals("\"Hello\"", block["text"].toString())
    }

    @Test
    fun `multi agent responses request keeps messages with usable attachment payloads`() {
        val request = responsesRequestDto(
            model = "grok-4.20-multi-agent",
            messages = listOf(
                ApiChatMessage(role = "assistant", content = ""),
                ApiChatMessage(
                    role = "user",
                    content = "",
                    attachments = listOf(
                        ApiMessageAttachment(
                            kind = ApiMessageAttachmentKind.DOCUMENT,
                            fileId = "file-123"
                        )
                    )
                )
            ),
            stream = false,
            settings = ChatModelSettings()
        )

        val input = request.input as JsonArray
        val message = input.single() as JsonObject
        assertEquals("\"user\"", message["role"].toString())
        assertEquals(1, (message["content"] as JsonArray).size)
    }

    @Test
    fun `multi agent responses request serializes text messages as strings`() {
        val request = responsesRequestDto(
            model = "grok-4.20-multi-agent",
            messages = listOf(
                ApiChatMessage(role = "user", content = "Hello")
            ),
            stream = false,
            settings = ChatModelSettings()
        )

        val input = request.input as JsonArray
        val message = input.single() as JsonObject
        val content = message["content"]
        assertTrue(content is JsonPrimitive)
        assertEquals("\"Hello\"", content.toString())
    }

    @Test
    fun `multi agent stateless request keeps non empty assistant history messages`() {
        val request = responsesRequestDto(
            model = "grok-4.20-multi-agent",
            messages = listOf(
                ApiChatMessage(role = "system", content = "Be concise"),
                ApiChatMessage(role = "user", content = "Hello"),
                ApiChatMessage(role = "assistant", content = "Hi"),
                ApiChatMessage(role = "user", content = "Next question")
            ),
            stream = false,
            settings = ChatModelSettings()
        )

        val input = request.input as JsonArray
        assertEquals(
            listOf("\"system\"", "\"user\"", "\"assistant\"", "\"user\""),
            input.map { (it as JsonObject)["role"].toString() }
        )
    }

    @Test
    fun `multi agent continuation serializes follow up as input string`() {
        val request = responsesRequestDto(
            model = "grok-4.20-multi-agent",
            messages = listOf(
                ApiChatMessage(role = "user", content = "Follow up")
            ),
            stream = false,
            settings = ChatModelSettings(),
            previousResponseId = "resp_123"
        )

        val input = request.input
        assertTrue(input is JsonPrimitive)
        assertEquals("\"Follow up\"", input.toString())
    }

    @Test
    fun `chat completions request skips messages that become empty content arrays`() {
        val request = chatCompletionRequestDto(
            model = "grok-test",
            messages = listOf(
                ApiChatMessage(
                    role = "user",
                    content = "",
                    attachments = listOf(
                        ApiMessageAttachment(
                            kind = ApiMessageAttachmentKind.DOCUMENT,
                            fileId = "file-123"
                        )
                    )
                ),
                ApiChatMessage(role = "user", content = "Next question")
            ),
            stream = false,
            settings = ChatModelSettings()
        )

        assertEquals(1, request.messages.size)
        val content = request.messages.single().content as JsonArray
        val block = content.single() as JsonObject
        assertEquals("\"Next question\"", block["text"].toString())
    }
}
