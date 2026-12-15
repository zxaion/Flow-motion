package com.zxaion.flowmotion.core.timeline

import com.zxaion.flowmotion.core.model.AnimatedFloat
import com.zxaion.flowmotion.core.model.Interpolation
import kotlin.math.pow

/** Deterministic scalar keyframe evaluation using integer frame positions. */
object TimelineMath {
    fun evaluate(track: AnimatedFloat, frame: Int, fallback: Float = 0f): Float {
        val keys = track.keyframes
        if (keys.isEmpty()) return fallback
        if (frame <= keys.first().frame) return keys.first().value
        if (frame >= keys.last().frame) return keys.last().value
        val rightIndex = keys.indexOfFirst { it.frame >= frame }
        val left = keys[rightIndex - 1]
        val right = keys[rightIndex]
        if (left.interpolation == Interpolation.HOLD) return left.value
        val rawT = (frame - left.frame).toFloat() / (right.frame - left.frame)
        val t = when (left.interpolation) {
            Interpolation.HOLD -> 0f
            Interpolation.LINEAR -> rawT
            Interpolation.EASE_IN -> rawT.pow(2)
            Interpolation.EASE_OUT -> 1f - (1f - rawT).pow(2)
            Interpolation.EASE_IN_OUT -> if (rawT < 0.5f) {
                2f * rawT.pow(2)
            } else {
                1f - (-2f * rawT + 2f).pow(2) / 2f
            }
            Interpolation.CUBIC_SPLINE -> {
                val p0 = keys[(rightIndex - 2).coerceAtLeast(0)].value
                val p1 = left.value
                val p2 = right.value
                val p3 = keys[(rightIndex + 1).coerceAtMost(keys.lastIndex)].value
                val t2 = rawT * rawT
                val t3 = t2 * rawT
                0.5f * (
                    2f * p1 + (-p0 + p2) * rawT +
                        (2f * p0 - 5f * p1 + 4f * p2 - p3) * t2 +
                        (-p0 + 3f * p1 - 3f * p2 + p3) * t3
                    )
            }
        }
        return left.value + (right.value - left.value) * t
    }
}
