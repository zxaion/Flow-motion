package com.zxaion.flowmotion.media

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.util.LruCache
import com.zxaion.flowmotion.core.model.EditorLayer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.max

/** Bounded in-memory thumbnail cache. Bitmap memory is accounted in KiB. */
object MediaThumbnailCache {
    private const val MAX_CACHE_KB = 24 * 1024
    private const val MAX_EDGE = 720
    private val cache = object : LruCache<String, Bitmap>(MAX_CACHE_KB) {
        override fun sizeOf(key: String, value: Bitmap): Int =
            (value.allocationByteCount / 1024).coerceAtLeast(1)
    }

    suspend fun load(context: Context, uri: Uri, isVideo: Boolean): Bitmap? = withContext(Dispatchers.IO) {
        val key = "${if (isVideo) "video" else "image"}:${uri}"
        synchronized(cache) { cache.get(key)?.let { return@withContext it } }
        val bitmap = if (isVideo) {
            val retriever = MediaMetadataRetriever()
            try {
                retriever.setDataSource(context, uri)
                retriever.getFrameAtTime(0L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)?.let(::scaleDown)
            } catch (_: Exception) {
                null
            } finally {
                retriever.release()
            }
        } else {
            decodeImage(context, uri)
        }
        if (bitmap != null) {
            synchronized(cache) {
                val existing = cache.get(key)
                if (existing != null) {
                    if (existing !== bitmap && !bitmap.isRecycled) bitmap.recycle()
                    return@withContext existing
                }
                cache.put(key, bitmap)
            }
        }
        bitmap
    }

    /** Drops retained thumbnails when Android reports memory pressure. */
    fun trimMemory() {
        synchronized(cache) { cache.trimToSize(MAX_CACHE_KB / 4) }
    }

    fun clear() {
        synchronized(cache) { cache.evictAll() }
    }

    private fun decodeImage(context: Context, uri: Uri): Bitmap? {
        val resolver = context.contentResolver
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        var sample = 1
        while (bounds.outWidth / sample > MAX_EDGE * 2 || bounds.outHeight / sample > MAX_EDGE * 2) sample *= 2
        val options = BitmapFactory.Options().apply {
            inSampleSize = sample
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        return resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) }?.let(::scaleDown)
    }

    private fun scaleDown(bitmap: Bitmap): Bitmap {
        val largest = max(bitmap.width, bitmap.height)
        if (largest <= MAX_EDGE) return bitmap
        val ratio = MAX_EDGE.toFloat() / largest
        val scaled = Bitmap.createScaledBitmap(
            bitmap,
            (bitmap.width * ratio).toInt().coerceAtLeast(1),
            (bitmap.height * ratio).toInt().coerceAtLeast(1),
            true
        )
        if (scaled !== bitmap) bitmap.recycle()
        return scaled
    }
}

/** Project-scoped media index; one library entry is kept per persisted source URI. */
object MediaLibraryIndex {
    fun uniqueAssets(layers: List<EditorLayer>): List<EditorLayer> =
        layers.filter { !it.mediaUri.isNullOrBlank() }.distinctBy { it.mediaUri }
}

object WaveformMath {
    fun bucketIndex(frameIndex: Long, totalFrames: Long, bucketCount: Int): Int {
        require(frameIndex >= 0L && totalFrames > 0L && bucketCount > 0)
        return ((frameIndex.coerceAtMost(totalFrames - 1L) * bucketCount) / totalFrames)
            .toInt().coerceIn(0, bucketCount - 1)
    }

    fun accumulatePeak(peaks: FloatArray, bucket: Int, amplitude: Float) {
        require(bucket in peaks.indices)
        if (amplitude.isFinite()) peaks[bucket] = max(peaks[bucket], abs(amplitude).coerceIn(0f, 1f))
    }
}

object AudioWaveformCache {
    private const val MAX_CACHE_KB = 2 * 1024
    private val cache = object : LruCache<String, List<Float>>(MAX_CACHE_KB) {
        override fun sizeOf(key: String, value: List<Float>): Int =
            ((value.size * Float.SIZE_BYTES + 1023) / 1024).coerceAtLeast(1)
    }

    suspend fun load(context: Context, uri: Uri, bucketCount: Int = 96): List<Float> = withContext(Dispatchers.IO) {
        require(bucketCount in 16..512)
        val key = "$uri#waveform:$bucketCount"
        synchronized(cache) { cache.get(key)?.let { return@withContext it } }
        val waveform = AudioWaveformExtractor.extract(context, uri, bucketCount)
        synchronized(cache) { cache.get(key) ?: waveform.also { cache.put(key, it) } }
    }

    /** Releases retained waveform data when the app receives a memory-pressure callback. */
    fun trimMemory() {
        synchronized(cache) { cache.trimToSize(MAX_CACHE_KB / 4) }
    }

    fun clear() {
        synchronized(cache) { cache.evictAll() }
    }
}

