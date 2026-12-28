package com.adam.xai_client.data.remote.client

import com.adam.xai_client.domain.model.ImageGenerationOptions
import com.adam.xai_client.domain.model.ImageQuality
import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.serialization.kotlinx.json.json
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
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
    fun `Image 2 sends quality for generation and editing and legacy omits it`() = runBlocking {
        val requests = mutableListOf<Request>()
        mockClient { request ->
            requests.add(request)
            200 to """{"data":[{"b64_json":"AA=="}]}"""
        }.use { client ->
            val api = KtorXaiApiClient(client)
            val options = ImageGenerationOptions(
                modelId = "grok-imagine-image-2.0",
                prompt = "A landscape",
                quality = ImageQuality.MEDIUM
            )
            api.generateImage("test", "https://example.test/v1", options)
            api.generateImage(
                "test", "https://example.test/v1",
                options.copy(sourceImageUrl = "https://example.test/input.png", quality = ImageQuality.LOW)
            )
            api.generateImage("test", "https://example.test/v1", options.copy(modelId = "grok-imagine-image"))
        }

        assertEquals(
            listOf("/v1/images/generations", "/v1/images/edits", "/v1/images/generations"),
            requests.map { it.url.encodedPath }
        )
        val qualities = requests.map { request ->
            val buffer = Buffer()
            checkNotNull(request.body).writeTo(buffer)
            Json.parseToJsonElement(buffer.readUtf8()).jsonObject["quality"]?.jsonPrimitive?.content
        }
        assertEquals("medium", qualities[0])
        assertEquals("low", qualities[1])
        assertNull(qualities[2])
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

    private fun mockClient(responseFor: (Request) -> Pair<Int, String>) =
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
                        .header("Content-Type", "application/json")
                        .body(body.toResponseBody("application/json".toMediaType()))
                        .build()
                }
            }
        }
}
