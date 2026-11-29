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
    private var tab = 0

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        tab = savedInstanceState?.getInt("tab", 0) ?: 0
        if (!Store.onboarded(this)) showWelcome() else showShell()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putInt("tab", tab)
    }

    override fun onResume() {
        super.onResume()
        CityPicker.resumed(this)
        Updater.resumed(this)
        if (Store.onboarded(this)) try { Reminders.scheduleAll(this) } catch (e: Throwable) {}
        if (Store.onboarded(this) && ::content.isInitialized) try { render() } catch (e: Throwable) { ErrorLog.write(this, "render", e) }
    }

    // ---------- onboarding ----------
    private var ob: Onboarding? = null

    private fun showWelcome() {
        ob = Onboarding(this) { ob = null; showShell() }
        setContentView(ob!!.view())
    }

    @Deprecated("x")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: android.content.Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == Audio.REQ && resultCode == RESULT_OK) Audio.handle(this, data)
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        val ok = grantResults.isNotEmpty() && grantResults[0] == android.content.pm.PackageManager.PERMISSION_GRANTED
        if (requestCode == 12) ob?.onNotifResult()
        else if (requestCode == 20) CityPicker.onPerm(this, grantResults.any { it == android.content.pm.PackageManager.PERMISSION_GRANTED })
    }

    // ---------- shell ----------
    private fun showShell() {
        val root = FrameLayout(this).apply { setBackgroundColor(col(R.color.bg)) }
        content = FrameLayout(this)
        root.addView(content, FrameLayout.LayoutParams(-1, -1))
        nav = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            background = rounded(col(R.color.nav_bg), 32)
            elevation = dp(8).toFloat()
            setPadding(dp(8), dp(8), dp(8), dp(8))
        }
        root.addView(nav, FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM).apply { setMargins(dp(16), 0, dp(16), dp(14)) })
        setContentView(root)
        render()
    }

    private fun render() {
        buildNav()
        content.removeAllViews()
        val page: View = when (tab) {
            0 -> adhkarPage()
            1 -> soonPage(R.drawable.ic_quran, s("quran"), s("quran_soon"))
            2 -> soonPage(R.drawable.ic_prayer, s("prayer"), s("prayer_soon"))
            else -> SettingsPage(this).view()
        }
        content.addView(page, FrameLayout.LayoutParams(-1, -1))
    }

    private fun buildNav() {
        nav.removeAllViews()
        val items = listOf(R.drawable.ic_adhkar to "adhkar", R.drawable.ic_quran to "quran", R.drawable.ic_prayer to "prayer", R.drawable.ic_settings to "settings")
        for ((i, p) in items.withIndex()) {
            val sel = i == tab
            val item = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                background = if (sel) rounded(col(R.color.nav_sel), 24) else null
                setPadding(dp(4), dp(8), dp(4), dp(8))
                pressable()
                setOnClickListener { tab = i; render() }
            }
            item.addView(icon(p.first, if (sel) R.color.accent else R.color.text_dim))
            item.addView(text(s(p.second), 12f, if (sel) R.color.accent else R.color.text_dim, if (sel) 2 else 1).apply { gravity = Gravity.CENTER }, lp(top = 3))
            nav.addView(item, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        }
    }

    private fun scrollRoot(inner: LinearLayout): View {
        val sv = ScrollView(this).apply { isFillViewport = true; clipToPadding = false }
        sv.addView(inner, FrameLayout.LayoutParams(-1, -2))
        return sv
    }

    private fun soonPage(ic: Int, title: String, sub: String): View {
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(24), dp(56), dp(24), dp(120))
        }
        box.addView(text(title, 34f, R.color.accent, 2))
        box.addView(View(this), LinearLayout.LayoutParams(1, 0, 1f))
        val circle = FrameLayout(this).apply {
            background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(col(R.color.nav_sel)) }
        }
        circle.addView(icon(ic, R.color.accent, 56), FrameLayout.LayoutParams(dp(56), dp(56), Gravity.CENTER))
        box.addView(circle, LinearLayout.LayoutParams(dp(128), dp(128)).apply { gravity = Gravity.CENTER_HORIZONTAL })
        box.addView(text(s("soon"), 24f, R.color.accent, 2).apply { gravity = Gravity.CENTER }, lp(top = 20))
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


    private fun adhkarPage(): View {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(52), dp(20), dp(120))
        }
        root.addView(text(s("adhkar"), 34f, R.color.accent, 2))
        root.addView(text(s("peace"), 20f, R.color.text), lp(top = 6))
        root.addView(text(hijriLine(), 14f, R.color.text_dim, 1), lp(top = 4, bottom = 28))
        val now = System.currentTimeMillis()
        val d = Prayer.day(this)
        // morning: from Fajr until Dhuhr. evening: from Asr until Maghrib (sunset).
        val morning = now >= d.fajr && now < d.dhuhr
        val evening = now >= d.asr && now < d.maghrib
        root.addView(sectionCard("morning", morning, if (morning) s("ends_at", fmtTime(this, d.dhuhr)) else s("starts_at", fmtTime(this, d.fajr))), lp(bottom = 16))
        root.addView(sectionCard("evening", evening, if (evening) s("ends_at", fmtTime(this, d.maghrib)) else s("starts_at", fmtTime(this, d.asr))), lp(bottom = 16))
        return scrollRoot(root)
    }

    private fun sectionCard(type: String, highlight: Boolean, timeLine: String): View {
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
        badge.addView(icon(if (finished) R.drawable.ic_check else R.drawable.ic_adhkar, if (finished || highlight) R.color.on_lime else R.color.accent, 26), FrameLayout.LayoutParams(dp(26), dp(26), Gravity.CENTER))
        top.addView(badge, LinearLayout.LayoutParams(dp(52), dp(52)))
        val titles = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        titles.addView(text(s(type), 20f, fg, 2))
        titles.addView(text(timeLine, 13f, dim).apply { alpha = 0.85f }, lp(top = 3))
        if (highlight) titles.addView(text(s("up_next"), 12f, R.color.on_lime, 2).apply {
            background = rounded(col(R.color.lime), 14); setPadding(dp(12), dp(5), dp(12), dp(5))
        }, LinearLayout.LayoutParams(-2, -2).apply { topMargin = dp(8) })
        top.addView(titles, LinearLayout.LayoutParams(0, -2, 1f).apply { marginStart = dp(14); marginEnd = dp(8) })
        card.addView(top)
        val status = if (done == total) s("all_done") else s("done_of", dg(done), dg(total))
        card.addView(text(status, 14f, dim, 1).apply { alpha = 0.9f }, lp(top = 18, bottom = 10))
        val bar = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
            max = total
            progress = done
            progressTintList = ColorStateList.valueOf(if (highlight) col(R.color.lime) else col(R.color.accent))
            progressBackgroundTintList = ColorStateList.valueOf(if (highlight) 0x33FFFFFF else col(R.color.track))
        }
        card.addView(bar, lp(h = dp(6)))
        return card
    }
}
