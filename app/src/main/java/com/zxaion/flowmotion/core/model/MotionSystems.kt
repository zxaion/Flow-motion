package com.zxaion.flowmotion.core.model

/** Normalized preview-space point in the range 0..1. */
data class TrackPoint(
    val frame: Int,
    val x: Float,
    val y: Float,
    val confidence: Float = 1f
) {
    init {
        require(frame >= 0)
        require(x.isFinite() && y.isFinite())
        require(confidence in 0f..1f)
    }
}

data class Anchor3D(
    val id: String,
    val name: String,
    val x: Float = 0f,
    val y: Float = 0f,
    val z: Float = 0f
) {
    init {
        require(id.isNotBlank())
        require(name.isNotBlank())
        require(x.isFinite() && y.isFinite() && z.isFinite())
    }
}

/** A parent relationship is evaluated as parent transform + local transform. */
data class LayerConstraint(
    val childLayerId: String,
    val parentLayerId: String
) {
    init {
        require(childLayerId.isNotBlank() && parentLayerId.isNotBlank())
        require(childLayerId != parentLayerId) { "A layer cannot parent itself." }
    }
}

/** AI implementations are optional. Manual tracking remains available without a model. */
fun interface TrackingProvider {
    suspend fun track(
        frame: Int,
        image: android.graphics.Bitmap,
        previousPoint: TrackPoint?
    ): TrackPoint?
}
