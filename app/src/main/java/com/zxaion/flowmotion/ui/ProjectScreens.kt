package com.zxaion.flowmotion.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zxaion.flowmotion.core.model.EditorProject
import com.zxaion.flowmotion.editor.AppScreen
import com.zxaion.flowmotion.editor.ProjectUiState
import com.zxaion.flowmotion.persistence.ProjectDocument
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun HomeScreen(
    state: ProjectUiState,
    onCreate: () -> Unit,
    onOpenProjects: () -> Unit,
    onOpenProject: (String) -> Unit,
    onRename: (String, String) -> Unit,
    onDuplicate: (String) -> Unit,
    onDelete: (String) -> Unit
) {
    Scaffold(
        bottomBar = {
            ProjectNavigationBar(
                selected = AppScreen.HOME,
                onHome = {},
                onProjects = onOpenProjects,
                onCreate = onCreate
            )
        }
    ) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).padding(horizontal = 18.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text("FLOW MOTION", fontSize = 22.sp, fontWeight = FontWeight.Black, letterSpacing = 2.sp)
                Text("Motion graphics studio", color = androidx.compose.material3.MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp)
            }
            Button(
                onClick = onCreate,
                modifier = Modifier.fillMaxWidth().height(54.dp),
                shape = RoundedCornerShape(14.dp),
                contentPadding = PaddingValues(12.dp)
            ) {
                Text("+   CREATE NEW PROJECT", fontWeight = FontWeight.Bold, letterSpacing = 0.5.sp)
            }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("RECENT PROJECTS", modifier = Modifier.weight(1f), fontWeight = FontWeight.Bold, fontSize = 13.sp)
                TextButton(onClick = onOpenProjects) { Text("VIEW ALL") }
            }
            if (state.isLoading && state.projects.isEmpty()) {
                Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                    androidx.compose.material3.CircularProgressIndicator()
                }
            } else if (state.projects.isEmpty()) {
                EmptyProjectsState(onCreate)
            } else {
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(bottom = 12.dp)
                ) {
                    items(state.projects.take(5), key = { it.project.id }) { document ->
                        ProjectCard(document, onOpenProject, onRename, onDuplicate, onDelete)
                    }
                }
            }
            if (state.unreadableProjectCount > 0) {
                Text(
                    "${state.unreadableProjectCount} project file(s) could not be read. They were left untouched.",
                    color = androidx.compose.material3.MaterialTheme.colorScheme.error,
                    fontSize = 11.sp
                )
            }
        }
    }
}

@Composable
fun ProjectListScreen(
    state: ProjectUiState,
    onHome: () -> Unit,
    onCreate: () -> Unit,
    onOpenProject: (String) -> Unit,
    onRename: (String, String) -> Unit,
    onDuplicate: (String) -> Unit,
    onDelete: (String) -> Unit
) {
    Scaffold(
        bottomBar = {
            ProjectNavigationBar(
                selected = AppScreen.PROJECTS,
                onHome = onHome,
                onProjects = {},
                onCreate = onCreate
            )
        }
    ) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).padding(horizontal = 18.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text("PROJECTS", fontSize = 21.sp, fontWeight = FontWeight.Black, letterSpacing = 1.5.sp)
            if (state.projects.isEmpty() && !state.isLoading) {
                EmptyProjectsState(onCreate)
            } else {
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(bottom = 12.dp)
                ) {
                    items(state.projects, key = { it.project.id }) { document ->
                        ProjectCard(document, onOpenProject, onRename, onDuplicate, onDelete)
                    }
                }
            }
        }
    }
}

@Composable
private fun ProjectNavigationBar(
    selected: AppScreen,
    onHome: () -> Unit,
    onProjects: () -> Unit,
    onCreate: () -> Unit
) {
    NavigationBar {
        NavigationBarItem(
            selected = selected == AppScreen.HOME,
            onClick = onHome,
            icon = { Text("⌂", fontSize = 20.sp) },
            label = { Text("Home") }
        )
        NavigationBarItem(
            selected = selected == AppScreen.PROJECTS,
            onClick = onProjects,
            icon = { Text("▤", fontSize = 18.sp) },
            label = { Text("Projects") }
        )
        NavigationBarItem(
            selected = false,
            onClick = onCreate,
            icon = { Text("+", fontSize = 22.sp, fontWeight = FontWeight.Bold) },
            label = { Text("Create") }
        )
    }
}

