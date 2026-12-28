package com.adam.xai_client.ui.videos

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VideoGenerationSettingsTest {
    @Test
    fun `1080p is available for Video 1 5 and switching to the old model uses 720p`() {
        val state = VideoGenerationUiState(
            selectedModelId = "grok-imagine-video-1.5-2026-05-30",
            preferredResolution = "1080p"
        )
        val lite = state.copy(selectedModelId = "grok-imagine-video-1.5-lite")
        val oldModel = state.copy(selectedModelId = "grok-imagine-video")

        assertTrue("1080p" in state.resolutionOptions)
        assertEquals("1080p", state.resolution)
        assertEquals("1080p", lite.resolution)
        assertFalse("1080p" in oldModel.resolutionOptions)
        assertEquals("720p", oldModel.resolution)
    }
}
