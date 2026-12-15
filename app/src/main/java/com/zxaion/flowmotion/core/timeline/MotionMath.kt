package com.zxaion.flowmotion.core.timeline

import com.zxaion.flowmotion.core.model.AnimatedFloat
import com.zxaion.flowmotion.core.model.EditorLayer
import com.zxaion.flowmotion.core.model.Interpolation
import com.zxaion.flowmotion.core.model.TrackPoint
import kotlin.math.max
import kotlin.math.min

data class ResolvedPosition(val x: Float, val y: Float)

object MotionMath {
    fun smooth(points: List<TrackPoint>, requestedWindow: Int = 5): List<TrackPoint> {
        if (points.size < 3) return points.sortedBy { it.frame }
        val window = max(1, requestedWindow).let { if (it % 2 == 0) it + 1 else it }
        val radius = window / 2
        val ordered = points.sortedBy { it.frame }
        return ordered.mapIndexed { index, point ->
            val from = max(0, index - radius)
            val to = min(ordered.lastIndex, index + radius)
            val sample = ordered.subList(from, to + 1)
            point.copy(
                x = sample.map { it.x }.average().toFloat(),
                y = sample.map { it.y }.average().toFloat(),
                confidence = sample.map { it.confidence }.average().toFloat()
            )
        }
    }

    /** The left keyframe controls interpolation for its outgoing segment. */
    fun evaluate(track: AnimatedFloat, frame: Int, fallback: Float): Float {
        val keys = track.keyframes
        if (keys.isEmpty()) return fallback
        if (frame <= keys.first().frame) return keys.first().value
        if (frame >= keys.last().frame) return keys.last().value
        val rightIndex = keys.indexOfFirst { it.frame >= frame }
        val left = keys[rightIndex - 1]
        val right = keys[rightIndex]
        val raw = (frame - left.frame).toFloat() / (right.frame - left.frame).toFloat()
        val t = when (left.interpolation) {
            Interpolation.HOLD -> 0f
            Interpolation.LINEAR -> raw
            Interpolation.EASE_IN -> raw * raw
            Interpolation.EASE_OUT -> 1f - (1f - raw) * (1f - raw)
            Interpolation.EASE_IN_OUT, Interpolation.CUBIC_SPLINE -> raw * raw * (3f - 2f * raw)
        }
        return left.value + (right.value - left.value) * t
    }

    /** Resolves local animated X/Y through the parent chain; invalid graphs return null. */
    fun resolveWorldPosition(layers: List<EditorLayer>, layerId: String, frame: Int): ResolvedPosition? {
        val byId = layers.associateBy { it.id }
        if (byId.size != layers.size) return null
        val visiting = mutableSetOf<String>()
        fun resolve(id: String): ResolvedPosition? {
            val layer = byId[id] ?: return null
            if (!visiting.add(id)) return null
            val localX = evaluate(layer.motion.x, frame, layer.transform.x)
            val localY = evaluate(layer.motion.y, frame, layer.transform.y)
            val result = layer.parentLayerId?.let { parentId ->
                val parent = resolve(parentId) ?: return null
                ResolvedPosition(parent.x + localX, parent.y + localY)
            } ?: ResolvedPosition(localX, localY)
            visiting.remove(id)
            return result
        }
        return resolve(layerId)
    }

    fun validateConstraints(constraints: List<Pair<String, String>>): Boolean {
        val parentByChild = constraints.toMap()
        if (parentByChild.size != constraints.size) return false
        for (child in parentByChild.keys) {
            val visited = mutableSetOf<String>()
            var current: String? = child
            while (current != null) {
                if (!visited.add(current)) return false
                current = parentByChild[current]
            }
        }
        return true
    }
}
