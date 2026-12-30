package com.adam.xai_client.data.remote.client

import com.adam.xai_client.data.remote.api.ChatStreamDelta
import com.adam.xai_client.data.remote.dto.ApiChatMessage
import com.adam.xai_client.domain.model.ChatModelSettings
import com.adam.xai_client.domain.model.ImageGenerationOptions
import com.adam.xai_client.domain.model.ImageQuality
import com.adam.xai_client.domain.model.VideoGenerationOptions
import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.serialization.kotlinx.json.json
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.flow.toList
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Buffer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class KtorXaiApiClientTest {
    @Test
    fun `Responses completes on its final event and sends no stream options`() = runBlocking {
        val events = """
            data: {"type":"response.created","response":{"id":"pending"}}

            data: {"type":"response.output_text.delta","delta":"Hello"}

            data: {"type":"response.completed","response":{"id":"finished","usage":{"total_tokens":8,"cost_in_usd_ticks":12000}}}

            data: {"type":"error","message":"Event after completion"}
        """.trimIndent()
        mockClient(contentType = "text/event-stream") { request ->
            assertEquals("/v1/responses", request.url.encodedPath)
            val buffer = Buffer()
            checkNotNull(request.body).writeTo(buffer)
            val body = Json.parseToJsonElement(buffer.readUtf8()).jsonObject
            assertEquals("true", body.getValue("stream").jsonPrimitive.content)
            assertFalse("stream_options" in body)
            200 to events
        }.use { client ->
            val recorded = mutableListOf<Triple<String, Int?, Long?>>()
            val api = KtorXaiApiClient(client) { modelId, usage, cost ->
                recorded.add(Triple(modelId, usage?.totalTokens, cost))
            }
            val output = api.streamText().toList()
            assertEquals(2, output.size)
            assertEquals(ChatStreamDelta(content = "Hello"), output.first())
            assertEquals("finished", output.last().responseId)
            assertEquals(12_000L, output.last().tokenUsage?.costInUsdTicks)
            assertEquals(listOf(Triple("grok-4.7", 8, 12_000L)), recorded)
        }
    }

    @Test
    fun `Responses rejects a partial answer without its completed event`() = runBlocking {
        val partial = """
            data: {"type":"response.created","response":{"id":"pending"}}

            data: {"type":"response.output_text.delta","delta":"Partial"}

        """.trimIndent() + "\n\n"
        for (ending in listOf("", "data: [DONE]\n\n", """data: {"type":"response.incomplete"}""")) {
            mockClient(contentType = "text/event-stream") { 200 to (partial + ending) }.use { client ->
                val output = mutableListOf<ChatStreamDelta>()
                val failure = runCatching { KtorXaiApiClient(client).streamText().toList(output) }.exceptionOrNull()
                assertTrue(failure is XaiApiException)
                assertEquals(listOf(ChatStreamDelta(content = "Partial")), output)
            }
        }
    }

    @Test
    fun `Chat Completions rejects EOF after text even with usage`() = runBlocking {
        val text = """data: {"choices":[{"delta":{"content":"partial"}}]}"""
        val usage = """data: {"choices":[],"usage":{"cost_in_usd_ticks":12000}}"""
        for (events in listOf(text, "$text\n\n", "$text\n\n$usage\n\n")) {
            mockClient(contentType = "text/event-stream") { request ->
                assertEquals("/v1/chat/completions", request.url.encodedPath)
                200 to events
            }.use { client ->
                val output = mutableListOf<ChatStreamDelta>()
                val api = KtorXaiApiClient(client) { _, _, _ -> error("Incomplete request was recorded") }
                val failure = runCatching {
                    api.streamText("grok-3").toList(output)
                }.exceptionOrNull()
                assertEquals("partial", output.first().content)
                assertTrue(failure is XaiApiException)
            }
        }
    }

    @Test
    fun `Chat Completions stops at DONE and keeps final usage`() = runBlocking {
        val events = """
            : keepalive

            data: {"choices":[{"delta":{"content":"Hello"}}]}

            data: {"choices":[],"usage":{"cost_in_usd_ticks":12000}}

            data: [DONE]
        """.trimIndent()
        for (ending in listOf("", "\n\ndata: invalid\n\n")) {
            mockClient(contentType = "text/event-stream") { 200 to (events + ending) }.use { client ->
                val output = KtorXaiApiClient(client).streamText("grok-3").toList()
                assertEquals("Hello", output.first().content)
                assertEquals(12_000L, output.last().tokenUsage?.costInUsdTicks)
            }
        }
    }

    @Test
    fun `Chat Completions still accepts a single non streaming JSON response`() = runBlocking {
        mockClient { 200 to """{"choices":[{"message":{"content":"Hello"}}]}""" }.use { client ->
            val output = KtorXaiApiClient(client).streamText("grok-3").toList()
            assertEquals("Hello", output.single().content)
        }
    }

    @Test
    fun `Non streaming text requests record reported tokens and zero cost`() = runBlocking {
        val recorded = mutableListOf<Triple<String, Int?, Long?>>()
        mockClient { request ->
            when (request.url.encodedPath) {
                "/v1/responses" -> 200 to
                    """{"output_text":"OK","usage":{"total_tokens":6,"cost_in_usd_ticks":0}}"""
                "/v1/chat/completions" -> 200 to
                    """{"choices":[{"message":{"content":"OK"}}],"usage":{"total_tokens":7,"cost_in_usd_ticks":0}}"""
                else -> error("Unexpected request to ${request.url}")
            }
        }.use { client ->
            val api = KtorXaiApiClient(client) { modelId, usage, cost ->
                recorded.add(Triple(modelId, usage?.totalTokens, cost))
            }
            for (modelId in listOf("grok-4.7", "grok-3")) {
                val reply = api.sendChatRequest(
                    "test", "https://example.test/v1", modelId,
                    listOf(ApiChatMessage(role = "user", content = "Hi"))
                )
                assertEquals("OK", reply)
            }
        }
        assertEquals(listOf(Triple("grok-4.7", 6, 0L), Triple("grok-3", 7, 0L)), recorded)
    }

    private fun KtorXaiApiClient.streamText(model: String = "grok-4.7") = streamChatRequest(
        apiKey = "test",
        baseUrl = "https://example.test/v1",
        modelId = model,
        messages = listOf(ApiChatMessage(role = "user", content = "Hi")),
        modelSettings = ChatModelSettings()
    )

    @Test
    fun `Image 2 sends quality for generation and editing and legacy omits it`() = runBlocking {
        val requests = mutableListOf<Request>()
        mockClient { request ->
            requests.add(request)
            when (requests.size) {
                1 -> 200 to """{"data":[{"b64_json":"AA=="}],"usage":{"cost_in_usd_ticks":400000000}}"""
                2 -> 200 to """{"data":[{"b64_json":"AA=="}],"usage":{"cost_in_usd_ticks":0}}"""
                else -> 200 to """{"data":[{"b64_json":"AA=="}]}"""
            }
        }.use { client ->
            val recorded = mutableListOf<Pair<String, Long?>>()
            val api = KtorXaiApiClient(client) { modelId, usage, cost ->
                assertNull(usage)
                recorded.add(modelId to cost)
            }
            val options = ImageGenerationOptions(
                modelId = "grok-imagine-image-2.0",
                prompt = "A landscape",
                quality = ImageQuality.MEDIUM
            )
            val generation = api.generateImage("test", "https://example.test/v1", options)
            val edit = api.generateImage(
                "test", "https://example.test/v1",
                options.copy(sourceImageUrls = listOf("https://example.test/input.png"), quality = ImageQuality.LOW)
            )
            val legacy = api.generateImage("test", "https://example.test/v1", options.copy(modelId = "grok-imagine-image"))
            assertEquals(400_000_000L, generation.costInUsdTicks)
            assertEquals(0L, edit.costInUsdTicks)
            assertNull(legacy.costInUsdTicks)
            assertEquals(
                listOf(
                    "grok-imagine-image-2.0" to 400_000_000L,
                    "grok-imagine-image-2.0" to 0L,
                    "grok-imagine-image" to null
                ),
                recorded
            )
        }

        assertEquals(
            listOf("/v1/images/generations", "/v1/images/edits", "/v1/images/generations"),
            requests.map { it.url.encodedPath }
        )
        val bodies = requests.map { request ->
            val buffer = Buffer()
            checkNotNull(request.body).writeTo(buffer)
            Json.parseToJsonElement(buffer.readUtf8()).jsonObject
        }
        val qualities = bodies.map { it["quality"]?.jsonPrimitive?.content }
        assertEquals("medium", qualities[0])
        assertEquals("low", qualities[1])
        assertNull(qualities[2])
        val singleEdit = bodies[1]
        assertEquals(
            "https://example.test/input.png",
            singleEdit.getValue("image").jsonObject.getValue("url").jsonPrimitive.content
        )
        assertNull(singleEdit["images"])
    }

    @Test
    fun `video uses the reported cost of the finished result`() = runBlocking {
        mockClient { request ->
            when (request.url.encodedPath) {
                "/v1/videos/generations" -> 200 to """{"request_id":"video-1"}"""
                "/v1/videos/video-1" -> 200 to """
                    {"status":"done","video":{"url":"https://example.test/video.mp4"},
                    "usage":{"cost_in_usd_ticks":2500000000}}
                """.trimIndent()
                else -> error("Unexpected request to ${request.url}")
            }
        }.use { client ->
            val recorded = mutableListOf<Pair<String, Long?>>()
            val api = KtorXaiApiClient(client) { modelId, usage, cost ->
                assertNull(usage)
                recorded.add(modelId to cost)
            }
            val result = api.generateVideo(
                "test", "https://example.test/v1",
                VideoGenerationOptions(modelId = "grok-imagine-video-1.5", prompt = "Ocean")
            ) {}
            assertEquals("video-1", result.requestId)
            assertEquals(2_500_000_000L, result.costInUsdTicks)
            assertEquals(listOf("grok-imagine-video-1.5" to 2_500_000_000L), recorded)
        }
    }

    @Test
    fun `Image 2 sends five ordered source photos in one edit request`() = runBlocking {
        val requests = mutableListOf<Request>()
        val sourceImages = listOf(
            "data:image/jpeg;base64,AA==",
            "data:image/png;base64,AQ==",
            "data:image/jpeg;base64,Ag==",
            "data:image/png;base64,Aw==",
            "data:image/jpeg;base64,BA=="
        )
        mockClient { request ->
            requests.add(request)
            200 to """{"data":[{"b64_json":"AA=="}]}"""
        }.use { client ->
            val api = KtorXaiApiClient(client)
            val options = ImageGenerationOptions(
                modelId = "grok-imagine-image-2.0",
                prompt = "Combine the sources",
                aspectRatio = "3:2",
                quality = ImageQuality.MEDIUM,
                sourceImageUrls = sourceImages
            )
            api.generateImage("test", "https://example.test/v1", options)
            assertTrue(runCatching {
                api.generateImage("test", "https://example.test/v1", options.copy(sourceImageUrls = sourceImages + "extra"))
            }.exceptionOrNull() is IllegalArgumentException)
            assertTrue(runCatching {
                api.generateImage("test", "https://example.test/v1", options.copy(modelId = "grok-imagine-image"))
            }.exceptionOrNull() is IllegalArgumentException)
        }
        assertEquals(1, requests.size)
        val request = requests.single()
        assertEquals("/v1/images/edits", request.url.encodedPath)
        val buffer = Buffer()
        checkNotNull(request.body).writeTo(buffer)
        val body = Json.parseToJsonElement(buffer.readUtf8()).jsonObject
        assertNull(body["image"])
        val references = body.getValue("images").jsonArray.map { it.jsonObject }
        assertEquals(sourceImages, references.map { it.getValue("url").jsonPrimitive.content })
        assertTrue(references.all { it.getValue("type").jsonPrimitive.content == "image_url" })
        assertEquals("3:2", body.getValue("aspect_ratio").jsonPrimitive.content)
        assertEquals("medium", body.getValue("quality").jsonPrimitive.content)
    }

    @Test
    fun `media endpoint failure or missing list makes the catalog incomplete`() = runBlocking {
        catalogClient(503 to "{}", 200 to """{"error":"unavailable"}""").use { client ->
            val catalog = KtorXaiApiClient(client).getModels("test", "https://example.test/v1")

            assertFalse(catalog.isComplete)
            assertEquals(listOf("grok-test"), catalog.models.map { it.id })
        }
    }

    @Test
    fun `explicitly empty media lists still form a complete catalog`() = runBlocking {
        val emptyModels = 200 to """{"models":[]}"""
        catalogClient(emptyModels, emptyModels).use { client ->
            val catalog = KtorXaiApiClient(client).getModels("test", "https://example.test/v1")

            assertTrue(catalog.isComplete)
            assertEquals(listOf("grok-test"), catalog.models.map { it.id })
        }
    }

    private fun catalogClient(imageResponse: Pair<Int, String>, videoResponse: Pair<Int, String>) =
        mockClient { request ->
            when (request.url.encodedPath) {
                "/v1/language-models" -> 200 to """{"models":[{"id":"grok-test"}]}"""
                "/v1/image-generation-models" -> imageResponse
                "/v1/video-generation-models" -> videoResponse
                else -> error("Unexpected request to ${request.url}")
            }
        }

    private fun mockClient(
        contentType: String = "application/json",
        responseFor: (Request) -> Pair<Int, String>
    ) =
        HttpClient(OkHttp) {
            install(ContentNegotiation) {
                json(Json {
                    ignoreUnknownKeys = true
                    explicitNulls = false
                })
            }
            engine {
                addInterceptor { chain ->
                    val request = chain.request()
                    val (code, body) = responseFor(request)
                    Response.Builder()
                        .request(request)
                        .protocol(Protocol.HTTP_1_1)
                        .code(code)
                        .message("Test response")
                        .header("Content-Type", contentType)
                        .body(body.toResponseBody(contentType.toMediaType()))
                        .build()
                }
            }
        }
}
