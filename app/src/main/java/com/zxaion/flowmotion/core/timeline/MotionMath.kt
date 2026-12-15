package com.zxaion.flowmotion.core.timeline

import com.zxaion.flowmotion.core.model.TrackPoint
import kotlin.math.max
import kotlin.math.min

object MotionMath {
    /** Centered moving-average smoothing. Window is clamped to an odd positive value. */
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

    /** Validates a parent map and rejects cycles before it reaches the composition graph. */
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
