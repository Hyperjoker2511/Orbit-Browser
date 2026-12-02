package com.orbit.browser

import android.content.Context
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Orbit crash catcher (Patch 2.3).
 *
 * The Jio box gives no logs and no tombstones — ever. So the only way to
 * learn why Orbit crashed is for Orbit to record it itself and show it
 * on screen the next time it opens (the same rule Zeph lives by: the
 * only crash evidence is what the app records and shows on screen).
 *
 * How it works:
 * - [install] sets the default uncaught-exception handler. On a crash it
 *   writes a short report (time, exception, top of the stack) to the
 *   app's private storage, then hands the crash to the previous handler
 *   so the app still dies normally — the catcher never swallows a crash.
 * - [markLoading] / [clearLoadMarker] bracket a page load. If the app
 *   is killed with no exception (for example the system killing it for
 *   memory on the 2 GB box), the marker survives and the next launch
 *   can say "closed while loading <url>" instead of guessing.
 * - [readLastCrash] is what the start page shows: the crash, or the
 *   killed-during-load marker, or null when the last run ended cleanly.
 *   [clear] dismisses it.
 *
 * The file functions take a [File] (the files dir) instead of a Context
 * so they stay unit-testable on the JVM; only [install] needs a Context.
 */
data class LastCrash(val headline: String, val detail: String)

object CrashCatcher {
    private const val CRASH_FILE = "orbit-crash-report.txt"
    private const val LOAD_MARKER_FILE = "orbit-last-load.txt"
    private const val MAX_REPORT_CHARS = 4000
    private const val MAX_STACK_LINES = 25

    /** Install the handler. Call once, first thing in MainActivity.onCreate. */
    fun install(context: Context) {
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            try {
                writeCrashReport(context.filesDir, throwable)
            } catch (_: Exception) {
                // The catcher must never make a crash worse.
            }
            if (previous != null) {
                previous.uncaughtException(thread, throwable)
            } else {
                android.os.Process.killProcess(android.os.Process.myPid())
            }
        }
    }

    /** A page load started — remember which URL, in case the app dies mid-load. */
    fun markLoading(dir: File, url: String) {
        try {
            File(dir, LOAD_MARKER_FILE).writeText(
                "LOAD ${now()} $url",
            )
        } catch (_: Exception) {
            // Marker is best-effort; a failed write must not break loading.
        }
    }

    /** A page finished loading — the load survived, drop the marker. */
    fun clearLoadMarker(dir: File) {
        try {
            File(dir, LOAD_MARKER_FILE).delete()
        } catch (_: Exception) {
            // Best-effort.
        }
    }

    /**
     * What the last run ended with, for the start page — or null when it
     * ended cleanly. A crash report wins over a load marker; a lone
     * marker means the app died mid-load without an exception.
     *
     * Patch 2.6 — the detail names the crashing call too (the first
     * stack frame), not just the exception. The 2.5 card showed only
     * "java.lang.IllegalStateException:" for the YouTube crash, which
     * says nothing about where it broke — a photo of the card has to
     * carry the answer, because no logs can ever be pulled off the box.
     */
    fun readLastCrash(dir: File): LastCrash? {
        val crashFile = File(dir, CRASH_FILE)
        val markerFile = File(dir, LOAD_MARKER_FILE)
        val markerUrl = readMarkerUrl(markerFile)
        if (crashFile.exists()) {
            val lines = try {
                crashFile.readLines()
            } catch (_: Exception) {
                emptyList()
            }
            // Line 0 is "CRASH <time>", line 1 is the exception,
            // line 2 is the first stack frame — the crashing call.
            val exceptionLine = lines.getOrNull(1) ?: "Unknown error"
            val frameLine = lines.getOrNull(2)?.trim().orEmpty()
            val detail = buildString {
                append(exceptionLine)
                if (frameLine.isNotEmpty()) append("\n$frameLine")
                if (markerUrl != null) append("\nWhile loading $markerUrl")
            }
            return LastCrash(
                headline = "Orbit crashed",
                detail = detail,
            )
        }
        if (markerUrl != null) {
            return LastCrash(
                headline = "Orbit closed while loading a page",
                detail = "No crash report was saved. The system may have " +
                    "closed Orbit while loading $markerUrl — for example, " +
                    "for memory on a 2 GB box.",
            )
        }
        return null
    }

    /** Dismiss the report (both files go). */
    fun clear(dir: File) {
        try {
            File(dir, CRASH_FILE).delete()
            File(dir, LOAD_MARKER_FILE).delete()
        } catch (_: Exception) {
            // Best-effort.
        }
    }

    /** Write the crash report. Internal so the unit test can drive it. */
    internal fun writeCrashReport(dir: File, throwable: Throwable) {
        val report = buildString {
            appendLine("CRASH ${now()}")
            appendLine(throwable.toString())
            throwable.stackTrace.take(MAX_STACK_LINES).forEach { frame ->
                appendLine("    at $frame")
            }
        }.take(MAX_REPORT_CHARS)
        File(dir, CRASH_FILE).writeText(report)
    }

    private fun readMarkerUrl(markerFile: File): String? {
        if (!markerFile.exists()) return null
        return try {
            val text = markerFile.readText().trim()
            // "LOAD <time> <url>" — the URL is everything after the second space.
            val afterLoad = text.removePrefix("LOAD ").trim()
            val url = afterLoad.substringAfter(' ', "").trim()
            url.ifEmpty { null }
        } catch (_: Exception) {
            null
        }
    }

    private fun now(): String =
        SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault()).format(Date())
}