/** Decodes audio to a compact peak envelope and discards PCM buffers immediately. */
object AudioWaveformExtractor {
    suspend fun extract(context: Context, uri: Uri, bucketCount: Int = 96): List<Float> =
        withContext(Dispatchers.IO) {
            require(bucketCount in 16..512)
            val extractor = MediaExtractor()
            var decoder: MediaCodec? = null
            var decoderStarted = false
            try {
                extractor.setDataSource(context, uri, null)
                val trackIndex = (0 until extractor.trackCount).firstOrNull { index ->
                    extractor.getTrackFormat(index).getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true
                } ?: return@withContext emptyList()
                val inputFormat = extractor.getTrackFormat(trackIndex)
                val mime = requireNotNull(inputFormat.getString(MediaFormat.KEY_MIME))
                val durationUs = if (inputFormat.containsKey(MediaFormat.KEY_DURATION)) {
                    inputFormat.getLong(MediaFormat.KEY_DURATION).coerceAtLeast(1L)
                } else 1L
                extractor.selectTrack(trackIndex)
                val codec = MediaCodec.createDecoderByType(mime)
                decoder = codec
                codec.configure(inputFormat, null, null, 0)
                codec.start()
                decoderStarted = true

                val peaks = FloatArray(bucketCount)
                var sampleFrames = 0L
                var channels = inputFormat.getInteger(MediaFormat.KEY_CHANNEL_COUNT).coerceAtLeast(1)
                var sampleRate = inputFormat.getInteger(MediaFormat.KEY_SAMPLE_RATE).coerceAtLeast(1)
                var expectedFrames = (durationUs * sampleRate / 1_000_000L).coerceAtLeast(1L)
                var inputEnded = false
                var outputEnded = false
                val info = MediaCodec.BufferInfo()
                val deadlineMs = android.os.SystemClock.elapsedRealtime() + 60_000L

                while (!outputEnded) {
                    currentCoroutineContext().ensureActive()
                    check(android.os.SystemClock.elapsedRealtime() < deadlineMs) {
                        "Audio waveform decoding timed out."
                    }
                    if (!inputEnded) {
                        val inputIndex = codec.dequeueInputBuffer(10_000L)
                        if (inputIndex >= 0) {
                            val inputBuffer = codec.getInputBuffer(inputIndex)
                            if (inputBuffer == null) {
                                codec.queueInputBuffer(inputIndex, 0, 0, 0L, 0)
                            } else {
                                inputBuffer.clear()
                                val size = extractor.readSampleData(inputBuffer, 0)
                                if (size < 0) {
                                    codec.queueInputBuffer(inputIndex, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                                    inputEnded = true
                                } else {
                                    codec.queueInputBuffer(inputIndex, 0, size, extractor.sampleTime.coerceAtLeast(0L), 0)
                                    extractor.advance()
                                }
                            }
                        }
                    }

                    when (val outputIndex = codec.dequeueOutputBuffer(info, 10_000L)) {
                        MediaCodec.INFO_TRY_AGAIN_LATER -> Unit
                        MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                            val outputFormat = codec.outputFormat
                            channels = outputFormat.getInteger(MediaFormat.KEY_CHANNEL_COUNT).coerceAtLeast(1)
                            sampleRate = outputFormat.getInteger(MediaFormat.KEY_SAMPLE_RATE).coerceAtLeast(1)
                            expectedFrames = (durationUs * sampleRate / 1_000_000L).coerceAtLeast(1L)
                        }
                        else -> if (outputIndex >= 0) {
                            if (info.size > 0) {
                                codec.getOutputBuffer(outputIndex)?.let { outputBuffer ->
                                    outputBuffer.position(info.offset)
                                    outputBuffer.limit(info.offset + info.size)
                                    val pcm = outputBuffer.slice().order(ByteOrder.LITTLE_ENDIAN)
                                    val encoding = if (codec.outputFormat.containsKey(MediaFormat.KEY_PCM_ENCODING)) {
                                        codec.outputFormat.getInteger(MediaFormat.KEY_PCM_ENCODING)
                                    } else AudioFormat.ENCODING_PCM_16BIT
                                    val bytesPerSample = when (encoding) {
                                        AudioFormat.ENCODING_PCM_FLOAT -> 4
                                        AudioFormat.ENCODING_PCM_8BIT -> 1
                                        else -> 2
                                    }
                                    val count = pcm.remaining() / bytesPerSample
                                    for (sample in 0 until count) {
                                        val amplitude = when (encoding) {
                                            AudioFormat.ENCODING_PCM_FLOAT -> pcm.getFloat(sample * 4)
                                            AudioFormat.ENCODING_PCM_8BIT -> ((pcm.get(sample).toInt() and 0xFF) - 128) / 128f
                                            else -> pcm.getShort(sample * 2).toFloat() / 32768f
                                        }
                                        val bucket = WaveformMath.bucketIndex(sampleFrames / channels, expectedFrames, bucketCount)
                                        WaveformMath.accumulatePeak(peaks, bucket, amplitude)
                                        sampleFrames++
                                    }
                                }
                            }
                            outputEnded = info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0
                            codec.releaseOutputBuffer(outputIndex, false)
                        }
                    }
                }
                peaks.toList()
            } finally {
                if (decoderStarted) runCatching { decoder?.stop() }
                runCatching { decoder?.release() }
                extractor.release()
            }
        }
}
