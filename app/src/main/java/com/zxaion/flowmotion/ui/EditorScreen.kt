package com.zxaion.flowmotion.ui

import android.content.Intent
import android.content.ComponentCallbacks2
import android.content.res.Configuration
import android.database.Cursor
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import androidx.media3.common.MediaItem
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import androidx.media3.ui.AspectRatioFrameLayout
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Surface
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zxaion.flowmotion.core.model.EditorLayer
import com.zxaion.flowmotion.core.model.EditorProject
import com.zxaion.flowmotion.core.model.LayerType
import com.zxaion.flowmotion.core.model.MediaAsset
import com.zxaion.flowmotion.core.model.Transform2D
import com.zxaion.flowmotion.editor.EditorProjectOperations
import com.zxaion.flowmotion.editor.ProjectUndoRedo
import com.zxaion.flowmotion.editor.TimelineMath
import com.zxaion.flowmotion.export.AndroidMp4Exporter
import com.zxaion.flowmotion.export.ExportPreset
import com.zxaion.flowmotion.export.ExportProgress
import com.zxaion.flowmotion.export.ExportSettings
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.coroutines.isActive
import kotlinx.coroutines.flow.collect
import com.zxaion.flowmotion.media.MediaThumbnailCache
import com.zxaion.flowmotion.media.AudioWaveformExtractor
import com.zxaion.flowmotion.media.AudioWaveformCache
import com.zxaion.flowmotion.media.MediaLibraryIndex

private val Bg = Color(0xFF100B19)
private val Panel = Color(0xFF1B1328)
private val Raised = Color(0xFF291C3D)
private val Purple = Color(0xFF9865E8)
private val PurpleLight = Color(0xFFB995F5)
private val Txt = Color(0xFFF2EAFB)
private val Muted = Color(0xFFAA9BBE)
private val TrackColors = listOf(Color(0xFF7650B8), Color(0xFF4D3975), Color(0xFF57416F))
private const val MAX_COMPOSITE_PREVIEW_BYTES = 24L * 1024L * 1024L
private data class CompositionPreviewImages(val bitmaps: Map<String, Bitmap>, val memoryLimited: Boolean)

