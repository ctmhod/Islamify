package com.ctmhod.islamify

import android.media.AudioAttributes
import android.media.MediaPlayer
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import org.json.JSONObject
import java.io.File
import java.net.URL

/** Quran listening: pick a reciter and a surah, stream it or download it for later. Recitation
 *  stays on the MEDIA stream per the audio spec (only non-Quran sounds moved to ALARM). Reciters
 *  and file URLs come from the mp3quran.net API; the Murattal edition is preferred per reciter. */
class ListenPage(val a: MainActivity) {
    fun view(): View {
        ListenCtl.onChange = { a.openTool("listen") }
        // page + a player bar pinned above the tab bar (the old player card sat after 114 rows
        // inside the scroll, so nobody ever saw it while browsing the list)
        val t = ToolsTab(a)
        val root = LinearLayout(a).apply { orientation = LinearLayout.VERTICAL; setPadding(a.dp(20), a.dp(52), a.dp(20), a.dp(108)) }
        root.addView(t.backHeader(a.s("tool_listen")), a.lp(bottom = 20))
        val inner = LinearLayout(a).apply { orientation = LinearLayout.VERTICAL; setPadding(0, 0, 0, a.dp(12)) }
        inner.addView(body())
        val sv = ScrollView(a).apply { isFillViewport = true; clipToPadding = false; isVerticalScrollBarEnabled = false }
        sv.addView(inner, FrameLayout.LayoutParams(-1, -2))
        a.blurOnScroll(sv)
        root.addView(sv, LinearLayout.LayoutParams(-1, 0, 1f))
        if (ListenCtl.cur != null) root.addView(playerBar(), a.lp(top = 10))
        return root
    }

    private fun surahName(s: Surah) = if (Store.lang(a) == "ar") s.ar else s.en

    private fun body(): View {
        val box = LinearLayout(a).apply { orientation = LinearLayout.VERTICAL }

        // reciter picker row
        box.addView(a.text(a.s("ln_reciter") + "   " + ListenCtl.display(a, Store.listenReciter(a)), 16f, R.color.text, 2).apply {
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
                setOnClickListener { ListenNotif.ask(a); ListenCtl.play(a, s.n); a.openTool("listen") }
                contentDescription = "ln_surah_" + s.n
            }
            val badge = FrameLayout(a).apply { background = a.rounded(a.col(if (playing) R.color.lime else R.color.nav_sel), 14) }
            badge.addView(a.text(a.dg(s.n), 14f, R.color.title_text, 2).apply { gravity = Gravity.CENTER }, FrameLayout.LayoutParams(-1, -1, Gravity.CENTER))
            row.addView(badge, LinearLayout.LayoutParams(a.dp(36), a.dp(36)))
            val tcol = LinearLayout(a).apply { orientation = LinearLayout.VERTICAL }
            tcol.addView(a.text(surahName(s), 16f, if (playing) R.color.on_accent else R.color.text, 2))
            tcol.addView(a.text(a.s(if (s.meccan) "ln_makki" else "ln_madani") + " - " + a.s("ln_verses", a.dg(s.count)), 12f, if (playing) R.color.on_accent else R.color.text_dim, 1), a.lp(top = 2))
            row.addView(tcol, LinearLayout.LayoutParams(0, -2, 1f).apply { marginStart = a.dp(12) })
            // One control in the row: the download button, the same in every row. It goes away
            // only once this surah is on the phone for the current reciter (downloads are kept per
            // reciter, see ListenCtl.localFile). Playing and stopping live in the player below.
            if (!downloaded) {
                val busy = ListenCtl.downloading.contains(s.n)
                row.addView(a.icon(R.drawable.ic_download, when {
                    busy -> R.color.text_dim
                    playing -> R.color.lime
                    else -> R.color.title_text
                }, 20).apply {
                    contentDescription = (if (busy) "ln_busy_" else "ln_dl_") + s.n
                    if (!busy) {
                        pressable()
                        setOnClickListener { ListenCtl.download(a, s.n) { a.openTool("listen") } }
                    }
                })
            }
            list.addView(row, a.lp(bottom = 8))
        }
        box.addView(list)
        return box
    }

