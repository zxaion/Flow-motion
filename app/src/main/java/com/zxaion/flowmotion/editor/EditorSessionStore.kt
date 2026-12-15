package com.zxaion.flowmotion.editor

import android.content.Context

data class EditorSession(
    val screen: AppScreen,
    val activeProjectId: String?
)

interface EditorSessionStore {
    fun load(): EditorSession
    fun save(screen: AppScreen, activeProjectId: String?)
}

object NoOpEditorSessionStore : EditorSessionStore {
    override fun load() = EditorSession(AppScreen.HOME, null)
    override fun save(screen: AppScreen, activeProjectId: String?) = Unit
}

/** Stores only navigation/session metadata; project content remains in ProjectRepository. */
class AndroidEditorSessionStore(context: Context) : EditorSessionStore {
    private val preferences = context.applicationContext.getSharedPreferences(
        PREFERENCES_NAME,
        Context.MODE_PRIVATE
    )

    override fun load(): EditorSession {
        val screenName = preferences.getString(KEY_SCREEN, AppScreen.HOME.name)
        val screen = runCatching { AppScreen.valueOf(screenName ?: AppScreen.HOME.name) }
            .getOrDefault(AppScreen.HOME)
        return EditorSession(
            screen = screen,
            activeProjectId = preferences.getString(KEY_ACTIVE_PROJECT_ID, null)
        )
    }

    override fun save(screen: AppScreen, activeProjectId: String?) {
        preferences.edit()
            .putString(KEY_SCREEN, screen.name)
            .apply {
                if (activeProjectId.isNullOrBlank()) remove(KEY_ACTIVE_PROJECT_ID)
                else putString(KEY_ACTIVE_PROJECT_ID, activeProjectId)
            }
            .apply()
    }

    private companion object {
        const val PREFERENCES_NAME = "flow_motion_editor_session"
        const val KEY_SCREEN = "screen"
        const val KEY_ACTIVE_PROJECT_ID = "active_project_id"
    }
}

/** Drops stale editor routes and project IDs when the referenced document cannot be restored. */
internal fun resolveEditorSession(session: EditorSession, projectExists: Boolean): EditorSession {
    return if (session.screen == AppScreen.EDITOR && projectExists && !session.activeProjectId.isNullOrBlank()) {
        session
    } else if (session.screen == AppScreen.EDITOR) {
        EditorSession(AppScreen.HOME, null)
    } else {
        session.copy(activeProjectId = null)
    }
}
