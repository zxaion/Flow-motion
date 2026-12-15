package com.zxaion.flowmotion.export

import com.zxaion.flowmotion.core.model.AnimatedFloat
import com.zxaion.flowmotion.core.model.EditorLayer
import com.zxaion.flowmotion.core.model.EditorProject
import com.zxaion.flowmotion.core.model.FloatKeyframe
import com.zxaion.flowmotion.core.model.LayerType
import com.zxaion.flowmotion.core.model.Transform2D
import com.zxaion.flowmotion.core.model.Transform3D
import org.junit.Assert.assertEquals
import org.junit.Test

class ExportTransformResolverTest {
    @Test
    fun evaluatesAnimatedChannelsAtRequestedFrame() {
        val layer = EditorLayer(
            id = "animated",
            name = "Animated",
            type = LayerType.SHAPE,
            transform = Transform2D(x = 10f, y = 20f),
            transform3D = Transform3D(x = 5f, y = -2f, rotationZ = 15f),
            motion = com.zxaion.flowmotion.core.model.LayerMotion(
                x = AnimatedFloat(listOf(FloatKeyframe(0, 10f), FloatKeyframe(10, 110f))),
                scaleX = AnimatedFloat(listOf(FloatKeyframe(0, 1f), FloatKeyframe(10, 3f))),
                rotationDegrees = AnimatedFloat(listOf(FloatKeyframe(0, 0f), FloatKeyframe(10, 90f))),
                opacity = AnimatedFloat(listOf(FloatKeyframe(0, 1f), FloatKeyframe(10, 0f)))
            )
        )
        val result = ExportTransformResolver.evaluate(EditorProject(layers = listOf(layer)), layer, 5)
        assertEquals(65f, result.x, 0.0001f)
        assertEquals(18f, result.y, 0.0001f)
        assertEquals(2f, result.scaleX, 0.0001f)
        assertEquals(1f, result.scaleY, 0.0001f)
        assertEquals(60f, result.rotationDegrees, 0.0001f)
        assertEquals(0.5f, result.opacity, 0.0001f)
    }

    @Test
    fun addsParentPositionToAnimatedChildPosition() {
        val parent = EditorLayer(
            id = "parent", name = "Parent", type = LayerType.NULL_OBJECT,
            transform = Transform2D(x = 100f, y = 200f)
        )
        val child = EditorLayer(
            id = "child", name = "Child", type = LayerType.SHAPE,
            transform = Transform2D(x = 15f, y = 25f),
            motion = com.zxaion.flowmotion.core.model.LayerMotion(
                x = AnimatedFloat(listOf(FloatKeyframe(0, 15f), FloatKeyframe(10, 35f)))
            ),
            parentLayerId = parent.id
        )
        val result = ExportTransformResolver.evaluate(EditorProject(layers = listOf(parent, child)), child, 10)
        assertEquals(135f, result.x, 0.0001f)
        assertEquals(225f, result.y, 0.0001f)
    }
}
