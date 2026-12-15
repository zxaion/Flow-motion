package com.zxaion.flowmotion.core.model

import java.util.UUID

data class EditorProject(
    val id: String = UUID.randomUUID().toString(),
    val name: String = "Untitled Project",
    val width: Int = 1080,
    val height: Int = 1920,
    val frameRate: Int = 30,
    val durationFrames: Int = 300,
    val backgroundColor: String = "#FF000000",
    val layers: List<EditorLayer> = emptyList()
) {
    init {
        require(width > 0 && height > 0)
        require(frameRate in 1..240)
        require(durationFrames > 0)
        require(backgroundColor.matches(Regex("^#[0-9A-Fa-f]{6}([0-9A-Fa-f]{2})?$")))
    }
}
