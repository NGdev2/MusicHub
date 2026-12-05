package com.musichub

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.musichub.download.DownloadPhase
import com.musichub.download.DownloadReport
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class DownloadReportTest {
    @Test fun stageDurationsAndSerialization() {
        val resolved = DownloadReport(phase = DownloadPhase.RESOLVING, phaseAt = 100).at(350)
        assertEquals(250L, resolved.resolveMs)
        val connected = resolved.copy(phase = DownloadPhase.CONNECTING, phaseAt = 350).at(850)
        assertEquals(500L, connected.connectMs)
        val downloading = connected.copy(phase = DownloadPhase.TRANSFERRING, phaseAt = 850,
            bytes = 1024, total = 4096, speed = 512, etaMs = 6000, httpStatus = 206,
            strategy = "range", streams = 4, reusedBytes = 512, networkBytes = 512).at(2850)
        assertEquals(2000L, downloading.downloadMs)
        assertEquals(25, downloading.percent)
        val restored = DownloadReport.from(downloading.data())
        assertTrue(restored.sampledAt > 0)
        assertEquals(downloading.copy(sampledAt = restored.sampledAt), restored)
        assertEquals(-1, DownloadReport().percent)
        assertEquals(100, downloading.copy(phase = DownloadPhase.DONE).percent)
    }
}
