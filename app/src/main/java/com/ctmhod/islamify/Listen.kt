package com.ctmhod.islamify

import android.media.AudioAttributes
import android.media.MediaPlayer
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import org.json.JSONObject
import java.net.URL

/** Quran listening: pick a reciter and a surah, stream it. Recitation stays on the MEDIA stream per
 *  the audio spec (only non-Quran sounds moved to ALARM). Reciters and file URLs come from the
 *  mp3quran.net API. */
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
            badge.addView(a.text(a.dg(s.n), 14f, R.color.accent, 2).apply { gravity = Gravity.CENTER }, FrameLayout.LayoutParams(-1, -1, Gravity.CENTER))
            row.addView(badge, LinearLayout.LayoutParams(a.dp(36), a.dp(36)))
            row.addView(a.text(surahName(s), 16f, if (playing) R.color.on_accent else R.color.text, 2), LinearLayout.LayoutParams(0, -2, 1f).apply { marginStart = a.dp(12) })
            row.addView(a.icon(if (playing) R.drawable.ic_stop else R.drawable.ic_play, if (playing) R.color.lime else R.color.accent, 20))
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
            ctr.addView(circleButton(a, R.drawable.ic_stop, R.color.lime, R.color.accent).apply { setOnClickListener { ListenCtl.stop(); a.openTool("listen") } }, LinearLayout.LayoutParams(-2, -2).apply { marginEnd = a.dp(14) })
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
            Thread {
                val names = ListenCtl.reciters()
                a.runOnUiThread {
                    box.removeAllViews()
                    for (n in names) box.addView(a.text(n, 16f, R.color.text, 2).apply {
                        background = a.rounded(a.col(R.color.surface_soft), 20)
                        setPadding(a.dp(16), a.dp(14), a.dp(16), a.dp(14))
                        pressable()
                        setOnClickListener { Store.setListenReciter(a, n); close(); a.openTool("listen") }
                    }, a.lp(bottom = 8))
                }
            }.start()
        }
    }
}

/** Shared playback state for the listening page: one MediaPlayer on the MEDIA stream. */
object ListenCtl {
    var player: MediaPlayer? = null
        private set
    var cur: Pair<String, Int>? = null
        private set
    private var urlCache: MutableMap<String, String>? = null
    private var names: List<String>? = null

    /** Stable reciter keys ("ln_rec_...") -> stream base URL, resolved once from the mp3quran API. */
    @Synchronized fun reciters(): List<String> {
        names?.let { return it }
        ensureMap()
        val l = urlCache!!.keys.sorted()
        names = l
        return l
    }

    @Synchronized private fun ensureMap() {
        if (urlCache != null) return
        val map = mutableMapOf<String, String>()
        try {
            val j = JSONObject(URL("https://www.mp3quran.net/api/v3/reciters?language=ar").readText())
            val arr = j.getJSONArray("reciters")
            for (i in 0 until arr.length()) {
                val r = arr.getJSONObject(i)
                val moshaf = r.optJSONArray("moshaf") ?: continue
                if (moshaf.length() == 0) continue
                val m = moshaf.getJSONObject(0)
                if (m.optInt("surah_total") != 114) continue
                map[r.getString("name")] = m.getString("server")
            }
        } catch (e: Throwable) {}
        urlCache = map
    }

    @Synchronized fun play(c: android.content.Context, surah: Int) {
        ensureMap()
        val rec = Store.listenReciter(c)
        val base = urlCache?.get(rec) ?: urlCache?.entries?.firstOrNull { it.key.contains(rec.take(6)) || rec.contains(it.key.take(6)) }?.value ?: return
        Store.setListenSurah(c, surah)
        stop()
        try {
            val mp = MediaPlayer()
            mp.setAudioAttributes(AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build())
            mp.setDataSource(base + "%03d".format(surah) + ".mp3")
            mp.setOnPreparedListener { it.start() }
            mp.setOnCompletionListener { play(c, if (surah < 114) surah + 1 else 1) }
            mp.prepareAsync()
            player = mp
            cur = Store.listenReciter(c) to surah
        } catch (e: Throwable) { player = null; cur = null }
    }

    @Synchronized fun stop() {
        try { player?.stop() } catch (e: Throwable) {}
        try { player?.release() } catch (e: Throwable) {}
        player = null; cur = null
    }
}
