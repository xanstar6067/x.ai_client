package com.adam.xai_client.domain.usecase

import com.adam.xai_client.domain.model.MessageAttachment
import com.adam.xai_client.domain.model.MessageAttachmentKind
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.yield
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class ChatFailureTest {
    @get:Rule val folder = TemporaryFolder()

    @Test
    fun `cancelling while receiving allows suspending cleanup to finish`() = runBlocking {
        val started = CompletableDeferred<Unit>()
        val removed = mutableListOf<Long>()
        val job = launch {
            withPendingReply(create = { 42L }, discard = { yield(); removed.add(it) }) {
                started.complete(Unit)
                awaitCancellation()
            }
        }
        started.await()
        job.cancelAndJoin()
        assertEquals(listOf(42L), removed)
    }

    @Test
    fun `cancellation during insert discards the committed row without starting a request`() = runBlocking {
        val inserting = CompletableDeferred<Unit>()
        val commit = CompletableDeferred<Long>()
        val removed = mutableListOf<Long>()
        val job = launch {
            withPendingReply(
                create = {
                    inserting.complete(Unit)
                    commit.await()
                },
                discard = { removed.add(it) }
            ) { error("Unexpected request") }
        }
        inserting.await()
        job.cancel()
        commit.complete(7L)
        job.join()
        assertEquals(listOf(7L), removed)
    }

    @Test
    fun `failed reply is discarded exactly once and completed reply is retained`() = runBlocking {
        val error = IllegalStateException("broken stream")
        val removed = mutableListOf<Long>()
        val failure = runCatching {
            withPendingReply({ 1L }, { removed.add(it) }) { throw error }
        }.exceptionOrNull()
        assertSame(error, failure)
        withPendingReply({ 2L }, { removed.add(it) }) { assertEquals(2L, it) }
        assertEquals(listOf(1L), removed)
    }

    @Test
    fun `unreadable attachments never silently become empty request parts`() = runBlocking {
        for (kind in listOf(MessageAttachmentKind.IMAGE, MessageAttachmentKind.DOCUMENT)) {
            val file = File(folder.root, kind.name)
            val attachment = MessageAttachment(kind, "source-$kind", "application/octet-stream", file.path, 3)
            for (badPath in listOf(file, folder.root, folder.newFile())) {
                val failure = runCatching {
                    attachment.copy(filePath = badPath.path).readChatBytes()
                }.exceptionOrNull()
                assertTrue(failure is UserFacingException)
                assertTrue(failure!!.message!!.contains(attachment.displayName))
            }
            val bytes = byteArrayOf(1, 2, 3)
            file.writeBytes(bytes)
            assertArrayEquals(bytes, attachment.readChatBytes())
        }
    }
}
