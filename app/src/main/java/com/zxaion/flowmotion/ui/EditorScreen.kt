package com.zxaion.flowmotion.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.weight
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.zxaion.flowmotion.core.model.EditorLayer
import com.zxaion.flowmotion.core.model.LayerType

@Composable
fun EditorScreen() {
    var playhead by remember { mutableIntStateOf(0) }
    val layers = remember {
        listOf(
            EditorLayer(name = "Text Layer", type = LayerType.TEXT, endFrame = 180),
            EditorLayer(name = "Shape Layer", type = LayerType.SHAPE, endFrame = 240),
            EditorLayer(name = "Background", type = LayerType.IMAGE, endFrame = 300)
        )
    }
    Surface(Modifier.fillMaxSize(), color = Color(0xFF101116), contentColor = Color.White) {
        Column(Modifier.fillMaxSize().padding(16.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("FLOW MOTION", style = MaterialTheme.typography.titleLarge)
                Text("1080 × 1920 · 30 FPS", color = Color.LightGray)
            }
            Spacer(Modifier.height(16.dp))
            Surface(Modifier.weight(1f).fillMaxWidth(), color = Color(0xFF1A1C24), shape = RoundedCornerShape(16.dp)) {
                Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("Composition Preview", color = Color.LightGray)
                    Text("Preview engine foundation", color = Color(0xFF777D8D))
                }
            }
            Spacer(Modifier.height(16.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("TIMELINE")
                Text("Frame $playhead / 300", color = Color.LightGray)
            }
            Spacer(Modifier.height(8.dp))
            layers.forEachIndexed { index, layer ->
                Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(layer.name, Modifier.weight(1f), color = Color(0xFFD7D9E0))
                    Surface(Modifier.weight(2f).height(28.dp), color = listOf(Color(0xFF6654B8), Color(0xFF267E89), Color(0xFF586174))[index], shape = RoundedCornerShape(6.dp)) {}
                }
            }
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { playhead = (playhead - 1).coerceAtLeast(0) }) { Text("−") }
                Button(onClick = { playhead = (playhead + 1).coerceAtMost(300) }) { Text("+1 frame") }
                Button(onClick = { playhead = 0 }) { Text("Reset") }
            }
        }
    }
}
