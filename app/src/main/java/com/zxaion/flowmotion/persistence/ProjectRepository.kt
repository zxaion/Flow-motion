package com.zxaion.flowmotion.persistence

import com.google.gson.Gson
import com.google.gson.GsonBuilder
import com.google.gson.JsonArray
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.zxaion.flowmotion.core.model.EditorProject
import com.zxaion.flowmotion.core.model.LayerType
import com.zxaion.flowmotion.core.model.MediaAsset
import java.io.File
import java.io.FileOutputStream
import java.io.OutputStreamWriter
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.UUID

data class ProjectDocument(
    val project: EditorProject,
    val createdAtEpochMs: Long,
    val updatedAtEpochMs: Long
)

data class ProjectListResult(
    val documents: List<ProjectDocument>,
    val unreadableCount: Int
)

interface ProjectRepository {
    fun listProjects(): ProjectListResult
    fun getProject(projectId: String): ProjectDocument?
    fun saveProject(project: EditorProject): ProjectDocument
    fun deleteProject(projectId: String): Boolean
}

/**
 * Stores each project as an independent, versioned JSON document.
 * Writes are staged in the same directory and atomically moved into place.
 */
class JsonProjectRepository(
    private val directory: File,
    private val gson: Gson = GsonBuilder().disableHtmlEscaping().create(),
    private val clock: () -> Long = System::currentTimeMillis
) : ProjectRepository {

    override fun listProjects(): ProjectListResult {
        if (!directory.exists()) return ProjectListResult(emptyList(), 0)
        val files = directory.listFiles { file -> file.isFile && file.extension == FILE_EXTENSION }
            ?: return ProjectListResult(emptyList(), 0)

        val documents = mutableListOf<ProjectDocument>()
        var unreadable = 0
        files.forEach { file ->
            try {
                documents += readDocument(file)
            } catch (_: Exception) {
                unreadable++
            }
        }
        return ProjectListResult(
            documents = documents.sortedByDescending { it.updatedAtEpochMs },
            unreadableCount = unreadable
        )
    }

    override fun getProject(projectId: String): ProjectDocument? {
        validateProjectId(projectId)
        val file = projectFile(projectId)
        if (!file.exists()) return null
        return readDocument(file)
    }

    override fun saveProject(project: EditorProject): ProjectDocument {
        validateProject(project)
        if (!directory.exists() && !directory.mkdirs()) {
            throw IllegalStateException("Unable to create the project storage directory.")
        }

        val target = projectFile(project.id)
        val existing = if (target.exists()) runCatching { readDocument(target) }.getOrNull() else null
        val now = clock().coerceAtLeast(existing?.updatedAtEpochMs ?: 0L)
        val document = ProjectDocument(
            project = project,
            createdAtEpochMs = existing?.createdAtEpochMs ?: now,
            updatedAtEpochMs = now
        )
        val envelope = StoredProject(
            schemaVersion = CURRENT_SCHEMA_VERSION,
            project = project,
            createdAtEpochMs = document.createdAtEpochMs,
            updatedAtEpochMs = document.updatedAtEpochMs
        )
        val json = gson.toJson(envelope)
        require(json.toByteArray(Charsets.UTF_8).size <= MAX_PROJECT_BYTES) {
            "Project document exceeds the 5 MB safety limit."
        }

        val temporary = File(directory, "${project.id}.${UUID.randomUUID()}.tmp")
        try {
            FileOutputStream(temporary).use { output ->
                val writer = OutputStreamWriter(output, Charsets.UTF_8)
                try {
                    writer.write(json)
                    writer.flush()
                    output.fd.sync()
                } finally {
                    writer.close()
                }
            }
            try {
                Files.move(
                    temporary.toPath(),
                    target.toPath(),
                    StandardCopyOption.ATOMIC_MOVE,
                    StandardCopyOption.REPLACE_EXISTING
                )
            } catch (_: AtomicMoveNotSupportedException) {
                Files.move(temporary.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING)
            }
        } finally {
            if (temporary.exists()) temporary.delete()
        }
        return document
    }

    override fun deleteProject(projectId: String): Boolean {
        validateProjectId(projectId)
        return Files.deleteIfExists(projectFile(projectId).toPath())
    }

    private fun readDocument(file: File): ProjectDocument {
        require(file.length() in 1..MAX_PROJECT_BYTES.toLong()) { "Invalid project file size." }
        val root = JsonParser.parseString(file.readText(Charsets.UTF_8)).asJsonObject
        val schemaVersion = root.get("schemaVersion")?.takeUnless { it.isJsonNull }?.asInt ?: 0
        require(schemaVersion in 0..CURRENT_SCHEMA_VERSION) {
            "This project was created by a newer version of Flow Motion."
        }

        // Schema 0 accepted either a bare EditorProject or an envelope without a version.
        val projectJson = if (root.has("project")) root.getAsJsonObject("project") else root
        if (!projectJson.has("id")) projectJson.addProperty("id", file.nameWithoutExtension)
        if (!projectJson.has("name")) projectJson.addProperty("name", "Recovered Project")
        if (!projectJson.has("backgroundColor")) projectJson.addProperty("backgroundColor", "#FF000000")
        if (!projectJson.has("layers")) projectJson.add("layers", JsonArray())
        // Migrate media sources embedded in timeline layers into the independent project library.
        if (!projectJson.has("mediaAssets") || projectJson.get("mediaAssets").isJsonNull) {
            val migratedAssets = JsonArray()
            val seenUris = mutableSetOf<String>()
            projectJson.getAsJsonArray("layers").forEach { element ->
                val layerJson = element.asJsonObject
                val uri = layerJson.get("mediaUri")?.takeUnless { it.isJsonNull }?.asString
                if (!uri.isNullOrBlank() && seenUris.add(uri)) {
                    val asset = JsonObject()
                    asset.addProperty("id", layerJson.get("id")?.takeUnless { it.isJsonNull }?.asString ?: UUID.randomUUID().toString())
                    asset.addProperty("name", layerJson.get("name")?.takeUnless { it.isJsonNull }?.asString ?: "Imported media")
                    asset.addProperty("type", layerJson.get("type")?.takeUnless { it.isJsonNull }?.asString ?: LayerType.IMAGE.name)
                    asset.addProperty("uri", uri)
                    asset.add("mimeType", layerJson.get("mediaMimeType")?.deepCopy() ?: com.google.gson.JsonNull.INSTANCE)
                    asset.add("durationMs", layerJson.get("mediaDurationMs")?.deepCopy() ?: com.google.gson.JsonNull.INSTANCE)
                    migratedAssets.add(asset)
                }
            }
            projectJson.add("mediaAssets", migratedAssets)
        }

        // Materialize empty motion channels for older project files before Gson deserialization.
        projectJson.getAsJsonArray("layers").forEach { element ->
            val layerJson = element.asJsonObject
            if (!layerJson.has("motion") || layerJson.get("motion").isJsonNull) {
                val motion = JsonObject()
                listOf("x", "y", "scaleX", "scaleY", "rotationDegrees", "opacity").forEach { channel ->
                    val track = JsonObject()
                    track.add("keyframes", JsonArray())
                    motion.add(channel, track)
                }
                motion.add("trackingPoints", JsonArray())
                motion.add("anchor3D", com.google.gson.JsonNull.INSTANCE)
                layerJson.add("motion", motion)
            }
        }

        val project = gson.fromJson(projectJson, EditorProject::class.java)
            ?: throw IllegalArgumentException("Project data is empty.")
        require(project.id == file.nameWithoutExtension) { "Project identifier does not match its file." }
        validateProject(project)

        val createdAt = root.get("createdAtEpochMs")?.takeUnless { it.isJsonNull }?.asLong
            ?: file.lastModified().coerceAtLeast(0L)
        val updatedAt = root.get("updatedAtEpochMs")?.takeUnless { it.isJsonNull }?.asLong
            ?: createdAt
        require(createdAt >= 0L && updatedAt >= createdAt) { "Project timestamps are invalid." }
        return ProjectDocument(project, createdAt, updatedAt)
    }

    private fun projectFile(projectId: String) = File(directory, "$projectId.$FILE_EXTENSION")

    private fun validateProject(project: EditorProject) {
        validateProjectId(project.id)
        require(project.name.isNotBlank() && project.name.length <= 80) { "Project name must contain 1–80 characters." }
        require(project.width in 16..8192 && project.height in 16..8192) { "Project dimensions must be between 16 and 8192 pixels." }
        require(project.frameRate in 1..240) { "Frame rate must be between 1 and 240 FPS." }
        require(project.durationFrames in 1..1_000_000) { "Project duration is outside the supported range." }
        require(project.backgroundColor.matches(Regex("^#[0-9A-Fa-f]{6}([0-9A-Fa-f]{2})?$"))) {
            "Project background color must be a hexadecimal color."
        }
        require(project.layers.size <= MAX_LAYERS) { "Project contains too many layers." }

        require(project.mediaAssets.size <= MAX_LAYERS) { "Project contains too many media assets." }
        val assetIds = project.mediaAssets.map { asset ->
            validateProjectId(asset.id)
            require(asset.name.isNotBlank() && asset.name.length <= 120) { "Media asset name is invalid." }
            require(asset.uri.startsWith("content://") && asset.uri.length <= 4_096) { "Media asset URI is invalid." }
            require(asset.type in setOf(LayerType.IMAGE, LayerType.FOOTAGE, LayerType.AUDIO)) { "Media asset type is invalid." }
            require(asset.mimeType == null || asset.mimeType.length <= 128) { "Media asset MIME type is invalid." }
            require(asset.durationMs == null || asset.durationMs in 0L..604_800_000L) { "Media asset duration is invalid." }
            asset.id
        }
        require(assetIds.size == assetIds.toSet().size) { "Media asset identifiers must be unique within a project." }
        val assetUris = project.mediaAssets.map { it.uri }
        require(assetUris.size == assetUris.toSet().size) { "Media asset source URIs must be unique within a project." }

        val ids = project.layers.map { layer ->
            validateProjectId(layer.id)
            require(layer.name.isNotBlank() && layer.name.length <= 120) { "Layer name is invalid." }
            require(layer.startFrame >= 0 && layer.endFrame >= layer.startFrame) { "Layer frame range is invalid." }
            require(layer.transform.opacity.isFinite() && layer.transform.opacity in 0f..1f) { "Layer opacity is invalid." }
            require(
                listOf(
                    layer.transform.x, layer.transform.y, layer.transform.scaleX,
                    layer.transform.scaleY, layer.transform.rotationDegrees
                ).all(Float::isFinite)
            ) { "Layer transform contains a non-finite value." }
            require(
                listOf(
                    layer.transform3D.x, layer.transform3D.y, layer.transform3D.z,
                    layer.transform3D.rotationX, layer.transform3D.rotationY, layer.transform3D.rotationZ
                ).all(Float::isFinite)
            ) { "Layer 3D transform contains a non-finite value." }
            require(layer.mediaUri == null || layer.mediaUri.startsWith("content://")) {
                "Media source must use a persisted content URI."
            }
            require(layer.mediaMimeType == null || layer.mediaMimeType.length <= 128) {
                "Media MIME type is invalid."
            }
            require(layer.mediaDurationMs == null || layer.mediaDurationMs in 0L..604_800_000L) {
                "Media duration is outside the supported range."
            }
            require(layer.mediaUri == null || layer.type in setOf(LayerType.IMAGE, LayerType.FOOTAGE, LayerType.AUDIO)) {
                "Only media layers may contain a media source."
            }
            val motionTracks = listOf(
                layer.motion.x, layer.motion.y, layer.motion.scaleX,
                layer.motion.scaleY, layer.motion.rotationDegrees, layer.motion.opacity
            )
            motionTracks.forEach { track ->
                require(track.keyframes.size <= 10_000) { "Layer contains too many keyframes." }
                require(track.keyframes.all { it.frame < project.durationFrames }) {
                    "Keyframe exceeds project duration."
                }
            }
            layer.motion.anchor3D?.let { anchor ->
                require(anchor.id.isNotBlank() && anchor.name.isNotBlank()) { "3D anchor identity is invalid." }
                require(listOf(anchor.x, anchor.y, anchor.z).all(Float::isFinite)) { "3D anchor coordinates are invalid." }
            }
            require(layer.motion.trackingPoints.size <= 10_000) { "Layer contains too many tracking points." }
            require(layer.motion.trackingPoints.all {
                it.frame < project.durationFrames && it.x in 0f..1f && it.y in 0f..1f
            }) { "Tracking points must use normalized project coordinates and valid frames." }
            layer.id
        }
        require(ids.size == ids.toSet().size) { "Layer identifiers must be unique within a project." }

        val parentById = project.layers.associate { it.id to it.parentLayerId }
        parentById.forEach { (layerId, parentId) ->
            require(parentId == null || parentById.containsKey(parentId)) {
                "Layer $layerId references a missing parent."
            }
            val visited = mutableSetOf<String>()
            var current = layerId
            while (true) {
                require(visited.add(current)) { "Layer parent relationships contain a cycle." }
                current = parentById[current] ?: break
            }
        }
    }

    private fun validateProjectId(projectId: String) {
        require(projectId.matches(ID_PATTERN)) { "Invalid project identifier." }
    }

    private data class StoredProject(
        val schemaVersion: Int,
        val project: EditorProject,
        val createdAtEpochMs: Long,
        val updatedAtEpochMs: Long
    )

    companion object {
        const val CURRENT_SCHEMA_VERSION = 2
        private const val FILE_EXTENSION = "json"
        private const val MAX_PROJECT_BYTES = 5 * 1024 * 1024
        private const val MAX_LAYERS = 2_000
        private val ID_PATTERN = Regex("^[A-Za-z0-9_-]{1,80}$")
    }
}
