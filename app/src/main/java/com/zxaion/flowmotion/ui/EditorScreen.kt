package com.zxaion.flowmotion.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zxaion.flowmotion.core.model.EditorLayer
import com.zxaion.flowmotion.core.model.LayerType

private val Bg = Color(0xFF100B19)
private val Panel = Color(0xFF1B1328)
private val Raised = Color(0xFF291C3D)
private val Purple = Color(0xFF9865E8)
private val PurpleLight = Color(0xFFB995F5)
private val Txt = Color(0xFFF2EAFB)
private val Muted = Color(0xFFAA9BBE)
private val TrackColors = listOf(Color(0xFF7650B8), Color(0xFF4D3975), Color(0xFF57416F))

@Composable
fun EditorScreen() {
    var frame by remember { mutableIntStateOf(0) }
    var selected by remember { mutableIntStateOf(0) }
    var playing by remember { mutableStateOf(false) }
    val duration = 300
    val layers = remember {
        listOf(
            EditorLayer(name = "Text Layer", type = LayerType.TEXT, endFrame = 180),
            EditorLayer(name = "Shape Layer", type = LayerType.SHAPE, endFrame = 240),
            EditorLayer(name = "Background", type = LayerType.IMAGE, endFrame = 300)
        )
    }

    Surface(Modifier.fillMaxSize(), color = Bg, contentColor = Txt) {
        Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(7.dp)) {
            Row(
                Modifier.fillMaxWidth().background(Panel).padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("‹", color = Txt, fontSize = 28.sp)
                Column(Modifier.weight(1f).padding(start = 10.dp)) {
                    Text("Untitled Project", color = Txt, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                    Text("1080 × 1920  ·  30 FPS", color = Muted, fontSize = 10.sp)
                }
                TextButton(onClick = {}) { Text("UNDO", color = Muted, fontSize = 10.sp) }
                TextButton(onClick = {}) { Text("REDO", color = Muted, fontSize = 10.sp) }
                Button(
                    onClick = {},
                    colors = ButtonDefaults.buttonColors(containerColor = Purple),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 3.dp)
                ) { Text("EXPORT", fontSize = 10.sp) }
            }

            Column(
                Modifier.fillMaxWidth().weight(1f).padding(horizontal = 12.dp)
                    .clip(RoundedCornerShape(10.dp)).background(Panel).padding(10.dp)
            ) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("PREVIEW", color = Muted, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    Text("FIT · 100%", color = Muted, fontSize = 10.sp)
                }
                Box(Modifier.weight(1f).fillMaxWidth().padding(vertical = 8.dp), contentAlignment = Alignment.Center) {
                    Box(
                        Modifier.fillMaxSize().clip(RoundedCornerShape(4.dp)).background(Color(0xFF08070C)),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("FLOW", color = PurpleLight, fontSize = 24.sp, fontWeight = FontWeight.Black, letterSpacing = 4.sp)
                            Text("MOTION", color = Txt, fontSize = 12.sp, letterSpacing = 5.sp)
                        }
                        Text("FRAME $frame", Modifier.align(Alignment.BottomEnd).padding(8.dp), color = Muted, fontSize = 9.sp)
                    }
                }
            }

            Row(
                Modifier.fillMaxWidth().padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("00:${(frame / 30).toString().padStart(2, '0')}:${(frame % 30).toString().padStart(2, '0')}", color = PurpleLight, fontSize = 12.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(7.dp), verticalAlignment = Alignment.CenterVertically) {
                    MiniControl("−1") { frame = (frame - 1).coerceAtLeast(0) }
                    Button(
                        onClick = { playing = !playing },
                        colors = ButtonDefaults.buttonColors(containerColor = Purple),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 3.dp)
                    ) { Text(if (playing) "PAUSE" else "PLAY", fontSize = 10.sp) }
                    MiniControl("+1") { frame = (frame + 1).coerceAtMost(duration) }
                }
                Text("$frame / $duration", color = Muted, fontSize = 10.sp)
            }

            Column(Modifier.fillMaxWidth().background(Panel).padding(horizontal = 12.dp, vertical = 9.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("TIMELINE", color = Txt, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    Text("30 FPS", color = Muted, fontSize = 10.sp)
                }
                Spacer(Modifier.height(7.dp))
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())) {
                    listOf("00:00", "00:02", "00:04", "00:06", "00:08", "00:10").forEach {
                        Text(it, Modifier.width(68.dp), color = Muted, fontSize = 9.sp)
                    }
                }
                layers.forEachIndexed { index, layer ->
                    Row(
                        Modifier.fillMaxWidth().padding(vertical = 3.dp)
                            .clip(RoundedCornerShape(5.dp))
                            .background(if (selected == index) Raised else Color.Transparent)
                            .clickable { selected = index }.padding(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            when (layer.type) {
                                LayerType.TEXT -> "T"
                                LayerType.IMAGE -> "IMG"
                                LayerType.SHAPE -> "◇"
                                LayerType.AUDIO -> "♪"
                                LayerType.FOOTAGE -> "VID"
                                LayerType.NULL_OBJECT -> "N"
                                LayerType.CAMERA -> "CAM"
                            },
                            Modifier.width(30.dp), color = PurpleLight, fontSize = 10.sp, fontWeight = FontWeight.Bold
                        )
                        Text(layer.name, Modifier.width(88.dp), color = if (selected == index) Txt else Muted, fontSize = 10.sp, maxLines = 1)
                        Box(
                            Modifier.weight(1f).height(23.dp).clip(RoundedCornerShape(4.dp))
                                .background(Color(0xFF120D1C)).border(1.dp, Color(0xFF352547), RoundedCornerShape(4.dp))
                        ) {
                            Box(
                                Modifier.fillMaxWidth(layer.endFrame.toFloat() / duration).fillMaxHeight()
                                    .clip(RoundedCornerShape(4.dp)).background(TrackColors[index % TrackColors.size])
                            )
                        }
                    }
                }
                Spacer(Modifier.height(5.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    MiniControl("−10") { frame = (frame - 10).coerceAtLeast(0) }
                    MiniControl("+10") { frame = (frame + 10).coerceAtMost(duration) }
                    MiniControl("START") { frame = 0 }
                    MiniControl("END") { frame = duration }
                }
            }

            Row(
                Modifier.fillMaxWidth().background(Panel).horizontalScroll(rememberScrollState()).padding(8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf("MEDIA", "SHAPE", "TEXT", "AUDIO", "EFFECTS", "TRACKING").forEach { tool ->
                    Surface(color = Raised, shape = RoundedCornerShape(7.dp)) {
                        Text(tool, Modifier.padding(horizontal = 12.dp, vertical = 10.dp), color = if (tool == "TRACKING") PurpleLight else Txt, fontSize = 9.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }
}

@Composable
private fun MiniControl(label: String, onClick: () -> Unit) {
    Surface(
        Modifier.clip(RoundedCornerShape(6.dp)).clickable(onClick = onClick),
        color = Raised
    ) {
        Text(label, Modifier.padding(horizontal = 9.dp, vertical = 7.dp), color = Txt, fontSize = 10.sp)
    }
}
