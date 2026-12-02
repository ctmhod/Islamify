package com.ctmhod.islamify

import android.media.AudioAttributes
import android.media.MediaPlayer
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import org.json.JSONObject
import java.io.File
import java.net.URL

/** Quran listening: pick a reciter and a surah, stream it or download it for later. Recitation
 *  stays on the MEDIA stream per the audio spec (only non-Quran sounds moved to ALARM). Reciters
 *  and file URLs come from the mp3quran.net API; the Murattal edition is preferred per reciter. */
class ListenPage(val a: MainActivity) {
    fun view(): View = ToolsTab(a).page("tool_listen") { body() }

    private fun surahName(s: Surah) = if (Store.lang(a) == "ar") s.ar else s.en

    private fun body(): View {
        val box = LinearLayout(a).apply { orientation = LinearLayout.VERTICAL }

        // reciter picker row
        box.addView(a.text(a.s("ln_reciter") + "   " + Store.listenReciter(a), 16f, R.color.text, 2).apply {
            background = a.rounded(a.col(R.color.surface), 24)
            setPadding(a.dp(18), a.dp(14), a.dp(18), a.dp(14))
            pressable()
            setOnClickListener { reciterSheet() }
            contentDescription = "ln_reciter_pick"
        }, a.lp(bottom = 14))

        // surah list
        val list = LinearLayout(a).apply { orientation = LinearLayout.VERTICAL }
        for (s in Quran.surahs(a)) {
            val playing = ListenCtl.cur?.second == s.n
            val downloaded = ListenCtl.isDownloaded(a, s.n)
            val row = LinearLayout(a).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                background = a.rounded(a.col(if (playing) R.color.card_b else R.color.surface), 22)
                setPadding(a.dp(14), a.dp(12), a.dp(14), a.dp(12))
                pressable()
                setOnClickListener { ListenCtl.play(a, s.n); a.openTool("listen") }
                contentDescription = "ln_surah_" + s.n
            }
            val badge = FrameLayout(a).apply { background = a.rounded(a.col(if (playing) R.color.lime else R.color.nav_sel), 14) }
            badge.addView(a.text(a.dg(s.n), 14f, R.color.title_text, 2).apply { gravity = Gravity.CENTER }, FrameLayout.LayoutParams(-1, -1, Gravity.CENTER))
            row.addView(badge, LinearLayout.LayoutParams(a.dp(36), a.dp(36)))
            val tcol = LinearLayout(a).apply { orientation = LinearLayout.VERTICAL }
            tcol.addView(a.text(surahName(s), 16f, if (playing) R.color.on_accent else R.color.text, 2))
            tcol.addView(a.text(a.s(if (s.meccan) "ln_makki" else "ln_madani") + " - " + a.s("ln_verses", a.dg(s.count)), 12f, if (playing) R.color.on_accent else R.color.text_dim, 1), a.lp(top = 2))
            row.addView(tcol, LinearLayout.LayoutParams(0, -2, 1f).apply { marginStart = a.dp(12) })
            val icon = when {
                playing -> Triple(R.drawable.ic_stop, R.color.lime, "ln_stop_" + s.n)
                downloaded -> Triple(R.drawable.ic_check, R.color.title_text, "ln_done_" + s.n)
                ListenCtl.downloading.contains(s.n) -> Triple(R.drawable.ic_download, R.color.text_dim, "ln_busy_" + s.n)
                else -> Triple(R.drawable.ic_download, R.color.title_text, "ln_dl_" + s.n)
            }
            row.addView(a.icon(icon.first, icon.second, 20).apply {
                contentDescription = icon.third
                if (!playing && !downloaded && !ListenCtl.downloading.contains(s.n)) {
                    pressable()
                    setOnClickListener { ListenCtl.download(a, s.n) { a.openTool("listen") } }
                }
            })
            list.addView(row, a.lp(bottom = 8))
        }
        box.addView(list)

