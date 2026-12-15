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
    fun evaluate(project: EditorProject, layer: EditorLayer, frame: Int): EvaluatedLayerTransform =
        evaluateAll(project, frame)[layer.id]
            ?: error("Layer '${layer.name}' does not belong to the project.")

    /** Resolves every layer in O(layer count), memoizing parent positions for the frame. */
    fun evaluateAll(project: EditorProject, frame: Int): Map<String, EvaluatedLayerTransform> {
        require(frame >= 0)
        val byId = project.layers.associateBy { it.id }
        require(byId.size == project.layers.size) { "Project contains duplicate layer IDs." }
        val positions = mutableMapOf<String, Pair<Float, Float>>()
        val visiting = mutableSetOf<String>()

        fun resolvePosition(layerId: String): Pair<Float, Float> {
            positions[layerId]?.let { return it }
            val layer = byId[layerId] ?: error("Parent layer '$layerId' does not exist.")
            check(visiting.add(layerId)) { "Layer parent graph contains a cycle at '$layerId'." }
            val localX = MotionMath.evaluate(layer.motion.x, frame, layer.transform.x) + layer.transform3D.x
            val localY = MotionMath.evaluate(layer.motion.y, frame, layer.transform.y) + layer.transform3D.y
            val result = layer.parentLayerId?.let { parentId ->
                val parent = resolvePosition(parentId)
                (parent.first + localX) to (parent.second + localY)
            } ?: (localX to localY)
            visiting.remove(layerId)
            positions[layerId] = result
            return result
        }

        return project.layers.associate { layer ->
            val position = resolvePosition(layer.id)
            layer.id to EvaluatedLayerTransform(
                x = position.first,
                y = position.second,
                scaleX = MotionMath.evaluate(layer.motion.scaleX, frame, layer.transform.scaleX),
                scaleY = MotionMath.evaluate(layer.motion.scaleY, frame, layer.transform.scaleY),
                rotationDegrees = MotionMath.evaluate(
                    layer.motion.rotationDegrees, frame, layer.transform.rotationDegrees
                ) + layer.transform3D.rotationZ,
                opacity = MotionMath.evaluate(layer.motion.opacity, frame, layer.transform.opacity).coerceIn(0f, 1f)
            )
        }
    }
}
