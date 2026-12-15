package com.zxaion.flowmotion.media

import com.zxaion.flowmotion.core.model.EditorLayer
import com.zxaion.flowmotion.core.model.LayerType
import org.junit.Assert.assertEquals
import org.junit.Test

class MediaLibraryIndexTest {
    @Test
    fun keepsOneEntryPerSourceAndPreservesFirstLayerOrder() {
        val first = EditorLayer(id = "image-1", name = "Image", type = LayerType.IMAGE, mediaUri = "content://media/image/1")
        val duplicate = EditorLayer(id = "image-2", name = "Image copy", type = LayerType.IMAGE, mediaUri = "content://media/image/1")
        val video = EditorLayer(id = "video-1", name = "Video", type = LayerType.FOOTAGE, mediaUri = "content://media/video/1")
        val noSource = EditorLayer(id = "shape-1", name = "Shape", type = LayerType.SHAPE)

        assertEquals(
            listOf(first, video),
            MediaLibraryIndex.uniqueAssets(listOf(first, duplicate, noSource, video))
        )
    }

    @Test
    fun ignoresBlankSourceUris() {
        val blank = EditorLayer(id = "audio-1", name = "Audio", type = LayerType.AUDIO, mediaUri = " ")
        assertEquals(emptyList<EditorLayer>(), MediaLibraryIndex.uniqueAssets(listOf(blank)))
    }
}
