package com.zxaion.flowmotion.export

import com.zxaion.flowmotion.core.model.EditorProject

enum class ExportPreset(val label: String, val width: Int, val height: Int, val bitrate: Int) {
    HD_720("720p", 720, 1280, 6_000_000),
    FULL_HD_1080("1080p", 1080, 1920, 12_000_000);

    fun settings(project: EditorProject): ExportSettings = ExportSettings(
        width = width,
        height = height,
        frameRate = project.frameRate,
        durationFrames = project.durationFrames,
        bitRate = bitrate
    )
}

data class ExportSettings(
    val width: Int,
    val height: Int,
    val frameRate: Int,
    val durationFrames: Int,
    val bitRate: Int
) {
    init {
        require(width >= 2 && width % 2 == 0)
        require(height >= 2 && height % 2 == 0)
        require(frameRate in 1..60)
        require(durationFrames > 0)
        require(bitRate >= 250_000)
    }

    companion object {
        fun fromProject(project: EditorProject, preset: ExportPreset) = preset.settings(project)
    }
}

data class ExportProgress(
    val completedFrames: Int,
    val totalFrames: Int
) {
    val fraction: Float
        get() = if (totalFrames == 0) 0f else completedFrames.toFloat() / totalFrames
}

data class ExportReport(
    val uri: android.net.Uri,
    val width: Int,
    val height: Int,
    val frameRate: Int,
    val frameCount: Int,
    val durationMs: Long
)

object FrameScheduler {
    fun presentationTimeUs(frameIndex: Int, frameRate: Int): Long {
        require(frameIndex >= 0)
        require(frameRate in 1..240)
        return frameIndex.toLong() * 1_000_000L / frameRate
    }

    fun frameCount(durationFrames: Int): Int {
        require(durationFrames > 0)
        return durationFrames
    }
}
