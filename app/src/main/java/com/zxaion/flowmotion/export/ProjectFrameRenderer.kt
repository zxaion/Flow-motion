package com.zxaion.flowmotion.export

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import com.zxaion.flowmotion.core.model.EditorProject
import com.zxaion.flowmotion.core.model.LayerType

/**
 * Deterministic fallback renderer for the current editor model.
 * Media URI compositing, effects, masks, and audio are intentionally not implied here.
 */
class ProjectFrameRenderer(
    private val project: EditorProject,
    private val settings: ExportSettings
) {
    fun render(frameIndex: Int): Bitmap {
        require(frameIndex in 0 until settings.durationFrames)
        val bitmap = Bitmap.createBitmap(settings.width, settings.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(Color.rgb(12, 9, 18))

        val scaleX = settings.width / project.width.toFloat()
        val scaleY = settings.height / project.height.toFloat()
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)

        project.layers.asSequence()
            .filter { it.isVisible && frameIndex in it.startFrame..it.endFrame }
            .forEachIndexed { index, layer ->
                val transform = layer.transform
                val left = transform.x * scaleX
                val top = transform.y * scaleY
                val layerWidth = (project.width * 0.42f * transform.scaleX).coerceAtLeast(1f) * scaleX
                val layerHeight = (project.height * 0.12f * transform.scaleY).coerceAtLeast(1f) * scaleY
                val rect = RectF(left, top, left + layerWidth, top + layerHeight)
                paint.alpha = (transform.opacity.coerceIn(0f, 1f) * 255).toInt()
                paint.color = when (layer.type) {
                    LayerType.TEXT -> Color.rgb(150, 101, 232)
                    LayerType.SHAPE -> Color.rgb(91, 65, 126)
                    LayerType.IMAGE -> Color.rgb(67, 52, 92)
                    LayerType.FOOTAGE -> Color.rgb(56, 65, 92)
                    LayerType.AUDIO -> Color.rgb(52, 91, 85)
                    LayerType.NULL_OBJECT -> Color.rgb(125, 105, 151)
                    LayerType.CAMERA -> Color.rgb(91, 103, 125)
                }
                canvas.save()
                canvas.rotate(transform.rotationDegrees, rect.centerX(), rect.centerY())
                canvas.drawRoundRect(rect, 18f * scaleX, 18f * scaleX, paint)
                if (layer.type == LayerType.TEXT) {
                    paint.color = Color.WHITE
                    paint.textSize = (36f * scaleX).coerceAtLeast(12f)
                    canvas.drawText(layer.name, rect.left + 18f * scaleX, rect.centerY(), paint)
                }
                canvas.restore()
                paint.alpha = 255
            }

        paint.color = Color.argb(170, 230, 220, 245)
        paint.textSize = (18f * scaleX).coerceAtLeast(10f)
        canvas.drawText("FRAME $frameIndex", 24f * scaleX, settings.height - 28f * scaleY, paint)
        return bitmap
    }
}
