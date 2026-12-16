package com.ctmhod.islamify

import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import java.util.Calendar
import java.util.Locale

class MainActivity : BaseActivity() {
    private lateinit var content: FrameLayout
    private lateinit var nav: LinearLayout
    private var blurView: BlurBehindView? = null
    private var tab = 0

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // debug-only QA hook: --es fs_debug_hijri 1448-1-12 renders/schedules as if today were that date
        // debug-only QA hook: --es qa_digits hindi|latin sets the digits choice the way Settings does
        if (0 != (applicationInfo.flags and android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE)) intent.getStringExtra("qa_digits")?.let { Store.setHindi(this, it == "hindi") }
        if (0 != (applicationInfo.flags and android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE)) intent.getStringExtra("fs_debug_hijri")?.let { Store.setFsDebugHijri(this, if (it == "off") "" else it) }
        tab = savedInstanceState?.getInt("tab", 0) ?: 0
        if (!Store.onboarded(this)) showWelcome() else { showShell(); deep(intent) }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (::content.isInitialized) deep(intent)
    }

    /** Widget and reminder deep links: a tab to show, a tool screen, or a surah to open. */
    private fun deep(i: Intent) {
        if (i.hasExtra("qa_listen")) { when (i.getStringExtra("qa_listen")) { "pause" -> ListenCtl.togglePause(); "stop" -> ListenCtl.stop() }; return }
        if (i.hasExtra("qa_widgets")) {
            // reflection: Lite shares this file but excludes Widgets.kt
            val n = try {
                val w = Class.forName("com.ctmhod.islamify.Widgets")
                w.getMethod("renderAll", android.content.Context::class.java).invoke(w.getField("INSTANCE").get(null), this) as Int
            } catch (e: Throwable) { 0 }
            getSharedPreferences("islamify", 0).edit().putString("dbg_widgets_rendered", n.toString()).apply()
            return
        }
        val t = i.getIntExtra("tab", -1)
        val tool = i.getStringExtra("tool")
        if (t in 0..3) tab = t
        if (tool != null) toolScreen = tool
        if (t in 0..3 || tool != null) render()
        val n = i.getIntExtra("surah", 0)
        if (n > 0) openSurah(n)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putInt("tab", tab)
    }

    private var cardHolder: FrameLayout? = null
    private val tick = android.os.Handler(android.os.Looper.getMainLooper())
    private val refresh = object : Runnable {
        override fun run() {
            try {
                cardHolder?.let { h -> h.removeAllViews(); h.addView(Suggest.strip(this@MainActivity, Suggest.compute(this@MainActivity))) }
            } catch (e: Throwable) { ErrorLog.write(this@MainActivity, "card", e) }
            tick.postDelayed(this, 30000)
        }
    }

    fun openTab(i: Int) { tab = i; render() }

    /** Which tools-tab screen is showing: null = the grid, "settings", or a feature id. */
    var toolScreen: String? = null
    fun openTool(id: String?) { toolScreen = id; render() }

    /** Set while the home page is on screen, so a re-render of the same open (onResume after
     *  the shell's first render, the 30s tick) doesn't advance the dhikr chip again. Cleared in
     *  onPause so returning to the app (from the reader, the drawer, the lock screen) rotates it. */
    private var dhikrShown = false
    fun openSurah(n: Int) { startActivity(Intent(this, QuranActivity::class.java).putExtra("n", n)) }

    override fun onPause() { dhikrShown = false; ob?.paused(); tick.removeCallbacks(refresh); super.onPause() }

    override fun onResume() {
        super.onResume()
        Hooks.onResume(this)
        CityPicker.resumed(this)
        QiblaPage.active?.resumed()
        ob?.resumed()
        Updater.resumed(this)
        if (Store.onboarded(this) && ::content.isInitialized) try { render() } catch (e: Throwable) { ErrorLog.write(this, "render", e) }
        tick.removeCallbacks(refresh); tick.postDelayed(refresh, 30000)
    }

    // ---------- onboarding ----------
    private var ob: Onboarding? = null

    private fun showWelcome() {
        ob = Onboarding(this) { ob = null; showShell() }
        // Onboarding pads itself for system bars (edgePad here would replace its own
        // listener and wipe the setup screens' side margins on every inset re-dispatch).
        setContentView(ob!!.view())
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        val ok = grantResults.isNotEmpty() && grantResults[0] == android.content.pm.PackageManager.PERMISSION_GRANTED
        if (requestCode == 12) ob?.onNotifResult()
        else if (requestCode == 20) CityPicker.onPerm(this, grantResults.any { it == android.content.pm.PackageManager.PERMISSION_GRANTED })
        else if (requestCode == 30) QiblaPage.active?.onPerm(grantResults.any { it == android.content.pm.PackageManager.PERMISSION_GRANTED })
    }

    // ---------- shell ----------
    private fun showShell() {
        val root = FrameLayout(this).apply { setBackgroundColor(col(R.color.bg)) }
        content = FrameLayout(this)
        // The bar floats a touch higher above the gesture bar, and page content stops at
        // the bar's bottom edge, so the strip under it stays clean background (scrolled
        // content only ever shows through the bar's glass, never bare below it).
        val barLift = dp(20)
        root.addView(content, FrameLayout.LayoutParams(-1, -1).apply { bottomMargin = barLift })
        val corner = dp(32).toFloat()
        val blur = BlurBehindView(this).apply {
            outlineProvider = object : android.view.ViewOutlineProvider() {
                override fun getOutline(view: View, outline: android.graphics.Outline) {
                    outline.setRoundRect(0, 0, view.width, view.height, corner)
                }
            }
            clipToOutline = true
            elevation = dp(8).toFloat()
            contentDescription = "tabbar"
        }
        blur.source = content
        blur.configure(corner, col(R.color.nav_blur_scrim), col(R.color.nav_fallback_scrim), col(R.color.nav_stroke), col(R.color.bg))
        blurView = blur
        nav = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(dp(8), dp(8), dp(8), dp(8))
        }
        blur.addView(nav, FrameLayout.LayoutParams(-1, -2))
        root.addView(blur, FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM).apply { setMargins(dp(16), 0, dp(16), barLift) })
        root.viewTreeObserver.addOnGlobalLayoutListener { blurView?.refresh() }
        edgePad(root, dp(52))
        setContentView(root)
        render()
    }

    private fun render() {
        buildNav()
        content.removeAllViews()
        if (tab == 0 && !dhikrShown) Store.setDhikrIdx(this, (Store.dhikrIdx(this) + 1) % DHIKR.size)
        dhikrShown = tab == 0
        val page: View = when (tab) {
            0 -> prayerPage()
            1 -> adhkarPage()
            2 -> quranPage()
            else -> when {
                // Lite has no tools grid: one of the content settings pages renders on its own,
                // anything else in the settings tab is the settings page itself.
                !Store.isLite(this) -> ToolsTab(this).view()
                toolScreen != null && toolScreen != "settings" -> ToolsTab(this).view()
                else -> SettingsPage(this).view()
            }
        }
        content.addView(page, FrameLayout.LayoutParams(-1, -1))
        blurView?.refresh()
    }

    /** Keeps the frosted tab bar's snapshot in sync while a page scrolls. */
    fun blurOnScroll(sv: ScrollView) {
        sv.viewTreeObserver.addOnScrollChangedListener { blurView?.refresh() }
    }

    private fun buildNav() {
        nav.removeAllViews()
        val items = if (Store.isLite(this))
            listOf(R.drawable.ic_prayer to "home", R.drawable.ic_adhkar to "adhkar", R.drawable.ic_quran to "quran", R.drawable.ic_settings to "settings")
        else
            listOf(R.drawable.ic_prayer to "home", R.drawable.ic_adhkar to "adhkar", R.drawable.ic_quran to "quran", R.drawable.ic_tools to "tools")
        for ((i, p) in items.withIndex()) {
            val sel = i == tab
            val item = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                background = if (sel) rounded(col(R.color.nav_sel), 24) else null
                setPadding(dp(4), dp(8), dp(4), dp(8))
                pressable()
                contentDescription = "tab_" + p.second
                setOnClickListener { tab = i; render() }
            }
            item.addView(icon(p.first, if (sel) R.color.title_text else R.color.text_dim))
            item.addView(text(s(p.second), 12f, if (sel) R.color.title_text else R.color.text_dim, if (sel) 2 else 1).apply { gravity = Gravity.CENTER }, lp(top = 3))
            nav.addView(item, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        }
    }

    private fun scrollRoot(inner: LinearLayout): View {
        val sv = ScrollView(this).apply { isFillViewport = true; clipToPadding = false; isVerticalScrollBarEnabled = false }
        sv.addView(inner, FrameLayout.LayoutParams(-1, -2))
        blurOnScroll(sv)
        return sv
    }

    private fun soonPage(ic: Int, title: String, sub: String): View {
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(24), dp(56), dp(24), dp(120))
        }
        box.addView(text(title, 34f, R.color.title_text, 2))
        box.addView(View(this), LinearLayout.LayoutParams(1, 0, 1f))
        val circle = FrameLayout(this).apply {
            background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(col(R.color.nav_sel)) }
        }
        circle.addView(icon(ic, R.color.title_text, 56), FrameLayout.LayoutParams(dp(56), dp(56), Gravity.CENTER))
        box.addView(circle, LinearLayout.LayoutParams(dp(128), dp(128)).apply { gravity = Gravity.CENTER_HORIZONTAL })
        box.addView(text(s("soon"), 24f, R.color.title_text, 2).apply { gravity = Gravity.CENTER }, lp(top = 20))
        box.addView(text(sub, 15f, R.color.text_dim).apply { gravity = Gravity.CENTER }, lp(top = 8))
        box.addView(View(this), LinearLayout.LayoutParams(1, 0, 1f))
        return scrollRoot(box)
    }

    // ---------- adhkar tab ----------
    private fun hijriLine(): String {
        return try {
            val loc = android.icu.util.ULocale("${Store.lang(this)}@calendar=islamic-umalqura;numbers=latn")
            val cal = android.icu.util.Calendar.getInstance(loc)
            val df = android.icu.text.SimpleDateFormat("EEEE d MMMM y", loc)
            df.calendar = cal
            dg(df.format(java.util.Date()))
        } catch (e: Throwable) { ErrorLog.write(this, "hijri", e); "" }
    }


    /** Title block on the start side and, when [withCard], the suggestion card in the corner beside it. */
    fun header(title: String, l2: String?, l3: String?, withCard: Boolean): View {
        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val colm = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        colm.addView(text(title, 34f, R.color.title_text, 2))
        if (!l2.isNullOrEmpty()) colm.addView(text(l2, 18f, R.color.text), lp(top = 6))
        if (!l3.isNullOrEmpty()) colm.addView(text(l3, 14f, R.color.text_dim, 1), lp(top = 4))
        row.addView(colm, LinearLayout.LayoutParams(0, -2, 1f))
        cardHolder = null
        if (withCard) {
            val holder = FrameLayout(this)
            holder.addView(Suggest.card(this, Suggest.compute(this)))
            cardHolder = holder
            row.addView(holder, LinearLayout.LayoutParams(dp(128), -2).apply { marginStart = dp(12) })
        }
        return row
    }

    private val DHIKR = listOf("سبحان الله", "الحمد لله", "الله أكبر", "أستغفر الله", "ما شاء الله", "حسبي الله", "بسم الله")

    /** Home header: centered greeting and Hijri date, the suggestion strip, and a two-word dhikr chip on its end edge.
     *  The chip shows the current DHIKR entry; the index advances once per home open (tab switch to home,
     *  app reopen, return from the reader) in render(), so recompositions never repeat or skip entries. */
    private fun homeHeader(): View {
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        box.addView(text(s("peace"), if (Store.lang(this) == "ar") 36f else 28f, R.color.title_text, 2).apply { gravity = Gravity.CENTER })
        val h = hijriLine()
        if (h.isNotEmpty()) box.addView(text(h, 15f, R.color.text_dim, 1).apply { gravity = Gravity.CENTER }, lp(top = 6))
        val holder = FrameLayout(this)
        cardHolder = holder
        holder.addView(Suggest.strip(this, Suggest.compute(this)))
        val wrap = FrameLayout(this).apply { clipChildren = false; clipToPadding = false }
        wrap.addView(holder, FrameLayout.LayoutParams(-1, -2).apply { topMargin = dp(14) })
        val dhikr = Store.dhikrIdx(this)
        val chip = text(DHIKR[dhikr], 14f, R.color.on_lime, 2).apply {
            background = rounded(col(R.color.lime), 16); setPadding(dp(14), dp(6), dp(14), dp(6)); setSingleLine(true)
            textDirection = View.TEXT_DIRECTION_RTL
        }
        wrap.addView(chip, FrameLayout.LayoutParams(-2, -2, Gravity.TOP or Gravity.END).apply { marginEnd = dp(18) })
        box.addView(wrap, lp(top = 20))
        return box
    }

    private fun prayerPage(): View {
        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(20), dp(52), dp(20), dp(120)) }
        root.addView(homeHeader(), lp(bottom = 24))
        if (!Store.hasCity(this)) {
            // No location saved (setup skipped or detection failed): never show made-up prayer times.
            val card = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_HORIZONTAL
                background = rounded(col(R.color.surface), 28)
                setPadding(dp(24), dp(28), dp(24), dp(28))
            }
            card.addView(text(s("loc_none_t"), 22f, R.color.text, 2).apply { gravity = Gravity.CENTER }, lp(bottom = 10))
            card.addView(text(s("loc_none_d"), 14f, R.color.text_dim).apply { gravity = Gravity.CENTER; setLineSpacing(0f, 1.3f) }, lp(bottom = 20))
            card.addView(text(s("use_location"), 15f, R.color.on_lime, 1).apply {
                gravity = Gravity.CENTER; background = rounded(col(R.color.lime), 20)
                setPadding(dp(22), dp(14), dp(22), dp(14)); pressable()
                setOnClickListener { CityPicker.detect(this@MainActivity) { render() } }
            })
            card.addView(text(s("choose_city"), 15f, R.color.text, 1).apply {
                gravity = Gravity.CENTER; background = rounded(col(R.color.nav_sel), 20)
                setPadding(dp(22), dp(14), dp(22), dp(14)); pressable()
                setOnClickListener { CityPicker.show(this@MainActivity) { render() } }
            }, lp(top = 12))
            root.addView(card, lp(bottom = 12))
            return scrollRoot(root)
        }
        if (Store.usesGps(this) && Store.locationOff(this)) {
            // Times were computed from a GPS position; with Location off they could be stale. Say so instead.
            val card = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_HORIZONTAL
                background = rounded(col(R.color.surface), 28)
                setPadding(dp(24), dp(28), dp(24), dp(28))
            }
            card.addView(text(s("loc_is_off"), 22f, R.color.text, 2).apply { gravity = Gravity.CENTER }, lp(bottom = 10))
            card.addView(text(s("loc_is_off_hint"), 14f, R.color.text_dim).apply { gravity = Gravity.CENTER; setLineSpacing(0f, 1.3f) }, lp(bottom = 20))
            card.addView(text(s("turn_on_loc"), 15f, R.color.on_lime, 1).apply {
                gravity = Gravity.CENTER; background = rounded(col(R.color.lime), 20)
                setPadding(dp(22), dp(14), dp(22), dp(14)); pressable()
                setOnClickListener { try { startActivity(Intent(android.provider.Settings.ACTION_LOCATION_SOURCE_SETTINGS)) } catch (e: Throwable) {} }
            })
            card.addView(text(s("choose_city"), 15f, R.color.text, 1).apply {
                gravity = Gravity.CENTER; background = rounded(col(R.color.nav_sel), 20)
                setPadding(dp(22), dp(14), dp(22), dp(14)); pressable()
                setOnClickListener { CityPicker.show(this@MainActivity) { render() } }
            }, lp(top = 12))
            root.addView(card, lp(bottom = 12))
            return scrollRoot(root)
        }
        val now = System.currentTimeMillis()
        val d = Prayer.day(this)
        val nx = Prayer.next(this, now)
        val tz = java.util.TimeZone.getTimeZone(if (Store.hasCity(this)) Store.cityTz(this) else java.util.TimeZone.getDefault().id)
        val plist = d.list()
        val afterLast = nx.second > plist.last().second
        for ((idx, kt) in plist.withIndex()) {
            val k = kt.first; val t = kt.second
            val hi = if (afterLast) idx == 0 else t == nx.second
            val fg = if (hi) R.color.on_accent else R.color.text
            val card = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
                background = rounded(col(if (hi) R.color.card_b else R.color.surface), 28)
                setPadding(dp(22), dp(18), dp(22), dp(18))
            }
            val badge = FrameLayout(this).apply { background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(col(if (hi) R.color.lime else R.color.nav_sel)) } }
            badge.addView(icon(R.drawable.ic_prayer, if (hi) R.color.on_lime else R.color.title_text, 26), FrameLayout.LayoutParams(dp(26), dp(26), Gravity.CENTER))
            card.addView(badge, LinearLayout.LayoutParams(dp(52), dp(52)))
            val titles = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
            titles.addView(text(s(k), 20f, fg, 2))
            if (hi) {
                val mins = ((nx.second - now) / 60000L).coerceAtLeast(0)
                val dur = if (mins >= 60) s("dur_hm", dg(mins / 60), dg(mins % 60)) else s("dur_m", dg(mins))
                val chipSp = if (resources.configuration.screenWidthDp < 340) 10f else 12f
                titles.addView(text(s("after_dur", dur), chipSp, R.color.on_lime, 2).apply {
                    background = rounded(col(R.color.lime), 14); setPadding(dp(12), dp(5), dp(12), dp(5))
                    setSingleLine(true)
                }, LinearLayout.LayoutParams(-2, -2).apply { topMargin = dp(8) })
            }
            card.addView(titles, LinearLayout.LayoutParams(0, -2, 1f).apply { marginStart = dp(14); marginEnd = dp(8) })
            card.addView(text(fmtClock(t, tz), 22f, fg, 2))
            root.addView(card, lp(bottom = 12))
        }
        return scrollRoot(root)
    }

    private fun quranPage(): View {
        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(20), dp(52), dp(20), dp(120)) }
        root.addView(header(s("quran"), null, null, false), lp(bottom = 20))
        QuranTab(this).fill(root)
        return scrollRoot(root)
    }

    private fun adhkarPage(): View {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(52), dp(20), dp(120))
        }
        root.addView(header(s("adhkar"), null, null, false), lp(bottom = 28))
        val now = System.currentTimeMillis()
        val d = Prayer.day(this)
        // morning: from Fajr until Asr. evening: from Asr until Fajr.
        val morning = now >= d.fajr && now < d.asr
        val evening = now >= d.asr || now < d.fajr
        if (!Store.isLite(this)) root.addView(sectionCard("wake_up", false), lp(bottom = 16))
        root.addView(sectionCard("morning", morning), lp(bottom = 16))
        root.addView(sectionCard("evening", evening), lp(bottom = 16))
        if (!Store.isLite(this)) root.addView(sectionCard("sleep", false), lp(bottom = 16))
        return scrollRoot(root)
    }

    private fun sectionCard(type: String, highlight: Boolean): View {
        val total = Store.load(this)[type]!!.size
        val done = Store.doneCount(this, type)
        val fg = if (highlight) R.color.on_accent else R.color.text
        val dim = if (highlight) R.color.on_accent else R.color.text_dim
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = rounded(col(if (highlight) R.color.card_b else R.color.surface), 28)
            setPadding(dp(22), dp(22), dp(22), dp(22))
            pressable()
            setOnClickListener { startActivity(Intent(this@MainActivity, AdhkarActivity::class.java).putExtra("type", type)) }
        }
        val top = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        val badge = FrameLayout(this).apply {
            background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(col(if (highlight) R.color.lime else R.color.nav_sel)) }
        }
        val finished = done == total
        if (finished) badge.background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(col(R.color.lime)) }
        val cardIcon = when (type) {
            "morning" -> R.drawable.ic_sun
            "evening" -> R.drawable.ic_moon
            "sleep" -> R.drawable.ic_moon_stars
            else -> R.drawable.ic_sunrise
        }
        badge.addView(icon(if (finished) R.drawable.ic_check else cardIcon, if (finished || highlight) R.color.on_lime else R.color.title_text, 26), FrameLayout.LayoutParams(dp(26), dp(26), Gravity.CENTER))
        top.addView(badge, LinearLayout.LayoutParams(dp(52), dp(52)))
        val titles = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        titles.addView(text(s(type), 20f, fg, 2))
        if (highlight) titles.addView(text(s("up_next"), 12f, R.color.on_lime, 2).apply {
            background = rounded(col(R.color.lime), 14); setPadding(dp(12), dp(5), dp(12), dp(5))
        }, LinearLayout.LayoutParams(-2, -2).apply { topMargin = dp(8) })
        top.addView(titles, LinearLayout.LayoutParams(0, -2, 1f).apply { marginStart = dp(14); marginEnd = dp(8) })
        card.addView(top)
        if (done > 0) {
            val status = if (done == total) s("all_done") else s("done_of", dg(done), dg(total))
            card.addView(text(status, 14f, dim, 1).apply { alpha = 0.9f }, lp(top = 18, bottom = 10))
            val bar = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
                max = total
                progress = done
                progressTintList = ColorStateList.valueOf(if (highlight) col(R.color.lime) else col(R.color.title_text))
                progressBackgroundTintList = ColorStateList.valueOf(if (highlight) 0x33FFFFFF else col(R.color.track))
            }
            card.addView(bar, lp(h = dp(6)))
        }
        return card
    }
}
