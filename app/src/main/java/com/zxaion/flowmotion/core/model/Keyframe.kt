package com.zxaion.flowmotion.core.model

enum class Interpolation { HOLD, LINEAR, EASE_IN, EASE_OUT, EASE_IN_OUT, CUBIC_SPLINE }

data class FloatKeyframe(
    val frame: Int,
    val value: Float,
    val interpolation: Interpolation = Interpolation.LINEAR
) {
    init {
        require(frame >= 0)
        require(value.isFinite())
    }
}

data class AnimatedFloat(val keyframes: List<FloatKeyframe> = emptyList()) {
    init { require(keyframes.zipWithNext().all { (a, b) -> a.frame < b.frame }) }
}

/** Per-layer animated channels. Empty channels use the layer's static transform value. */
data class LayerMotion(
    val x: AnimatedFloat = AnimatedFloat(),
    val y: AnimatedFloat = AnimatedFloat(),
    val scaleX: AnimatedFloat = AnimatedFloat(),
    val scaleY: AnimatedFloat = AnimatedFloat(),
    val rotationDegrees: AnimatedFloat = AnimatedFloat(),
    val opacity: AnimatedFloat = AnimatedFloat(),
    val trackingPoints: List<TrackPoint> = emptyList(),
    val anchor3D: Anchor3D? = null
)