        // bottom player card
        val p = ListenCtl.cur
        if (p != null) {
            val card = LinearLayout(a).apply {
                orientation = LinearLayout.VERTICAL
                background = a.rounded(a.col(R.color.card_b), 28)
                setPadding(a.dp(20), a.dp(16), a.dp(20), a.dp(16))
            }
            card.addView(a.text(a.s("ln_now", Store.listenReciter(a), surahName(Quran.surahs(a)[p.second - 1])), 15f, R.color.on_accent, 2), a.lp(bottom = 10))
            val ctr = LinearLayout(a).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER }
            ctr.addView(circleButton(a, R.drawable.ic_skip_prev, R.color.surface_soft, R.color.on_accent).apply { setOnClickListener { ListenCtl.play(a, if (p.second > 1) p.second - 1 else 114); a.openTool("listen") } }, LinearLayout.LayoutParams(-2, -2).apply { marginEnd = a.dp(14) })
            ctr.addView(circleButton(a, R.drawable.ic_stop, R.color.lime, R.color.on_lime).apply { setOnClickListener { ListenCtl.stop(); a.openTool("listen") } }, LinearLayout.LayoutParams(-2, -2).apply { marginEnd = a.dp(14) })
            ctr.addView(circleButton(a, R.drawable.ic_skip_next, R.color.surface_soft, R.color.on_accent).apply { setOnClickListener { ListenCtl.play(a, if (p.second < 114) p.second + 1 else 1); a.openTool("listen") } })
            card.addView(ctr)
            box.addView(card, a.lp(top = 8))
        }
        return box
    }

    private fun reciterSheet() {
        val d = Sheet.open(a, a.s("ln_reciter")) { sheet, close ->
            val box = LinearLayout(a).apply { orientation = LinearLayout.VERTICAL }
            box.addView(a.text(a.s("ln_loading"), 14f, R.color.text_dim))
            sheet.addView(Sheet.scroll(a, box, 420))
            fun load() {
                box.removeAllViews()
                box.addView(a.text(a.s("ln_loading"), 14f, R.color.text_dim))
                Thread {
                    val names = ListenCtl.reciters()
                    a.runOnUiThread {
                        box.removeAllViews()
                        if (names.isEmpty()) {
                            // offline on first open: nothing is cached, so a tap retries the fetch
                            box.addView(a.text(a.s("ln_retry"), 16f, R.color.text, 2).apply {
                                background = a.rounded(a.col(R.color.surface_soft), 20)
                                setPadding(a.dp(16), a.dp(14), a.dp(16), a.dp(14))
                                pressable()
                                setOnClickListener { load() }
                                contentDescription = "ln_retry"
                            })
                        }
                        for (n in names) box.addView(a.text(n, 16f, R.color.text, 2).apply {
                            background = a.rounded(a.col(R.color.surface_soft), 20)
                            setPadding(a.dp(16), a.dp(14), a.dp(16), a.dp(14))
                            pressable()
                            setOnClickListener { Store.setListenReciter(a, n); close(); a.openTool("listen") }
                        }, a.lp(bottom = 8))
                    }
                }.start()
            }
            load()
        }
    }
}

/** Shared playback state for the listening page: one MediaPlayer on the MEDIA stream. */
object ListenCtl {
    var player: MediaPlayer? = null
        private set
    var cur: Pair<String, Int>? = null
        private set
    val downloading = java.util.Collections.synchronizedSet(mutableSetOf<Int>())
    private var urlCache: MutableMap<String, String>? = null
    private var moshafPick = mutableMapOf<String, String>()
    private var names: List<String>? = null

    /** Stable reciter names -> stream base URL, resolved once from the mp3quran API.
     *  A failed fetch is NOT cached, so an offline first open recovers on the next try. */
    @Synchronized fun reciters(): List<String> {
        names?.let { return it }
        if (!ensureMap()) return emptyList()
        val l = urlCache!!.keys.sorted()
        names = l
        return l
    }

