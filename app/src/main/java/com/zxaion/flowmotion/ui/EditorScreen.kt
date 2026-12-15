package com.zxaion.flowmotion.ui

import android.content.Intent
import android.database.Cursor
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zxaion.flowmotion.core.model.EditorLayer
import com.zxaion.flowmotion.core.model.EditorProject
import com.zxaion.flowmotion.core.model.LayerType
import com.zxaion.flowmotion.export.AndroidMp4Exporter
import com.zxaion.flowmotion.export.ExportPreset
import com.zxaion.flowmotion.export.ExportProgress
import com.zxaion.flowmotion.export.ExportSettings
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val Bg = Color(0xFF100B19)
private val Panel = Color(0xFF1B1328)
private val Raised = Color(0xFF291C3D)
private val Purple = Color(0xFF9865E8)
private val PurpleLight = Color(0xFFB995F5)
private val Txt = Color(0xFFF2EAFB)
private val Muted = Color(0xFFAA9BBE)
private val TrackColors = listOf(Color(0xFF7650B8), Color(0xFF4D3975), Color(0xFF57416F))

private data class ImportedMedia(
    val uri: Uri,
    val name: String,
    val type: LayerType
)

@Composable
fun EditorScreen() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val exporter = remember(context) { AndroidMp4Exporter(context.applicationContext) }
    var frame by remember { mutableIntStateOf(0) }
    var selected by remember { mutableIntStateOf(0) }
    var playing by remember { mutableStateOf(false) }
    val importedMedia = remember { mutableStateListOf<ImportedMedia>() }
    var selectedMedia by remember { mutableStateOf<ImportedMedia?>(null) }
    var showExportDialog by remember { mutableStateOf(false) }
    var pendingPreset by remember { mutableStateOf<ExportPreset?>(null) }
    var exportProgress by remember { mutableStateOf<ExportProgress?>(null) }
    var exportMessage by remember { mutableStateOf<String?>(null) }
    var exportJob by remember { mutableStateOf<Job?>(null) }
    val duration = 300

    fun registerMedia(uri: Uri, type: LayerType) {
        runCatching {
            context.contentResolver.takePersistableUriPermission(
                uri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION
            )
        }
        val name = queryDisplayName(context.contentResolver, uri)
        val media = ImportedMedia(uri = uri, name = name, type = type)
        importedMedia.add(media)
        selectedMedia = media
        selected = 3 + importedMedia.lastIndex
    }

    val imagePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let { registerMedia(it, LayerType.IMAGE) }
    }
    val videoPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let { registerMedia(it, LayerType.FOOTAGE) }
    }
    val audioPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let { registerMedia(it, LayerType.AUDIO) }
    }

    val previewBitmap by produceState<Bitmap?>(
        initialValue = null,
        key1 = selectedMedia?.uri,
        key2 = selectedMedia?.type
    ) {
        val media = selectedMedia
        value = if (media == null || media.type == LayerType.AUDIO) {
            null
        } else {
            withContext(Dispatchers.IO) {
                runCatching {
                    when (media.type) {
                        LayerType.IMAGE -> decodeSampledImage(context, media.uri)
                        LayerType.FOOTAGE -> extractVideoThumbnail(context, media.uri)
                        else -> null
                    }
                }.getOrNull()
            }
        }
    }

    val layers = remember(importedMedia.size) {
        buildList {
            add(EditorLayer(name = "Text Layer", type = LayerType.TEXT, endFrame = 180))
            add(EditorLayer(name = "Shape Layer", type = LayerType.SHAPE, endFrame = 240))
            add(EditorLayer(name = "Background", type = LayerType.IMAGE, endFrame = duration))
            importedMedia.forEach { media ->
                add(EditorLayer(name = media.name, type = media.type, endFrame = duration))
            }
        }
    }
    val project = remember(layers) {
        EditorProject(
            name = "Untitled Project",
            width = 1080,
            height = 1920,
            frameRate = 30,
            durationFrames = duration,
            layers = layers
        )
    }

    val exportDestinationPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("video/mp4")
    ) { uri ->
        val preset = pendingPreset
        pendingPreset = null
        if (uri != null && preset != null) {
            exportJob = scope.launch {
                try {
                    val settings = ExportSettings.fromProject(project, preset)
                    exporter.export(uri, project, settings) { progress ->
                        scope.launch { exportProgress = progress }
                    }
                    exportMessage = "MP4 berhasil disimpan."
                } catch (cancelled: CancellationException) {
                    exportMessage = "Export dibatalkan."
                } catch (error: Exception) {
                    exportMessage = error.message?.take(220) ?: "Export gagal. Periksa ruang penyimpanan dan coba lagi."
                } finally {
                    exportProgress = null
                    exportJob = null
                }
            }
        }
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
                    onClick = { showExportDialog = true },
                    enabled = exportJob == null,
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
                    Text(if (selectedMedia == null) "FIT · 100%" else selectedMedia!!.name, color = Muted, fontSize = 10.sp, maxLines = 1)
                }
                Box(
                    Modifier.weight(1f).fillMaxWidth().padding(vertical = 8.dp)
                        .clip(RoundedCornerShape(4.dp)).background(Color(0xFF08070C)),
                    contentAlignment = Alignment.Center
                ) {
                    if (previewBitmap != null) {
                        Image(
                            bitmap = previewBitmap!!.asImageBitmap(),
                            contentDescription = selectedMedia?.name ?: "Media preview",
                            modifier = Modifier.fillMaxSize(),
                            contentScale = ContentScale.Fit
                        )
                    } else {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                when (selectedMedia?.type) {
                                    LayerType.AUDIO -> "AUDIO IMPORTED"
                                    LayerType.FOOTAGE -> "VIDEO THUMBNAIL UNAVAILABLE"
                                    else -> "FLOW"
                                },
                                color = PurpleLight,
                                fontSize = 18.sp,
                                fontWeight = FontWeight.Black,
                                letterSpacing = 2.sp
                            )
                            Text(
                                selectedMedia?.name ?: "MOTION",
                                color = Txt,
                                fontSize = 11.sp,
                                maxLines = 2
                            )
                        }
                    }
                    Text("FRAME $frame", Modifier.align(Alignment.BottomEnd).padding(8.dp), color = Muted, fontSize = 9.sp)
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
                    Text("${importedMedia.size} MEDIA · 30 FPS", color = Muted, fontSize = 10.sp)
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
                            .clickable {
                                selected = index
                                selectedMedia = importedMedia.getOrNull(index - 3)
                            }.padding(6.dp),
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
                ImportTool("IMAGE", PurpleLight) { imagePicker.launch(arrayOf("image/*")) }
                ImportTool("VIDEO", Txt) { videoPicker.launch(arrayOf("video/*")) }
                ImportTool("AUDIO", Txt) { audioPicker.launch(arrayOf("audio/*")) }
                listOf("SHAPE", "TEXT", "EFFECTS", "TRACKING").forEach { tool ->
                    Surface(color = Raised, shape = RoundedCornerShape(7.dp)) {
                        Text(
                            tool,
                            Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            color = if (tool == "TRACKING") PurpleLight else Txt,
                            fontSize = 9.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }
    }

    if (showExportDialog) {
        AlertDialog(
            onDismissRequest = { showExportDialog = false },
            title = { Text("Export video", color = Txt) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Pilih resolusi output MP4.", color = Txt)
                    Text(
                        "Catatan: tahap ini merender model layer dasar. Media impor, audio, efek, mask, dan animasi keyframe belum ikut dikomposisikan.",
                        color = Muted,
                        fontSize = 12.sp
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    showExportDialog = false
                    pendingPreset = ExportPreset.FULL_HD_1080
                    exportDestinationPicker.launch("FlowMotion_1080p.mp4")
                }) { Text("1080p", color = PurpleLight) }
            },
            dismissButton = {
                Row {
                    TextButton(onClick = {
                        showExportDialog = false
                        pendingPreset = ExportPreset.HD_720
                        exportDestinationPicker.launch("FlowMotion_720p.mp4")
                    }) { Text("720p", color = PurpleLight) }
                    TextButton(onClick = { showExportDialog = false }) { Text("BATAL", color = Muted) }
                }
            },
            containerColor = Panel
        )
    }

    if (exportJob != null) {
        AlertDialog(
            onDismissRequest = {},
            title = { Text("Sedang export", color = Txt) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    val progress = exportProgress
                    Text(
                        if (progress == null) "Menyiapkan encoder…" else
                            "${progress.completedFrames} / ${progress.totalFrames} frame",
                        color = Muted
                    )
                    LinearProgressIndicator(
                        progress = { progress?.fraction?.coerceIn(0f, 1f) ?: 0f },
                        modifier = Modifier.fillMaxWidth(),
                        color = PurpleLight
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { exportJob?.cancel() }) { Text("BATALKAN", color = PurpleLight) }
            },
            containerColor = Panel
        )
    }

    exportMessage?.let { message ->
        AlertDialog(
            onDismissRequest = { exportMessage = null },
            title = { Text("Status export", color = Txt) },
            text = { Text(message, color = Muted) },
            confirmButton = {
                TextButton(onClick = { exportMessage = null }) { Text("OK", color = PurpleLight) }
            },
            containerColor = Panel
        )
    }
}

