package com.zxaion.flowmotion.core.timeline

import com.zxaion.flowmotion.core.model.AnimatedFloat
import com.zxaion.flowmotion.core.model.FloatKeyframe
import com.zxaion.flowmotion.core.model.Interpolation
import org.junit.Assert.assertEquals
import org.junit.Test

class TimelineMathTest {
    @Test
    fun emptyTrackUsesFallback() {
        assertEquals(7f, TimelineMath.evaluate(AnimatedFloat(), 12, 7f))
    }

    @Test
    fun clampsBeforeAndAfterKeyframeRange() {
        val track = AnimatedFloat(listOf(FloatKeyframe(10, 2f), FloatKeyframe(20, 8f)))
        assertEquals(2f, TimelineMath.evaluate(track, 0))
        assertEquals(8f, TimelineMath.evaluate(track, 30))
    }

    @Test
    fun linearlyInterpolatesBetweenKeys() {
        val track = AnimatedFloat(listOf(
            FloatKeyframe(0, 0f, Interpolation.LINEAR),
            FloatKeyframe(10, 100f)
        ))
        assertEquals(50f, TimelineMath.evaluate(track, 5))
    }

    @Test
    fun holdKeepsPreviousValueUntilNextKey() {
        val track = AnimatedFloat(listOf(
            FloatKeyframe(0, 3f, Interpolation.HOLD),
            FloatKeyframe(10, 9f)
        ))
        assertEquals(3f, TimelineMath.evaluate(track, 7))
        assertEquals(9f, TimelineMath.evaluate(track, 10))
    }

    @Test
    fun cubicSplinePassesThroughSegmentEndpoints() {
        val track = AnimatedFloat(listOf(
            FloatKeyframe(0, 0f, Interpolation.CUBIC_SPLINE),
            FloatKeyframe(10, 10f),
            FloatKeyframe(20, 20f)
        ))
        assertEquals(0f, TimelineMath.evaluate(track, 0))
        assertEquals(10f, TimelineMath.evaluate(track, 10))
        assertEquals(5f, TimelineMath.evaluate(track, 5), 0.0001f)
    }
}
