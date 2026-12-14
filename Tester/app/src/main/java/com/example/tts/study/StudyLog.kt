package com.example.tts.study

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import com.example.tts.stretch.StretchKind
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * The study record: one CSV line per event (mode set, measuring on/off, each 60 s measuring cycle with D_n, D_s and the
 * neck angle, reminders, stretches opened / finished / quit, "It hurts" skips). Kept in the app's files and shared as
 * a file from Settings ("Send study record").
 */
object StudyLog {

    const val HEADER = "time,epoch_ms,device,mode,event,kind,detail,dn,ds,neck_deg"
    private const val FILE = "study_log.csv"

    @Synchronized
    fun event(
        context: Context,
        event: String,
        kind: StretchKind? = null,
        detail: String = "",
        dn: Double? = null,
        ds: Double? = null,
        neckDeg: Double? = null,
    ) {
        val now = System.currentTimeMillis()
        val file = file(context)
        if (!file.exists()) file.writeText(HEADER + "\n")
        val line = listOf(
            SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date(now)),
            now.toString(),
            Study.deviceCode(context),
            Study.mode(context).name,
            event,
            kind?.name.orEmpty(),
            detail,
            dn?.let { "%.2f".format(Locale.US, it) }.orEmpty(),
            ds?.let { "%.2f".format(Locale.US, it) }.orEmpty(),
            neckDeg?.let { "%.1f".format(Locale.US, it) }.orEmpty(),
        ).joinToString(",") { csv(it) }
        file.appendText(line + "\n")
    }

    fun lineCount(context: Context): Int = file(context).takeIf { it.exists() }?.useLines { it.count() - 1 }?.coerceAtLeast(0) ?: 0

    /** A share sheet with a copy of the log named after the participant and time. */
    fun shareIntent(context: Context): Intent? {
        val src = file(context).takeIf { it.exists() } ?: return null
        val dir = File(context.cacheDir, "exports").apply { mkdirs() }
        val stamp = SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(Date())
        val out = File(dir, "TTS_${Study.deviceCode(context)}_$stamp.csv")
        src.copyTo(out, overwrite = true)
        val uri = FileProvider.getUriForFile(context, context.packageName + ".fileprovider", out)
        return Intent(Intent.ACTION_SEND)
            .setType("text/csv")
            .putExtra(Intent.EXTRA_STREAM, uri)
            .putExtra(Intent.EXTRA_SUBJECT, out.name)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }

    private fun file(context: Context) = File(context.filesDir, FILE)

    private fun csv(value: String): String =
        if (value.any { it == ',' || it == '"' || it == '\n' }) "\"" + value.replace("\"", "\"\"") + "\"" else value
}
