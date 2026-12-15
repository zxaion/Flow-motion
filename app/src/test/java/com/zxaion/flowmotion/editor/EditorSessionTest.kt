package com.zxaion.flowmotion.editor

import org.junit.Assert.assertEquals
import org.junit.Test

class EditorSessionTest {
    @Test
    fun restoresEditorWhenSavedProjectStillExists() {
        val saved = EditorSession(AppScreen.EDITOR, "project-123")

        assertEquals(saved, resolveEditorSession(saved, projectExists = true))
    }

    @Test
    fun fallsBackToHomeWhenSavedProjectWasDeleted() {
        val saved = EditorSession(AppScreen.EDITOR, "deleted-project")

        assertEquals(
            EditorSession(AppScreen.HOME, null),
            resolveEditorSession(saved, projectExists = false)
        )
    }

    @Test
    fun doesNotKeepAnActiveProjectOutsideEditorRoute() {
        val saved = EditorSession(AppScreen.PROJECTS, "stale-project")

        assertEquals(
            EditorSession(AppScreen.PROJECTS, null),
            resolveEditorSession(saved, projectExists = true)
        )
    }

    @Test
    fun invalidEditorSessionWithoutProjectFallsBackToHome() {
        val saved = EditorSession(AppScreen.EDITOR, null)

        assertEquals(
            EditorSession(AppScreen.HOME, null),
            resolveEditorSession(saved, projectExists = true)
        )
    }
}
