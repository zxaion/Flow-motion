package com.zxaion.flowmotion.editor

import com.zxaion.flowmotion.core.model.EditorLayer
import com.zxaion.flowmotion.core.model.EditorProject
import com.zxaion.flowmotion.core.model.LayerType
import com.zxaion.flowmotion.core.model.Transform2D
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class EditorCoreTest {
    @Test fun frameConversionsUseIntegerFrameIndices() {
        assertEquals(2.0, TimelineMath.frameToSeconds(60, 30), 0.0001)
        assertEquals(60, TimelineMath.secondsToFrame(2.0, 30))
        assertEquals("00:01:02:05", TimelineMath.formatTimecode(62 * 30 + 5, 30))
        assertEquals(299, TimelineMath.clampFrame(400, 300))
    }

    @Test fun playbackAdvancesAndStopsAtLastValidFrame() {
        assertEquals(45, TimelineMath.advanceFrame(15, 1_000_000_000L, 30, 300))
        assertEquals(299, TimelineMath.advanceFrame(290, 1_000_000_000L, 30, 300))
    }

    @Test fun layerOperationsPreserveUnchangedLayers() {
        val first = EditorLayer(id = "first", name = "First", type = LayerType.SHAPE)
        val second = EditorLayer(id = "second", name = "Second", type = LayerType.TEXT)
        val project = EditorProject(durationFrames = 300, layers = listOf(first, second))
        val moved = EditorProjectOperations.reorderLayer(project, "second", 0)
        assertEquals(listOf("second", "first"), moved.layers.map { it.id })

        val hidden = EditorProjectOperations.setVisibility(moved, "first", false)
        assertFalse(hidden.layers.last().isVisible)
        assertTrue(hidden.layers.first().isVisible)

        val transformed = EditorProjectOperations.updateLayer(
            hidden, "second", Transform2D(x = 120f, y = 80f, opacity = 0.5f)
        )
        assertEquals(120f, transformed.layers.first().transform.x)
        assertEquals("first", transformed.layers.last().id)
    }

    @Test fun duplicateLayerCreatesIndependentIdentityAndPreservesLayerData() {
        val source = EditorLayer(
            id = "source",
            name = "Title",
            type = LayerType.TEXT,
            transform = Transform2D(x = 10f, y = 20f),
            parentLayerId = "parent"
        )
        val parent = EditorLayer(id = "parent", name = "Parent", type = LayerType.NULL_OBJECT)
        val project = EditorProject(layers = listOf(parent, source))

        val duplicated = EditorProjectOperations.duplicateLayer(project, "source")
        val copy = duplicated.layers.last()

        assertEquals(3, duplicated.layers.size)
        assertTrue(copy.id != source.id)
        assertEquals("Title Copy", copy.name)
        assertEquals(34f, copy.transform.x)
        assertEquals(44f, copy.transform.y)
        assertEquals(source.parentLayerId, copy.parentLayerId)
        assertEquals(source.type, copy.type)
        assertEquals(source, duplicated.layers[1])
    }

    @Test fun duplicateLayerDoesNotDuplicateLockedOrMissingLayer() {
        val locked = EditorLayer(id = "locked", name = "Locked", type = LayerType.TEXT, isLocked = true)
        val project = EditorProject(layers = listOf(locked))

        assertEquals(project, EditorProjectOperations.duplicateLayer(project, "locked"))
        assertEquals(project, EditorProjectOperations.duplicateLayer(project, "missing"))
    }

    @Test fun undoRedoRestoresDuplicatedLayerSnapshot() {
        val original = EditorProject(layers = listOf(
            EditorLayer(id = "layer", name = "Layer", type = LayerType.SHAPE)
        ))
        val duplicated = EditorProjectOperations.duplicateLayer(original, "layer")
        val history = ProjectUndoRedo()

        history.record(original, duplicated)
        val undone = history.undo(duplicated)
        assertEquals(original, undone)
        val redone = history.redo(requireNotNull(undone))
        assertEquals(duplicated, redone)
    }

    @Test fun deleteParentAlsoRemovesDescendants() {
        val parent = EditorLayer(id = "parent", name = "Parent", type = LayerType.NULL_OBJECT)
        val child = EditorLayer(id = "child", name = "Child", type = LayerType.SHAPE, parentLayerId = "parent")
        val grandchild = EditorLayer(id = "grandchild", name = "Grandchild", type = LayerType.SHAPE, parentLayerId = "child")
        val project = EditorProject(layers = listOf(parent, child, grandchild))
        assertTrue(EditorProjectOperations.deleteLayer(project, "parent").layers.isEmpty())
    }

    @Test fun undoRedoMovesBetweenSnapshotsAndClearsRedoOnNewEdit() {
        val original = EditorProject(name = "Original")
        val changed = original.copy(name = "Changed")
        val third = original.copy(name = "Third")
        val history = ProjectUndoRedo()
        history.record(original, changed)
        assertTrue(history.canUndo())
        assertEquals(original, history.undo(changed))
        assertTrue(history.canRedo())
        assertEquals(changed, history.redo(original))
        history.undo(changed)
        history.record(original, third)
        assertFalse(history.canRedo())
        assertNull(history.redo(third))
    }

    @Test fun trimRejectsOutOfProjectRange() {
        val layer = EditorLayer(id = "layer", name = "Layer", type = LayerType.SHAPE)
        val project = EditorProject(durationFrames = 100, layers = listOf(layer))
        val trimmed = EditorProjectOperations.trimLayer(project, "layer", 10, 90)
        assertEquals(10, trimmed.layers.single().startFrame)
        assertEquals(90, trimmed.layers.single().endFrame)
    }
}
