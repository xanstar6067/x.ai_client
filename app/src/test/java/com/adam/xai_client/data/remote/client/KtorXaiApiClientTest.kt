package com.adam.xai_client.data.remote.client

import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.serialization.kotlinx.json.json
import kotlinx.coroutines.runBlocking
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class KtorXaiApiClientTest {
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
        HttpClient(OkHttp) {
            install(ContentNegotiation) { json() }
            engine {
                addInterceptor { chain ->
                    val request = chain.request()
                    val (code, body) = when (request.url.encodedPath) {
                        "/v1/language-models" -> 200 to """{"models":[{"id":"grok-test"}]}"""
                        "/v1/image-generation-models" -> imageResponse
                        "/v1/video-generation-models" -> videoResponse
                        else -> error("Unexpected request to ${request.url}")
                    }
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
