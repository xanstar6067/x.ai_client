package com.adam.xai_client.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ModelPricingTest {
    @Test
    fun `formats image prices from xai usd ticks`() {
        assertEquals("$0.02", 200_000_000.toUsdPerImage())
        assertEquals("$0.04", 400_000_000.toUsdPerImage())
        assertEquals("$0.07", 700_000_000.toUsdPerImage())
    }

    @Test
    fun `retired chat models use grok 4_3 rates even with old catalog prices`() {
        val retiredIds = listOf(
            "grok-3",
            "grok-3-fast-latest",
            "grok-4-0709",
            "grok-4-latest",
            "grok-4-fast-reasoning",
            "grok-4-fast-non-reasoning",
            "grok-4-1-fast-reasoning",
            "grok-4-1-fast-non-reasoning"
        )
        for (id in retiredIds) {
            assertTrue(id.redirectsToGrok43())
            val original = AiModel(id = id, promptTextTokenPrice = 30_000, completionTextTokenPrice = 150_000)
            val pricedModel = original.withChatTokenPricing(id)
            assertEquals(id, original.id)
            assertEquals(1_250L, estimatedPromptCostMicros(1_000, pricedModel))
            assertEquals(3_540L, estimatedTokenUsageCostMicros(1_000, 1_000, 200, 0, pricedModel))
        }
    }

    @Test
    fun `grok 4_3 long context rates apply from 200K prompt tokens`() {
        val pricedModel = AiModel("grok-3").withChatTokenPricing("grok-3")

        assertEquals(249_998L, estimatedPromptCostMicros(199_999, pricedModel))
        assertEquals(500_000L, estimatedPromptCostMicros(200_000, pricedModel))
        assertEquals(502_900L, estimatedTokenUsageCostMicros(200_000, 1_000, 1_000, 0, pricedModel))
    }

    @Test
    fun `unrelated models keep their own pricing`() {
        for (id in listOf("grok-3-mini", "grok-4.20-reasoning", "grok-4.7", "grok-code-fast-1", "grok-imagine-image-pro")) {
            assertFalse(id.redirectsToGrok43())
            val pricedModel = AiModel(id, promptTextTokenPrice = 30_000).withChatTokenPricing(id)
            assertEquals(3_000L, estimatedPromptCostMicros(1_000, pricedModel))
        }
    }
}