@Composable
private fun EmptyProjectsState(onCreate: () -> Unit) {
    Column(
        Modifier.fillMaxWidth().padding(vertical = 28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text("No projects yet", fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
        Text(
            "Create a project to start building a motion design.",
            color = androidx.compose.material3.MaterialTheme.colorScheme.onSurfaceVariant,
            fontSize = 12.sp
        )
        TextButton(onClick = onCreate) { Text("CREATE PROJECT") }
    }
}

@Composable
private fun ProjectCard(
    document: ProjectDocument,
    onOpen: (String) -> Unit,
    onRename: (String, String) -> Unit,
    onDuplicate: (String) -> Unit,
    onDelete: (String) -> Unit
) {
    val project = document.project
    var menuExpanded by remember { mutableStateOf(false) }
    var renameDialog by remember { mutableStateOf(false) }
    var deleteDialog by remember { mutableStateOf(false) }
    var name by remember(project.id, project.name) { mutableStateOf(project.name) }

    Surface(
        modifier = Modifier.fillMaxWidth().clickable { onOpen(project.id) },
        shape = RoundedCornerShape(14.dp),
        color = androidx.compose.material3.MaterialTheme.colorScheme.surface
    ) {
        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(width = 66.dp, height = 82.dp)
                    .background(androidx.compose.material3.MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(8.dp)),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    aspectRatioLabel(project.width, project.height),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold
                )
            }
            Column(Modifier.weight(1f).padding(start = 12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(project.name, fontWeight = FontWeight.SemiBold, maxLines = 1)
                Text("${project.width} × ${project.height}  ·  ${project.frameRate} FPS", fontSize = 11.sp, color = androidx.compose.material3.MaterialTheme.colorScheme.onSurfaceVariant)
                Text("${project.durationFrames / project.frameRate}s  ·  ${project.layers.size} layers", fontSize = 11.sp, color = androidx.compose.material3.MaterialTheme.colorScheme.onSurfaceVariant)
                Text(formatTimestamp(document.updatedAtEpochMs), fontSize = 10.sp, color = androidx.compose.material3.MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Box {
                TextButton(onClick = { menuExpanded = true }, contentPadding = PaddingValues(4.dp)) { Text("⋮", fontSize = 22.sp) }
                DropdownMenu(expanded = menuExpanded, onDismissRequest = { menuExpanded = false }) {
                    DropdownMenuItem(text = { Text("Rename") }, onClick = { menuExpanded = false; renameDialog = true })
                    DropdownMenuItem(text = { Text("Duplicate") }, onClick = { menuExpanded = false; onDuplicate(project.id) })
                    DropdownMenuItem(text = { Text("Delete") }, onClick = { menuExpanded = false; deleteDialog = true })
                }
            }
        }
    }

    if (renameDialog) {
        AlertDialog(
            onDismissRequest = { renameDialog = false },
            title = { Text("Rename project") },
            text = {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it.take(80) },
                    singleLine = true,
                    label = { Text("Project name") }
                )
            },
            confirmButton = {
                TextButton(onClick = { onRename(project.id, name); renameDialog = false }) { Text("SAVE") }
            },
            dismissButton = { TextButton(onClick = { renameDialog = false }) { Text("CANCEL") } }
        )
    }
    if (deleteDialog) {
        AlertDialog(
            onDismissRequest = { deleteDialog = false },
            title = { Text("Delete project?") },
            text = { Text("'${project.name}' will be removed from this device.") },
            confirmButton = {
                TextButton(onClick = { onDelete(project.id); deleteDialog = false }) { Text("DELETE") }
            },
            dismissButton = { TextButton(onClick = { deleteDialog = false }) { Text("CANCEL") } }
        )
    }
}

