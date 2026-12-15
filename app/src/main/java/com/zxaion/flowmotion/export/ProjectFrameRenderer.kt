package com.zxaion.flowmotion.export

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.util.LruCache
import com.zxaion.flowmotion.core.model.EditorLayer
import com.zxaion.flowmotion.core.model.EditorProject
import com.zxaion.flowmotion.core.model.LayerType
import java.io.Closeable
import kotlin.math.max
import kotlin.math.min

/**
 * CPU composition renderer used by the MP4 encoder.
 *
 * Image assets are decoded once into a bounded cache. Video sources retain one
 * retriever each and decode only the frame requested by the export timeline.
 * All decoded video frames are released immediately after their canvas draw.
 */
class ProjectFrameRenderer(
    private val context: Context,
    private val project: EditorProject,
    private val settings: ExportSettings
) : Closeable {
    private val imageCache = object : LruCache<String, Bitmap>(MAX_IMAGE_CACHE_KB) {
        override fun sizeOf(key: String, value: Bitmap): Int =
            (value.allocationByteCount / 1024).coerceAtLeast(1)

        override fun entryRemoved(evicted: Boolean, key: String, oldValue: Bitmap, newValue: Bitmap?) {
            if (oldValue !== newValue && !oldValue.isRecycled) oldValue.recycle()
        }
    }
    private val videoRetrievers = mutableMapOf<String, MediaMetadataRetriever>()
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val scaleX = settings.width / project.width.toFloat()
    private val scaleY = settings.height / project.height.toFloat()
    private var closed = false

    fun render(frameIndex: Int): Bitmap {
        check(!closed) { "Renderer has already been closed." }
        require(frameIndex in 0 until settings.durationFrames)
        val bitmap = Bitmap.createBitmap(settings.width, settings.height, Bitmap.Config.ARGB_8888)
        try {
            val canvas = Canvas(bitmap)
            canvas.drawColor(runCatching { Color.parseColor(project.backgroundColor) }.getOrDefault(Color.BLACK))

            val evaluatedTransforms = ExportTransformResolver.evaluateAll(project, frameIndex)
            project.layers.asSequence()
            .filter { it.isVisible && frameIndex in it.startFrame..it.endFrame }
            .forEach { layer ->
                if (layer.type == LayerType.AUDIO || layer.type == LayerType.NULL_OBJECT ||
                    layer.type == LayerType.CAMERA) return@forEach

                val transform = requireNotNull(evaluatedTransforms[layer.id])
                paint.alpha = (transform.opacity.coerceIn(0f, 1f) * 255f).toInt()
                val mediaBitmap = when (layer.type) {
                    LayerType.IMAGE -> layer.mediaUri?.let { loadImage(layer, it) }
                    LayerType.FOOTAGE -> layer.mediaUri?.let { loadVideoFrame(layer, it, frameIndex) }
                    else -> null
                }

                val rect = if (mediaBitmap != null) {
                    mediaDestinationRect(mediaBitmap, transform.x, transform.y, transform.scaleX, transform.scaleY)
                } else {
                    val width = (project.width * 0.42f * kotlin.math.abs(transform.scaleX)).coerceAtLeast(1f)
                    val height = (project.height * 0.12f * kotlin.math.abs(transform.scaleY)).coerceAtLeast(1f)
                    RectF(transform.x, transform.y, transform.x + width, transform.y + height)
                }

                val pivotX = layer.motion.anchor3D?.x?.let { transform.x + it } ?: rect.centerX()
                val pivotY = layer.motion.anchor3D?.y?.let { transform.y + it } ?: rect.centerY()
                val save = canvas.save()
                canvas.rotate(transform.rotationDegrees, pivotX * scaleX, pivotY * scaleY)
                canvas.scale(if (transform.scaleX < 0f) -1f else 1f, if (transform.scaleY < 0f) -1f else 1f, pivotX * scaleX, pivotY * scaleY)
                try {
                    if (mediaBitmap != null) {
                        paint.color = Color.WHITE
                        canvas.drawBitmap(mediaBitmap, null, scaledRect(rect), paint)
                    } else {
                    paint.color = when (layer.type) {
                        LayerType.TEXT -> Color.rgb(150, 101, 232)
                        LayerType.SHAPE -> Color.rgb(91, 65, 126)
                        LayerType.IMAGE -> Color.rgb(67, 52, 92)
                        LayerType.FOOTAGE -> Color.rgb(56, 65, 92)
                        else -> Color.rgb(91, 103, 125)
                    }
                    canvas.drawRoundRect(scaledRect(rect), 18f * scaleX, 18f * scaleX, paint)
                    if (layer.type == LayerType.TEXT) {
                        paint.color = Color.WHITE
                        paint.textSize = (36f * scaleX).coerceAtLeast(12f)
                        canvas.drawText(layer.name, rect.left * scaleX + 18f * scaleX, rect.centerY() * scaleY, paint)
                    }
                    }
                } finally {
                    canvas.restoreToCount(save)
                    paint.alpha = 255
                    if (layer.type == LayerType.FOOTAGE && mediaBitmap != null && !mediaBitmap.isRecycled) {
                        mediaBitmap.recycle()
                    }
                }
            }
            return bitmap
        } catch (error: Throwable) {
            if (!bitmap.isRecycled) bitmap.recycle()
            throw error
        }
    }

    private fun loadImage(layer: EditorLayer, source: String): Bitmap {
        val key = source
        synchronized(imageCache) { imageCache.get(key)?.let { return it } }
        val uri = Uri.parse(source)
        val resolver = context.contentResolver
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
            ?: error("Cannot open image source for layer '${layer.name}'.")
        require(bounds.outWidth > 0 && bounds.outHeight > 0) {
            "Image source for layer '${layer.name}' is not a supported bitmap."
        }
        var sample = 1
        val maxEdge = max(settings.width, settings.height)
        while (bounds.outWidth / sample > maxEdge * 2 || bounds.outHeight / sample > maxEdge * 2) sample *= 2
        val options = BitmapFactory.Options().apply {
            inSampleSize = sample
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val decoded = resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) }
            ?: error("Image decoding failed for layer '${layer.name}'.")
        synchronized(imageCache) { imageCache.put(key, decoded) }
        return decoded
    }

    private fun loadVideoFrame(layer: EditorLayer, source: String, frameIndex: Int): Bitmap {
        val retriever = videoRetrievers.getOrPut(layer.id) {
            MediaMetadataRetriever().apply {
                try {
                    setDataSource(context, Uri.parse(source))
                } catch (error: Throwable) {
                    release()
                    throw IllegalStateException("Cannot open video source for layer '${layer.name}'.", error)
                }
            }
        }
        val localFrame = (frameIndex - layer.startFrame).coerceAtLeast(0)
        val timeUs = localFrame.toLong() * 1_000_000L / project.frameRate
        val boundedTimeUs = layer.mediaDurationMs?.takeIf { it > 0L }
            ?.let { min(timeUs, (it - 1L).coerceAtLeast(0L) * 1_000L) } ?: timeUs
        return retriever.getFrameAtTime(boundedTimeUs, MediaMetadataRetriever.OPTION_CLOSEST)
            ?: error("Video frame decode failed for layer '${layer.name}' at frame $frameIndex.")
    }

    private fun mediaDestinationRect(
        bitmap: Bitmap,
        x: Float,
        y: Float,
        scaleX: Float,
        scaleY: Float
    ): RectF {
        val maxWidth = project.width * MEDIA_FIT_FRACTION
        val maxHeight = project.height * MEDIA_FIT_FRACTION
        val fit = min(maxWidth / bitmap.width, maxHeight / bitmap.height)
        val width = (bitmap.width * fit * kotlin.math.abs(scaleX)).coerceAtLeast(1f)
        val height = (bitmap.height * fit * kotlin.math.abs(scaleY)).coerceAtLeast(1f)
        return RectF(x, y, x + width, y + height)
    }

    private fun scaledRect(rect: RectF) = RectF(
        rect.left * scaleX, rect.top * scaleY, rect.right * scaleX, rect.bottom * scaleY
    )

    override fun close() {
        if (closed) return
        closed = true
        synchronized(imageCache) { imageCache.evictAll() }
        videoRetrievers.values.forEach { runCatching { it.release() } }
        videoRetrievers.clear()
    }

    companion object {
        private const val MAX_IMAGE_CACHE_KB = 48 * 1024
        private const val MEDIA_FIT_FRACTION = 0.82f
    }
}
