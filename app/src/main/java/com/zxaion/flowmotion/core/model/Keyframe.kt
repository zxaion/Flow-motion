package com.zxaion.flowmotion.core.model

enum class Interpolation { HOLD, LINEAR, EASE_IN, EASE_OUT, EASE_IN_OUT }

data class FloatKeyframe(
    val frame: Int,
    val value: Float,
    val interpolation: Interpolation = Interpolation.LINEAR
) {
    init { require(frame >= 0) }
}

data class AnimatedFloat(val keyframes: List<FloatKeyframe> = emptyList()) {
    init { require(keyframes.zipWithNext().all { (a, b) -> a.frame < b.frame }) }
}
