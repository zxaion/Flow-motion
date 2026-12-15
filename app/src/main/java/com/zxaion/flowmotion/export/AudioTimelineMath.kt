package com.zxaion.flowmotion.export

object AudioTimelineMath {
    fun timelineOffsetUs(layerStartFrame: Int, frameRate: Int): Long {
        require(layerStartFrame >= 0)
        return FrameScheduler.presentationTimeUs(layerStartFrame, frameRate)
    }

    fun clipDurationUs(
        layerStartFrame: Int,
        layerEndFrame: Int,
        projectDurationFrames: Int,
        mediaDurationMs: Long?,
        frameRate: Int
    ): Long {
        require(layerStartFrame >= 0 && layerEndFrame >= layerStartFrame)
        require(projectDurationFrames > 0)
        val endExclusive = (layerEndFrame + 1).coerceAtMost(projectDurationFrames)
        val activeFrames = (endExclusive - layerStartFrame).coerceAtLeast(0)
        val timelineDuration = FrameScheduler.presentationTimeUs(activeFrames, frameRate)
        return mediaDurationMs?.takeIf { it > 0L }?.let { minOf(timelineDuration, it * 1_000L) }
            ?: timelineDuration
    }

    fun presentationTimeUs(layerStartFrame: Int, sourceTimeUs: Long, frameRate: Int): Long {
        require(sourceTimeUs >= 0L)
        return timelineOffsetUs(layerStartFrame, frameRate) + sourceTimeUs
    }
}
