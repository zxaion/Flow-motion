package com.zxaion.flowmotion.core.timeline

import com.zxaion.flowmotion.core.model.TrackPoint
import com.zxaion.flowmotion.core.model.AnimatedFloat
import com.zxaion.flowmotion.core.model.EditorLayer
import com.zxaion.flowmotion.core.model.FloatKeyframe
import com.zxaion.flowmotion.core.model.Interpolation
import com.zxaion.flowmotion.core.model.LayerType
import com.zxaion.flowmotion.core.model.Transform2D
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

    @Test fun keyframeEvaluationHonorsLinearAndHoldInterpolation() {
        val linear = AnimatedFloat(listOf(FloatKeyframe(0, 0f, Interpolation.LINEAR), FloatKeyframe(10, 10f)))
        assertEquals(5f, MotionMath.evaluate(linear, 5, -1f), 0.0001f)
        val hold = AnimatedFloat(listOf(FloatKeyframe(0, 2f, Interpolation.HOLD), FloatKeyframe(10, 8f)))
        assertEquals(2f, MotionMath.evaluate(hold, 5, -1f), 0.0001f)
        assertEquals(8f, MotionMath.evaluate(hold, 20, -1f), 0.0001f)
    }

    @Test fun parentPositionAccumulatesLocalOffsets() {
        val parent = EditorLayer(id = "parent", name = "Parent", type = LayerType.NULL_OBJECT,
            transform = Transform2D(x = 10f, y = 20f))
        val child = EditorLayer(id = "child", name = "Child", type = LayerType.SHAPE,
            transform = Transform2D(x = 3f, y = 4f), parentLayerId = "parent")
        val position = MotionMath.resolveWorldPosition(listOf(parent, child), "child", 0)
        assertEquals(13f, position!!.x, 0.0001f)
        assertEquals(24f, position.y, 0.0001f)
    }

    @Test fun smoothingKeepsFrameOrder() {
        val result = MotionMath.smooth(listOf(TrackPoint(2, 2f, 2f), TrackPoint(0, 0f, 0f)))
        assertEquals(listOf(0, 2), result.map { it.frame })
    }
}
