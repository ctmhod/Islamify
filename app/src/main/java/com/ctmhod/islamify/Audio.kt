package com.ctmhod.islamify

import android.content.Context
import android.content.Intent
import android.net.Uri
import java.io.File
import java.util.zip.ZipInputStream

/** Private audio pack: clips live only on the phone (imported from a zip), never inside the app package. */
object Audio {
    const val REQ = 31
    var onDone: (() -> Unit)? = null

    private fun dir(c: Context) = File(c.filesDir, "audio").apply { mkdirs() }
    fun file(c: Context, id: String): File? = File(dir(c), "$id.mp3").takeIf { it.isFile && it.length() > 1000 }
    fun count(c: Context): Int = dir(c).listFiles { f -> f.name.endsWith(".mp3") }?.size ?: 0

    fun pick(a: android.app.Activity) {
        val i = Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*")
        a.startActivityForResult(i, REQ)
    }

    fun clear(c: Context) { dir(c).listFiles()?.forEach { it.delete() } }

    /** Reads a zip of clips named like m0.mp3 or e12.mp3. Returns the number of clips saved, or -1 on failure. */
    fun importZip(c: Context, uri: Uri): Int {
        var n = 0
        try {
            val d = dir(c)
            val ok = Regex("^[me][0-9]{1,2}\\.mp3$")
            c.contentResolver.openInputStream(uri)!!.use { ins ->
                ZipInputStream(ins.buffered()).use { z ->
                    while (true) {
                        val e = z.nextEntry ?: break
                        val name = e.name.substringAfterLast('/')
                        if (e.isDirectory || !ok.matches(name)) continue
                        val out = File(d, name)
                        var total = 0L
                        out.outputStream().use { o ->
                            val buf = ByteArray(16384)
                            while (true) {
                                val r = z.read(buf); if (r < 0) break
                                total += r; if (total > 20_000_000L) throw java.io.IOException("too large")
                                o.write(buf, 0, r)
                            }
                        }
                        n++
                    }
                }
            }
        } catch (e: Throwable) { ErrorLog.write(c, "audio import", e); return -1 }
        return n
    }

    fun handle(a: android.app.Activity, data: Intent?) {
        val uri = data?.data
        if (uri == null) return
        Thread {
            val n = importZip(a, uri)
            a.runOnUiThread {
                android.widget.Toast.makeText(a, if (n > 0) a.s("audio_done", a.dg(n)) else a.s("audio_bad"), android.widget.Toast.LENGTH_LONG).show()
                onDone?.invoke()
            }
        }.start()
    }
}
