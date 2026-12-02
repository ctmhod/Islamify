package com.ctmhod.islamify

import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import androidx.appcompat.app.AppCompatDelegate

/** Lite onboarding: language, location, appearance. The reminders page of the full app
 *  does not exist here, so the step bar has three dots. */
class Onboarding(private val a: MainActivity, private val finish: () -> Unit) {
    private var step = Store.obStep(a).coerceIn(0, 2)
    private val root = LinearLayout(a).apply { orientation = LinearLayout.VERTICAL; setBackgroundColor(a.col(R.color.bg)) }
    /** Last system-bar insets, remembered so re-renders keep the same padding (a fresh
     *  dispatch is not guaranteed between steps - dialogs and permission prompts are what
     *  trigger one, and relying on it cost the setup screens their side margins). */
    private val ins = IntArray(4)

    fun view(): View {
        render()
        androidx.core.view.ViewCompat.setOnApplyWindowInsetsListener(root) { v, insets ->
            val i = insets.getInsets(androidx.core.view.WindowInsetsCompat.Type.systemBars())
            ins[0] = i.left; ins[1] = i.top; ins[2] = i.right; ins[3] = i.bottom
            pad()
            androidx.core.view.WindowInsetsCompat.CONSUMED
        }
        return root
    }

    private fun pad() { root.setPadding(a.dp(24) + ins[0], a.dp(36) + ins[1], a.dp(24) + ins[2], a.dp(16) + ins[3]) }

    private fun go(n: Int) { step = n; Store.setObStep(a, n); render() }

    private fun chips(opts: List<String>, sel: Int, pick: (Int) -> Unit): View {
        val row = LinearLayout(a).apply { orientation = LinearLayout.HORIZONTAL }
        for ((i, o) in opts.withIndex()) {
            val on = i == sel
            val b = a.text(o, 15f, if (on) R.color.on_lime else R.color.text, 1).apply {
                gravity = Gravity.CENTER
                background = a.rounded(a.col(if (on) R.color.lime else R.color.surface), 20)
                setPadding(a.dp(6), a.dp(14), a.dp(6), a.dp(14)); pressable()
                setOnClickListener { pick(i) }
            }
            row.addView(b, LinearLayout.LayoutParams(0, -2, 1f).apply { marginStart = a.dp(4); marginEnd = a.dp(4) })
        }
        return row
    }

    private fun bigButton(label: String, filled: Boolean, click: () -> Unit): View = a.text(label, 18f, if (filled) R.color.on_cta else R.color.title_text, 2).apply {
        gravity = Gravity.CENTER
        background = a.rounded(if (filled) a.col(R.color.cta_bg) else 0x00000000, 32)
        setPadding(a.dp(16), a.dp(16), a.dp(16), a.dp(16)); pressable()
        setOnClickListener { click() }
    }

    private fun render() {
        root.removeAllViews()
        pad()
        val bar = LinearLayout(a).apply { orientation = LinearLayout.HORIZONTAL }
        for (i in 0..2) {
            val seg = View(a).apply { background = a.rounded(a.col(if (i <= step) R.color.title_text else R.color.track), 3) }
            bar.addView(seg, LinearLayout.LayoutParams(0, a.dp(5), 1f).apply { marginStart = a.dp(3); marginEnd = a.dp(3) })
        }
        root.addView(bar, a.lp(bottom = 18))
        val body = LinearLayout(a).apply { orientation = LinearLayout.VERTICAL }
        val sv = ScrollView(a).apply { isFillViewport = true; isVerticalScrollBarEnabled = false; addView(body, FrameLayout.LayoutParams(-1, -2)) }
        root.addView(sv, LinearLayout.LayoutParams(-1, 0, 1f))
        when (step) { 0 -> stepLang(body); 1 -> stepLoc(body); else -> stepApp(body) }
        val last = step == 2
        root.addView(bigButton(a.s(if (last) "start" else "continue"), true) {
            when (step) {
                0 -> go(1)
                1 -> go(2)
                else -> { Store.setOnboarded(a); finish() }
            }
        }, a.lp(top = 12))
        if (step == 1) root.addView(bigButton(a.s("skip"), false) { go(2) }, a.lp(top = 4))
    }

    private fun title(body: LinearLayout, t: String, d: String) {
        body.addView(a.text(t, 32f, R.color.title_text, 2))
        body.addView(a.text(d, 15f, R.color.text_dim), a.lp(top = 8, bottom = 16))
    }

