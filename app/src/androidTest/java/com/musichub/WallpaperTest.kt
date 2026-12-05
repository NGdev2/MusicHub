package com.musichub

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.musichub.core.PixelSize
import com.musichub.core.wallpaperPlan
import com.musichub.ui.decodeLegacyWallpaper
import com.musichub.ui.decodeWallpaper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class WallpaperTest {
    private val resources = ApplicationProvider.getApplicationContext<Context>().resources
    private val source = PixelSize(2823, 5016)

    @Test fun bundledImageDecodesToWindowSize() {
        val viewport = PixelSize(1344, 2992)
        val bitmap = decodeWallpaper(resources, viewport)
        try {
            val expected = wallpaperPlan(source, viewport).output
            assertEquals(expected.width, bitmap.width)
            assertEquals(expected.height, bitmap.height)
            assertTrue(bitmap.byteCount.toLong() < source.rgbaBytes)
        } finally {
            bitmap.recycle()
        }
    }

    @Test fun legacyDecoderHandlesPortraitAndLandscape() {
        for (viewport in listOf(PixelSize(720, 1280), PixelSize(1280, 720))) {
            val bitmap = decodeLegacyWallpaper(resources, viewport)
            try {
                assertEquals(viewport.width, bitmap.width)
                assertEquals(viewport.height, bitmap.height)
                assertTrue(bitmap.byteCount.toLong() < source.rgbaBytes)
            } finally {
                bitmap.recycle()
            }
        }
    }
}
