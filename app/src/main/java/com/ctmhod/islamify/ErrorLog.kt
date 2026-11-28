package com.ctmhod.islamify

import android.content.Context
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object ErrorLog {
    private const val MAX = 60_000

    fun file(c: Context) = File(c.filesDir, "error.log")

    fun install(c: Context) {
        val app = c.applicationContext
        val prev = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { t, e ->
            write(app, "Crash in ${t.name}", e)
            prev?.uncaughtException(t, e)
        }
    }

    fun write(c: Context, what: String, e: Throwable? = null) {
        try {
            val sw = StringWriter()
            e?.printStackTrace(PrintWriter(sw))
            val time = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date())
            val f = file(c)
            var old = if (f.exists()) f.readText() else ""
            if (old.length > MAX) old = old.takeLast(MAX / 2)
            f.writeText(old + "[$time] $what\n$sw\n")
        } catch (_: Throwable) {
        }
    }

    fun read(c: Context): String {
        val f = file(c)
        return if (f.exists() && f.length() > 0) f.readText() else ""
    }

    fun clear(c: Context) {
        file(c).delete()
    }
}
