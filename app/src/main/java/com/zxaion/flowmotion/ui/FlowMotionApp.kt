package com.zxaion.flowmotion.ui

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.viewmodel.compose.viewModel
import com.zxaion.flowmotion.editor.AppScreen
import com.zxaion.flowmotion.editor.ProjectViewModel

@Composable
fun FlowMotionApp() {
    val context = LocalContext.current
    val viewModel: ProjectViewModel = viewModel(
        factory = ProjectViewModel.Factory(context.applicationContext)
    )
    val state by viewModel.state.collectAsState()

    when (state.screen) {
        AppScreen.HOME -> HomeScreen(
            state = state,
            onCreate = { viewModel.navigate(AppScreen.CREATE_PROJECT) },
            onOpenProjects = { viewModel.navigate(AppScreen.PROJECTS) },
            onOpenProject = viewModel::openProject,
            onRename = viewModel::renameProject,
            onDuplicate = viewModel::duplicateProject,
            onDelete = viewModel::deleteProject
        )
        AppScreen.PROJECTS -> ProjectListScreen(
            state = state,
            onHome = { viewModel.navigate(AppScreen.HOME) },
            onCreate = { viewModel.navigate(AppScreen.CREATE_PROJECT) },
            onOpenProject = viewModel::openProject,
            onRename = viewModel::renameProject,
            onDuplicate = viewModel::duplicateProject,
            onDelete = viewModel::deleteProject
        )
        AppScreen.CREATE_PROJECT -> ProjectSetupScreen(
            onBack = { viewModel.navigate(AppScreen.HOME) },
            onCreate = viewModel::createProject
        )
        AppScreen.EDITOR -> {
            val project = state.activeProject
            if (project == null) {
                CircularProgressIndicator()
            } else {
                EditorScreen(initialProject = project, onBack = viewModel::closeEditor, onProjectChange = viewModel::updateActiveProject)
            }
        }
    }

    state.errorMessage?.let { message ->
        AlertDialog(
            onDismissRequest = viewModel::clearError,
            title = { Text("Flow Motion") },
            text = { Text(message) },
            confirmButton = {
                TextButton(onClick = viewModel::clearError) { Text("OK") }
            }
        )
    }
}
