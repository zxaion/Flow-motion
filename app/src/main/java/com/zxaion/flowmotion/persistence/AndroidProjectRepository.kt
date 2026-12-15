package com.zxaion.flowmotion.persistence

import android.content.Context
import java.io.File

class AndroidProjectRepository(context: Context) : ProjectRepository {
    private val delegate = JsonProjectRepository(File(context.filesDir, "projects"))

    override fun listProjects() = delegate.listProjects()
    override fun getProject(projectId: String) = delegate.getProject(projectId)
    override fun saveProject(project: com.zxaion.flowmotion.core.model.EditorProject) =
        delegate.saveProject(project)
    override fun deleteProject(projectId: String) = delegate.deleteProject(projectId)
}
