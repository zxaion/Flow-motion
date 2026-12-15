package com.zxaion.flowmotion.core.timeline

import com.zxaion.flowmotion.core.model.TrackPoint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MotionMathTest {
    @Test fun smoothingReducesSinglePointJitter() {
        val points = listOf(
            TrackPoint(0, 0f, 0f),
            TrackPoint(1, 1f, 1f),
            TrackPoint(2, 0f, 0f)
        )
        val result = MotionMath.smooth(points, 3)
        assertEquals(1f / 3f, result[1].x, 0.0001f)
        assertEquals(1f / 3f, result[1].y, 0.0001f)
    }

    @Test fun constraintValidationRejectsCycles() {
        assertTrue(MotionMath.validateConstraints(listOf("child" to "parent")))
        assertFalse(MotionMath.validateConstraints(listOf("a" to "b", "b" to "a")))
    }

    @Test fun smoothingKeepsFrameOrder() {
        val result = MotionMath.smooth(listOf(TrackPoint(2, 2f, 2f), TrackPoint(0, 0f, 0f)))
        assertEquals(listOf(0, 2), result.map { it.frame })
    }
}
