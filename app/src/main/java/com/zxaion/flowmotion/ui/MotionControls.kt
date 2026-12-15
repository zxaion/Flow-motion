package com.zxaion.flowmotion.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.Slider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zxaion.flowmotion.core.model.AnimatedFloat
import com.zxaion.flowmotion.core.model.EditorLayer
import com.zxaion.flowmotion.core.model.EditorProject
import com.zxaion.flowmotion.core.model.FloatKeyframe
import com.zxaion.flowmotion.core.model.Interpolation
import com.zxaion.flowmotion.core.model.LayerType
import com.zxaion.flowmotion.core.model.TrackPoint
import com.zxaion.flowmotion.core.model.Anchor3D
import com.zxaion.flowmotion.core.model.Transform3D
import com.zxaion.flowmotion.core.timeline.MotionMath

private enum class MotionChannel(val label: String) {
    X("X"), Y("Y"), SCALE_X("SCALE X"), SCALE_Y("SCALE Y"), ROTATION("ROT"), OPACITY("OPACITY")
}

@Composable
internal fun MotionControls(
    project: EditorProject,
    layer: EditorLayer,
    frame: Int,
    onProjectChange: (EditorProject) -> Unit
) {
    var channel by remember(layer.id) { mutableStateOf(MotionChannel.X) }
    var interpolation by remember(layer.id) { mutableStateOf(Interpolation.EASE_IN_OUT) }
    var transform3D by remember(layer.id, layer.transform3D) { mutableStateOf(layer.transform3D) }
    val defaultAnchor = layer.motion.anchor3D ?: Anchor3D(id = "${layer.id}-anchor", name = "Anchor")
    var anchor3D by remember(layer.id, layer.motion.anchor3D) { mutableStateOf(defaultAnchor) }
    val keyFrame = frame.coerceIn(layer.startFrame, layer.endFrame)
    val baseValue = when (channel) {
        MotionChannel.X -> layer.transform.x
        MotionChannel.Y -> layer.transform.y
        MotionChannel.SCALE_X -> layer.transform.scaleX
        MotionChannel.SCALE_Y -> layer.transform.scaleY
        MotionChannel.ROTATION -> layer.transform.rotationDegrees
        MotionChannel.OPACITY -> layer.transform.opacity
    }
    val track = when (channel) {
        MotionChannel.X -> layer.motion.x
        MotionChannel.Y -> layer.motion.y
        MotionChannel.SCALE_X -> layer.motion.scaleX
        MotionChannel.SCALE_Y -> layer.motion.scaleY
        MotionChannel.ROTATION -> layer.motion.rotationDegrees
        MotionChannel.OPACITY -> layer.motion.opacity
    }
    val parentName = project.layers.firstOrNull { it.id == layer.parentLayerId }?.name ?: "NONE"
    val interpolationValues = Interpolation.values()
    val nextInterpolation = interpolationValues[(interpolationValues.indexOf(interpolation) + 1) % interpolationValues.size]

    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp))
            .background(Color(0xFF291C3D)).padding(8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Text("MOTION · ${layer.name}", color = Color(0xFFB995F5), fontSize = 9.sp)
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
            MotionChannel.values().forEach { item ->
                TextButton(onClick = { channel = item }) {
                    Text(item.label, color = if (channel == item) Color(0xFFB995F5) else Color(0xFFAA9BBE), fontSize = 9.sp)
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            TextButton(onClick = {
                val key = FloatKeyframe(keyFrame, baseValue, interpolation)
                val updatedTrack = AnimatedFloat((track.keyframes.filterNot { it.frame == keyFrame } + key).sortedBy { it.frame })
                val updatedMotion = when (channel) {
                    MotionChannel.X -> layer.motion.copy(x = updatedTrack)
                    MotionChannel.Y -> layer.motion.copy(y = updatedTrack)
                    MotionChannel.SCALE_X -> layer.motion.copy(scaleX = updatedTrack)
                    MotionChannel.SCALE_Y -> layer.motion.copy(scaleY = updatedTrack)
                    MotionChannel.ROTATION -> layer.motion.copy(rotationDegrees = updatedTrack)
                    MotionChannel.OPACITY -> layer.motion.copy(opacity = updatedTrack)
                }
                onProjectChange(project.copy(layers = project.layers.map {
                    if (it.id == layer.id) it.copy(motion = updatedMotion) else it
                }))
            }) { Text("+ KEY", color = Color(0xFFF2EAFB), fontSize = 9.sp) }
            TextButton(onClick = {
                val updatedTrack = AnimatedFloat(track.keyframes.filterNot { it.frame == keyFrame })
                val updatedMotion = when (channel) {
                    MotionChannel.X -> layer.motion.copy(x = updatedTrack)
                    MotionChannel.Y -> layer.motion.copy(y = updatedTrack)
                    MotionChannel.SCALE_X -> layer.motion.copy(scaleX = updatedTrack)
                    MotionChannel.SCALE_Y -> layer.motion.copy(scaleY = updatedTrack)
                    MotionChannel.ROTATION -> layer.motion.copy(rotationDegrees = updatedTrack)
                    MotionChannel.OPACITY -> layer.motion.copy(opacity = updatedTrack)
                }
                onProjectChange(project.copy(layers = project.layers.map {
                    if (it.id == layer.id) it.copy(motion = updatedMotion) else it
                }))
            }) { Text("− KEY", color = Color(0xFFAA9BBE), fontSize = 9.sp) }
            TextButton(onClick = { interpolation = nextInterpolation }) {
                Text(interpolation.name, color = Color(0xFFB995F5), fontSize = 9.sp)
            }
        }
        Canvas(Modifier.fillMaxWidth().height(62.dp).background(Color(0xFF171020), RoundedCornerShape(5.dp))) {
            val left = 8f
            val right = size.width - 8f
            val top = 7f
            val bottom = size.height - 7f
            repeat(3) { index ->
                val y = top + (bottom - top) * index / 2f
                drawLine(Color(0xFF493B59), Offset(left, y), Offset(right, y), 1f)
            }
            val values = track.keyframes.map { it.value } + baseValue
            val minValue = (values.minOrNull() ?: 0f) - 0.001f
            val maxValue = (values.maxOrNull() ?: 1f) + 0.001f
            val range = (maxValue - minValue).coerceAtLeast(0.002f)
            val startFrame = layer.startFrame
            val endFrame = layer.endFrame.coerceAtLeast(startFrame + 1)
            val path = Path()
            for (sample in 0..48) {
                val progress = sample / 48f
                val sampleFrame = startFrame + ((endFrame - startFrame) * progress).toInt()
                val value = MotionMath.evaluate(track, sampleFrame, baseValue)
                val x = left + (right - left) * progress
                val y = bottom - ((value - minValue) / range).coerceIn(0f, 1f) * (bottom - top)
                if (sample == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            drawPath(path, Color(0xFFB995F5), style = Stroke(width = 2f))
            track.keyframes.forEach { key ->
                val progress = ((key.frame - startFrame).toFloat() / (endFrame - startFrame)).coerceIn(0f, 1f)
                val y = bottom - ((key.value - minValue) / range).coerceIn(0f, 1f) * (bottom - top)
                drawCircle(Color.White, 3.5f, Offset(left + (right - left) * progress, y))
            }
        }
        Text("${track.keyframes.size} keyframe · frame $keyFrame · ${"%.2f".format(baseValue)}", color = Color(0xFFAA9BBE), fontSize = 9.sp)


        Text("3D TRANSFORM · X / Y / Z", color = Color(0xFFB995F5), fontSize = 9.sp)
        MotionAxisSlider("X", transform3D.x, -2000f..2000f, { transform3D = transform3D.copy(x = it) }) {
            onProjectChange(project.copy(layers = project.layers.map { if (it.id == layer.id) it.copy(transform3D = transform3D) else it }))
        }
        MotionAxisSlider("Y", transform3D.y, -2000f..2000f, { transform3D = transform3D.copy(y = it) }) {
            onProjectChange(project.copy(layers = project.layers.map { if (it.id == layer.id) it.copy(transform3D = transform3D) else it }))
        }
        MotionAxisSlider("Z", transform3D.z, -2000f..2000f, { transform3D = transform3D.copy(z = it) }) {
            onProjectChange(project.copy(layers = project.layers.map { if (it.id == layer.id) it.copy(transform3D = transform3D) else it }))
        }
        MotionAxisSlider("RX", transform3D.rotationX, -360f..360f, { transform3D = transform3D.copy(rotationX = it) }) {
            onProjectChange(project.copy(layers = project.layers.map { if (it.id == layer.id) it.copy(transform3D = transform3D) else it }))
        }
        MotionAxisSlider("RY", transform3D.rotationY, -360f..360f, { transform3D = transform3D.copy(rotationY = it) }) {
            onProjectChange(project.copy(layers = project.layers.map { if (it.id == layer.id) it.copy(transform3D = transform3D) else it }))
        }
        MotionAxisSlider("RZ", transform3D.rotationZ, -360f..360f, { transform3D = transform3D.copy(rotationZ = it) }) {
            onProjectChange(project.copy(layers = project.layers.map { if (it.id == layer.id) it.copy(transform3D = transform3D) else it }))
        }
        Text("3D ANCHOR · CUSTOM PIVOT", color = Color(0xFFB995F5), fontSize = 9.sp)
        MotionAxisSlider("AX", anchor3D.x, -2000f..2000f, { anchor3D = anchor3D.copy(x = it) }) {
            val updatedMotion = layer.motion.copy(anchor3D = anchor3D)
            onProjectChange(project.copy(layers = project.layers.map { if (it.id == layer.id) it.copy(motion = updatedMotion) else it }))
        }
        MotionAxisSlider("AY", anchor3D.y, -2000f..2000f, { anchor3D = anchor3D.copy(y = it) }) {
            val updatedMotion = layer.motion.copy(anchor3D = anchor3D)
            onProjectChange(project.copy(layers = project.layers.map { if (it.id == layer.id) it.copy(motion = updatedMotion) else it }))
        }
        MotionAxisSlider("AZ", anchor3D.z, -2000f..2000f, { anchor3D = anchor3D.copy(z = it) }) {
            val updatedMotion = layer.motion.copy(anchor3D = anchor3D)
            onProjectChange(project.copy(layers = project.layers.map { if (it.id == layer.id) it.copy(motion = updatedMotion) else it }))
        }
        Text("MANUAL TRACKING · TAP TO PLACE", color = Color(0xFFB995F5), fontSize = 9.sp)
        Canvas(
            Modifier.fillMaxWidth().height(82.dp)
                .background(Color(0xFF171020), RoundedCornerShape(5.dp))
                .pointerInput(layer.id, keyFrame, layer.motion.trackingPoints) {
                    detectTapGestures { offset ->
                        val point = TrackPoint(
                            frame = keyFrame,
                            x = (offset.x / size.width).coerceIn(0f, 1f),
                            y = (offset.y / size.height).coerceIn(0f, 1f)
                        )
                        val points = (layer.motion.trackingPoints.filterNot { it.frame == keyFrame } + point)
                            .sortedBy { it.frame }
                        val updatedMotion = layer.motion.copy(trackingPoints = points)
                        onProjectChange(project.copy(layers = project.layers.map {
                            if (it.id == layer.id) it.copy(motion = updatedMotion) else it
                        }))
                    }
                }
        ) {
            layer.motion.trackingPoints.forEach { point ->
                drawCircle(
                    color = if (point.frame == keyFrame) Color.White else Color(0xFF9865E8),
                    radius = if (point.frame == keyFrame) 5f else 3.5f,
                    center = Offset(point.x * size.width, point.y * size.height)
                )
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            TextButton(onClick = {
                val remaining = layer.motion.trackingPoints.filterNot { it.frame == keyFrame }
                val updatedMotion = layer.motion.copy(trackingPoints = remaining)
                onProjectChange(project.copy(layers = project.layers.map {
                    if (it.id == layer.id) it.copy(motion = updatedMotion) else it
                }))
            }) { Text("REMOVE POINT AT FRAME", color = Color(0xFFAA9BBE), fontSize = 9.sp) }
            Text("${layer.motion.trackingPoints.size} points", color = Color(0xFFAA9BBE), fontSize = 9.sp)
        }
        Text("PARENT · $parentName", color = Color(0xFFB995F5), fontSize = 9.sp)
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
            TextButton(onClick = {
                onProjectChange(com.zxaion.flowmotion.editor.EditorProjectOperations.setParent(project, layer.id, null))
            }) { Text("DETACH", color = if (layer.parentLayerId == null) Color(0xFFB995F5) else Color(0xFFAA9BBE), fontSize = 9.sp) }
            project.layers.filter { it.id != layer.id && it.type != LayerType.AUDIO }.forEach { candidate ->
                TextButton(onClick = {
                    onProjectChange(com.zxaion.flowmotion.editor.EditorProjectOperations.setParent(project, layer.id, candidate.id))
                }) {
                    Text(candidate.name.take(12), color = if (layer.parentLayerId == candidate.id) Color(0xFFB995F5) else Color(0xFFAA9BBE), fontSize = 9.sp)
                }
            }
        }
    }
}

@Composable
private fun MotionAxisSlider(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit,
    onFinished: () -> Unit
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.width(28.dp), color = Color(0xFFAA9BBE), fontSize = 8.sp)
        Slider(
            value = value.coerceIn(range),
            onValueChange = onValueChange,
            valueRange = range,
            onValueChangeFinished = onFinished,
            modifier = Modifier.weight(1f)
        )
        Text("%.1f".format(value), Modifier.width(40.dp), color = Color(0xFFF2EAFB), fontSize = 8.sp)
    }
}