@Composable
fun EditorScreen(initialProject: EditorProject, onBack: () -> Unit, onProjectChange: (EditorProject) -> Unit) {
    var project by remember(initialProject.id) { mutableStateOf(initialProject) }
    val history = remember(initialProject.id) { ProjectUndoRedo() }
    var selectedLayerId by remember(initialProject.id) { mutableStateOf(initialProject.layers.firstOrNull()?.id) }
    LaunchedEffect(initialProject) {
        if (initialProject != project) {
            project = initialProject
            if (initialProject.layers.none { it.id == selectedLayerId }) selectedLayerId = initialProject.layers.firstOrNull()?.id
        }
    }
    fun commitProject(next: EditorProject) {
        if (next == project) return
        history.record(project, next)
        project = next
        if (next.layers.none { it.id == selectedLayerId }) selectedLayerId = next.layers.firstOrNull()?.id
        onProjectChange(next)
    }
    BackHandler(onBack = onBack)
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    DisposableEffect(context.applicationContext) {
        val appContext = context.applicationContext
        val memoryCallbacks = object : ComponentCallbacks2 {
            override fun onConfigurationChanged(newConfig: Configuration) = Unit
            override fun onLowMemory() {
                MediaThumbnailCache.clear()
                AudioWaveformCache.clear()
            }
            override fun onTrimMemory(level: Int) {
                if (level >= ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW) {
                    MediaThumbnailCache.trimMemory()
                    AudioWaveformCache.trimMemory()
                }
                if (level >= ComponentCallbacks2.TRIM_MEMORY_BACKGROUND) {
                    MediaThumbnailCache.clear()
                    AudioWaveformCache.clear()
                }
            }
        }
        appContext.registerComponentCallbacks(memoryCallbacks)
        onDispose { appContext.unregisterComponentCallbacks(memoryCallbacks) }
    }
    val exporter = remember(context) { AndroidMp4Exporter(context.applicationContext) }
    var frame by remember { mutableIntStateOf(0) }
    var playing by remember { mutableStateOf(false) }
    var mediaMessage by remember { mutableStateOf<String?>(null) }
    var showMediaLibrary by remember(project.id) { mutableStateOf(true) }
    val selectedLayer = project.layers.firstOrNull { it.id == selectedLayerId }
    val selectedMediaLayer = selectedLayer?.takeIf { it.mediaUri != null }
    val currentFrame by rememberUpdatedState(frame)
    val previewPlayer = remember(context) { ExoPlayer.Builder(context.applicationContext).build() }
    DisposableEffect(previewPlayer) { onDispose { previewPlayer.release() } }
    LaunchedEffect(selectedMediaLayer?.mediaUri) {
        previewPlayer.pause()
        previewPlayer.clearMediaItems()
        val layer = selectedMediaLayer
        if (layer != null && (layer.type == LayerType.FOOTAGE || layer.type == LayerType.AUDIO)) {
            previewPlayer.setMediaItem(MediaItem.fromUri(Uri.parse(requireNotNull(layer.mediaUri))))
            previewPlayer.prepare()
        }
    }
    LaunchedEffect(selectedMediaLayer?.mediaUri, selectedMediaLayer?.startFrame, selectedMediaLayer?.endFrame, playing) {
        snapshotFlow { currentFrame }.collect { current ->
            val layer = selectedMediaLayer
            val isTimedMedia = layer?.type == LayerType.FOOTAGE || layer?.type == LayerType.AUDIO
            val isInsideLayer = layer != null && current in layer.startFrame..layer.endFrame
            previewPlayer.playWhenReady = playing && isTimedMedia && isInsideLayer
        }
    }
    LaunchedEffect(selectedMediaLayer?.mediaUri, playing, project.frameRate, selectedMediaLayer?.startFrame, selectedMediaLayer?.endFrame) {
        val layer = selectedMediaLayer
        if (layer != null && (layer.type == LayerType.FOOTAGE || layer.type == LayerType.AUDIO)) {
            if (!playing) {
                snapshotFlow { currentFrame }.collect { current ->
                    val offsetFrames = (current - layer.startFrame).coerceAtLeast(0)
                    previewPlayer.seekTo(offsetFrames * 1_000L / project.frameRate)
                }
            } else {
                while (isActive) {
                    kotlinx.coroutines.delay(250)
                    if (currentFrame !in layer.startFrame..layer.endFrame) {
                        previewPlayer.pause()
                    } else {
                        val offsetFrames = (currentFrame - layer.startFrame).coerceAtLeast(0)
                        val expectedMs = offsetFrames * 1_000L / project.frameRate
                        if (kotlin.math.abs(previewPlayer.currentPosition - expectedMs) > 180L) {
                            previewPlayer.seekTo(expectedMs)
                        }
                    }
                }
            }
        }
    }
    var showExportDialog by remember { mutableStateOf(false) }
    var pendingPreset by remember { mutableStateOf<ExportPreset?>(null) }
    var exportProgress by remember { mutableStateOf<ExportProgress?>(null) }
    var exportMessage by remember { mutableStateOf<String?>(null) }
    var exportJob by remember { mutableStateOf<Job?>(null) }
    val duration = project.durationFrames
    LaunchedEffect(playing, project.frameRate, duration) {
        var lastFrameTimeNanos = 0L
        while (playing) {
            val now = withFrameNanos { it }
            if (lastFrameTimeNanos == 0L) {
                lastFrameTimeNanos = now
            } else {
                val elapsed = (now - lastFrameTimeNanos).coerceAtLeast(0L)
                val nextFrame = TimelineMath.advanceFrame(currentFrame, elapsed, project.frameRate, duration)
                val advancedFrames = nextFrame - currentFrame
                if (advancedFrames > 0) {
                    frame = nextFrame
                    lastFrameTimeNanos += advancedFrames.toLong() * 1_000_000_000L / project.frameRate
                }
                if (nextFrame >= duration - 1) playing = false
            }
        }
    }

    fun registerMedia(uri: Uri, type: LayerType) {
        scope.launch {
            try {
                context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
                val metadata = if (type == LayerType.IMAGE) null else withContext(Dispatchers.IO) {
                    runCatching {
                        val retriever = MediaMetadataRetriever()
                        try {
                            retriever.setDataSource(context, uri)
                            retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull()
                        } finally { retriever.release() }
                    }.getOrNull()
                }
                val name = queryDisplayName(context.contentResolver, uri)
                val mimeType = context.contentResolver.getType(uri) ?: when (type) {
                    LayerType.IMAGE -> "image/*"
                    LayerType.FOOTAGE -> "video/*"
                    else -> "audio/*"
                }
                val asset = MediaAsset(
                    name = name,
                    type = type,
                    uri = uri.toString(),
                    mimeType = mimeType,
                    durationMs = metadata
                )
                val layer = EditorLayer(
                    name = name, type = type, endFrame = duration - 1,
                    mediaUri = uri.toString(), mediaMimeType = mimeType, mediaDurationMs = metadata
                )
                val next = EditorProjectOperations.addLayer(
                    project.copy(mediaAssets = MediaLibraryIndex.uniqueAssets(project.mediaAssets + asset)),
                    layer
                )
                commitProject(next)
                selectedLayerId = layer.id
                playing = false
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                mediaMessage = error.message?.take(200)
                    ?: "Media tidak dapat disimpan. Pilih file dari penyimpanan yang mendukung izin akses permanen."
            }
        }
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

    val imageSources = project.layers
        .filter { it.isVisible && frame in it.startFrame..it.endFrame && it.type == LayerType.IMAGE && it.mediaUri != null }
        .map { it.id to requireNotNull(it.mediaUri) }
    val compositionPreview by produceState(
        initialValue = CompositionPreviewImages(emptyMap(), false),
        key1 = imageSources
    ) {
        val loaded = mutableMapOf<String, Bitmap>()
        var retainedBytes = 0L
        var memoryLimited = false
        imageSources.forEach { (layerId, uri) ->
            try {
                val bitmap = MediaThumbnailCache.load(context, Uri.parse(uri), false)
                if (bitmap != null) {
                    val bytes = bitmap.allocationByteCount.toLong()
                    if (retainedBytes + bytes <= MAX_COMPOSITE_PREVIEW_BYTES) {
                        loaded[layerId] = bitmap
                        retainedBytes += bytes
                    } else {
                        memoryLimited = true
                    }
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                // A missing source remains represented by an empty canvas layer.
            }
        }
        value = CompositionPreviewImages(loaded, memoryLimited)
    }
    val waveform by produceState<List<Float>>(
        initialValue = emptyList(),
        key1 = selectedMediaLayer?.mediaUri,
        key2 = selectedMediaLayer?.type
    ) {
        val layer = selectedMediaLayer
        value = if (layer?.type == LayerType.AUDIO && layer.mediaUri != null) {
            try {
                AudioWaveformCache.load(context, Uri.parse(layer.mediaUri))
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                emptyList()
            }
        } else emptyList()
    }
    val layers = project.layers
    val exportProject = project

    val exportDestinationPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("video/mp4")
    ) { uri ->
        val preset = pendingPreset
        pendingPreset = null
        if (uri != null && preset != null) {
            exportJob = scope.launch {
                try {
                    val settings = ExportSettings.fromProject(exportProject, preset)
                    exporter.export(uri, exportProject, settings) { progress ->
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
                Text("‹", Modifier.clickable(onClick = onBack), color = Txt, fontSize = 28.sp)
                Column(Modifier.weight(1f).padding(start = 10.dp)) {
                    Text(project.name, color = Txt, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                    Text("${project.width} × ${project.height}  ·  ${project.frameRate} FPS", color = Muted, fontSize = 10.sp)
                }
                TextButton(onClick = {
                    history.undo(project)?.let { restored ->
                        project = restored
                        if (restored.layers.none { it.id == selectedLayerId }) selectedLayerId = restored.layers.firstOrNull()?.id
                        onProjectChange(restored)
                    }
                }, enabled = history.canUndo()) { Text("UNDO", color = if (history.canUndo()) PurpleLight else Muted, fontSize = 10.sp) }
                TextButton(onClick = {
                    history.redo(project)?.let { restored ->
                        project = restored
                        if (restored.layers.none { it.id == selectedLayerId }) selectedLayerId = restored.layers.firstOrNull()?.id
                        onProjectChange(restored)
                    }
                }, enabled = history.canRedo()) { Text("REDO", color = if (history.canRedo()) PurpleLight else Muted, fontSize = 10.sp) }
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
                    Text(selectedLayer?.name ?: "COMPOSITE · FIT", color = Muted, fontSize = 10.sp, maxLines = 1)
                }
                Box(
                    Modifier.weight(1f).fillMaxWidth().padding(vertical = 8.dp)
                        .clip(RoundedCornerShape(4.dp)).background(Color(0xFF08070C)),
                    contentAlignment = Alignment.Center
                ) {
                    BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        val density = androidx.compose.ui.platform.LocalDensity.current
                        val canvasScale = with(density) {
                            minOf(maxWidth.toPx() / project.width.toFloat(), maxHeight.toPx() / project.height.toFloat())
                        }
                        Box(
                            Modifier.fillMaxWidth()
                                .aspectRatio(project.width.toFloat() / project.height.toFloat())
                                .background(parseProjectColor(project.backgroundColor))
                        ) {
                            if (selectedMediaLayer?.type == LayerType.FOOTAGE &&
                                frame in selectedMediaLayer.startFrame..selectedMediaLayer.endFrame
                            ) {
                                AndroidView(
                                    factory = { viewContext ->
                                        PlayerView(viewContext).apply {
                                            player = previewPlayer
                                            useController = false
                                            resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                                        }
                                    },
                                    update = { it.player = previewPlayer },
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                            project.layers.forEachIndexed { layerIndex, layer ->
                                if (!layer.isVisible || frame !in layer.startFrame..layer.endFrame) return@forEachIndexed
                                val transformModifier = Modifier.graphicsLayer {
                                    translationX = layer.transform.x * canvasScale
                                    translationY = layer.transform.y * canvasScale
                                    scaleX = layer.transform.scaleX
                                    scaleY = layer.transform.scaleY
                                    rotationZ = layer.transform.rotationDegrees
                                    alpha = layer.transform.opacity
                                }
                                when (layer.type) {
                                    LayerType.IMAGE -> compositionPreview.bitmaps[layer.id]?.let { bitmap ->
                                        Image(
                                            bitmap = bitmap.asImageBitmap(),
                                            contentDescription = layer.name,
                                            modifier = Modifier.fillMaxSize().then(transformModifier),
                                            contentScale = ContentScale.Fit
                                        )
                                    }
                                    LayerType.SHAPE -> Box(Modifier.fillMaxSize().then(transformModifier), contentAlignment = Alignment.Center) {
                                        Box(Modifier.size(96.dp).background(TrackColors[layerIndex % TrackColors.size], RoundedCornerShape(8.dp)))
                                    }
                                    LayerType.TEXT -> Text(
                                        text = layer.name,
                                        modifier = Modifier.fillMaxSize().then(transformModifier).wrapContentSize(Alignment.Center),
                                        color = Txt,
                                        fontSize = 24.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                    else -> Unit
                                }
                            }
                            if (selectedMediaLayer?.type == LayerType.AUDIO && waveform.isNotEmpty()) {
                                Canvas(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(56.dp)) {
                                    val step = size.width / waveform.size
                                    val center = size.height / 2f
                                    waveform.forEachIndexed { index, peak ->
                                        val half = peak * (size.height * 0.46f)
                                        drawLine(
                                            color = PurpleLight,
                                            start = Offset(index * step + step / 2f, center - half),
                                            end = Offset(index * step + step / 2f, center + half),
                                            strokeWidth = (step * 0.58f).coerceAtLeast(1f),
                                            cap = StrokeCap.Round
                                        )
                                    }
                                }
                            }
                            if (compositionPreview.memoryLimited) {
                                Text(
                                    "PREVIEW MEMORY LIMIT · SOME IMAGE LAYERS HIDDEN",
                                    Modifier.align(Alignment.TopCenter).padding(4.dp),
                                    color = Muted,
                                    fontSize = 8.sp
                                )
                            }
                            if (project.layers.none { it.isVisible && it.type in setOf(LayerType.IMAGE, LayerType.SHAPE, LayerType.TEXT, LayerType.FOOTAGE) }) {
                                Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text("FLOW", color = PurpleLight, fontSize = 18.sp, fontWeight = FontWeight.Black, letterSpacing = 2.sp)
                                    Text("MOTION CANVAS", color = Muted, fontSize = 10.sp)
                                }
                            }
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
                Text(TimelineMath.formatTimecode(frame, project.frameRate), color = PurpleLight, fontSize = 12.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(7.dp), verticalAlignment = Alignment.CenterVertically) {
                    MiniControl("−1") { playing = false; frame = (frame - 1).coerceAtLeast(0) }
                    Button(
                        onClick = { playing = !playing },
                        colors = ButtonDefaults.buttonColors(containerColor = Purple),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 3.dp)
                    ) { Text(if (playing) "PAUSE" else "PLAY", fontSize = 10.sp) }
                    MiniControl("+1") { playing = false; frame = TimelineMath.clampFrame(frame + 1, duration) }
                }
                Text("${frame + 1} / $duration", color = Muted, fontSize = 10.sp)
            }

            Column(Modifier.fillMaxWidth().background(Panel).verticalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 9.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("TIMELINE", color = Txt, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    Text("${project.layers.count { it.mediaUri != null }} MEDIA · ${project.frameRate} FPS", color = Muted, fontSize = 10.sp)
                }
                Spacer(Modifier.height(7.dp))
                Slider(
                    value = frame.toFloat(),
                    onValueChange = { playing = false; frame = it.toInt().coerceIn(0, duration - 1) },
                    valueRange = 0f..(duration - 1).coerceAtLeast(1).toFloat(),
                    modifier = Modifier.fillMaxWidth()
                )
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    listOf(0, duration / 4, duration / 2, (duration * 3) / 4, duration - 1).distinct().forEach { tick ->
                        Text(TimelineMath.formatTimecode(tick, project.frameRate), color = Muted, fontSize = 8.sp)
                    }
                }
                layers.forEachIndexed { index, layer ->
                    Row(
                        Modifier.fillMaxWidth().padding(vertical = 3.dp)
                            .clip(RoundedCornerShape(5.dp))
                            .background(if (selectedLayerId == layer.id) Raised else Color.Transparent)
                            .clickable {
                                selectedLayerId = layer.id
                                playing = false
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
                        Text(layer.name, Modifier.width(88.dp), color = if (selectedLayerId == layer.id) Txt else Muted, fontSize = 10.sp, maxLines = 1)
                        BoxWithConstraints(
                            Modifier.weight(1f).height(23.dp).clip(RoundedCornerShape(4.dp))
                                .background(Color(0xFF120D1C)).border(1.dp, Color(0xFF352547), RoundedCornerShape(4.dp))
                        ) {
                            val clipStart = maxWidth * (layer.startFrame.toFloat() / duration).coerceIn(0f, 1f)
                            val clipWidth = maxWidth * ((layer.endFrame - layer.startFrame + 1).toFloat() / duration).coerceIn(0f, 1f)
                            Box(Modifier.offset(x = clipStart).width(clipWidth).fillMaxHeight()
                                .clip(RoundedCornerShape(4.dp))
                                .background(if (selectedLayerId == layer.id) Purple else TrackColors[index % TrackColors.size]))
                            Box(Modifier.offset(x = maxWidth * (frame.toFloat() / duration).coerceIn(0f, 1f))
                                .width(1.dp).fillMaxHeight().background(PurpleLight))
                        }
                    }
                    if (index < project.layers.size) {
                        Row(Modifier.fillMaxWidth().padding(start = 36.dp, bottom = 3.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            MiniControl(if (layer.isVisible) "HIDE" else "SHOW") { commitProject(EditorProjectOperations.setVisibility(project, layer.id, !layer.isVisible)) }
                            MiniControl(if (layer.isLocked) "UNLOCK" else "LOCK") { commitProject(EditorProjectOperations.setLocked(project, layer.id, !layer.isLocked)) }
                            MiniControl("DUP") {
                                val next = EditorProjectOperations.duplicateLayer(project, layer.id)
                                if (next != project) {
                                    commitProject(next)
                                    selectedLayerId = next.layers.last().id
                                }
                            }
                            MiniControl("↑") { commitProject(EditorProjectOperations.reorderLayer(project, layer.id, index - 1)); selectedLayerId = layer.id }
                            MiniControl("↓") { commitProject(EditorProjectOperations.reorderLayer(project, layer.id, index + 1)); selectedLayerId = layer.id }
                            MiniControl("IN −") {
                                val start = (layer.startFrame + 1).coerceAtMost(layer.endFrame)
                                commitProject(EditorProjectOperations.trimLayer(project, layer.id, start, layer.endFrame))
                            }
                            MiniControl("OUT +") {
                                val end = (layer.endFrame + 1).coerceAtMost(duration - 1)
                                commitProject(EditorProjectOperations.trimLayer(project, layer.id, layer.startFrame, end))
                            }
                            MiniControl("DEL") {
                                val next = EditorProjectOperations.deleteLayer(project, layer.id)
                                commitProject(next)
                                if (selectedLayerId == layer.id || next.layers.none { it.id == selectedLayerId }) {
                                    selectedLayerId = next.layers.getOrNull((index - 1).coerceAtLeast(0))?.id
                                }
                                playing = false
                            }
                        }
                    }
                }
                MediaLibrary(
                    assets = MediaLibraryIndex.uniqueAssets(project.mediaAssets),
                    expanded = showMediaLibrary,
                    onExpandedChange = { showMediaLibrary = it },
                    onAddToTimeline = { source ->
                        val layer = EditorLayer(
                            name = source.name,
                            type = source.type,
                            endFrame = duration - 1,
                            mediaUri = source.uri,
                            mediaMimeType = source.mimeType,
                            mediaDurationMs = source.durationMs
                        )
                        val next = EditorProjectOperations.addLayer(project, layer)
                        if (next != project) {
                            commitProject(next)
                            selectedLayerId = layer.id
                            playing = false
                        }
                    }
                )
                selectedLayer?.takeIf { !it.isLocked }?.let { activeLayer ->
                    EditorInspector(layer = activeLayer) { transform ->
                        commitProject(EditorProjectOperations.updateLayer(project, activeLayer.id, transform))
                    }
                }
                selectedLayer?.takeIf { !it.isLocked }?.let { activeLayer ->
                    MotionControls(project = project, layer = activeLayer, frame = frame, onProjectChange = ::commitProject)
                }
                Spacer(Modifier.height(5.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    MiniControl("−10") { playing = false; frame = (frame - 10).coerceAtLeast(0) }
                    MiniControl("+10") { playing = false; frame = TimelineMath.clampFrame(frame + 10, duration) }
                    MiniControl("START") { playing = false; frame = 0 }
                    MiniControl("END") { playing = false; frame = duration - 1 }
                }
            }

            Row(
                Modifier.fillMaxWidth().background(Panel).horizontalScroll(rememberScrollState()).padding(8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ImportTool("IMAGE", PurpleLight) { imagePicker.launch(arrayOf("image/*")) }
                ImportTool("VIDEO", Txt) { videoPicker.launch(arrayOf("video/*")) }
                ImportTool("AUDIO", Txt) { audioPicker.launch(arrayOf("audio/*")) }
                ImportTool("SHAPE", Txt) {
                    val layer = EditorLayer(name = "Shape ${project.layers.size + 1}", type = LayerType.SHAPE, endFrame = duration - 1)
                    commitProject(EditorProjectOperations.addLayer(project, layer))
                    selectedLayerId = layer.id
                }
                ImportTool("TEXT", Txt) {
                    val layer = EditorLayer(name = "Text ${project.layers.size + 1}", type = LayerType.TEXT, endFrame = duration - 1)
                    commitProject(EditorProjectOperations.addLayer(project, layer))
                    selectedLayerId = layer.id
                }
                ImportTool("NULL", PurpleLight) {
                    val layer = EditorLayer(name = "Null ${project.layers.size + 1}", type = LayerType.NULL_OBJECT, endFrame = duration - 1)
                    commitProject(EditorProjectOperations.addLayer(project, layer))
                    selectedLayerId = layer.id
                }
                listOf("EFFECTS", "TRACKING").forEach { tool ->
                    Surface(color = Raised, shape = RoundedCornerShape(7.dp)) {
                        Text(tool, Modifier.padding(horizontal = 12.dp, vertical = 10.dp), color = if (tool == "TRACKING") PurpleLight else Txt, fontSize = 9.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }

    mediaMessage?.let { message ->
        AlertDialog(
            onDismissRequest = { mediaMessage = null },
            title = { Text("Import media", color = Txt) },
            text = { Text(message, color = Muted) },
            confirmButton = { TextButton(onClick = { mediaMessage = null }) { Text("OK", color = PurpleLight) } },
            containerColor = Panel
        )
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
private fun MediaLibrary(
    assets: List<MediaAsset>,
    expanded: Boolean,
    onExpandedChange: (Boolean) -> Unit,
    onAddToTimeline: (EditorLayer) -> Unit
) {
    Column(
        Modifier.fillMaxWidth().padding(top = 8.dp)
            .clip(RoundedCornerShape(7.dp)).background(Raised).padding(8.dp)
    ) {
        Row(
            Modifier.fillMaxWidth().clickable { onExpandedChange(!expanded) },
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("MEDIA LIBRARY · ${assets.size}", color = PurpleLight, fontSize = 10.sp, fontWeight = FontWeight.Bold)
            Text(if (expanded) "HIDE" else "SHOW", color = Muted, fontSize = 9.sp)
        }
        if (expanded) {
            if (assets.isEmpty()) {
                Text("Import IMAGE, VIDEO, atau AUDIO untuk menambahkan aset.", color = Muted, fontSize = 9.sp,
                    modifier = Modifier.padding(top = 8.dp))
            } else {
                assets.takeLast(20).asReversed().forEach { asset ->
                    MediaLibraryItem(asset = asset, onAdd = { onAddToTimeline(asset) })
                }
                if (assets.size > 20) {
                    Text("Menampilkan 20 aset terbaru dari ${assets.size}.", color = Muted, fontSize = 8.sp)
                }
            }
        }
    }
}

@Composable
private fun MediaLibraryItem(asset: EditorLayer, onAdd: () -> Unit) {
    val context = LocalContext.current
    val thumbnail by produceState<Bitmap?>(
        initialValue = null,
        key1 = asset.uri,
        key2 = asset.type
    ) {
        value = if (asset.type == LayerType.IMAGE || asset.type == LayerType.FOOTAGE) {
            try {
                MediaThumbnailCache.load(context, Uri.parse(asset.uri), asset.type == LayerType.FOOTAGE)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                null
            }
        } else null
    }
    Row(
        Modifier.fillMaxWidth().padding(top = 6.dp)
            .clip(RoundedCornerShape(5.dp)).background(Panel).padding(horizontal = 7.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (thumbnail != null && !thumbnail!!.isRecycled) {
            Image(
                bitmap = thumbnail!!.asImageBitmap(),
                contentDescription = asset.name,
                modifier = Modifier.size(38.dp).clip(RoundedCornerShape(4.dp)),
                contentScale = ContentScale.Crop
            )
        } else {
            Box(
                Modifier.size(38.dp).clip(RoundedCornerShape(4.dp)).background(Color(0xFF120D1C)),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    when (asset.type) {
                        LayerType.IMAGE -> "IMG"
                        LayerType.FOOTAGE -> "VID"
                        LayerType.AUDIO -> "♪"
                        else -> "?"
                    },
                    color = PurpleLight, fontSize = 9.sp, fontWeight = FontWeight.Bold
                )
            }
        }
        Column(Modifier.weight(1f).padding(horizontal = 8.dp)) {
            Text(asset.name, color = Txt, fontSize = 9.sp, maxLines = 1)
            Text(
                when (asset.type) {
                    LayerType.IMAGE -> "IMAGE"
                    LayerType.FOOTAGE -> "VIDEO"
                    LayerType.AUDIO -> "AUDIO"
                    else -> asset.type.name
                } + (asset.durationMs?.let { " · ${it / 1_000}s" } ?: ""),
                color = Muted, fontSize = 8.sp
            )
        }
        TextButton(onClick = onAdd, contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp)) {
            Text("ADD", color = PurpleLight, fontSize = 9.sp)
        }
    }
}

private fun parseProjectColor(value: String): Color = runCatching {
    Color(android.graphics.Color.parseColor(value))
}.getOrDefault(Color.Black)

@Composable
private fun EditorInspector(layer: EditorLayer, onTransformChange: (Transform2D) -> Unit) {
    var draft by remember(layer.id, layer.transform) { mutableStateOf(layer.transform) }
    Column(Modifier.fillMaxWidth().padding(top = 6.dp).clip(RoundedCornerShape(6.dp)).background(Raised).padding(horizontal = 8.dp, vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Text("TRANSFORM · ${layer.name}", color = PurpleLight, fontSize = 9.sp, fontWeight = FontWeight.Bold)
        InspectorSlider("X", draft.x, -2_000f..2_000f, { draft = draft.copy(x = it) }) { onTransformChange(draft) }
        InspectorSlider("Y", draft.y, -2_000f..2_000f, { draft = draft.copy(y = it) }) { onTransformChange(draft) }
        InspectorSlider("SCALE X", draft.scaleX, 0.1f..5f, { draft = draft.copy(scaleX = it) }) { onTransformChange(draft) }
        InspectorSlider("SCALE Y", draft.scaleY, 0.1f..5f, { draft = draft.copy(scaleY = it) }) { onTransformChange(draft) }
        InspectorSlider("ROT", draft.rotationDegrees, -360f..360f, { draft = draft.copy(rotationDegrees = it) }) { onTransformChange(draft) }
        InspectorSlider("OPACITY", draft.opacity, 0f..1f, { draft = draft.copy(opacity = it) }) { onTransformChange(draft) }
    }
}

@Composable
private fun InspectorSlider(label: String, value: Float, range: ClosedFloatingPointRange<Float>, onValueChange: (Float) -> Unit, onFinished: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.width(58.dp), color = Muted, fontSize = 8.sp)
        Slider(value = value.coerceIn(range), onValueChange = onValueChange, valueRange = range, onValueChangeFinished = onFinished, modifier = Modifier.weight(1f))
        Text(if (label == "OPACITY") "${(value * 100).toInt()}%" else "%.1f".format(value), Modifier.width(42.dp), color = Txt, fontSize = 8.sp)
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
