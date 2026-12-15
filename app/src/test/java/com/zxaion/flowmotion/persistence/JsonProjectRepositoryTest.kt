package com.zxaion.flowmotion.persistence

import com.zxaion.flowmotion.core.model.EditorLayer
import com.zxaion.flowmotion.core.model.EditorProject
import com.zxaion.flowmotion.core.model.LayerType
import java.io.File
import java.nio.file.Files
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class JsonProjectRepositoryTest {
    private val directory: File = Files.createTempDirectory("flow-motion-projects").toFile()
    private var clockValue = 1_000L
    private val repository = JsonProjectRepository(directory, clock = { clockValue })

    @After
    fun tearDown() {
        directory.deleteRecursively()
    }

    @Test
    fun savesAndReloadsProjectWithLayerData() {
        val project = EditorProject(
            name = "Portrait edit",
            width = 1080,
            height = 1920,
            frameRate = 60,
            durationFrames = 900,
            backgroundColor = "#FF101018",
            layers = listOf(EditorLayer(name = "Title", type = LayerType.TEXT, endFrame = 120))
        )

        val saved = repository.saveProject(project)
        val loaded = repository.getProject(project.id)

        assertNotNull(loaded)
        assertEquals(project, loaded!!.project)
        assertEquals(1_000L, saved.createdAtEpochMs)
        assertEquals(1_000L, saved.updatedAtEpochMs)
    }


    @Test
    fun persistsMotionKeyframesAndManualTrackingPoints() {
        val layer = EditorLayer(
            name = "Tracked shape",
            type = LayerType.SHAPE,
            motion = com.zxaion.flowmotion.core.model.LayerMotion(
                x = com.zxaion.flowmotion.core.model.AnimatedFloat(
                    listOf(com.zxaion.flowmotion.core.model.FloatKeyframe(12, 120f))
                ),
                trackingPoints = listOf(com.zxaion.flowmotion.core.model.TrackPoint(12, 0.25f, 0.75f)),
                anchor3D = com.zxaion.flowmotion.core.model.Anchor3D("anchor-1", "Pivot", 1f, 2f, 3f)
            )
        )
        val project = EditorProject(layers = listOf(layer))
        repository.saveProject(project)
        val loaded = repository.getProject(project.id)!!.project.layers.single()
        assertEquals(layer.motion, loaded.motion)
    }

    @Test
    fun updatesTimestampAndKeepsOriginalCreationTime() {
        val project = EditorProject(name = "Before")
        repository.saveProject(project)
        clockValue = 2_000L
        val updated = repository.saveProject(project.copy(name = "After"))

        assertEquals(1_000L, updated.createdAtEpochMs)
        assertEquals(2_000L, updated.updatedAtEpochMs)
    }

    @Test
    fun listsNewestProjectsFirst() {
        val first = EditorProject(name = "First")
        repository.saveProject(first)
        clockValue = 2_000L
        val second = EditorProject(name = "Second")
        repository.saveProject(second)

        assertEquals(
            listOf("Second", "First"),
            repository.listProjects().documents.map { it.project.name }
        )
    }

    @Test
    fun reportsCorruptFilesWithoutDeletingThem() {
        val corrupt = File(directory, "corrupt.json")
        directory.mkdirs()
        corrupt.writeText("{ invalid json")

        val result = repository.listProjects()

        assertEquals(1, result.unreadableCount)
        assertTrue(corrupt.exists())
    }

    @Test
    fun migratesLegacyProjectWithoutEnvelopeOrBackgroundColor() {
        val id = "legacy-project"
        directory.mkdirs()
        File(directory, "$id.json").writeText(
            """{"id":"$id","name":"Legacy","width":1080,"height":1920,"frameRate":30,"durationFrames":300,"layers":[{"id":"legacy-layer","name":"Legacy layer","type":"SHAPE","startFrame":0,"endFrame":10,"transform":{"x":0.0,"y":0.0,"scaleX":1.0,"scaleY":1.0,"rotationDegrees":0.0,"opacity":1.0},"transform3D":{"x":0.0,"y":0.0,"z":0.0,"rotationX":0.0,"rotationY":0.0,"rotationZ":0.0}}]}"""
        )

        val migrated = repository.getProject(id)

        assertNotNull(migrated)
        assertEquals("#FF000000", migrated!!.project.backgroundColor)
        assertEquals("Legacy", migrated.project.name)
        assertTrue(migrated.project.layers.single().motion.x.keyframes.isEmpty())
    }

    @Test
    fun deletesOnlyTheRequestedProject() {
        val first = EditorProject(name = "Keep")
        val second = EditorProject(name = "Remove")
        repository.saveProject(first)
        repository.saveProject(second)

        assertTrue(repository.deleteProject(second.id))
        assertNull(repository.getProject(second.id))
        assertNotNull(repository.getProject(first.id))
        assertFalse(repository.deleteProject(second.id))
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsPathTraversalProjectIds() {
        repository.getProject("../outside")
    }
    
    @Test
    fun persistsIndependentMediaLibraryAssetsAcrossProjectReload() {
        val asset = com.zxaion.flowmotion.core.model.MediaAsset(
            id = "library-image",
            name = "Background",
            type = LayerType.IMAGE,
            uri = "content://media/images/background",
            mimeType = "image/png"
        )
        val project = EditorProject(mediaAssets = listOf(asset))

        repository.saveProject(project)

        assertEquals(listOf(asset), repository.getProject(project.id)!!.project.mediaAssets)
    }

    @Test
    fun migratesMediaSourcesFromLegacyTimelineLayersIntoLibrary() {
        val id = "legacy-media"
        directory.mkdirs()
        File(directory, "$id.json").writeText(
            """{"schemaVersion":1,"project":{"id":"$id","name":"Legacy media","width":1080,"height":1920,"frameRate":30,"durationFrames":300,"backgroundColor":"#FF000000","layers":[{"id":"legacy-video","name":"Video","type":"FOOTAGE","startFrame":0,"endFrame":120,"transform":{"x":0.0,"y":0.0,"scaleX":1.0,"scaleY":1.0,"rotationDegrees":0.0,"opacity":1.0},"transform3D":{"x":0.0,"y":0.0,"z":0.0,"rotationX":0.0,"rotationY":0.0,"rotationZ":0.0},"mediaUri":"content://media/video/legacy","mediaMimeType":"video/mp4","mediaDurationMs":5000}]},"createdAtEpochMs":1000,"updatedAtEpochMs":1000}"""
        )

        val migrated = repository.getProject(id)!!.project

        assertEquals(1, migrated.mediaAssets.size)
        assertEquals("content://media/video/legacy", migrated.mediaAssets.single().uri)
        assertEquals(LayerType.FOOTAGE, migrated.mediaAssets.single().type)
        assertEquals("video/mp4", migrated.mediaAssets.single().mimeType)
        assertEquals(5_000L, migrated.mediaAssets.single().durationMs)
    }

    @Test
    fun persistsMediaSourceReferenceAcrossProjectReload() {
        val layer = EditorLayer(
            name = "Clip",
            type = LayerType.FOOTAGE,
            endFrame = 120,
            mediaUri = "content://com.android.providers.media.documents/document/video%3A42",
            mediaMimeType = "video/mp4",
            mediaDurationMs = 12_500L
        )
        val project = EditorProject(layers = listOf(layer))

        repository.saveProject(project)

        val loaded = repository.getProject(project.id)!!.project
        assertEquals(layer.mediaUri, loaded.layers.single().mediaUri)
        assertEquals("video/mp4", loaded.layers.single().mediaMimeType)
        assertEquals(12_500L, loaded.layers.single().mediaDurationMs)
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsNonContentMediaSourceUris() {
        val project = EditorProject(
            layers = listOf(
                EditorLayer(
                    name = "External",
                    type = LayerType.IMAGE,
                    mediaUri = "https://example.invalid/image.png",
                    mediaMimeType = "image/png"
                )
            )
        )
        repository.saveProject(project)
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsDuplicateLayerIds() {
        val duplicateId = "same-layer"
        val project = EditorProject(
            layers = listOf(
                EditorLayer(id = duplicateId, name = "A", type = LayerType.SHAPE),
                EditorLayer(id = duplicateId, name = "B", type = LayerType.SHAPE)
            )
        )
        repository.saveProject(project)
    }
}
