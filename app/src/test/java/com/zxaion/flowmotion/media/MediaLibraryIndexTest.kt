package com.zxaion.flowmotion.media

import com.zxaion.flowmotion.core.model.LayerType
import com.zxaion.flowmotion.core.model.MediaAsset
import org.junit.Assert.assertEquals
import org.junit.Test

class MediaLibraryIndexTest {
    @Test
    fun keepsOneEntryPerSourceAndPreservesFirstAssetOrder() {
        val first = MediaAsset(id = "image-1", name = "Image", type = LayerType.IMAGE, uri = "content://media/image/1")
        val duplicate = MediaAsset(id = "image-2", name = "Image copy", type = LayerType.IMAGE, uri = "content://media/image/1")
        val video = MediaAsset(id = "video-1", name = "Video", type = LayerType.FOOTAGE, uri = "content://media/video/1")

        assertEquals(
            listOf(first, video),
            MediaLibraryIndex.uniqueAssets(listOf(first, duplicate, video))
        )
    }

    @Test
    fun ignoresBlankSourceUris() {
        val blank = MediaAsset(id = "audio-1", name = "Audio", type = LayerType.AUDIO, uri = " ")
        assertEquals(emptyList<MediaAsset>(), MediaLibraryIndex.uniqueAssets(listOf(blank)))
    }
}
