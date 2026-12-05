package com.musichub.core

import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class WallpaperPlanTest {
    private val source = PixelSize(2823, 5016)

    @Test fun fullResolutionPhoneUsesOnlyVisiblePixels() {
        val plan = wallpaperPlan(source, PixelSize(1344, 2992))
        assertEquals(PixelSize(1684, 2992), plan.scaled)
        assertEquals(PixelSize(1344, 2992), plan.output)
        assertEquals(170, plan.left)
        assertEquals(0, plan.top)
        assertEquals(16_084_992L, plan.output.rgbaBytes)
        assertTrue(plan.output.rgbaBytes < source.rgbaBytes / 3)
    }

    @Test fun smallerWindowPreservesCoverAspect() {
        val plan = wallpaperPlan(source, PixelSize(1080, 2400))
        assertEquals(PixelSize(1351, 2400), plan.scaled)
        assertEquals(PixelSize(1080, 2400), plan.output)
        assertEquals(135, plan.left)
        assertEquals(0, plan.top)
        assertEquals(10_368_000L, plan.output.rgbaBytes)
    }

    @Test fun landscapeCropsVerticallyWithoutUpscaling() {
        val plan = wallpaperPlan(source, PixelSize(2992, 1344))
        assertEquals(source, plan.scaled)
        assertEquals(PixelSize(2823, 1268), plan.output)
        assertEquals(0, plan.left)
        assertEquals(1874, plan.top)
    }

    @Test fun boundsLargeWindowsAndTinyImages() {
        assertEquals(PixelSize(2304, 4096), wallpaperPlan(source, PixelSize(4320, 7680)).output)
        assertEquals(PixelSize(1, 1), wallpaperPlan(PixelSize(1, 1), PixelSize(4000, 4000)).output)
        assertEquals(PixelSize(1, 1), wallpaperPlan(source, PixelSize(1, 1)).output)
        assertFailsWith<IllegalArgumentException> { PixelSize(0, 10) }
        assertFailsWith<IllegalArgumentException> { WallpaperPlan(PixelSize(10, 10), PixelSize(11, 10)) }
    }

    @Test fun legacySamplingUsesLargestSafePowerOfTwo() {
        assertEquals(1, wallpaperSampleSize(source, wallpaperPlan(source, PixelSize(1344, 2992)).scaled))
        assertEquals(2, wallpaperSampleSize(source, wallpaperPlan(source, PixelSize(1080, 2400)).scaled))
        assertEquals(4, wallpaperSampleSize(PixelSize(4000, 8000), PixelSize(1000, 2000)))
        assertFailsWith<IllegalArgumentException> { wallpaperSampleSize(source, PixelSize(2824, 5016)) }
    }

    @Test fun plansAreCenteredAndBoundedAcrossWindowSizes() {
        val random = Random(29)
        repeat(5_000) {
            val image = PixelSize(random.nextInt(1, 8193), random.nextInt(1, 8193))
            val window = PixelSize(random.nextInt(1, 16385), random.nextInt(1, 16385))
            val plan = wallpaperPlan(image, window)
            assertTrue(plan.scaled.width in plan.output.width..image.width)
            assertTrue(plan.scaled.height in plan.output.height..image.height)
            assertTrue(plan.output.width <= minOf(window.width, 4096))
            assertTrue(plan.output.height <= minOf(window.height, 4096))
            assertTrue(plan.scaled.width - plan.output.width - 2 * plan.left in 0..1)
            assertTrue(plan.scaled.height - plan.output.height - 2 * plan.top in 0..1)
            val sample = wallpaperSampleSize(image, plan.scaled)
            assertTrue(sample > 0 && (sample and (sample - 1)) == 0)
            assertTrue(image.width / sample >= plan.scaled.width && image.height / sample >= plan.scaled.height)
            assertTrue(image.width / sample / 2 < plan.scaled.width || image.height / sample / 2 < plan.scaled.height)
        }
    }
}
