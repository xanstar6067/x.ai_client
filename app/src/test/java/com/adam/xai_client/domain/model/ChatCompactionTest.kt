package com.adam.xai_client.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ChatCompactionTest {
    @Test
    fun summaryIsKeptOutsideMessageLimitAndCannotCrossBranches() {
        val early = message(1)
        val boundary = message(2)
        val summary = ChatCompaction(1, boundary.id, "Summary", 3)
        val branch = listOf(early, boundary, message(3), message(4))

        val limited = branch.withCompactedContext(listOf(summary), messageLimit = 1)
        assertEquals(summary, limited.summary)
        assertEquals(listOf(4L), limited.messages.map { it.id })
        assertEquals(listOf(3L, 4L), branch.withCompactedContext(listOf(summary)).messages.map { it.id })

        val alternate = listOf(early, message(5))
        assertNull(alternate.withCompactedContext(listOf(summary)).summary)
        assertEquals(alternate, alternate.withCompactedContext(listOf(summary)).messages)
    }

    @Test
    fun deepestBoundaryWinsAndUndoFallsBackToPreviousBoundary() {
        val branch = (1L..4L).map(::message)
        val laterBoundary = ChatCompaction(1, 3, "Farther down the branch", 7)
        val earlierBoundary = ChatCompaction(2, 1, "Created later at an ancestor", 7)

        val active = branch.withCompactedContext(listOf(laterBoundary, earlierBoundary))
        assertEquals(laterBoundary, active.summary)
        assertEquals(listOf(4L), active.messages.map { it.id })

        val afterUndo = branch.withCompactedContext(listOf(earlierBoundary))
        assertEquals(earlierBoundary, afterUndo.summary)
        assertEquals(listOf(2L, 3L, 4L), afterUndo.messages.map { it.id })
    }

    private fun message(id: Long) = Message(
        id = id,
        chatId = 1,
        role = MessageRole.USER,
        content = "Message $id",
        createdAt = id
    )
}
