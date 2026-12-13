package com.cpobaid.retrocardash.diag

import android.content.Context
import android.os.SystemClock
import android.util.Log
import java.io.File
import java.io.FileWriter
import java.io.PrintWriter
import java.io.StringWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.Executors

object DiagLogger {
    private const val LOG_TAG = "RetroCarDash"
    private const val LOG_FILE_NAME = "retrocardash_debug.log"
    private const val ROTATED_FILE_NAME = "retrocardash_debug.log.1"
    private const val MAX_LOG_BYTES = 5L * 1024L * 1024L // 5 MB

    data class NetCallStat(
        val timestampMs: Long,
        val durationMs: Long,
        val ok: Boolean,
        val errorMsg: String? = null
    )

    data class DiagSnapshot(
        val lastFixWallMs: Long,
        val totalFixes: Long,
        val lastLat: Double?,
        val lastLon: Double?,
        val lastAccuracy: Float?,
        val locationComponentActive: Boolean,
        val satellitesTotal: Int,
        val satellitesUsed: Int,
        val lastPhoton: NetCallStat?,
        val lastNominatim: NetCallStat?,
        val lastValhalla: NetCallStat?,
        val memoryAvailMb: Long,
        val memoryTotalMb: Long,
        val appStartElapsedMs: Long,
        val logFilePath: String,
        val logFileSizeKb: Long
    )

    private val stateLock = Any()
    private val fileLock = Any()
    private val dateFormat = SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.US)
    private val appStartElapsedMs: Long = SystemClock.elapsedRealtime()

    private val writerExecutor = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "DiagLogger-IO").apply { isDaemon = true }
    }

    @Volatile
    private var logFile: File? = null

    @Volatile
    private var rotatedFile: File? = null

    private var lastFixWallMs: Long = 0L
    private var totalFixes: Long = 0L
    private var lastLat: Double? = null
    private var lastLon: Double? = null
    private var lastAccuracy: Float? = null
    private var locationComponentActive: Boolean = false
    private var satellitesTotal: Int = 0
    private var satellitesUsed: Int = 0

    private var lastPhoton: NetCallStat? = null
    private var lastNominatim: NetCallStat? = null
    private var lastValhalla: NetCallStat? = null

    private var memoryAvailMb: Long = 0L
    private var memoryTotalMb: Long = 0L

    fun init(context: Context) {
        val appCtx = context.applicationContext
        val dir = appCtx.getExternalFilesDir(null) ?: appCtx.filesDir
        synchronized(fileLock) {
            if (!dir.exists()) {
                dir.mkdirs()
            }
            logFile = File(dir, LOG_FILE_NAME)
            rotatedFile = File(dir, ROTATED_FILE_NAME)
        }
    }

    fun log(tag: String, msg: String) {
        val timestamp = synchronized(stateLock) {
            dateFormat.format(Date())
        }
        val line = "[$timestamp] [$tag] $msg"
        enqueueWrite(line)
    }

    fun gpsFix(lat: Double, lon: Double, timeMs: Long, accuracy: Float?) {
        val now = System.currentTimeMillis()
        synchronized(stateLock) {
            lastFixWallMs = now
            totalFixes += 1
            lastLat = lat
            lastLon = lon
            lastAccuracy = accuracy
        }
        val accStr = accuracy?.let { String.format(Locale.US, "%.1fm", it) } ?: "n/a"
        val latStr = String.format(Locale.US, "%.6f", lat)
        val lonStr = String.format(Locale.US, "%.6f", lon)
        log("GPS", "fix lat=$latStr lon=$lonStr timeMs=$timeMs acc=$accStr")
    }

    fun gpsLost(reason: String) {
        log("GPS", "lost reason=$reason")
    }

    fun netCall(url: String, startMs: Long, endMs: Long?, errorMsg: String? = null) {
        if (endMs == null) {
            log("NET", "START $url")
            return
        }
        val durationMs = (endMs - startMs).coerceAtLeast(0L)
        val ok = errorMsg == null
        val stat = NetCallStat(
            timestampMs = endMs,
            durationMs = durationMs,
            ok = ok,
            errorMsg = errorMsg
        )
        val lower = url.lowercase(Locale.US)
        synchronized(stateLock) {
            when {
                lower.contains("photon") -> lastPhoton = stat
                lower.contains("nominatim") -> lastNominatim = stat
                lower.contains("valhalla") || lower.contains("stadiamaps") -> lastValhalla = stat
            }
        }
        val status = if (ok) "OK" else "FAIL ($errorMsg)"
        log("NET", "END $url ${durationMs}ms $status")
    }

    fun error(tag: String, msg: String, e: Throwable? = null) {
        val detail = if (e != null) {
            val sw = StringWriter()
            e.printStackTrace(PrintWriter(sw))
            val firstLines = sw.toString().lineSequence().take(6).joinToString(" | ")
            "$msg — ${e.javaClass.simpleName}: ${e.message} [$firstLines]"
        } else {
            msg
        }
        log("ERR/$tag", detail)
    }

    fun memory(availMb: Long, totalMb: Long) {
        synchronized(stateLock) {
            memoryAvailMb = availMb
            memoryTotalMb = totalMb
        }
        log("MEM", "avail=${availMb}MB total=${totalMb}MB")
    }

    fun updateLocationComponentActive(active: Boolean) {
        synchronized(stateLock) {
            locationComponentActive = active
        }
    }

    fun updateSatellites(total: Int, used: Int) {
        synchronized(stateLock) {
            satellitesTotal = total
            satellitesUsed = used
        }
    }

    fun snapshot(): DiagSnapshot {
        val file = logFile
        val path = file?.absolutePath ?: "(uninitialized)"
        val sizeKb = try {
            if (file != null && file.exists()) file.length() / 1024L else 0L
        } catch (_: Exception) {
            0L
        }
        return synchronized(stateLock) {
            DiagSnapshot(
                lastFixWallMs = lastFixWallMs,
                totalFixes = totalFixes,
                lastLat = lastLat,
                lastLon = lastLon,
                lastAccuracy = lastAccuracy,
                locationComponentActive = locationComponentActive,
                satellitesTotal = satellitesTotal,
                satellitesUsed = satellitesUsed,
                lastPhoton = lastPhoton,
                lastNominatim = lastNominatim,
                lastValhalla = lastValhalla,
                memoryAvailMb = memoryAvailMb,
                memoryTotalMb = memoryTotalMb,
                appStartElapsedMs = appStartElapsedMs,
                logFilePath = path,
                logFileSizeKb = sizeKb
            )
        }
    }

    private fun enqueueWrite(line: String) {
        try {
            writerExecutor.execute {
                writeLine(line)
            }
        } catch (e: Exception) {
            Log.e(LOG_TAG, "DiagLogger enqueue failed", e)
        }
    }

    private fun writeLine(line: String) {
        synchronized(fileLock) {
            val file = logFile ?: return
            try {
                if (file.exists() && file.length() >= MAX_LOG_BYTES) {
                    val backup = rotatedFile
                    if (backup != null) {
                        if (backup.exists()) {
                            backup.delete()
                        }
                        file.renameTo(backup)
                    }
                }
                FileWriter(file, true).use { fw ->
                    fw.write(line)
                    fw.write("\n")
                    fw.flush()
                }
            } catch (e: Exception) {
                Log.e(LOG_TAG, "DiagLogger write failed", e)
            }
        }
    }
}
