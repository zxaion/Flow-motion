package com.zxaion.flowmotion.core.model

import java.util.UUID

enum class LayerType { FOOTAGE, IMAGE, TEXT, SHAPE, AUDIO, NULL_OBJECT, CAMERA }

data class Transform2D(
    val x: Float = 0f,
    val y: Float = 0f,
    val scaleX: Float = 1f,
    val scaleY: Float = 1f,
    val rotationDegrees: Float = 0f,
    val opacity: Float = 1f
)

data class Transform3D(
    val x: Float = 0f,
    val y: Float = 0f,
    val z: Float = 0f,
    val rotationX: Float = 0f,
    val rotationY: Float = 0f,
    val rotationZ: Float = 0f
) {
    init {
        require(listOf(x, y, z, rotationX, rotationY, rotationZ).all { it.isFinite() })
    }
}

data class EditorLayer(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val type: LayerType,
    val startFrame: Int = 0,
    val endFrame: Int = 150,
    val transform: Transform2D = Transform2D(),
    val transform3D: Transform3D = Transform3D(),
    val motion: LayerMotion = LayerMotion(),
    val parentLayerId: String? = null,
    val isVisible: Boolean = true,
    val isLocked: Boolean = false,
    val mediaUri: String? = null,
    val mediaMimeType: String? = null,
    val mediaDurationMs: Long? = null
) {
    init {
        require(startFrame >= 0)
        require(endFrame >= startFrame)
        require(transform.opacity in 0f..1f)
        require(parentLayerId != id) { "A layer cannot parent itself." }
        require(mediaUri == null || mediaUri.length <= 4_096)
        require(mediaMimeType == null || mediaMimeType.length <= 128)
        require(mediaDurationMs == null || mediaDurationMs >= 0L)
    }
}
