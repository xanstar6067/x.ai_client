package com.adam.xai_client.domain.usecase

import com.adam.xai_client.data.local.database.RoomConverters
import com.adam.xai_client.data.remote.api.TokenUsage
import com.adam.xai_client.domain.model.AiModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MessageUsageTest {
    private val model = AiModel("example", promptTextTokenPrice = 10_000, completionTextTokenPrice = 20_000)

    @Test
    fun storedUsageKeepsApiTotalAndExactTicks() {
        val usage = TokenUsage(100, 25, 130, 60, 5, 2).toMessageUsage(123_456L, model)
        val converters = RoomConverters()
        assertEquals(usage, converters.stringToUsage(converters.usageToString(usage)))
        assertNull(converters.stringToUsage(null))
        assertEquals(130, usage.totalTokens)
        assertEquals(0.6f, usage.cacheFraction, 0.0001f)
        assertEquals(123_456L, usage.costInUsdTicks)
        assertEquals(12L, usage.costMicros)
        assertNull(usage.estimatedCostMicros)
    }

    @Test
    fun zeroChargeAndMissingChargeAreDistinct() {
        val tokens = TokenUsage(promptTokens = 10, completionTokens = 3)
        val free = tokens.toMessageUsage(0L, model)
        assertEquals(0L, free.costMicros)
        assertNull(free.estimatedCostMicros)
        val estimate = tokens.toMessageUsage(null, model)
        assertEquals(16L, estimate.estimatedCostMicros)
        assertEquals(13, estimate.totalTokens)
        assertEquals(0f, TokenUsage().toMessageUsage(null, null).cacheFraction, 0f)
    }
}
