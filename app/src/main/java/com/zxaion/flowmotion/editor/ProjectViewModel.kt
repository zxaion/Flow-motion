package com.zxaion.flowmotion.editor

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.zxaion.flowmotion.core.model.EditorProject
import com.zxaion.flowmotion.persistence.AndroidProjectRepository
import com.zxaion.flowmotion.persistence.ProjectDocument
import com.zxaion.flowmotion.persistence.ProjectRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.util.UUID

enum class AppScreen { HOME, PROJECTS, CREATE_PROJECT, EDITOR }

data class ProjectUiState(
    val screen: AppScreen = AppScreen.HOME,
    val projects: List<ProjectDocument> = emptyList(),
    val activeProject: EditorProject? = null,
    val isLoading: Boolean = true,
    val unreadableProjectCount: Int = 0,
    val errorMessage: String? = null
)

class ProjectViewModel(
    private val repository: ProjectRepository,
    private val sessionStore: EditorSessionStore = NoOpEditorSessionStore
) : ViewModel() {
    private val mutex = Mutex()
    private val mutableState = MutableStateFlow(ProjectUiState())
    val state: StateFlow<ProjectUiState> = mutableState.asStateFlow()

    init {
        restoreSession()
    }

    private fun restoreSession() {
        viewModelScope.launch {
            mutex.withLock {
                mutableState.value = mutableState.value.copy(isLoading = true)
                try {
                    val session = sessionStore.load()
                    val projects = withContext(Dispatchers.IO) { repository.listProjects() }
                    val restoredProject = session.activeProjectId?.let { projectId ->
                        withContext(Dispatchers.IO) { repository.getProject(projectId) }?.project
                    }
                    val restoredScreen = when {
                        restoredProject != null -> AppScreen.EDITOR
                        session.screen == AppScreen.EDITOR -> AppScreen.HOME
                        else -> session.screen
                    }
                    if (restoredProject == null && session.activeProjectId != null) {
                        sessionStore.save(restoredScreen, null)
                    } else {
                        sessionStore.save(restoredScreen, restoredProject?.id)
                    }
                    mutableState.value = ProjectUiState(
                        screen = restoredScreen,
                        projects = projects.documents,
                        activeProject = restoredProject,
                        isLoading = false,
                        unreadableProjectCount = projects.unreadableCount
                    )
                } catch (error: Exception) {
                    mutableState.value = mutableState.value.copy(
                        screen = AppScreen.HOME,
                        activeProject = null,
                        isLoading = false,
                        errorMessage = error.message ?: "Unable to restore the previous session."
                    )
                }
            }
        }
    }

    fun navigate(screen: AppScreen) {
        val activeProjectId = mutableState.value.activeProject?.id
        sessionStore.save(screen, if (screen == AppScreen.EDITOR) activeProjectId else null)
        mutableState.value = mutableState.value.copy(screen = screen, errorMessage = null)
    }

    fun clearError() {
        mutableState.value = mutableState.value.copy(errorMessage = null)
    }

    fun refreshProjects() {
        viewModelScope.launch {
            mutex.withLock {
                mutableState.value = mutableState.value.copy(isLoading = true)
                try {
                    val result = withContext(Dispatchers.IO) { repository.listProjects() }
                    mutableState.value = mutableState.value.copy(
                        projects = result.documents,
                        unreadableProjectCount = result.unreadableCount,
                        isLoading = false,
                        errorMessage = null
                    )
                } catch (error: Exception) {
                    mutableState.value = mutableState.value.copy(
                        isLoading = false,
                        errorMessage = error.message ?: "Unable to load projects."
                    )
                }
            }
        }
    }

    fun createProject(project: EditorProject) {
        viewModelScope.launch {
            mutex.withLock {
                try {
                    val saved = withContext(Dispatchers.IO) { repository.saveProject(project) }
                    refreshListLocked()
                    sessionStore.save(AppScreen.EDITOR, saved.project.id)
                    mutableState.value = mutableState.value.copy(
                        screen = AppScreen.EDITOR,
                        activeProject = saved.project,
                        errorMessage = null
                    )
                } catch (error: Exception) {
                    mutableState.value = mutableState.value.copy(
                        errorMessage = error.message ?: "Unable to create project."
                    )
                }
            }
        }
    }

    fun openProject(projectId: String) {
        viewModelScope.launch {
            mutex.withLock {
                try {
                    val document = withContext(Dispatchers.IO) { repository.getProject(projectId) }
                        ?: throw IllegalStateException("Project no longer exists.")
                    sessionStore.save(AppScreen.EDITOR, document.project.id)
                    mutableState.value = mutableState.value.copy(
                        screen = AppScreen.EDITOR,
                        activeProject = document.project,
                        errorMessage = null
                    )
                } catch (error: Exception) {
                    mutableState.value = mutableState.value.copy(
                        errorMessage = error.message ?: "Unable to open project."
                    )
                    refreshListLocked()
                }
            }
        }
    }


    /** Updates the active editor document and persists the latest committed edit. */
    fun updateActiveProject(project: EditorProject) {
        if (mutableState.value.activeProject?.id != project.id) return
        mutableState.value = mutableState.value.copy(activeProject = project, errorMessage = null)
        viewModelScope.launch {
            mutex.withLock {
                try {
                    withContext(Dispatchers.IO) { repository.saveProject(project) }
                    refreshListLocked()
                } catch (error: Exception) {
                    mutableState.value = mutableState.value.copy(
                        errorMessage = error.message ?: "Unable to save editor changes."
                    )
                }
            }
        }
    }

    fun closeEditor() {
        viewModelScope.launch {
            mutex.withLock {
                try {
                    val active = mutableState.value.activeProject
                    if (active != null) withContext(Dispatchers.IO) { repository.saveProject(active) }
                    refreshListLocked()
                    sessionStore.save(AppScreen.HOME, null)
                    mutableState.value = mutableState.value.copy(
                        screen = AppScreen.HOME,
                        activeProject = null,
                        errorMessage = null
                    )
                } catch (error: Exception) {
                    mutableState.value = mutableState.value.copy(
                        errorMessage = error.message ?: "Unable to save project."
                    )
                }
            }
        }
    }

    fun renameProject(projectId: String, newName: String) {
        val normalizedName = newName.trim()
        if (normalizedName.isEmpty() || normalizedName.length > 80) {
            mutableState.value = mutableState.value.copy(errorMessage = "Project name must contain 1–80 characters.")
            return
        }
        viewModelScope.launch {
            mutex.withLock {
                try {
                    val document = withContext(Dispatchers.IO) { repository.getProject(projectId) }
                        ?: throw IllegalStateException("Project no longer exists.")
                    withContext(Dispatchers.IO) { repository.saveProject(document.project.copy(name = normalizedName)) }
                    refreshListLocked()
                } catch (error: Exception) {
                    mutableState.value = mutableState.value.copy(errorMessage = error.message ?: "Unable to rename project.")
                }
            }
        }
    }

    fun duplicateProject(projectId: String) {
        viewModelScope.launch {
            mutex.withLock {
                try {
                    val source = withContext(Dispatchers.IO) { repository.getProject(projectId) }
                        ?: throw IllegalStateException("Project no longer exists.")
                    val newLayerIds = source.project.layers.associate { it.id to UUID.randomUUID().toString() }
                    val duplicate = source.project.copy(
                        id = UUID.randomUUID().toString(),
                        name = "${source.project.name} Copy".take(80),
                        layers = source.project.layers.map { layer ->
                            layer.copy(
                                id = newLayerIds.getValue(layer.id),
                                parentLayerId = layer.parentLayerId?.let(newLayerIds::get)
                            )
                        }
                    )
                    withContext(Dispatchers.IO) { repository.saveProject(duplicate) }
                    refreshListLocked()
                } catch (error: Exception) {
                    mutableState.value = mutableState.value.copy(errorMessage = error.message ?: "Unable to duplicate project.")
                }
            }
        }
    }

    fun deleteProject(projectId: String) {
        viewModelScope.launch {
            mutex.withLock {
                try {
                    withContext(Dispatchers.IO) { repository.deleteProject(projectId) }
                    refreshListLocked()
                } catch (error: Exception) {
                    mutableState.value = mutableState.value.copy(errorMessage = error.message ?: "Unable to delete project.")
                }
            }
        }
    }

    private suspend fun refreshListLocked() {
        val result = withContext(Dispatchers.IO) { repository.listProjects() }
        mutableState.value = mutableState.value.copy(
            projects = result.documents,
            unreadableProjectCount = result.unreadableCount,
            isLoading = false
        )
    }

    class Factory(context: Context) : ViewModelProvider.Factory {
        private val appContext = context.applicationContext

        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            if (!modelClass.isAssignableFrom(ProjectViewModel::class.java)) {
                throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
            }
            return ProjectViewModel(
                repository = AndroidProjectRepository(appContext),
                sessionStore = AndroidEditorSessionStore(appContext)
            ) as T
        }
    }
}
