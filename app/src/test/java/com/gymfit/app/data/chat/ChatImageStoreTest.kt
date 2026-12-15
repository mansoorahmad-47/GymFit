package com.gymfit.app.data.chat

import org.junit.Assert.assertEquals
import org.junit.Test

class ChatImageStoreTest {

    @Test
    fun sampleSize_leavesNormalPhotosFullResolution() {
        assertEquals(1, ChatImageStore.computeSampleSize(800, 600, maxDim = 1024))
        assertEquals(1, ChatImageStore.computeSampleSize(1920, 1080, maxDim = 1024))
        assertEquals(1, ChatImageStore.computeSampleSize(2048, 1536, maxDim = 1024))
    }

    @Test
    fun sampleSize_subsamplesHugeCameraPhotos() {
        assertEquals(2, ChatImageStore.computeSampleSize(4000, 3000, maxDim = 1024))
        assertEquals(4, ChatImageStore.computeSampleSize(8192, 6144, maxDim = 1024))
    }

    @Test
    fun sampleSize_handlesNonPositiveDimensions() {
        assertEquals(1, ChatImageStore.computeSampleSize(0, 0, maxDim = 1024))
        assertEquals(1, ChatImageStore.computeSampleSize(-100, 500, maxDim = 1024))
    }

    @Test
    fun targetSize_preservesImagesWithinLimit() {
        assertEquals(800 to 600, ChatImageStore.computeTargetSize(800, 600, maxDim = 1024))
        assertEquals(1024 to 768, ChatImageStore.computeTargetSize(1024, 768, maxDim = 1024))
    }

    @Test
    fun targetSize_scalesLandscapeAndPortraitProportionally() {
        assertEquals(1024 to 768, ChatImageStore.computeTargetSize(2048, 1536, maxDim = 1024))
        assertEquals(768 to 1024, ChatImageStore.computeTargetSize(1536, 2048, maxDim = 1024))
        assertEquals(1024 to 1, ChatImageStore.computeTargetSize(4096, 1, maxDim = 1024))
    }
}
