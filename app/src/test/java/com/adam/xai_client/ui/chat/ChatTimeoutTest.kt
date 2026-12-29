package com.adam.xai_client.ui.chat

import com.adam.xai_client.domain.usecase.UserFacingException
import com.adam.xai_client.ui.components.toUserMessage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ChatTimeoutTest {
    @Test
    fun `timeout is visible to the user`() = runBlocking {
        val failure = runCatching { withChatTimeout(25) { awaitCancellation() } }.exceptionOrNull()
        assertTrue(failure is UserFacingException)
        assertTrue(failure!!.toUserMessage().contains("Время ожидания"))
    }

    @Test
    fun `manual cancellation is not a timeout`() = runBlocking {
        val started = CompletableDeferred<Unit>()
        var failure: Throwable? = null
        val job = launch {
            failure = runCatching {
                withChatTimeout(5000) {
                    started.complete(Unit)
                    awaitCancellation()
                }
            }.exceptionOrNull()
        }
        started.await()
        job.cancelAndJoin()
        assertTrue(failure is CancellationException)
        assertEquals(42L, withChatTimeout(5000) { 42L })
    }
}
