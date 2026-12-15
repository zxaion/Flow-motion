package com.zxaion.flowmotion.media

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WaveformMathTest {
    @Test
    fun mapsFirstMiddleAndLastFramesIntoExpectedBuckets() {
        assertEquals(0, WaveformMath.bucketIndex(0, 1_000, 100))
        assertEquals(50, WaveformMath.bucketIndex(500, 1_000, 100))
        assertEquals(99, WaveformMath.bucketIndex(999, 1_000, 100))
        assertEquals(99, WaveformMath.bucketIndex(2_000, 1_000, 100))
    }

    @Test
    fun accumulatesAbsoluteNormalizedPeakWithoutExceedingOne() {
        val peaks = FloatArray(2)
        WaveformMath.accumulatePeak(peaks, 0, -0.35f)
        WaveformMath.accumulatePeak(peaks, 0, 0.8f)
        WaveformMath.accumulatePeak(peaks, 1, 1.7f)
        assertEquals(0.8f, peaks[0], 0.0001f)
        assertEquals(1f, peaks[1], 0.0001f)
        assertTrue(peaks.all { it in 0f..1f })
    }
}