    private fun stepLang(body: LinearLayout) {
        body.addView(a.text(a.s("welcome"), 40f, R.color.title_text, 2))
        body.addView(a.text(a.s("welcome_text"), 17f, R.color.text), a.lp(top = 14))
        body.addView(View(a), LinearLayout.LayoutParams(1, 0, 1f))
        body.addView(ImageView(a).apply { setImageResource(R.mipmap.ic_launcher_round) }, LinearLayout.LayoutParams(a.dp(96), a.dp(96)).apply { gravity = Gravity.CENTER_HORIZONTAL; topMargin = a.dp(24) })
        body.addView(a.text("Islamify", 26f, R.color.title_text, 2).apply { gravity = Gravity.CENTER }, a.lp(top = 12))
        body.addView(View(a), LinearLayout.LayoutParams(1, 0, 1f))
        body.addView(a.text(a.s("ob_lang_t"), 14f, R.color.text_dim, 1), a.lp(bottom = 8, top = 16))
        val sel = if (Store.lang(a) == "ar") 0 else 1
        body.addView(chips(listOf(a.s("arabic"), a.s("english")), sel) { i ->
            val code = if (i == 0) "ar" else "en"
            if (Store.lang(a) != code) { Store.setLang(a, code); a.recreate() }
        }, a.lp(bottom = 8))
    }

    private fun cityPreview(box: LinearLayout) {
        box.removeAllViews()
        if (!Store.hasCity(a)) { box.addView(a.text(a.s("not_set"), 15f, R.color.text_dim, 1)); return }
        val d = Prayer.day(a)
        box.addView(a.text(a.s("today_times", Store.cityDisplay(a)), 14f, R.color.text_dim, 1), a.lp(bottom = 10))
        val row = LinearLayout(a).apply { orientation = LinearLayout.HORIZONTAL }
        for ((k, t) in d.list()) {
            val cell = LinearLayout(a).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER }
            cell.addView(a.text(a.s(k), 12f, R.color.text_dim, 1).apply { gravity = Gravity.CENTER })
            cell.addView(a.text(fmtTime(a, t), 13f, R.color.title_text, 2).apply { gravity = Gravity.CENTER }, a.lp(top = 4))
            row.addView(cell, LinearLayout.LayoutParams(0, -2, 1f))
        }
        box.addView(row)
    }

    private fun stepLoc(body: LinearLayout) {
        title(body, a.s("ob_loc_t"), a.s("ob_loc_d"))
        val prev = LinearLayout(a).apply { orientation = LinearLayout.VERTICAL; background = a.rounded(a.col(R.color.surface), 24); setPadding(a.dp(16), a.dp(16), a.dp(16), a.dp(16)) }
        cityPreview(prev)
        body.addView(bigButton(a.s("use_location"), true) {
            CityPicker.detect(a) { cityPreview(prev) }
        }, a.lp(bottom = 8))
        body.addView(bigButton(a.s("choose_city"), false) { CityPicker.show(a) { cityPreview(prev) } }.apply {
            background = a.rounded(a.col(R.color.surface), 32)
        }, a.lp(bottom = 14))
        body.addView(prev, a.lp())
    }

    private fun stepApp(body: LinearLayout) {
        title(body, a.s("ob_app_t"), a.s("ob_app_d"))
        body.addView(a.text(a.s("theme"), 14f, R.color.text_dim, 1), a.lp(bottom = 8))
        body.addView(chips(listOf(a.s("theme_auto").substringBefore(" ("), a.s("theme_light"), a.s("theme_dark")), Store.themeChoice(a)) { i ->
            Store.setThemeChoice(a, i)
            AppCompatDelegate.setDefaultNightMode(Store.nightMode(a))
            render()
        }, a.lp(bottom = 20))
        body.addView(a.text(a.s("digits"), 14f, R.color.text_dim, 1), a.lp(bottom = 8))
        body.addView(chips(listOf("1 2 3", "١ ٢ ٣"), if (Store.hindi(a)) 1 else 0) { i ->
            Store.setHindi(a, i == 1); render()
        }, a.lp(bottom = 20))
        body.addView(a.text(a.s("text_size"), 14f, R.color.text_dim, 1), a.lp(bottom = 8))
        body.addView(chips(listOf(a.s("small"), a.s("medium"), a.s("large")), Store.sizeChoice(a)) { i ->
            Store.setSizeChoice(a, i); render()
        }, a.lp(bottom = 20))
    }

    /** Kept for MainActivity's permission-result forwarding; Lite never asks for notifications. */
    fun onNotifResult() {}
    fun paused() {}
    fun resumed() {}
}
