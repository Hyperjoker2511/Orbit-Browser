package com.orbit.browser

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File
import java.nio.file.Files

/**
 * Patch 2.3 — the crash catcher must record a crash and a mid-load kill,
 * and stay silent when the last run ended cleanly. The file functions
 * take a plain directory, so these run on the JVM with a temp dir.
 */
class CrashCatcherTest {

    private lateinit var dir: File

    @Before
    fun setUp() {
        dir = Files.createTempDirectory("orbit-crash-test").toFile()
    }

    @After
    fun tearDown() {
        dir.deleteRecursively()
    }

    @Test
    fun `no files means no crash to report`() {
        assertNull(CrashCatcher.readLastCrash(dir))
    }

    @Test
    fun `a written crash report reads back with the exception line`() {
        val error = RuntimeException("Test crash boom")
        CrashCatcher.writeCrashReport(dir, error)

        val last = CrashCatcher.readLastCrash(dir)
        assertEquals("Orbit crashed", last?.headline)
        assertTrue(last?.detail?.contains("Test crash boom") == true)
    }

    @Test
    fun `a load marker alone means killed during load`() {
        CrashCatcher.markLoading(dir, "https://www.google.com/search?q=test")

        val last = CrashCatcher.readLastCrash(dir)
        assertEquals("Orbit closed while loading a page", last?.headline)
        assertTrue(
            last?.detail?.contains("https://www.google.com/search?q=test") == true,
        )
    }

    @Test
    fun `a finished load clears the marker`() {
        CrashCatcher.markLoading(dir, "https://www.google.com")
        CrashCatcher.clearLoadMarker(dir)

        assertNull(CrashCatcher.readLastCrash(dir))
    }

    @Test
    fun `clear removes both the crash report and the marker`() {
        CrashCatcher.writeCrashReport(dir, RuntimeException("boom"))
        CrashCatcher.markLoading(dir, "https://example.com")
        CrashCatcher.clear(dir)

        assertNull(CrashCatcher.readLastCrash(dir))
    }

    @Test
    fun `a crash plus a marker names the page it died on`() {
        CrashCatcher.writeCrashReport(dir, RuntimeException("boom"))
        CrashCatcher.markLoading(dir, "https://www.google.com/search?q=test")

        val last = CrashCatcher.readLastCrash(dir)
        assertEquals("Orbit crashed", last?.headline)
        assertTrue(
            last?.detail?.contains("https://www.google.com/search?q=test") == true,
        )
    }

    @Test
    fun `a huge exception message is truncated in the stored report`() {
        val longMessage = "x".repeat(20_000)
        CrashCatcher.writeCrashReport(dir, RuntimeException(longMessage))

        val stored = File(dir, "orbit-crash-report.txt").readText()
        assertTrue(stored.length <= 4_500)
        assertTrue(CrashCatcher.readLastCrash(dir)?.headline == "Orbit crashed")
    }

    @Test
    fun `the crash detail names the crashing call, the first stack frame`() {
        val error = RuntimeException("Test crash boom")
        CrashCatcher.writeCrashReport(dir, error)

        val last = CrashCatcher.readLastCrash(dir)
        // The first frame is this test method itself — the detail must
        // carry a stack frame line, not just the exception. Patch 2.6:
        // the 2.5 card showed only "java.lang.IllegalStateException:"
        // for the YouTube crash, which named nothing.
        val firstFrame = error.stackTrace.first().toString()
        assertTrue(last?.detail?.contains(firstFrame) == true)
    }
}
