package com.zxaion.flowmotion.export

import org.junit.Assert.assertEquals
import org.junit.Test

class FrameSchedulerTest {
    @Test
    fun timestampsAreMonotonicAndFrameRateBased() {
        assertEquals(0L, FrameScheduler.presentationTimeUs(0, 30))
        assertEquals(33_333L, FrameScheduler.presentationTimeUs(1, 30))
        assertEquals(1_000_000L, FrameScheduler.presentationTimeUs(30, 30))
    }

    @Test
    fun frameCountMatchesExclusiveDurationFrames() {
        assertEquals(300, FrameScheduler.frameCount(300))
    }

    @Test
    fun exportPresetUsesProjectFrameRateAndDuration() {
        val project = com.zxaion.flowmotion.core.model.EditorProject(frameRate = 24, durationFrames = 240)
        val settings = ExportSettings.fromProject(project, ExportPreset.HD_720)
        assertEquals(720, settings.width)
        assertEquals(1280, settings.height)
        assertEquals(24, settings.frameRate)
        assertEquals(240, settings.durationFrames)
    }

    @Test
    fun audioSamplesAreOffsetToLayerStartAndClippedToLayerRange() {
        assertEquals(2_000_000L, AudioTimelineMath.presentationTimeUs(60, 0L, 30))
        assertEquals(2_250_000L, AudioTimelineMath.presentationTimeUs(60, 250_000L, 30))
        assertEquals(1_000_000L, AudioTimelineMath.clipDurationUs(30, 59, 300, 2_000L, 30))
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsInvalidFrameRate() {
        FrameScheduler.presentationTimeUs(1, 0)
    }
}
