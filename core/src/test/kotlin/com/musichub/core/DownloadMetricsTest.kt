package com.musichub.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue

class DownloadMetricsTest {
    @Test fun throttlesAndMeasuresRate() {
        val meter = TransferMeter(10_000, 4_000_000)
        assertNull(meter.sample(500_000, 10_500))
        assertEquals(TransferSample(1_000_000, 4_000_000, 1_000, 1_000_000, 3_000), meter.sample(1_000_000, 11_000))
        assertNull(meter.sample(1_200_000, 11_200))
        assertEquals(TransferSample(1_500_000, 4_000_000, 2_000, 500_000, 5_000), meter.sample(1_500_000, 12_000))
        assertEquals(TransferSample(4_000_000, 4_000_000, 4_000, 1_000_000, 0), meter.sample(4_000_000, 14_000, final = true))
    }

    @Test fun handlesUnknownLengthAndZeroSpeed() {
        assertEquals(TransferSample(100, null, 1_000, 100, null), TransferMeter(0, -1).sample(100, 1_000))
        assertEquals(TransferSample(0, 100, 1_000, 0, null), TransferMeter(0, 100).sample(0, 1_000))
        assertEquals(TransferSample(100, 100, 0, 0, 0), TransferMeter(0, 100).sample(100, 0, final = true))
    }

    @Test fun rejectsBackwardSamples() {
        val meter = TransferMeter(0, 100)
        meter.sample(10, 1_000)
        assertFailsWith<IllegalArgumentException> { meter.sample(9, 2_000) }
        assertFailsWith<IllegalArgumentException> { meter.sample(20, 999) }
    }

    @Test fun automaticSaveOnlyOnActualPlayback() {
        val gate = AutoSaveGate()
        assertFalse(gate.shouldSave("a", true, false))
        assertFalse(gate.shouldSave("a", false, true))
        assertTrue(gate.shouldSave("a", true, true))
        assertFalse(gate.shouldSave("a", false, true))
        assertFalse(gate.shouldSave("a", true, true))
        assertTrue(gate.shouldSave("b", true, true))
        assertTrue(gate.shouldSave("a", true, true))
        assertFalse(gate.shouldSave("a", true, false))
        assertTrue(gate.shouldSave("a", true, true))
        assertFalse(gate.shouldSave(null, true, true))
    }

    @Test fun validatesCoverUrl() {
        assertEquals("https://i.ytimg.com/vi/abcdefghijk/hqdefault.jpg", artworkUrl("abcdefghijk"))
        assertFailsWith<IllegalArgumentException> { artworkUrl("../../secret") }
    }
}
