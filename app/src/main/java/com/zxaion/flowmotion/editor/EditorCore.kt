package com.zxaion.flowmotion.editor

import com.zxaion.flowmotion.core.model.EditorLayer
import com.zxaion.flowmotion.core.model.EditorProject
import com.zxaion.flowmotion.core.model.Transform2D
import java.util.ArrayDeque
import java.util.UUID

/** Frame-based timeline helpers. Frames are zero-based and project duration is an exclusive bound. */
object TimelineMath {
    fun clampFrame(frame: Int, durationFrames: Int): Int {
        require(durationFrames > 0)
        return frame.coerceIn(0, durationFrames - 1)
    }

    fun frameToSeconds(frame: Int, frameRate: Int): Double {
        require(frame >= 0 && frameRate > 0)
        return frame.toDouble() / frameRate
    }

    fun secondsToFrame(seconds: Double, frameRate: Int): Int {
        require(seconds.isFinite() && seconds >= 0.0 && frameRate > 0)
        return (seconds * frameRate).toLong().coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
    }

    fun formatTimecode(frame: Int, frameRate: Int): String {
        require(frame >= 0 && frameRate > 0)
        val totalSeconds = frame / frameRate
        val hours = totalSeconds / 3_600
        val minutes = (totalSeconds % 3_600) / 60
        val seconds = totalSeconds % 60
        val frames = frame % frameRate
        return "%02d:%02d:%02d:%02d".format(hours, minutes, seconds, frames)
    }

    /** Converts elapsed monotonic time to a frame without accumulating per-tick rounding drift. */
    fun advanceFrame(
        currentFrame: Int,
        elapsedNanos: Long,
        frameRate: Int,
        durationFrames: Int
    ): Int {
        require(elapsedNanos >= 0 && frameRate > 0 && durationFrames > 0)
        val advanced = (elapsedNanos / 1_000_000_000.0 * frameRate).toLong()
        return clampFrame((currentFrame.toLong() + advanced).coerceAtMost(Int.MAX_VALUE.toLong()).toInt(), durationFrames)
    }
}

/** Pure project mutations used by the editor and unit tests. */
object EditorProjectOperations {
    fun updateLayer(project: EditorProject, layerId: String, transform: Transform2D): EditorProject =
        project.copy(layers = project.layers.map { if (it.id == layerId && !it.isLocked) it.copy(transform = transform) else it })

    fun setVisibility(project: EditorProject, layerId: String, visible: Boolean): EditorProject =
        project.copy(layers = project.layers.map { if (it.id == layerId) it.copy(isVisible = visible) else it })

    fun setLocked(project: EditorProject, layerId: String, locked: Boolean): EditorProject =
        project.copy(layers = project.layers.map { if (it.id == layerId) it.copy(isLocked = locked) else it })

    /** Assigns or clears a parent only when the resulting graph remains valid. */
    fun setParent(project: EditorProject, childLayerId: String, parentLayerId: String?): EditorProject {
        val child = project.layers.firstOrNull { it.id == childLayerId } ?: return project
        if (child.isLocked) return project
        if (parentLayerId != null && project.layers.none { it.id == parentLayerId }) return project
        if (parentLayerId == childLayerId) return project
        val updated = project.layers.map { layer ->
            if (layer.id == childLayerId) layer.copy(parentLayerId = parentLayerId) else layer
        }
        val constraints = updated.mapNotNull { layer -> layer.parentLayerId?.let { layer.id to it } }
        return if (com.zxaion.flowmotion.core.timeline.MotionMath.validateConstraints(constraints)) {
            project.copy(layers = updated)
        } else project
    }

    fun trimLayer(project: EditorProject, layerId: String, startFrame: Int, endFrame: Int): EditorProject {
        require(startFrame >= 0 && endFrame >= startFrame)
        require(endFrame < project.durationFrames)
        return project.copy(layers = project.layers.map {
            if (it.id == layerId && !it.isLocked) it.copy(startFrame = startFrame, endFrame = endFrame) else it
        })
    }

    fun reorderLayer(project: EditorProject, layerId: String, targetIndex: Int): EditorProject {
        val sourceIndex = project.layers.indexOfFirst { it.id == layerId }
        if (sourceIndex < 0 || project.layers.isEmpty() || project.layers[sourceIndex].isLocked) return project
        val boundedTarget = targetIndex.coerceIn(0, project.layers.lastIndex)
        if (sourceIndex == boundedTarget) return project
        val reordered = project.layers.toMutableList()
        val layer = reordered.removeAt(sourceIndex)
        reordered.add(boundedTarget, layer)
        return project.copy(layers = reordered)
    }

    fun deleteLayer(project: EditorProject, layerId: String): EditorProject {
        if (project.layers.firstOrNull { it.id == layerId }?.isLocked == true) return project
        val removedIds = descendantsOf(project.layers, layerId) + layerId
        return project.copy(layers = project.layers.filterNot { it.id in removedIds })
    }

    /** Duplicates one unlocked layer with a fresh identity and a small visual offset. */
    fun duplicateLayer(project: EditorProject, layerId: String): EditorProject {
        val source = project.layers.firstOrNull { it.id == layerId } ?: return project
        if (source.isLocked) return project
        require(project.layers.size < 2_000) { "Layer limit reached." }
        val duplicate = source.copy(
            id = UUID.randomUUID().toString(),
            name = "${source.name} Copy".take(80),
            transform = source.transform.copy(
                x = source.transform.x + 24f,
                y = source.transform.y + 24f
            )
        )
        return project.copy(layers = project.layers + duplicate)
    }

    fun addLayer(project: EditorProject, layer: EditorLayer): EditorProject {
        require(project.layers.none { it.id == layer.id }) { "Layer ID already exists." }
        require(project.layers.size < 2_000) { "Layer limit reached." }
        require(layer.endFrame < project.durationFrames) { "Layer end frame exceeds project duration." }
        return project.copy(layers = project.layers + layer)
    }

    private fun descendantsOf(layers: List<EditorLayer>, parentId: String): Set<String> {
        val result = mutableSetOf<String>()
        var changed: Boolean
        do {
            changed = false
            layers.forEach { layer ->
                if (layer.parentLayerId == parentId || layer.parentLayerId?.let { it in result } == true) {
                    if (result.add(layer.id)) changed = true
                }
            }
        } while (changed)
        return result
    }
}

/** Bounded snapshot history. Each committed edit is one undo step. */
class ProjectUndoRedo(private val maxHistory: Int = 100) {
    private val undoStack = ArrayDeque<EditorProject>()
    private val redoStack = ArrayDeque<EditorProject>()

    init { require(maxHistory in 1..1_000) }

    fun record(before: EditorProject, after: EditorProject) {
        if (before == after) return
        undoStack.addLast(before)
        while (undoStack.size > maxHistory) undoStack.removeFirst()
        redoStack.clear()
    }

    fun undo(current: EditorProject): EditorProject? {
        if (undoStack.isEmpty()) return null
        redoStack.addLast(current)
        return undoStack.removeLast()
    }

    fun redo(current: EditorProject): EditorProject? {
        if (redoStack.isEmpty()) return null
        undoStack.addLast(current)
        while (undoStack.size > maxHistory) undoStack.removeFirst()
        return redoStack.removeLast()
    }

    fun canUndo(): Boolean = undoStack.isNotEmpty()
    fun canRedo(): Boolean = redoStack.isNotEmpty()
}
