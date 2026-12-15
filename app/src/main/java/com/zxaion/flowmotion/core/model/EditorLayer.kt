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

data class EditorLayer(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val type: LayerType,
    val startFrame: Int = 0,
    val endFrame: Int = 150,
    val transform: Transform2D = Transform2D(),
    val isVisible: Boolean = true,
    val isLocked: Boolean = false
) {
    init {
        require(startFrame >= 0)
        require(endFrame >= startFrame)
        require(transform.opacity in 0f..1f)
    }
}