@Composable
fun ProjectSetupScreen(
    onBack: () -> Unit,
    onCreate: (EditorProject) -> Unit
) {
    var projectName by rememberSaveable { mutableStateOf("New Project") }
    var ratio by rememberSaveable { mutableStateOf("9:16") }
    var resolution by rememberSaveable { mutableStateOf("1080p") }
    var frameRate by rememberSaveable { mutableStateOf("30 FPS") }
    var duration by rememberSaveable { mutableStateOf("30 seconds") }
    var background by rememberSaveable { mutableStateOf("Black") }

    val ratios = listOf("9:16", "16:9", "1:1", "4:5", "4:3", "3:4")
    val resolutions = listOf("480p", "720p", "1080p", "1440p", "2160p")
    val frameRates = listOf("24 FPS", "25 FPS", "30 FPS", "50 FPS", "60 FPS")
    val durations = listOf("10 seconds", "15 seconds", "30 seconds", "60 seconds")
    val backgrounds = listOf("Black", "White", "Transparent")

    Scaffold { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = onBack) { Text("‹  BACK") }
                Text("NEW PROJECT", fontSize = 18.sp, fontWeight = FontWeight.Bold)
            }
            LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                contentPadding = PaddingValues(bottom = 12.dp)
            ) {
                item {
                    OutlinedTextField(
                        value = projectName,
                        onValueChange = { projectName = it.take(80) },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        label = { Text("Project name") }
                    )
                }
                item { ChoiceField("Aspect ratio", ratio, ratios) { ratio = it } }
                item { ChoiceField("Resolution", resolution, resolutions) { resolution = it } }
                item { ChoiceField("Frame rate", frameRate, frameRates) { frameRate = it } }
                item { ChoiceField("Duration", duration, durations) { duration = it } }
                item { ChoiceField("Background", background, backgrounds) { background = it } }
                item {
                    val dimensions = calculateDimensions(ratio, resolution)
                    Surface(
                        color = androidx.compose.material3.MaterialTheme.colorScheme.surfaceVariant,
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Row(
                            Modifier.fillMaxWidth().padding(14.dp),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column {
                                Text("OUTPUT CANVAS", fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                Text("${dimensions.first} × ${dimensions.second}", fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                            }
                            Text(frameRate, color = androidx.compose.material3.MaterialTheme.colorScheme.primary)
                        }
                    }
                }
            }
            Button(
                onClick = {
                    val dimensions = calculateDimensions(ratio, resolution)
                    val fps = frameRate.substringBefore(' ').toInt()
                    val seconds = duration.substringBefore(' ').toInt()
                    val color = when (background) {
                        "White" -> "#FFFFFFFF"
                        "Transparent" -> "#00000000"
                        else -> "#FF000000"
                    }
                    onCreate(
                        EditorProject(
                            name = projectName.trim(),
                            width = dimensions.first,
                            height = dimensions.second,
                            frameRate = fps,
                            durationFrames = fps * seconds,
                            backgroundColor = color
                        )
                    )
                },
                enabled = projectName.trim().isNotEmpty(),
                modifier = Modifier.fillMaxWidth().height(52.dp)
            ) {
                Text("CREATE PROJECT", fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun ChoiceField(
    label: String,
    selected: String,
    options: List<String>,
    onSelect: (String) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Text(label, fontSize = 12.sp, color = androidx.compose.material3.MaterialTheme.colorScheme.onSurfaceVariant)
        Box {
            OutlinedButton(onClick = { expanded = true }, modifier = Modifier.fillMaxWidth()) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(selected)
                    Text("⌄")
                }
            }
            DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                options.forEach { option ->
                    DropdownMenuItem(
                        text = { Text(option) },
                        onClick = { onSelect(option); expanded = false }
                    )
                }
            }
        }
    }
}

private fun calculateDimensions(ratio: String, resolution: String): Pair<Int, Int> {
    val (ratioWidth, ratioHeight) = when (ratio) {
        "16:9" -> 16 to 9
        "1:1" -> 1 to 1
        "4:5" -> 4 to 5
        "4:3" -> 4 to 3
        "3:4" -> 3 to 4
        else -> 9 to 16
    }
    val longEdge = when (resolution) {
        "480p" -> 854
        "720p" -> 1280
        "1440p" -> 2560
        "2160p" -> 3840
        else -> 1920
    }
    val width: Int
    val height: Int
    if (ratioWidth >= ratioHeight) {
        width = longEdge
        height = (longEdge.toFloat() * ratioHeight / ratioWidth).roundToInt()
    } else {
        height = longEdge
        width = (longEdge.toFloat() * ratioWidth / ratioHeight).roundToInt()
    }
    return even(width) to even(height)
}

private fun even(value: Int): Int = (value / 2) * 2

private fun aspectRatioLabel(width: Int, height: Int): String {
    fun gcd(a: Int, b: Int): Int = if (b == 0) a else gcd(b, a % b)
    val divisor = gcd(width, height).coerceAtLeast(1)
    return "${width / divisor}:${height / divisor}"
}

private fun formatTimestamp(timestamp: Long): String =
    SimpleDateFormat("dd MMM yyyy · HH:mm", Locale.getDefault()).format(Date(timestamp))
