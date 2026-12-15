package com.zxaion.flowmotion.export

import android.content.Context
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import android.net.Uri
import com.zxaion.flowmotion.core.model.EditorLayer
import com.zxaion.flowmotion.core.model.EditorProject
import java.io.Closeable
import java.nio.ByteBuffer
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

/**
 * Remuxes an AAC source track without decoding/re-encoding its compressed samples.
 * Each project audio layer becomes a separate MP4 audio track; this is not a mixer.
 */
internal class AudioTrackMuxInput private constructor(
    private val extractor: MediaExtractor,
    val format: MediaFormat,
    private val layer: EditorLayer,
    private val settings: ExportSettings
) : Closeable {
    private var muxerTrackIndex: Int = -1

    fun addTrack(muxer: MediaMuxer) {
        check(muxerTrackIndex == -1) { "Audio track was already added to the muxer." }
        muxerTrackIndex = muxer.addTrack(format)
    }

    suspend fun writeSamples(muxer: MediaMuxer) {
        check(muxerTrackIndex >= 0) { "Audio track must be added before writing samples." }
        extractor.seekTo(0L, MediaExtractor.SEEK_TO_CLOSEST_SYNC)
        val endExclusive = (layer.endFrame + 1).coerceAtMost(settings.durationFrames)
        val activeFrames = (endExclusive - layer.startFrame).coerceAtLeast(0)
        val layerDurationUs = FrameScheduler.presentationTimeUs(activeFrames, settings.frameRate)
        val sourceLimitUs = layer.mediaDurationMs?.takeIf { it > 0L }
            ?.let { minOf(layerDurationUs, it * 1_000L) } ?: layerDurationUs
        val timelineOffsetUs = FrameScheduler.presentationTimeUs(layer.startFrame, settings.frameRate)
        val buffer = ByteBuffer.allocateDirect(MAX_SAMPLE_BYTES)
        val info = MediaCodecBufferInfoFactory.create()

        while (true) {
            currentCoroutineContext().ensureActive()
            val sampleTimeUs = extractor.sampleTime
            if (sampleTimeUs < 0L || sampleTimeUs >= sourceLimitUs) break
            buffer.clear()
            val size = extractor.readSampleData(buffer, 0)
            if (size < 0) break
            check(size <= buffer.capacity()) { "AAC sample exceeds the safe export buffer size." }
            buffer.position(0)
            buffer.limit(size)
            info.set(size, timelineOffsetUs + sampleTimeUs)
            muxer.writeSampleData(muxerTrackIndex, buffer, info.toAndroidBufferInfo())
            extractor.advance()
        }
    }

    override fun close() {
        runCatching { extractor.release() }
    }

    companion object {
        private const val MAX_SAMPLE_BYTES = 1024 * 1024

        fun openAll(context: Context, project: EditorProject, settings: ExportSettings): List<AudioTrackMuxInput> {
            val inputs = mutableListOf<AudioTrackMuxInput>()
            try {
                project.layers.asSequence()
                    .filter {
                        it.isVisible && it.type.name == "AUDIO" && it.mediaUri != null &&
                            it.startFrame < settings.durationFrames
                    }
                    .forEach { layer ->
                        val extractor = MediaExtractor()
                        try {
                            extractor.setDataSource(context, Uri.parse(requireNotNull(layer.mediaUri)), null)
                            val trackIndex = (0 until extractor.trackCount).firstOrNull { index ->
                                extractor.getTrackFormat(index).getString(MediaFormat.KEY_MIME)
                                    ?.startsWith("audio/") == true
                            } ?: error("No audio stream found for layer '${layer.name}'.")
                            val format = extractor.getTrackFormat(trackIndex)
                            val mime = format.getString(MediaFormat.KEY_MIME)
                            require(mime == MediaFormat.MIMETYPE_AUDIO_AAC) {
                                "Audio layer '${layer.name}' uses $mime. MP4 export currently supports AAC passthrough only."
                            }
                            extractor.selectTrack(trackIndex)
                            inputs += AudioTrackMuxInput(extractor, format, layer, settings)
                        } catch (error: Throwable) {
                            extractor.release()
                            throw error
                        }
                    }
                return inputs
            } catch (error: Throwable) {
                inputs.forEach { it.close() }
                throw error
            }
        }
    }
}

/** Small adapter so audio sample metadata is explicit and testable without Android codecs. */
private class MediaCodecBufferInfoFactory {
    companion object {
        fun create() = android.media.MediaCodec.BufferInfo()
    }
}

private fun android.media.MediaCodec.BufferInfo.set(size: Int, presentationTimeUs: Long) {
    offset = 0
    this.size = size
    this.presentationTimeUs = presentationTimeUs
    flags = 0
}
private fun android.media.MediaCodec.BufferInfo.toAndroidBufferInfo() = this