@Composable
private fun ImportTool(label: String, color: Color, onClick: () -> Unit) {
    Surface(
        Modifier.clip(RoundedCornerShape(7.dp)).clickable(onClick = onClick),
        color = Raised
    ) {
        Text(label, Modifier.padding(horizontal = 12.dp, vertical = 10.dp), color = color, fontSize = 9.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun MiniControl(label: String, onClick: () -> Unit) {
    Surface(Modifier.clip(RoundedCornerShape(6.dp)).clickable(onClick = onClick), color = Raised) {
        Text(label, Modifier.padding(horizontal = 9.dp, vertical = 7.dp), color = Txt, fontSize = 10.sp)
    }
}

private fun queryDisplayName(resolver: android.content.ContentResolver, uri: Uri): String {
    var cursor: Cursor? = null
    return try {
        cursor = resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
        if (cursor != null && cursor.moveToFirst()) {
            cursor.getString(cursor.getColumnIndexOrThrow(OpenableColumns.DISPLAY_NAME))
        } else {
            uri.lastPathSegment ?: "Imported media"
        }
    } catch (_: Exception) {
        "Imported media"
    } finally {
        cursor?.close()
    }
}

private fun decodeSampledImage(context: android.content.Context, uri: Uri): Bitmap? {
    val resolver = context.contentResolver
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

    var sampleSize = 1
    while (bounds.outWidth / sampleSize > 1280 || bounds.outHeight / sampleSize > 1280) {
        sampleSize *= 2
    }
    val options = BitmapFactory.Options().apply {
        inSampleSize = sampleSize
        inPreferredConfig = Bitmap.Config.ARGB_8888
    }
    return resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) }
}

private fun extractVideoThumbnail(context: android.content.Context, uri: Uri): Bitmap? {
    val retriever = MediaMetadataRetriever()
    return try {
        retriever.setDataSource(context, uri)
        retriever.getFrameAtTime(0L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
    } finally {
        retriever.release()
    }
}
