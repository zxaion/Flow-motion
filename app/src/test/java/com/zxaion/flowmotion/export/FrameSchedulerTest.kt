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

    @Test(expected = IllegalArgumentException::class)
    fun rejectsInvalidFrameRate() {
        FrameScheduler.presentationTimeUs(1, 0)
    }
}
