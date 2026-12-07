package com.ctmhod.islamify

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.drawable.GradientDrawable
import android.location.Location
import android.location.LocationManager
import android.os.Build
import android.view.Gravity
import android.view.View
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.content.ContextCompat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

class Onboarding(private val a: MainActivity, private val finish: () -> Unit) {
    private var step = Store.obStep(a).coerceIn(0, 3)
    private val root = LinearLayout(a).apply { orientation = LinearLayout.VERTICAL; setBackgroundColor(a.col(R.color.bg)) }
    private var locStatus: TextView? = null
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
        // step bar
        val bar = LinearLayout(a).apply { orientation = LinearLayout.HORIZONTAL }
        for (i in 0..3) {
            val seg = View(a).apply { background = a.rounded(a.col(if (i <= step) R.color.title_text else R.color.track), 3) }
            bar.addView(seg, LinearLayout.LayoutParams(0, a.dp(5), 1f).apply { marginStart = a.dp(3); marginEnd = a.dp(3) })
        }
        root.addView(bar, a.lp(bottom = 18))
        val body = LinearLayout(a).apply { orientation = LinearLayout.VERTICAL }
        val sv = ScrollView(a).apply { isFillViewport = true; isVerticalScrollBarEnabled = false; addView(body, FrameLayout.LayoutParams(-1, -2)) }
        root.addView(sv, LinearLayout.LayoutParams(-1, 0, 1f))
        when (step) { 0 -> stepLang(body); 1 -> stepLoc(body); 2 -> stepNotif(body); else -> stepApp(body) }
        val last = step == 3
        root.addView(bigButton(a.s(if (last) "start" else "continue"), true) {
            when (step) {
                0 -> go(1)
                1 -> go(2)
                2 -> if (Store.uiKinds.any { Store.remindUi(a, it) }) askNotifPermission { askExact { askOverlay { askBattery { go(3) } } } } else { Reminders.scheduleAll(a); go(3) }
                else -> { Store.setOnboarded(a); Reminders.scheduleAll(a); finish() }
            }
        }, a.lp(top = 12))
        if (step in 1..2) root.addView(bigButton(a.s("skip"), false) {
            if (step == 2) { for (k in Reminders.kinds) Store.setRemind(a, k, false) }
            go(step + 1)
        }, a.lp(top = 4))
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
        locStatus = null
        cityPreview(prev)
        body.addView(bigButton(a.s("use_location"), true) {
            CityPicker.detect(a) { cityPreview(prev) }
        }, a.lp(bottom = 8))
        body.addView(bigButton(a.s("choose_city"), false) { CityPicker.show(a) { cityPreview(prev) } }.apply {
            background = a.rounded(a.col(R.color.surface), 32)
        }, a.lp(bottom = 14))
        body.addView(prev, a.lp())
    }

    private fun stepNotif(body: LinearLayout) {
        title(body, a.s("ob_not_t"), a.s("ob_not_d"))
        for (k in Store.uiKinds) {
            val row = LinearLayout(a).apply {
                orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
                background = a.rounded(a.col(R.color.surface), 20); setPadding(a.dp(18), a.dp(12), a.dp(14), a.dp(12))
            }
            row.addView(a.text(a.s("rem_$k"), 16f, R.color.text, 1), LinearLayout.LayoutParams(0, -2, 1f))
            val pill = FrameLayout(a)
            val thumb = View(a)
            pill.addView(thumb, FrameLayout.LayoutParams(a.dp(24), a.dp(24)))
            fun paint() {
                val on = Store.remindUi(a, k)
                pill.background = GradientDrawable().apply {
                    cornerRadius = a.dp(16).toFloat()
                    setColor(a.col(if (on) R.color.cta_bg else R.color.track))
                    setStroke(a.dp(2), a.col(if (on) R.color.title_text else R.color.text_dim))
                }
                thumb.background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(a.col(if (on) R.color.on_accent else R.color.text_dim)) }
                (thumb.layoutParams as FrameLayout.LayoutParams).apply {
                    gravity = (if (on) Gravity.END else Gravity.START) or Gravity.CENTER_VERTICAL
                    marginStart = a.dp(4); marginEnd = a.dp(4)
                }
                thumb.requestLayout()
            }
            paint()
            row.addView(pill, LinearLayout.LayoutParams(a.dp(56), a.dp(32)))
            row.pressable()
            row.setOnClickListener { Store.setRemindUi(a, k, !Store.remindUi(a, k)); paint() }
            body.addView(row, a.lp(bottom = 8))
        }
    }

    private fun askNotifPermission(next: () -> Unit) {
        Reminders.channel(a)
        if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(a, "android.permission.POST_NOTIFICATIONS") != PackageManager.PERMISSION_GRANTED) {
            a.requestPermissions(arrayOf("android.permission.POST_NOTIFICATIONS"), 12)
            afterNotif = next
        } else { Reminders.scheduleAll(a); next() }
    }
    /** Android 12+: reminders need the "Alarms & reminders" grant to fire exactly on time.
     *  Same go-and-come-back pattern as the battery screen. */
    private fun askExact(next: () -> Unit) {
        if (Build.VERSION.SDK_INT < 31 || !Reminders.exactMissing(a)) { next(); return }
        val pkg = android.net.Uri.parse("package:" + a.packageName)
        val tries = listOf(
            android.content.Intent(android.provider.Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, pkg),
            android.content.Intent(android.provider.Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM),
        )
        afterBattery = next; sawPause = false
        for (i in tries) { try { a.startActivity(i); return } catch (e: Throwable) {} }
        afterBattery = null; next()
    }
    /** Android 6+: the full-screen adhan screen needs "display over other apps". Same go-and-come-back pattern. */
    private fun askOverlay(next: () -> Unit) {
        if (AdhanOverlay.available(a)) { next(); return }
        afterBattery = next; sawPause = false
        val pkg = android.net.Uri.parse("package:" + a.packageName)
        val tries = listOf(
            android.content.Intent(android.provider.Settings.ACTION_MANAGE_OVERLAY_PERMISSION, pkg),
            android.content.Intent(android.provider.Settings.ACTION_MANAGE_OVERLAY_PERMISSION),
        )
        for (i in tries) { try { a.startActivity(i); return } catch (e: Throwable) {} }
        afterBattery = null; next()
    }
    private var afterBattery: (() -> Unit)? = null
    /** Asks Android to leave Islamify unrestricted so reminders arrive on time. Same approach as Stationify, with a settings fallback. */
    private fun askBattery(next: () -> Unit) {
        val pm = a.getSystemService(android.content.Context.POWER_SERVICE) as android.os.PowerManager
        if (pm.isIgnoringBatteryOptimizations(a.packageName)) { next(); return }
        val pkg = android.net.Uri.parse("package:" + a.packageName)
        val tries = listOf(
            android.content.Intent(android.provider.Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, pkg),
            android.content.Intent(android.provider.Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS),
            android.content.Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS, pkg),
        )
        afterBattery = next; sawPause = false
        for (i in tries) { try { a.startActivity(i); return } catch (e: Throwable) {} }
        afterBattery = null; next()
    }
    /** Called when the app comes back to the front (the battery screen closed). */
    private var sawPause = false
    fun paused() { if (afterBattery != null) sawPause = true }
    fun resumed() { val n = afterBattery; if (n != null && sawPause) { afterBattery = null; sawPause = false; n() } }
    private var afterNotif: (() -> Unit)? = null
    fun onNotifResult() { Reminders.scheduleAll(a); afterNotif?.invoke(); afterNotif = null }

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
        body.addView(a.text(a.s("rem_type"), 14f, R.color.text_dim, 1), a.lp(bottom = 8))
        body.addView(chips(listOf(a.s("rt_silent"), a.s("rt_voice")), if (Store.remType(a, "prayer") == 1) 1 else 0) { i ->
            for (k in listOf("prayer", "adhkar", "quran")) Store.setRemType(a, k, i)
            render()
        })
    }
}
