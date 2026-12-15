package com.zxaion.flowmotion.export

import com.zxaion.flowmotion.core.model.EditorLayer
import com.zxaion.flowmotion.core.model.EditorProject
import com.zxaion.flowmotion.core.timeline.MotionMath

data class EvaluatedLayerTransform(
    val x: Float,
    val y: Float,
    val scaleX: Float,
    val scaleY: Float,
    val rotationDegrees: Float,
    val opacity: Float
)

/** Resolves animated local channels and the validated parent translation chain for one frame. */
object ExportTransformResolver {
    fun evaluate(project: EditorProject, layer: EditorLayer, frame: Int): EvaluatedLayerTransform {
        require(frame >= 0)
        val position = MotionMath.resolveWorldPosition(project.layers, layer.id, frame)
            ?: error("Invalid parent graph for layer '${layer.name}'.")
        return EvaluatedLayerTransform(
            x = position.x + layer.transform3D.x,
            y = position.y + layer.transform3D.y,
            scaleX = MotionMath.evaluate(layer.motion.scaleX, frame, layer.transform.scaleX),
            scaleY = MotionMath.evaluate(layer.motion.scaleY, frame, layer.transform.scaleY),
            rotationDegrees = MotionMath.evaluate(
                layer.motion.rotationDegrees, frame, layer.transform.rotationDegrees
            ) + layer.transform3D.rotationZ,
            opacity = MotionMath.evaluate(layer.motion.opacity, frame, layer.transform.opacity).coerceIn(0f, 1f)
        )
    }
}