    @Synchronized private fun ensureMap(): Boolean {
        if (urlCache != null) return true
        try {
            val j = JSONObject(URL("https://www.mp3quran.net/api/v3/reciters?language=ar").readText())
            val arr = j.getJSONArray("reciters")
            val m = mutableMapOf<String, String>()
            for (i in 0 until arr.length()) {
                val r = arr.getJSONObject(i)
                val moshaf = r.optJSONArray("moshaf") ?: continue
                // pick the Murattal edition with all 114 surahs; fall back to any complete edition
                var pick: JSONObject? = null
                for (k in 0 until moshaf.length()) {
                    val mm = moshaf.getJSONObject(k)
                    if (mm.optInt("surah_total") != 114) continue
                    if (pick == null) pick = mm
                    if (mm.optString("name").contains("مرتل")) { pick = mm; break }
                }
                if (pick != null) {
                    m[r.getString("name")] = pick.getString("server")
                    moshafPick[r.getString("name")] = pick.optString("name")
                }
            }
            if (m.isEmpty()) return false
            urlCache = m
            return true
        } catch (e: Throwable) { return false }
    }

    private fun serverFor(c: android.content.Context, rec: String): String? {
        if (!ensureMap()) return null
        return urlCache?.get(rec) ?: urlCache?.entries?.firstOrNull { it.key.contains(rec.take(6)) || rec.contains(it.key.take(6)) }?.value
    }

    private fun reciterDir(c: android.content.Context) = "rec" + Store.listenReciter(c).hashCode()
    fun localFile(c: android.content.Context, surah: Int) = File(c.filesDir, "listen/${reciterDir(c)}/%03d.mp3".format(surah))
    fun isDownloaded(c: android.content.Context, surah: Int) = localFile(c, surah).let { it.exists() && it.length() > 100000 }

    fun download(c: android.content.Context, surah: Int, done: (Boolean) -> Unit) {
        if (!downloading.add(surah)) return
        Thread {
            val ok = try {
                val base = serverFor(c, Store.listenReciter(c)) ?: throw java.io.IOException("no server")
                val f = localFile(c, surah); f.parentFile?.mkdirs()
                val tmp = File(f.path + ".part")
                URL(base + "%03d".format(surah) + ".mp3").openStream().use { it.copyTo(tmp.outputStream()) }
                tmp.renameTo(f)
            } catch (e: Throwable) { false }
            downloading.remove(surah)
            android.os.Handler(android.os.Looper.getMainLooper()).post { done(ok) }
        }.start()
    }

    @Synchronized fun play(c: android.content.Context, surah: Int) {
        val rec = Store.listenReciter(c)
        val local = isDownloaded(c, surah)
        val src = if (local) localFile(c, surah).absolutePath
            else (serverFor(c, rec) ?: return) + "%03d".format(surah) + ".mp3"
        Store.setListenSurah(c, surah)
        stop()
        try {
            val mp = MediaPlayer()
            mp.setAudioAttributes(AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build())
            mp.setDataSource(src)
            mp.setOnPreparedListener {
                it.start()
                dbg(c, "playing", if (local) "file" else "stream", moshafPick[rec] ?: "")
            }
            mp.setOnErrorListener { _, _, _ -> dbg(c, "error", "", ""); true }
            mp.setOnCompletionListener { play(c, if (surah < 114) surah + 1 else 1) }
            mp.prepareAsync()
            player = mp
            cur = rec to surah
        } catch (e: Throwable) { player = null; cur = null }
    }

    private fun dbg(c: android.content.Context, state: String, src: String, moshaf: String) {
        if (0 == (c.applicationInfo.flags and android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE)) return
        c.getSharedPreferences("islamify", android.content.Context.MODE_PRIVATE).edit()
            .putString("dbg_listen_state", state).putString("dbg_listen_src", src)
            .putString("dbg_listen_moshaf", moshaf).apply()
    }

    @Synchronized fun stop() {
        try { player?.stop() } catch (e: Throwable) {}
        try { player?.release() } catch (e: Throwable) {}
        player = null; cur = null
    }
}
