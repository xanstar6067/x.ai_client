package com.adam.xai_client.domain.usecase

import com.adam.xai_client.data.remote.api.ChatStreamDelta
import com.adam.xai_client.data.remote.client.XaiApiException
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test

class ResponseContinuationTest {
    @Test
    fun missingResponseReplaysOnce() = runBlocking {
        var retries = 0
        val answer = ChatStreamDelta(content = "Восстановленный ответ", responseId = "new-id")
        val output = flow<ChatStreamDelta> { throw XaiApiException(404, "Response not found") }
            .recoverMissingPreviousResponse {
                retries++
                flowOf(answer)
            }
            .toList()

        assertEquals(1, retries)
        assertEquals(listOf(answer), output)
    }

    @Test
    fun missingResponseDuringReplayIsPropagated() = runBlocking {
        val replayError = XaiApiException(404, "Model not found")
        val failure = runCatching {
            flow<ChatStreamDelta> { throw XaiApiException(404, "Response not found") }
                .recoverMissingPreviousResponse { flow { throw replayError } }
                .toList()
        }.exceptionOrNull()

        assertSame(replayError, failure)
    }

    @Test
    fun authorizationErrorDoesNotReplay() = runBlocking {
        val apiError = XaiApiException(401, "Unauthorized")
        val failure = runCatching {
            flow<ChatStreamDelta> { throw apiError }
                .recoverMissingPreviousResponse { error("Unexpected replay") }
                .toList()
        }.exceptionOrNull()

        assertSame(apiError, failure)
    }

    @Test
    fun errorAfterResponseStartedDoesNotReplay() = runBlocking {
        val apiError = XaiApiException(404, "Response not found")
        val failure = runCatching {
            flow {
                emit(ChatStreamDelta(content = "Partial answer"))
                throw apiError
            }.recoverMissingPreviousResponse { error("Unexpected replay") }.toList()
        }.exceptionOrNull()

        assertSame(apiError, failure)
    }
}