    /** Pinned player: surah + reciter, prev/play-pause/next/stop, and a live seek bar. */
    private fun playerBar(): View {
        val p = ListenCtl.cur ?: return View(a)
        fun fmt(ms: Int): String { val s = (ms / 1000).coerceAtLeast(0); return a.dg("%d:%02d".format(s / 60, s % 60)) }
        // approved redesign: always-dark deep green card, lime accents
        val card = LinearLayout(a).apply {
            orientation = LinearLayout.VERTICAL
            background = a.rounded(a.col(R.color.pcard), 24)
            setPadding(a.dp(16), a.dp(14), a.dp(16), a.dp(14))
        }
        // header: lime number badge, surah + reciter lines, small stop in the far corner
        val head = LinearLayout(a).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        val badge = FrameLayout(a).apply { background = a.rounded(a.col(R.color.wchip), 12) }
        badge.addView(a.text(a.dg(p.second), 15f, R.color.wchip_ink, 2).apply { gravity = Gravity.CENTER }, FrameLayout.LayoutParams(-1, -1, Gravity.CENTER))
        head.addView(badge, LinearLayout.LayoutParams(a.dp(40), a.dp(40)))
        val names = LinearLayout(a).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.START }
        names.addView(a.text(surahName(Quran.surahs(a)[p.second - 1]), 16f, android.R.color.white, 2).apply { maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.END })
        names.addView(a.text(ListenCtl.display(a, Store.listenReciter(a)), 12f, R.color.wcard_dim).apply { maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.END }, a.lp(top = 2))
        head.addView(names, LinearLayout.LayoutParams(0, -2, 1f).apply { marginStart = a.dp(12) })
        // repeat cycles off -> surah -> whole list; no stop button (his call: play/pause is enough)
        val rep = Store.listenRepeat(a)
        // off: soft chip with a dim icon; on: lime chip with a dark icon. Mode "surah" uses the repeat-one icon (the 1 sits inside the arrows).
        val repBtn = FrameLayout(a).apply {
            background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(a.col(if (rep == 0) R.color.psoft else R.color.wchip)) }
            addView(ImageView(a).apply { setImageResource(if (rep == 1) R.drawable.ic_repeat_one else R.drawable.ic_repeat); setColorFilter(a.col(if (rep == 0) R.color.wcard_dim else R.color.wchip_ink)) },
                FrameLayout.LayoutParams(a.dp(22), a.dp(22), Gravity.CENTER))
            pressable()
        }
        repBtn.contentDescription = "ln_repeat"
        repBtn.setOnClickListener { Store.setListenRepeat(a, (Store.listenRepeat(a) + 1) % 3); a.openTool("listen") }
        head.addView(repBtn, LinearLayout.LayoutParams(a.dp(36), a.dp(36)).apply { marginStart = a.dp(12) })
        card.addView(head)
        // slim seek with lime progress and a small thumb; times sit under the bar ends
        val elapsed = a.text(fmt(ListenCtl.position()), 11f, R.color.wcard_dim).apply { importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO }
        val total = a.text(fmt(ListenCtl.duration()), 11f, R.color.wcard_dim).apply { importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO }
        var dragging = false
        val seek = android.widget.SeekBar(a).apply {
            max = ListenCtl.duration().coerceAtLeast(1)
            progress = ListenCtl.position()
            progressDrawable = androidx.core.content.ContextCompat.getDrawable(a, R.drawable.player_seek)
            thumb = androidx.core.content.ContextCompat.getDrawable(a, R.drawable.player_thumb)
            splitTrack = false
            setPadding(a.dp(6), 0, a.dp(6), 0) // room for the whole thumb at both ends
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
            setOnSeekBarChangeListener(object : android.widget.SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(s: android.widget.SeekBar, prog: Int, fromUser: Boolean) { if (fromUser) elapsed.text = fmt(prog) }
                override fun onStartTrackingTouch(s: android.widget.SeekBar) { dragging = true }
                override fun onStopTrackingTouch(s: android.widget.SeekBar) { dragging = false; try { ListenCtl.player?.seekTo(s.progress) } catch (e: Throwable) {} }
            })
        }
        card.addView(seek, a.lp(top = 18))
        val times = LinearLayout(a).apply { orientation = LinearLayout.HORIZONTAL; setPadding(a.dp(6), 0, a.dp(6), 0) }
        times.addView(elapsed)
        times.addView(View(a), LinearLayout.LayoutParams(0, 1, 1f))
        times.addView(total)
        card.addView(times, a.lp(top = 2))
        // centered controls: prev / big lime play-pause / next
        val ctr = LinearLayout(a).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER }
        ctr.addView(circleButton(a, R.drawable.ic_skip_prev, R.color.psoft, android.R.color.white, 40).apply { contentDescription = "ln_prev"; setOnClickListener { ListenCtl.play(a, if (p.second > 1) p.second - 1 else 114); a.openTool("listen") } }, LinearLayout.LayoutParams(a.dp(40), a.dp(40)).apply { marginEnd = a.dp(14) })
        ctr.addView(circleButton(a, if (ListenCtl.playing()) R.drawable.ic_pause else R.drawable.ic_play, R.color.wchip, R.color.wchip_ink, 56).apply { contentDescription = if (ListenCtl.playing()) "ln_pause" else "ln_play"; setOnClickListener { ListenCtl.togglePause(); a.openTool("listen") } }, LinearLayout.LayoutParams(a.dp(56), a.dp(56)).apply { marginEnd = a.dp(14) })
        ctr.addView(circleButton(a, R.drawable.ic_skip_next, R.color.psoft, android.R.color.white, 40).apply { contentDescription = "ln_next"; setOnClickListener { ListenCtl.play(a, if (p.second < 114) p.second + 1 else 1); a.openTool("listen") } }, LinearLayout.LayoutParams(a.dp(40), a.dp(40)))
        card.addView(ctr, a.lp(top = 12))
        // live updates without rebuilding the page; a surah change or stop rebuilds it
        val h = android.os.Handler(android.os.Looper.getMainLooper())
        val wasPlaying = ListenCtl.playing()
        val tick = object : Runnable {
            override fun run() {
                val c = ListenCtl.cur
                if (c == null || c.second != p.second) { a.openTool("listen"); return }
                // paused or resumed from the notification: redraw the play/pause button
                if (ListenCtl.playing() != wasPlaying) { a.openTool("listen"); return }
                if (!dragging && ListenCtl.playing()) { seek.max = ListenCtl.duration().coerceAtLeast(1); seek.progress = ListenCtl.position(); elapsed.text = fmt(ListenCtl.position()); total.text = fmt(ListenCtl.duration()) }
                h.postDelayed(this, 1000)
            }
        }
        card.addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
            override fun onViewAttachedToWindow(v: View) { h.post(tick) }
            override fun onViewDetachedFromWindow(v: View) { h.removeCallbacks(tick) }
        })
        return card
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
                    val names = ListenCtl.reciters(a)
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
                        for (n in names) box.addView(a.text(ListenCtl.display(a, n), 16f, R.color.text, 2).apply {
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
    /** The listen page sets this so async starts/stops refresh the player bar. */
    var onChange: (() -> Unit)? = null
    val downloading = java.util.Collections.synchronizedSet(mutableSetOf<Int>())
    private var urlCache: MutableMap<String, String>? = null
    private var moshafPick = mutableMapOf<String, String>()
    private var names: List<String>? = null
    private val engLive = mutableMapOf<String, String>()
    private var engCache: Map<String, String>? = null

    /** English display name for a reciter (the Arabic API name stays the key everywhere else). */
    fun display(c: android.content.Context, ar: String): String {
        if (Store.lang(c) != "en") return ar
        engLive[ar]?.let { return it }
        var cache = engCache
        if (cache == null) {
            val m = HashMap<String, String>()
            try { val j = JSONObject(Store.reciterEng(c)); for (k in j.keys()) m[k] = j.getString(k) } catch (e: Throwable) {}
            engCache = m; cache = m
        }
        return cache[ar] ?: ar
    }

    /** Stable reciter names -> stream base URL, resolved once from the mp3quran API.
     *  A failed fetch is NOT cached, so an offline first open recovers on the next try. */
    @Synchronized fun reciters(c: android.content.Context): List<String> {
        names?.let { return it }
        if (!ensureMap()) return emptyList()
        try {
            val o = JSONObject(); for ((k, v) in engLive) o.put(k, v)
            if (engLive.isNotEmpty()) { Store.setReciterEng(c, o.toString()); engCache = HashMap(engLive) }
        } catch (e: Throwable) {}
        val l = urlCache!!.keys.sortedBy { display(c, it).lowercase() }
        names = l
        return l
    }

    @Synchronized private fun ensureMap(): Boolean {
        if (urlCache != null) return true
        try {
            val j = JSONObject(URL("https://www.mp3quran.net/api/v3/reciters?language=ar").readText())
            val arr = j.getJSONArray("reciters")
            val m = mutableMapOf<String, String>()
            // English display names, by reciter id (best effort; Arabic is the fallback)
            val engById = HashMap<Int, String>()
            try {
                val ej = JSONObject(URL("https://www.mp3quran.net/api/v3/reciters?language=eng").readText()).getJSONArray("reciters")
                for (i in 0 until ej.length()) { val e = ej.getJSONObject(i); engById[e.getInt("id")] = e.getString("name") }
            } catch (e: Throwable) {}
            for (i in 0 until arr.length()) {
                val r = arr.getJSONObject(i)
                val moshaf = r.optJSONArray("moshaf") ?: continue
                // only a complete (114-surah) Murattal edition qualifies; a complete-only
                // fallback can be a teaching mushaf (المصحف المعلم), never a plain recitation
                var pick: JSONObject? = null
                for (k in 0 until moshaf.length()) {
                    val mm = moshaf.getJSONObject(k)
                    if (mm.optInt("surah_total") != 114) continue
                    if (mm.optString("name").contains("مرتل")) { pick = mm; break }
                }
                if (pick != null) {
                    m[r.getString("name")] = pick.getString("server")
                    engById[r.optInt("id", -1)]?.let { engLive[r.getString("name")] = it }
                    moshafPick[r.getString("name")] = pick.optString("name")
                }
            }
            if (m.isEmpty()) return false
            urlCache = m
            return true
        } catch (e: Throwable) { return false }
    }

    private fun reciterKey(c: android.content.Context, rec: String): String? {
        if (!ensureMap()) return null
        if (urlCache?.containsKey(rec) == true) return rec
        return urlCache?.keys?.firstOrNull { it.contains(rec.take(6)) || rec.contains(it.take(6)) }
    }

    private fun serverFor(c: android.content.Context, rec: String): String? {
        val k = reciterKey(c, rec) ?: return null
        return urlCache?.get(k)
    }

    /** The moshaf edition picked for a reciter, resolved through the canonical API name. */
    private fun moshafFor(c: android.content.Context, rec: String): String {
        val k = reciterKey(c, rec) ?: return ""
        return moshafPick[k] ?: ""
    }

    private fun reciterDir(c: android.content.Context) = "rec" + Store.listenReciter(c).hashCode()
    // ascii digits whatever the default locale: String.format localizes %d to Hindi digits
    // on old ICU (API ~29-32) when the app language is Arabic, which breaks urls and paths
    private fun num3(n: Int) = String.format(java.util.Locale.US, "%03d", n)
    fun localFile(c: android.content.Context, surah: Int) = File(c.filesDir, "listen/${reciterDir(c)}/" + num3(surah) + ".mp3")
    fun isDownloaded(c: android.content.Context, surah: Int) = localFile(c, surah).let { it.exists() && it.length() > 100000 }

    fun download(c: android.content.Context, surah: Int, done: (Boolean) -> Unit) {
        if (!downloading.add(surah)) return
        Thread {
            val ok = try {
                val base = serverFor(c, Store.listenReciter(c)) ?: throw java.io.IOException("no server")
                val f = localFile(c, surah); f.parentFile?.mkdirs()
                val tmp = File(f.path + ".part")
                URL(base + num3(surah) + ".mp3").openStream().use { it.copyTo(tmp.outputStream()) }
                tmp.renameTo(f)
            } catch (e: Throwable) { false }
            downloading.remove(surah)
            android.os.Handler(android.os.Looper.getMainLooper()).post { done(ok) }
        }.start()
    }

    @Synchronized fun play(c: android.content.Context, surah: Int) {
        val rec = Store.listenReciter(c)
        Store.setListenSurah(c, surah)
        val local = isDownloaded(c, surah)
        if (local) { start(c, rec, surah, localFile(c, surah).absolutePath, "file"); return }
        val base = serverFor(c, rec)
        if (base != null) { start(c, rec, surah, base + num3(surah) + ".mp3", "stream"); return }
        // cold cache on first open: the synchronous fetch may fail; resolve off-thread and start
        // when it lands instead of silently doing nothing
        Thread {
            val b = serverFor(c, rec)
            android.os.Handler(android.os.Looper.getMainLooper()).post {
                if (b != null) start(c, rec, surah, b + num3(surah) + ".mp3", "stream")
            }
        }.start()
    }

    @Synchronized private fun start(c: android.content.Context, rec: String, surah: Int, src: String, kind: String) {
        releasePlayer()
        appCtx = c.applicationContext
        paused = false
        try {
            val mp = MediaPlayer()
            mp.setWakeMode(c.applicationContext, android.os.PowerManager.PARTIAL_WAKE_LOCK)
            mp.setAudioAttributes(AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build())
            mp.setDataSource(src)
            mp.setOnPreparedListener {
                it.start()
                wirdSince = System.currentTimeMillis()
                dbg(c, "playing", kind, moshafFor(c, rec))
                // the bar was built while prepareAsync was in flight (play icon, no duration);
                // rebuild it now that playback is actually on
                onChange?.invoke()
                ListenNotif.update(c)
            }
            mp.setOnErrorListener { _, _, _ -> dbg(c, "error", "", ""); true }
            mp.setOnCompletionListener {
                when (Store.listenRepeat(c)) {
                    1 -> play(c, surah)
                    2 -> play(c, if (surah < 114) surah + 1 else 1)
                    else -> { stop(); onChange?.invoke() }
                }
            }
            mp.prepareAsync()
            player = mp
            cur = rec to surah
            curSrc = src
            // MediaPlayer.duration on a remote mp3 is a metadata estimate some devices get badly
            // wrong (0:06 for a 0:52 Fatiha on a ColorOS phone): compute the real length ourselves
            // from the file size and the first frame's bitrate
            if (kind == "stream" && !durCache.containsKey(src)) Thread { resolveDuration(src) }.start()
            onChange?.invoke()
            ListenNotif.update(c)
        } catch (e: Throwable) { player = null; cur = null; curSrc = null }
    }

    private var curSrc: String? = null
    private val durCache = mutableMapOf<String, Int>()

    private fun resolveDuration(url: String) {
        try {
            val h = java.net.URL(url).openConnection() as java.net.HttpURLConnection
            h.connectTimeout = 8000; h.readTimeout = 8000
            h.setRequestProperty("Range", "bytes=0-65535")
            val len = h.getHeaderField("Content-Range")?.substringAfter('/')?.toLongOrNull()
                ?: h.getHeaderField("Content-Length")?.toLongOrNull() ?: return
            // bounded read: a server that ignores Range answers 200 with the whole file, and
            // readBytes() would try to download a full 2-hour surah just to read its header
            val head = ByteArray(65536)
            var hn = 0
            val inp = h.inputStream
            try { while (hn < head.size) { val r = inp.read(head, hn, head.size - hn); if (r < 0) break; hn += r } } finally { inp.close() }
            val headN = hn
            // skip an ID3v2 tag (10-byte header with a syncsafe size) to find the first frame
            var off = 0
            if (headN > 10 && head[0] == 'I'.code.toByte() && head[1] == 'D'.code.toByte() && head[2] == '3'.code.toByte()) {
                off = 10 + ((head[6].toInt() and 0x7F) shl 21) + ((head[7].toInt() and 0x7F) shl 14) +
                    ((head[8].toInt() and 0x7F) shl 7) + (head[9].toInt() and 0x7F)
            }
            val br1 = intArrayOf(32, 40, 48, 56, 64, 80, 96, 112, 128, 160, 192, 224, 256, 320) // MPEG1 Layer III
            val br2 = intArrayOf(8, 16, 24, 32, 40, 48, 56, 64, 80, 96, 112, 128, 144, 160)      // MPEG2/2.5 Layer III
            var i = off
            while (i + 3 < headN) {
                val b0 = head[i].toInt() and 0xFF; val b1 = head[i + 1].toInt() and 0xFF; val b2 = head[i + 2].toInt() and 0xFF
                if (b0 == 0xFF && (b1 and 0xE0) == 0xE0) {
                    val ver = (b1 shr 3) and 3; val layer = (b1 shr 1) and 3; val bi = (b2 shr 4) and 0xF
                    if (layer == 1 && bi in 1..14) {
                        val kbps = (if (ver == 3) br1 else br2)[bi - 1]
                        val ms = ((len - off) * 8000 / (kbps * 1000L)).toInt()
                        if (ms > 1000) {
                            durCache[url] = ms
                            android.os.Handler(android.os.Looper.getMainLooper()).post { onChange?.invoke(); appCtx?.let { ListenNotif.update(it) } }
                        }
                    }
                    return
                }
                i++
            }
        } catch (e: Throwable) {}
    }

    private fun dbg(c: android.content.Context, state: String, src: String, moshaf: String) {
        if (0 == (c.applicationInfo.flags and android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE)) return
        c.getSharedPreferences("islamify", android.content.Context.MODE_PRIVATE).edit()
            .putString("dbg_listen_state", state).putString("dbg_listen_src", src)
            .putString("dbg_listen_moshaf", moshaf).apply()
    }

    private var wirdSince = 0L
    /** Credit the playing time so far to today's listening wird and restart the clock. */
    @Synchronized fun flushWird(c: android.content.Context) {
        val t = wirdSince
        if (t > 0) {
            val now = System.currentTimeMillis()
            Store.qtLisAddSec(c, ((now - t) / 1000).toInt().coerceIn(0, 6 * 3600))
            wirdSince = if (playing()) now else 0L
        } else if (playing()) wirdSince = System.currentTimeMillis()
    }

    @Synchronized private fun releasePlayer() {
        appCtx?.let { try { flushWird(it) } catch (e: Throwable) {} }
        wirdSince = 0L
        try { player?.stop() } catch (e: Throwable) {}
        try { player?.release() } catch (e: Throwable) {}
        player = null; cur = null; curSrc = null
    }

    @Synchronized fun stop() {
        releasePlayer()
        paused = false
        onChange?.invoke()
        appCtx?.let { ListenNotif.update(it) }
    }

    /** Application context kept for the notification, set on every start. */
    var appCtx: android.content.Context? = null
        private set
    /** True after the user (page or notification) paused; drives the notification's play/pause icon. */
    var paused = false
        private set
    fun attach(c: android.content.Context) { appCtx = c.applicationContext }

    /** Previous (-1) / next (+1) surah with wrap-around, used by the notification buttons. */
    fun skip(c: android.content.Context, d: Int) {
        val n = cur?.second ?: return
        play(c, if (d > 0) (if (n < 114) n + 1 else 1) else (if (n > 1) n - 1 else 114))
    }

    fun playing(): Boolean = try { player?.isPlaying == true } catch (e: Throwable) { false }
    fun position(): Int = try { player?.currentPosition ?: 0 } catch (e: Throwable) { 0 }
    fun duration(): Int = try { durCache[curSrc] ?: (player?.duration ?: 0) } catch (e: Throwable) { 0 }
    @Synchronized fun togglePause() {
        val mp = player ?: return
        try { if (mp.isPlaying) { appCtx?.let { flushWird(it) }; mp.pause(); paused = true; wirdSince = 0L } else { mp.start(); paused = false; wirdSince = System.currentTimeMillis() } } catch (e: Throwable) {}
        appCtx?.let { ListenNotif.update(it) }
    }
}
