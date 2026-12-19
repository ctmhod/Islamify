package com.ctmhod.islamify

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.content.FileProvider
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

object Updater {
    @Volatile var busy = false
    /** Delete downloaded update files that are not newer than the installed version (run at every launch). */
    fun cleanup(c: android.content.Context) {
        try {
            val cur = c.packageManager.getPackageInfo(c.packageName, 0).versionName ?: return
            val dir = File(c.cacheDir, "update")
            dir.listFiles()?.forEach { f ->
                val tag = f.name.removePrefix("Islamify-").removeSuffix(".part").removeSuffix(".apk")
                val a = tag.split('.').map { it.toIntOrNull() ?: 0 }; val b = cur.split('.').map { it.toIntOrNull() ?: 0 }
                var newer = false
                for (i in 0 until maxOf(a.size, b.size)) { val p = a.getOrElse(i) { 0 }; val q = b.getOrElse(i) { 0 }; if (p != q) { newer = p > q; break } }
                if (!newer || f.name.endsWith(".part")) f.delete()
            }
        } catch (e: Throwable) { ErrorLog.write(c, "update cleanup", e) }
    }
    var pending: File? = null
    var launched = false
    /** Called from onResume: after the user allows unknown apps, start the installer once. */
    fun resumed(a: BaseActivity) {
        val f = pending ?: return
        if (a.packageManager.canRequestPackageInstalls()) { pending = null; launch(a, f) }
    }
    /** Set by the settings page: shows the failure with the download-page fallback. */
    var onFail: ((String) -> Unit)? = null

    /** Install through the system PackageInstaller session so a failure comes back with its exact reason. */
    private fun session(a: BaseActivity, f: File): Boolean = try {
        val pi = a.packageManager.packageInstaller
        val params = android.content.pm.PackageInstaller.SessionParams(android.content.pm.PackageInstaller.SessionParams.MODE_FULL_INSTALL)
        params.setSize(f.length())
        val id = pi.createSession(params)
        pi.openSession(id).use { ses ->
            f.inputStream().use { input -> ses.openWrite("Islamify.apk", 0, f.length()).use { o -> input.copyTo(o); ses.fsync(o) } }
            val action = a.packageName + ".INSTALL_RESULT"
            val rcv = object : android.content.BroadcastReceiver() {
                override fun onReceive(c: android.content.Context, i: Intent) {
                    val st = i.getIntExtra(android.content.pm.PackageInstaller.EXTRA_STATUS, -1)
                    val msg = i.getStringExtra(android.content.pm.PackageInstaller.EXTRA_STATUS_MESSAGE) ?: ""
                    when (st) {
                        android.content.pm.PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                            @Suppress("DEPRECATION") val it = i.getParcelableExtra<Intent>(Intent.EXTRA_INTENT)
                            try { if (it != null) c.startActivity(it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } catch (e: Throwable) { onFail?.invoke("status $st: $e") }
                        }
                        android.content.pm.PackageInstaller.STATUS_SUCCESS -> try { c.unregisterReceiver(this) } catch (e: Throwable) {}
                        else -> { try { c.unregisterReceiver(this) } catch (e: Throwable) {}; ErrorLog.write(c, "install status $st", RuntimeException(msg)); onFail?.invoke("status $st: $msg") }
                    }
                }
            }
            androidx.core.content.ContextCompat.registerReceiver(a, rcv, android.content.IntentFilter(action), androidx.core.content.ContextCompat.RECEIVER_NOT_EXPORTED)
            val pend = android.app.PendingIntent.getBroadcast(a, id, Intent(action).setPackage(a.packageName), android.app.PendingIntent.FLAG_MUTABLE or android.app.PendingIntent.FLAG_UPDATE_CURRENT)
            ses.commit(pend.intentSender)
        }
        true
    } catch (e: Throwable) { ErrorLog.write(a, "install session", e); false }

    fun launch(a: BaseActivity, f: File) {
        if (launched) return
        launched = true
        android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({ launched = false }, 4000)
        if (session(a, f)) return
        val uri = FileProvider.getUriForFile(a, "${a.packageName}.fileprovider", f)
        a.startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(uri, "application/vnd.android.package-archive")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}

class SettingsPage(private val a: MainActivity) {
    private val box = LinearLayout(a).apply { orientation = LinearLayout.VERTICAL }

    /** Lite hosts settings as a bottom tab, so the page supplies its own title, padding and scroll. */
    fun view(): View {
        box.setPadding(a.dp(20), a.dp(52), a.dp(20), a.dp(120))
        build()
        val sv = ScrollView(a).apply { clipToPadding = false; isVerticalScrollBarEnabled = false }
        sv.addView(box, FrameLayout.LayoutParams(-1, -2))
        a.blurOnScroll(sv)
        return sv
    }

    /** Full hosts settings inside the tools scaffold (ToolsTab.page), which already has the back
     *  header, the side/top padding, the scroll and the tab-bar clearance; the page is just rows.
     *  A "set_*" tool screen asks for one of the content pages instead of the settings list. */
    fun body(): View {
        box.setPadding(0, 0, 0, 0)
        val scr = a.toolScreen
        if (scr != null && scr.startsWith("set_")) contentBody(scr.removePrefix("set_")) else build()
        return box
    }

    private fun header(sv: String) = box.addView(a.text(sv, 13f, R.color.text_dim, 2).apply { setPadding(a.dp(6), a.dp(20), a.dp(6), a.dp(8)) })

    private fun row(title: String, value: String?, pill: Boolean? = null, click: (() -> Unit)?) {
        val outer = LinearLayout(a).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = android.view.Gravity.CENTER_VERTICAL
            background = a.rounded(a.col(R.color.surface), 20)
            setPadding(a.dp(18), a.dp(16), a.dp(18), a.dp(16))
            if (click != null) { pressable(); setOnClickListener { click() } }
        }
        val r = LinearLayout(a).apply {
            orientation = LinearLayout.VERTICAL
            background = a.rounded(a.col(R.color.surface), 20)
            setPadding(a.dp(18), a.dp(16), a.dp(18), a.dp(16))
            if (click != null) { pressable(); setOnClickListener { click() } }
        }
        r.addView(a.text(title, 16f, R.color.text, 1).apply {
            maxLines = 1
            ellipsize = android.text.TextUtils.TruncateAt.END
        })
        if (value != null) r.addView(a.text(value, 13f, R.color.text_dim).apply {
            maxLines = 1
            ellipsize = android.text.TextUtils.TruncateAt.END
        }, a.lp(top = 4))
        if (pill != null) {
            r.background = null; r.setPadding(0, 0, 0, 0); r.isClickable = false
            outer.addView(r, LinearLayout.LayoutParams(0, -2, 1f)); outer.addView(a.settingsPill(pill))
            box.addView(outer, a.lp(bottom = 8))
        } else box.addView(r, a.lp(bottom = 8))
    }

    private fun build() {
        box.removeAllViews()
        // the tools scaffold already shows this title (backHeader); lite hosts the page as a tab and needs it
        if (Store.isLite(a)) box.addView(a.text(a.s("settings"), 34f, R.color.title_text, 2))
        val langs = arrayOf(a.s("arabic"), a.s("english"))
        val themes = arrayOf(a.s("theme_auto"), a.s("theme_light"), a.s("theme_dark"))
        val digits = arrayOf(a.s("digits_latin"), a.s("digits_hindi"))
        header(a.s("appearance"))
        val li = if (Store.lang(a) == "ar") 0 else 1
        row(a.s("language"), langs[li]) {
            Sheet.choose(a, a.s("language"), langs.toList(), li) { which ->
                Store.setLang(a, if (which == 0) "ar" else "en")
                a.recreate()
            }
        }
        row(a.s("theme"), themes[Store.themeChoice(a)]) {
            Sheet.choose(a, a.s("theme"), themes.toList(), Store.themeChoice(a)) { which ->
                Store.setThemeChoice(a, which)
                AppCompatDelegate.setDefaultNightMode(Store.nightMode(a))
                build()
            }
        }
        row(a.s("digits"), digits[if (Store.hindi(a)) 1 else 0]) {
            Sheet.choose(a, a.s("digits"), digits.toList(), if (Store.hindi(a)) 1 else 0) { which ->
                Store.setHindi(a, which == 1); a.recreate()
            }
        }
        header(a.s("times_hdr"))
        row(a.s("location"), if (Store.hasCity(a)) Store.cityDisplay(a) else a.s("not_set")) {
            Sheet.choose(a, a.s("location"), listOf(a.s("use_location"), a.s("choose_city")), -1) { w ->
                if (w == 1) CityPicker.show(a) { build() }
                else CityPicker.detect(a) { build() }
            }
        }
        row(a.s("clock_fmt"), a.s(if (Store.hour24(a)) "fmt_24" else "fmt_12")) {
            Sheet.choose(a, a.s("clock_fmt"), listOf(a.s("fmt_12"), a.s("fmt_24")), if (Store.hour24(a)) 1 else 0) { w ->
                Store.setHour24(a, w == 1); build()
            }
        }
        header(a.s("content_hdr"))
        for (id in listOf("adhkar", "quran", "prayer", "fast")) {
            navRow(a.s("cs_$id"), "cs_$id") { a.openTool("set_$id") }
        }
        header(a.s("about"))
        row(a.s("check_updates"), a.s("check_updates_sub")) { checkUpdates() }
        row(a.s("source_code"), "github.com/ctmhod/Islamify") { open("https://github.com/ctmhod/Islamify") }
        row(a.s("report_issue"), "github.com/ctmhod/Islamify/issues") { open("https://github.com/ctmhod/Islamify/issues/new") }
        row(a.s("developer"), a.s("dev_sub")) { open("https://t.me/ctmhod") }
        row(a.s("share_app"), a.s("share_app_sub")) { shareApp() }
        row(a.s("privacy"), a.s("privacy_sub")) { privacySheet() }
        val devOptions = try { android.provider.Settings.Global.getInt(a.contentResolver, android.provider.Settings.Global.DEVELOPMENT_SETTINGS_ENABLED, 0) == 1 } catch (e: Exception) { false }
        if (devOptions) row(a.s("error_log"), a.s("error_log_sub")) { showLog() }
    }

    // ---------- content settings: one full page per content area (إعدادات المحتوى) ----------

    /** The body of one content settings page (id: adhkar, quran, prayer, fast). */
    private fun contentBody(id: String): View {
        box.removeAllViews()
        when (id) {
            "adhkar" -> adhkarPage(box)
            "quran" -> quranPage(box)
            "prayer" -> prayerPage(box)
            else -> fastPage(box)
        }
        // the last card must be able to scroll clear of the tab bar
        box.setPadding(0, 0, 0, a.dp(28))
        return box
    }

    /** A row that opens another screen: the name and a chevron on the end edge. */
    private fun navRow(title: String, desc: String, click: () -> Unit) {
        val r = LinearLayout(a).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = android.view.Gravity.CENTER_VERTICAL
            background = a.rounded(a.col(R.color.surface), 20)
            setPadding(a.dp(18), a.dp(16), a.dp(18), a.dp(16))
            pressable(); contentDescription = desc
            setOnClickListener { click() }
        }
        r.addView(a.text(title, 16f, R.color.text, 1).apply {
            maxLines = 1
            ellipsize = android.text.TextUtils.TruncateAt.END
        }, LinearLayout.LayoutParams(0, -2, 1f))
        r.addView(a.text("\u2039", 20f, R.color.text_dim))
        box.addView(r, a.lp(bottom = 8))
    }

    /** A section label inside a content page. */
    private fun pageHeader(parent: LinearLayout, s: String) =
        parent.addView(a.text(s, 13f, R.color.text_dim, 2).apply { setPadding(a.dp(6), a.dp(20), a.dp(6), a.dp(8)) })

    /** One alert's on/off card: the state and the pill on one row. */
    private fun toggleRow(parent: LinearLayout, title: String, on: () -> Boolean, set: (Boolean) -> Unit, desc: String) {
        val state = a.text("", 16f, R.color.text, 1)
        val pillBox = FrameLayout(a)
        fun paint() {
            val now = on()
            state.text = a.s(if (now) "on" else "off")
            pillBox.removeAllViews()
            val p = a.settingsPill(now)
            p.pressable(); p.contentDescription = desc
            p.setOnClickListener {
                set(!on())
                if (on()) Reminders.ensurePerms(a)
                Reminders.scheduleAll(a)
                paint()
            }
            pillBox.addView(p)
        }
        paint()
        val r = LinearLayout(a).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = android.view.Gravity.CENTER_VERTICAL
            background = a.rounded(a.col(R.color.surface), 20)
            setPadding(a.dp(18), a.dp(14), a.dp(18), a.dp(14))
        }
        r.addView(state, LinearLayout.LayoutParams(0, -2, 1f))
        r.addView(pillBox)
        parent.addView(r, a.lp(bottom = 12))
    }

    /** A plain on/off card for a reading choice (no reminder side effects). */
    private fun switchRow(parent: LinearLayout, title: String, desc: String, on: () -> Boolean, set: (Boolean) -> Unit, cid: String) {
        val state = a.text("", 16f, R.color.text, 1)
        val pillBox = FrameLayout(a)
        fun paint() {
            val now = on()
            state.text = a.s(if (now) "on" else "off")
            pillBox.removeAllViews()
            val p = a.settingsPill(now)
            p.pressable(); p.contentDescription = cid
            p.setOnClickListener { set(!on()); paint() }
            pillBox.addView(p)
        }
        paint()
        val r = LinearLayout(a).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = android.view.Gravity.CENTER_VERTICAL
            background = a.rounded(a.col(R.color.surface), 20)
            setPadding(a.dp(18), a.dp(14), a.dp(18), a.dp(14))
        }
        val col = LinearLayout(a).apply { orientation = LinearLayout.VERTICAL }
        col.addView(a.text(title, 16f, R.color.text, 1))
        col.addView(a.text(desc, 13f, R.color.text_dim).apply { setLineSpacing(0f, 1.15f) }, a.lp(top = 4))
        r.addView(col, LinearLayout.LayoutParams(0, -2, 1f))
        r.addView(pillBox)
        parent.addView(r, a.lp(bottom = 12))
    }

    /** The alert sound chips for one content area (default or voice). */
    private fun soundChips(parent: LinearLayout, k: String) {
        parent.addView(a.text(a.s("rem_type"), 14f, R.color.text_dim, 1), a.lp(top = 4, bottom = 6))
        chips(parent, listOf("rt_silent", "rt_voice").map { a.s(it) }, Store.remType(a, k)) { w ->
            Store.setRemType(a, k, w); Reminders.scheduleAll(a)
        }
    }

    /** The three text sizes as one row of chips. */
    private fun sizeChips(parent: LinearLayout, cur: Int, set: (Int) -> Unit) {
        chips(parent, listOf("small", "medium", "large").map { a.s(it) }, cur) { w -> set(w) }
    }

    /** إعدادات الأذكار: the four adhkar alerts with their times, and the Azkar text size. */
    private fun adhkarPage(parent: LinearLayout) {
        pageHeader(parent, a.s("hdr_alerts"))
        toggleRow(parent, a.s("rem_adhkar"), { Store.remindUi(a, "adhkar") }, { v -> Store.setRemindUi(a, "adhkar", v) }, "cs_tgl_adhkar")
        soundChips(parent, "adhkar")
        val group = groupCard(parent)
        var first = true
        for (which in Store.adhkarKinds.filter { !Store.isLite(a) || it == "morning" || it == "evening" }) {
            if (!first) group.addView(View(a).apply { setBackgroundColor(a.col(R.color.track)) }, LinearLayout.LayoutParams(-1, a.dp(1)).apply { marginStart = a.dp(18); marginEnd = a.dp(18) })
            first = false
            val pb = FrameLayout(a)
            fun refresh() {
                pb.removeAllViews()
                val p = a.settingsPill(Store.remind(a, which))
                p.pressable(); p.contentDescription = "tgl_adhkar_$which"
                p.setOnClickListener {
                    Store.setRemind(a, which, !Store.remind(a, which))
                    if (Store.remind(a, which)) Reminders.ensurePerms(a)
                    Reminders.scheduleAll(a); refresh()
                }
                pb.addView(p)
            }
            refresh()
            val rl = LinearLayout(a).apply {
                orientation = LinearLayout.HORIZONTAL; gravity = android.view.Gravity.CENTER_VERTICAL
                setPadding(a.dp(18), a.dp(14), a.dp(18), a.dp(14))
            }
            val tv = a.text("", 13f, R.color.text_dim)
            fun label() {
                val m = Store.adhkarMin(a, which)
                tv.text = if (m >= 0) a.fmtClock(m * 60000L, java.util.TimeZone.getTimeZone("UTC")) else a.s(when (which) { "morning" -> "rem_adhkar_auto_m"; "evening" -> "rem_adhkar_auto_e"; "wake_up" -> "rem_adhkar_auto_w"; else -> "rem_adhkar_auto_s" })
            }
            label()
            val tr = LinearLayout(a).apply { orientation = LinearLayout.VERTICAL; pressable(); contentDescription = "time_adhkar_$which" }
            tr.addView(a.text(a.s(which), 16f, R.color.text, 1))
            tr.addView(tv, a.lp(top = 4))
            tr.setOnClickListener {
                val slots = (0 until 48).map { it * 30 }
                val utc = java.util.TimeZone.getTimeZone("UTC")
                Sheet.choose(a, a.s("${which}_time"), slots.map { a.fmtClock(it * 60000L, utc) }, slots.indexOf(Store.adhkarMin(a, which)), 360) { w ->
                    Store.setAdhkarMin(a, which, slots[w]); Reminders.scheduleAll(a); label()
                }
            }
            rl.addView(tr, LinearLayout.LayoutParams(0, -2, 1f))
            rl.addView(pb)
            group.addView(rl)
        }
        pageHeader(parent, a.s("hdr_textsize"))
        parent.addView(a.text(a.s("size_azkar"), 16f, R.color.text, 1), a.lp(bottom = 6))
        sizeChips(parent, Store.azkarSizeChoice(a)) { w -> Store.setAzkarSizeChoice(a, w) }
    }

    /** إعدادات القرآن: the wird alert, then the Quran text size over a live preview of آية الأحزاب ٥٦. */
    private fun quranPage(parent: LinearLayout) {
        // the size comes first, so the preview and the box under it are on screen without scrolling
        pageHeader(parent, a.s("hdr_textsize"))
        // the preview: آية الأحزاب ٥٦ drawn the way the reader draws a verse, at the chosen size
        val verse = TextView(a).apply {
            typeface = Fonts.quran(a)
            setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, Store.quranSp(a))
            setTextColor(a.col(R.color.text))
            layoutDirection = View.LAYOUT_DIRECTION_RTL
            includeFontPadding = false
            setLineSpacing(0f, 1.3f)
            maxLines = 3
            ellipsize = android.text.TextUtils.TruncateAt.END
            text = previewVerse()
        }
        val verseCard = LinearLayout(a).apply {
            orientation = LinearLayout.VERTICAL
            background = a.rounded(a.col(R.color.surface), 20)
            setPadding(a.dp(16), a.dp(12), a.dp(16), a.dp(12))
        }
        verseCard.addView(verse)
        parent.addView(verseCard, a.lp(bottom = 10))
        // the box under the verse: the three sizes, so the preview shows what each one looks like
        val sizeBox = LinearLayout(a).apply {
            orientation = LinearLayout.VERTICAL
            background = a.rounded(a.col(R.color.surface_soft), 20)
            setPadding(a.dp(14), a.dp(14), a.dp(14), a.dp(6))
        }
        sizeBox.addView(a.text(a.s("size_quran"), 16f, R.color.text, 1), a.lp(bottom = 6))
        parent.addView(sizeBox, a.lp(bottom = 12))
        sizeChips(sizeBox, Store.quranSizeChoice(a)) { w ->
            Store.setQuranSizeChoice(a, w)
            // rebuild this page so the preview above changes size
            a.openTool("set_quran")
        }

        pageHeader(parent, a.s("hdr_tajweed"))
        switchRow(parent, a.s("tajweed"), a.s("tajweed_note"), { Store.tajweed(a) }, { v -> Store.setTajweed(a, v) }, "cs_tgl_tajweed")

        pageHeader(parent, a.s("hdr_alerts"))
        toggleRow(parent, a.s("rem_quran"), { Store.remindUi(a, "quran") }, { v -> Store.setRemindUi(a, "quran", v) }, "cs_tgl_quran")
        soundChips(parent, "quran")
        val tv = a.text("", 13f, R.color.text_dim)
        fun label() { tv.text = a.fmtClock(Store.quranMin(a) * 60000L, java.util.TimeZone.getTimeZone("UTC")) }
        label()
        val tr = LinearLayout(a).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(a.dp(18), a.dp(14), a.dp(18), a.dp(14))
            pressable(); contentDescription = "time_quran"
        }
        tr.addView(a.text(a.s("wird_time"), 16f, R.color.text, 1))
        tr.addView(tv, a.lp(top = 4))
        tr.setOnClickListener {
            val slots = (0 until 48).map { it * 30 }
            val utc = java.util.TimeZone.getTimeZone("UTC")
            val labels = slots.map { a.fmtClock(it * 60000L, utc) }
            val cur = slots.indexOfFirst { it == Store.quranMin(a) }
            Sheet.choose(a, a.s("wird_time"), labels, cur, 360) { w ->
                Store.setQuranMin(a, slots[w]); Reminders.scheduleAll(a); label()
            }
        }
        addRow(groupCard(parent), tr)
    }

    /**
     * آية الأحزاب ٥٦ from the app's own Quran data, with the same ayah marker the reader draws.
     * Only the opening words are drawn (two lines at most), so the size box below stays on screen
     * at every size without scrolling.
     */
    private fun previewVerse(): CharSequence {
        val full = try { Quran.ayahs(a, 33).getOrNull(55) } catch (e: Throwable) { null }
            ?: return ""
        val text = run {
            val words = full.trim().split(' ')
            val sb = StringBuilder()
            for (w in words) {
                if (sb.isNotEmpty() && sb.length + 1 + w.length > 60) break
                if (sb.isNotEmpty()) sb.append(' ')
                sb.append(w)
            }
            sb.toString()
        }
        // no ayah number: the preview is a fragment, so a number at its end would read as the verse's end
        return text
    }

    /** إعدادات الصلاة: the prayer alert controls that used to live in the prayer sheet, as a full page. */
    private fun prayerPage(parent: LinearLayout) {
        val pp = globalPP()
        masterCard(parent, pp) { }
        parent.addView(a.text(a.s("pp_apply"), 14f, R.color.text_dim, 1), a.lp(top = 4, bottom = 6))
        val content = FrameLayout(a)
        fun fill() {
            content.removeAllViews()
            val inner = LinearLayout(a).apply { orientation = LinearLayout.VERTICAL }
            if (Store.prayerSheetMode(a) == 0) {
                prayerControls(inner, pp, withMaster = false) { }
            } else {
                val pg = groupCard(inner)
                for (p in Reminders.prayers) {
                    val r = LinearLayout(a).apply {
                        orientation = LinearLayout.HORIZONTAL; gravity = android.view.Gravity.CENTER_VERTICAL
                        setPadding(a.dp(18), a.dp(14), a.dp(18), a.dp(14)); pressable()
                        contentDescription = "pp_$p"
                        setOnClickListener { prayerOneSheet(p) }
                    }
                    r.addView(a.text(a.s(p), 16f, R.color.text, 1), LinearLayout.LayoutParams(0, -2, 1f))
                    r.addView(a.text("\u2039", 20f, R.color.text_dim))
                    addRow(pg, r)
                }
            }
            content.addView(inner)
        }
        chips(parent, listOf(a.s("pp_all"), a.s("pp_custom")), Store.prayerSheetMode(a)) { w ->
            Store.setPrayerSheetMode(a, w); fill()
        }
        fill()
        parent.addView(content, a.lp())
    }

    /** إعدادات الصيام: the fasting alert and the days it covers. */
    private fun fastPage(parent: LinearLayout) {
        pageHeader(parent, a.s("hdr_alerts"))
        toggleRow(parent, a.s("rem_fast"), { Store.remindUi(a, "fast") }, { v -> Store.setRemindUi(a, "fast", v) }, "cs_tgl_fast")
        soundChips(parent, "fast")
        pageHeader(parent, a.s("hdr_days"))
        val fg = groupCard(parent)
        for (which in listOf("monthu", "white", "ramadan")) {
            fun catOn() = when (which) { "monthu" -> Store.fastMonThu(a); "white" -> Store.fastWhite(a); else -> Store.fastRamadan(a) }
            fun catSet(v: Boolean) = when (which) { "monthu" -> Store.setFastMonThu(a, v); "white" -> Store.setFastWhite(a, v); else -> Store.setFastRamadan(a, v) }
            val pb = FrameLayout(a)
            fun refresh() {
                pb.removeAllViews()
                val p = a.settingsPill(catOn())
                p.pressable(); p.contentDescription = "tgl_fast_$which"
                p.setOnClickListener { catSet(!catOn()); Reminders.scheduleAll(a); refresh() }
                pb.addView(p)
            }
            refresh()
            val rl = LinearLayout(a).apply {
                orientation = LinearLayout.HORIZONTAL; gravity = android.view.Gravity.CENTER_VERTICAL
                setPadding(a.dp(18), a.dp(14), a.dp(18), a.dp(14))
            }
            rl.addView(a.text(a.s(when (which) { "monthu" -> "fs_mon_thu"; "white" -> "fs_white"; else -> "fs_ramadan_m" }), 16f, R.color.text, 1), LinearLayout.LayoutParams(0, -2, 1f))
            rl.addView(pb)
            addRow(fg, rl)
        }
    }

    /** A row of equal selectable chips. */
    /** A rounded card that groups rows; rows are separated by thin dividers (see [addRow]). */
    private fun groupCard(parent: LinearLayout, top: Int = 0): LinearLayout {
        val g = LinearLayout(a).apply { orientation = LinearLayout.VERTICAL; background = a.rounded(a.col(R.color.surface_soft), 20) }
        parent.addView(g, a.lp(top = top, bottom = 12))
        return g
    }
    private fun addRow(g: LinearLayout, row: View) {
        if (g.childCount > 0) g.addView(View(a).apply { setBackgroundColor(a.col(R.color.track)) }, LinearLayout.LayoutParams(-1, a.dp(1)).apply { marginStart = a.dp(18); marginEnd = a.dp(18) })
        g.addView(row)
    }

    private fun chips(box: LinearLayout, labels: List<String>, cur: Int, segmented: Boolean = true, pick: (Int) -> Unit) {
        val row = LinearLayout(a).apply { orientation = LinearLayout.HORIZONTAL; if (segmented) { background = a.rounded(a.col(R.color.surface_soft), 24); setPadding(a.dp(4), a.dp(4), a.dp(4), a.dp(4)) } }
        val views = ArrayList<TextView>()
        fun paint(sel: Int) = views.forEachIndexed { i, t ->
            t.background = a.rounded(a.col(if (i == sel) R.color.accent else if (segmented) R.color.surface_soft else R.color.surface_soft), 22)
            t.setTextColor(a.col(if (i == sel) R.color.on_accent else R.color.text))
        }
        for ((i, l) in labels.withIndex()) {
            val t = a.text(l, 15f, R.color.text, 2).apply { gravity = android.view.Gravity.CENTER; setPadding(a.dp(8), a.dp(12), a.dp(8), a.dp(12)); pressable() }
            t.setOnClickListener { paint(i); pick(i) }
            views.add(t)
            row.addView(t, LinearLayout.LayoutParams(0, -2, 1f).apply { if (i > 0 && !segmented) marginStart = a.dp(8) })
        }
        paint(cur)
        // same vertical rhythm as the cards above and below: without a bottom gap the chips touch the next card
        box.addView(row, a.lp(bottom = 12))
    }

    private var preview: android.media.MediaPlayer? = null
    private fun stopPreview() { try { preview?.stop() } catch (e: Throwable) {}; try { preview?.release() } catch (e: Throwable) {}; preview = null }

    /** The muezzin chooser: tap a row to choose, tap its play button to preview the excerpt.
     *  [cur]/[setM] read and write the backing choice (the global setting or one prayer's override). */
    private fun muezzinSheet(cur: () -> Int, setM: (Int) -> Unit, done: () -> Unit) {
        Sheet.open(a, a.s("muezzin_pick")) { box, close ->
            var playing = -1
            val rows = ArrayList<Pair<LinearLayout, ImageView>>()
            fun paint() = rows.forEachIndexed { i, r ->
                r.first.background = a.rounded(a.col(if (cur() == i + 1) R.color.nav_sel else R.color.surface_soft), 20)
                r.second.setImageResource(if (playing == i) R.drawable.ic_pause else R.drawable.ic_play)
            }
            val sv = ScrollView(a).apply { isVerticalScrollBarEnabled = false }
            val list = LinearLayout(a).apply { orientation = LinearLayout.VERTICAL }
            for ((i, name) in Reminders.muezzinNames(a).withIndex()) {
                val r = LinearLayout(a).apply { orientation = LinearLayout.HORIZONTAL; gravity = android.view.Gravity.CENTER_VERTICAL; setPadding(a.dp(18), a.dp(10), a.dp(10), a.dp(10)); pressable() }
                r.addView(a.text(name, 17f, R.color.text, 1), LinearLayout.LayoutParams(0, -2, 1f))
                val play = a.icon(R.drawable.ic_play, R.color.title_text, 24).apply { setPadding(a.dp(10), a.dp(10), a.dp(10), a.dp(10)); contentDescription = "adhan_play" }
                r.addView(play, LinearLayout.LayoutParams(a.dp(44), a.dp(44)))
                rows.add(r to play)
                r.setOnClickListener { setM(i + 1); stopPreview(); playing = -1; paint(); done() }
                play.setOnClickListener {
                    val was = playing
                    stopPreview(); playing = -1
                    if (was != i) try {
                        val afd = a.resources.openRawResourceFd(Reminders.adhanFullRes(a, i + 1))
                        val mp = android.media.MediaPlayer()
                        mp.setAudioAttributes(
                            android.media.AudioAttributes.Builder()
                                .setUsage(android.media.AudioAttributes.USAGE_ALARM)
                                .setContentType(android.media.AudioAttributes.CONTENT_TYPE_MUSIC)
                                .build()
                        )
                        mp.setDataSource(afd.fileDescriptor, afd.startOffset, afd.declaredLength); afd.close()
                        mp.setOnCompletionListener { playing = -1; stopPreview(); paint() }
                        mp.prepare(); mp.start(); preview = mp; playing = i
                    } catch (e: Throwable) { ErrorLog.write(a, "preview", e) }
                    paint()
                }
                list.addView(r, a.lp(bottom = 6))
            }
            paint()
            sv.addView(list)
            box.addView(sv, LinearLayout.LayoutParams(-1, a.dp(420)))
        }.setOnDismissListener { stopPreview() }
    }

    /** Backing settings for a prayer sheet: the global prayer reminder settings, or one prayer's
     *  overrides (which display the effective values and write explicit overrides when touched). */
    private interface PP {
        fun on(): Boolean; fun setOn(v: Boolean)
        fun type(): Int; fun setType(v: Int)
        fun muezzin(): Int; fun setMuezzin(v: Int)
        fun apprOn(): Boolean; fun setApprOn(v: Boolean)
        fun apprMin(): Int; fun setApprMin(v: Int)
        fun iqOn(): Boolean; fun setIqOn(v: Boolean)
        fun iqMin(): Int; fun setIqMin(v: Int)
    }

    private fun globalPP() = object : PP {
        override fun on() = Store.remindUi(a, "prayer")
        override fun setOn(v: Boolean) = Store.setRemindUi(a, "prayer", v)
        override fun type() = Store.remType(a, "prayer")
        override fun setType(v: Int) = Store.setRemType(a, "prayer", v)
        override fun muezzin() = Store.muezzin(a)
        override fun setMuezzin(v: Int) = Store.setMuezzin(a, v)
        override fun apprOn() = Store.approachOn(a)
        override fun setApprOn(v: Boolean) = Store.setApproachOn(a, v)
        override fun apprMin() = Store.approachMin(a)
        override fun setApprMin(v: Int) = Store.setApproachMin(a, v)
        override fun iqOn() = Store.iqamaOn(a)
        override fun setIqOn(v: Boolean) = Store.setIqamaOn(a, v)
        override fun iqMin() = Store.iqamaMin(a)
        override fun setIqMin(v: Int) = Store.setIqamaMin(a, v)
    }

    /** One prayer's overrides; each read falls back to the global value until that control is touched. */
    private fun perPP(p: String) = object : PP {
        override fun on() = Reminders.effOn(a, p)
        override fun setOn(v: Boolean) = Store.setRemOnP(a, p, if (v) 1 else 0)
        override fun type() = Reminders.effType(a, p)
        override fun setType(v: Int) = Store.setRemTypeP(a, p, v)
        override fun muezzin() = Reminders.effMuezzin(a, p)
        override fun setMuezzin(v: Int) = Store.setMuezzinP(a, p, v)
        override fun apprOn() = Reminders.effApprOn(a, p)
        override fun setApprOn(v: Boolean) = Store.setApproachOnP(a, p, if (v) 1 else 0)
        override fun apprMin() = Reminders.effApprMin(a, p)
        override fun setApprMin(v: Int) = Store.setApproachMinP(a, p, v)
        override fun iqOn() = Reminders.effIqamaOn(a, p)
        override fun setIqOn(v: Boolean) = Store.setIqamaOnP(a, p, if (v) 1 else 0)
        override fun iqMin() = Reminders.effIqamaMin(a, p)
        override fun setIqMin(v: Int) = Store.setIqamaMinP(a, p, v)
    }

    /** The on/off card at the top of a prayer sheet. */
    private fun masterCard(sheetBox: LinearLayout, pp: PP, onToggle: () -> Unit) {
        val state = a.text("", 16f, R.color.text, 1)
        val pillBox = FrameLayout(a)
        fun refreshPill() {
            val on = pp.on()
            state.text = a.s(if (on) "on" else "off")
            pillBox.removeAllViews()
            val p = a.settingsPill(on)
            p.pressable()
            p.contentDescription = "tgl_master_prayer"
            p.setOnClickListener {
                pp.setOn(!pp.on())
                if (pp.on()) Reminders.ensurePerms(a)
                Reminders.scheduleAll(a)
                refreshPill()
                onToggle()
            }
            pillBox.addView(p)
        }
        refreshPill()
        val rowL = LinearLayout(a).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = android.view.Gravity.CENTER_VERTICAL
            background = a.rounded(a.col(R.color.surface_soft), 20)
            setPadding(a.dp(18), a.dp(14), a.dp(18), a.dp(14))
        }
        rowL.addView(state, LinearLayout.LayoutParams(0, -2, 1f))
        rowL.addView(pillBox)
        sheetBox.addView(rowL, a.lp(bottom = 12))
    }


    /** Tallest sheet body that stays on screen: display height minus the sheet's handle, title and padding. */
    private fun sheetBodyMax() =
        (a.resources.displayMetrics.heightPixels / a.resources.displayMetrics.density).toInt() - 130

    /** One prayer's sheet (تنبيه الفجر …): the same controls as the all-prayers sheet, backed by
     *  that prayer's overrides. */
    private fun prayerOneSheet(p: String) {
        Sheet.open(a, a.s("rem_one", a.s(p))) { box, _ ->
            val body = LinearLayout(a).apply { orientation = LinearLayout.VERTICAL }
            prayerControls(body, perPP(p), withMaster = true) { }
            box.addView(Sheet.scroll(a, body, sheetBodyMax()))
        }
    }

    /** The prayer reminder controls: sound type, muezzin and the two extra voice
     *  reminders (plus the master switch when [withMaster]). Shared by the all-prayers sheet
     *  (global settings) and each per-prayer sheet, per the approved mockups. */
    private fun prayerControls(sheetBox: LinearLayout, pp: PP, withMaster: Boolean, onMaster: () -> Unit) {
        if (withMaster) masterCard(sheetBox, pp, onMaster)
        sheetBox.addView(a.text(a.s("rem_type"), 14f, R.color.text_dim, 1), a.lp(top = 4, bottom = 6))
        var mrRef: LinearLayout? = null
        chips(sheetBox, listOf("rt_silent", "rt_voice", "rt_adhan").map { a.s(it) }, pp.type()) { w -> pp.setType(w); Reminders.scheduleAll(a); mrRef?.visibility = if (w == 2) android.view.View.VISIBLE else android.view.View.GONE }
        val mz = a.text("", 13f, R.color.text_dim)
        fun mzLabel() { mz.text = Reminders.muezzinNames(a)[pp.muezzin() - 1] }
        mzLabel()
        val mr = LinearLayout(a).apply {
            orientation = LinearLayout.VERTICAL
            background = a.rounded(a.col(R.color.surface_soft), 20)
            setPadding(a.dp(18), a.dp(14), a.dp(18), a.dp(14)); pressable()
            setOnClickListener { muezzinSheet({ pp.muezzin() }, { pp.setMuezzin(it) }) { mzLabel() } }
        }
        mr.addView(a.text(a.s("muezzin"), 16f, R.color.text, 1)); mr.addView(mz, a.lp(top = 4))
        mrRef = mr
        mr.visibility = if (pp.type() == 2) android.view.View.VISIBLE else android.view.View.GONE
        sheetBox.addView(mr, a.lp(bottom = 12))
        // extra voice reminders: "prayer approaching" and "iqama" (approved mockups)
        sheetBox.addView(a.text(a.s("extra_voice"), 14f, R.color.text_dim, 1), a.lp(top = 4, bottom = 6))
        val extraGroup = groupCard(sheetBox)
        fun extraCard(kind: String) {
            val title = a.s(if (kind == "approach") "appr_t" else "iqama_t")
            val card = LinearLayout(a).apply {
                orientation = LinearLayout.HORIZONTAL; gravity = android.view.Gravity.CENTER_VERTICAL
                setPadding(a.dp(18), a.dp(14), a.dp(18), a.dp(14))
            }
            val txt = LinearLayout(a).apply { orientation = LinearLayout.VERTICAL }
            txt.addView(a.text(title, 16f, R.color.text, 1))
            txt.addView(a.text(a.s(if (kind == "approach") "appr_sub" else "iqama_sub"), 13f, R.color.text_dim), a.lp(top = 4))
            card.addView(txt, LinearLayout.LayoutParams(0, -2, 1f))
            val chip = a.text("", 15f, R.color.on_cta, 2).apply {
                background = a.rounded(a.col(R.color.cta_bg), 22)
                gravity = android.view.Gravity.CENTER
                setPadding(a.dp(12), a.dp(6), a.dp(12), a.dp(6)); pressable()
            }
            fun minLabel() {
                val m = if (kind == "approach") pp.apprMin() else pp.iqMin()
                chip.text = a.s("chip_min", a.dg(m))
            }
            minLabel()
            chip.setOnClickListener {
                val slots = (1..6).map { it * 5 }
                val cur = slots.indexOf(if (kind == "approach") pp.apprMin() else pp.iqMin())
                Sheet.choose(a, title, slots.map { a.s("chip_min", a.dg(it)) }, cur, 360) { w ->
                    if (kind == "approach") pp.setApprMin(slots[w]) else pp.setIqMin(slots[w])
                    Reminders.scheduleAll(a); minLabel()
                }
            }
            card.addView(chip)
            val tglBox = FrameLayout(a)
            fun paintPill() {
                tglBox.removeAllViews()
                val on = if (kind == "approach") pp.apprOn() else pp.iqOn()
                val p = a.settingsPill(on); p.pressable()
                p.contentDescription = "tgl_$kind"
                p.setOnClickListener {
                    val now = if (kind == "approach") pp.apprOn() else pp.iqOn()
                    if (kind == "approach") pp.setApprOn(!now) else pp.setIqOn(!now)
                    if (!now) Reminders.ensurePerms(a)
                    Reminders.scheduleAll(a); paintPill()
                }
                tglBox.addView(p)
            }
            paintPill()
            card.addView(tglBox, LinearLayout.LayoutParams(-2, -2).apply { marginStart = a.dp(10) })
            addRow(extraGroup, card)
        }
        extraCard("approach")
        extraCard("iqama")
    }


    private fun version(): String = try { a.packageManager.getPackageInfo(a.packageName, 0).versionName ?: "?" } catch (e: Exception) { "?" }

    private fun open(url: String) {
        try { a.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) } catch (e: Exception) {
            ErrorLog.write(a, "open $url", e)
            Toast.makeText(a, a.s("no_app"), Toast.LENGTH_SHORT).show()
        }
    }

    /** The system share sheet: Islamify is the one app whose share text is Arabic and English together. */
    private fun shareApp() {
        try {
            val send = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_TEXT, SHARE_TEXT)
            }
            a.startActivity(Intent.createChooser(send, a.s("share_app")))
        } catch (e: Exception) { }
    }

    /** The app's own privacy policy, in the app. */
    private fun privacySheet() {
        Sheet.open(a, a.s("privacy")) { box, close ->
            val body = LinearLayout(a).apply { orientation = LinearLayout.VERTICAL }
            for (k in listOf("privacy_1", "privacy_2", "privacy_3", "privacy_4", "privacy_5")) {
                body.addView(a.text(a.s(k), 14f, R.color.text), a.lp(bottom = 12))
            }
            box.addView(Sheet.scroll(a, body, 420), a.lp(bottom = 16))
            box.addView(Sheet.button(a, a.s("close"), true) { close() })
        }
    }

    private fun showLog() {
        val log = ErrorLog.read(a)
        Sheet.open(a, a.s("error_log")) { box, close ->
            val tv = a.text(if (log.isEmpty()) a.s("no_errors") else log, 12f, R.color.text).apply { setTextIsSelectable(true) }
            box.addView(Sheet.scroll(a, tv, 360), a.lp(bottom = 16))
            box.addView(Sheet.button(a, a.s("copy"), true) {
                val cm = a.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
                cm.setPrimaryClip(android.content.ClipData.newPlainText("Islamify error log", log))
                Toast.makeText(a, a.s("copied"), Toast.LENGTH_SHORT).show()
            }, a.lp(bottom = 8))
            box.addView(Sheet.button(a, a.s("clear"), false) { ErrorLog.clear(a); close() })
        }
    }

    private val RELEASES_PAGE = "https://ctmhod.github.io/Islamify/"

    private val SHARE_TEXT = "إسلاميفاي: رفيقك اليومي للصلاة والقرآن والأذكار.\n" +
            "Islamify: your daily companion for prayer, Quran and adhkar.\n" + RELEASES_PAGE

    /** Fallback for any failed update step: say what went wrong and offer the download page. */
    private fun updateFailed(msgKey: String, page: String = RELEASES_PAGE) =
        Sheet.message(a, a.s("check_updates"), a.s(msgKey), listOf(a.s("open_page") to { open(page) }, a.s("close") to {}))

    private fun checkUpdates() {
        Toast.makeText(a, a.s("checking"), Toast.LENGTH_SHORT).show()
        Thread {
            try {
                var tag = ""; var page = ""; var apk: String? = null
                // no universal build anymore: pick the APK for this phone's own processor, arm64 as fallback
                val abi = android.os.Build.SUPPORTED_ABIS.firstOrNull() ?: "arm64-v8a"
                try {
                    val c = URL("https://api.github.com/repos/ctmhod/Islamify/releases/latest").openConnection() as HttpURLConnection
                    c.connectTimeout = 8000; c.readTimeout = 8000
                    c.setRequestProperty("Accept", "application/vnd.github+json")
                    if (c.responseCode == 404) { a.runOnUiThread { upToDate() }; return@Thread }
                    if (c.responseCode != 200) throw java.io.IOException("api ${c.responseCode}")
                    val j = JSONObject(c.inputStream.bufferedReader().use { it.readText() })
                    tag = j.getString("tag_name").trimStart('v', 'V')
                    page = RELEASES_PAGE
                    val assets = j.getJSONArray("assets")
                    var arm64: String? = null; var universal: String? = null
                    for (i in 0 until assets.length()) {
                        val x = assets.getJSONObject(i)
                        val n = x.getString("name")
                        if (!n.endsWith(".apk")) continue
                        // current releases ship ONE APK under one fixed name: Islamify.apk (works on any device);
                        // the versioned name of older releases is still accepted
                        if (n == "Islamify.apk") apk = x.getString("browser_download_url")
                        else if (n == "Islamify-$tag.apk" && apk == null) apk = x.getString("browser_download_url")
                        else if (n.contains(abi) && apk == null) apk = x.getString("browser_download_url")
                        else if (n.contains("arm64-v8a")) arm64 = x.getString("browser_download_url")
                        else if (n.contains("universal")) universal = x.getString("browser_download_url")
                    }
                    if (apk == null) apk = arm64 ?: universal
                } catch (e: java.io.IOException) {
                    // GitHub's API has a low anonymous rate limit. Fall back to the release page redirect.
                    val c = URL("https://github.com/ctmhod/Islamify/releases/latest").openConnection() as HttpURLConnection
                    c.instanceFollowRedirects = false; c.connectTimeout = 8000; c.readTimeout = 8000
                    val loc = c.getHeaderField("Location") ?: throw e
                    val t = loc.substringAfterLast("/tag/", "")
                    if (t.isEmpty()) throw e
                    tag = t.trimStart('v', 'V'); page = RELEASES_PAGE
                    apk = "https://github.com/ctmhod/Islamify/releases/download/$t/Islamify.apk"
                }
                a.runOnUiThread {
                    if (newer(tag, version())) {
                        val btns = ArrayList<Pair<String, () -> Unit>>()
                        if (apk != null) btns.add(a.s("download") to { download(apk, tag, page) })
                        // the download page is only a fallback: shown here only when no direct APK link exists
                        if (apk == null) btns.add(a.s("open_page") to { open(page) })
                        btns.add(a.s("close") to {})
                        Sheet.message(a, a.s("check_updates"), a.s("new_version"), btns)
                    } else upToDate()
                }
            } catch (e: Throwable) {
                ErrorLog.write(a, "update check", e)
                a.runOnUiThread { updateFailed("cant_check") }
            }
        }.start()
    }

    private fun download(url: String, tag: String, page: String = RELEASES_PAGE) {
        if (Updater.busy) { Toast.makeText(a, a.s("downloading", "").removeSuffix("%"), Toast.LENGTH_SHORT).show(); return }
        val dir0 = File(a.cacheDir, "update"); dir0.mkdirs()
        val ready = File(dir0, "Islamify-$tag.apk")
        dir0.listFiles()?.forEach { if (it.name != ready.name) it.delete() }
        if (ready.exists() && ready.length() > 100_000) { install(ready, page); return }
        ready.delete()
        Updater.busy = true
        val bar = ProgressBar(a, null, android.R.attr.progressBarStyleHorizontal).apply {
            max = 100
            progressTintList = android.content.res.ColorStateList.valueOf(a.col(R.color.cta_bg))
            progressBackgroundTintList = android.content.res.ColorStateList.valueOf(a.col(R.color.track))
        }
        val cancelled = java.util.concurrent.atomic.AtomicBoolean(false)
        val pctText = a.text(a.s("downloading", a.dg("0")), 16f, R.color.text_dim)
        val dialog = Sheet.open(a, a.s("check_updates"), false) { box, close ->
            box.addView(pctText, a.lp(bottom = 10))
            box.addView(bar, a.lp(top = 6, bottom = 14))
            box.addView(Sheet.button(a, a.s("cancel"), true) { cancelled.set(true); close() })
        }
        Thread {
            try {
                val dir = File(a.cacheDir, "update"); dir.mkdirs()
                val out = File(dir, "Islamify-$tag.apk.part")
                var conn = URL(url).openConnection() as HttpURLConnection
                conn.connectTimeout = 15000; conn.readTimeout = 15000
                var hops = 0
                while (conn.responseCode in 300..399 && hops++ < 5) {
                    val loc = conn.getHeaderField("Location")
                    conn = URL(loc).openConnection() as HttpURLConnection
                    conn.connectTimeout = 15000; conn.readTimeout = 15000
                }
                val total = conn.contentLength.toLong()
                conn.inputStream.use { input ->
                    out.outputStream().use { o ->
                        val buf = ByteArray(32 * 1024); var done = 0L; var n: Int; var last = -1
                        while (input.read(buf).also { n = it } > 0) {
                            if (cancelled.get()) throw java.io.IOException("cancelled")
                            o.write(buf, 0, n); done += n
                            if (total > 0) {
                                val pct = (done * 100 / total).toInt()
                                if (pct != last) { last = pct; a.runOnUiThread { bar.progress = pct; pctText.text = a.s("downloading", a.dg(pct.toString())) } }
                            }
                        }
                    }
                }
                // a short or interrupted file would give "package appears to be invalid": refuse it
                if (conn.responseCode != 200 || (total > 0 && out.length() != total) || out.length() < 100_000) throw java.io.IOException("incomplete download ${out.length()}/$total")
                val fin = File(dir, "Islamify-$tag.apk"); out.renameTo(fin)
                Updater.busy = false
                a.runOnUiThread { dialog.dismiss(); install(fin, page) }
            } catch (e: Throwable) {
                ErrorLog.write(a, "update download", e)
                Updater.busy = false
                File(a.cacheDir, "update").listFiles()?.forEach { if (it.name.endsWith(".part")) it.delete() }
                a.runOnUiThread { dialog.dismiss(); if (!cancelled.get()) updateFailed("dl_failed", page) }
            }
        }.start()
    }

    private fun install(f: File, page: String = RELEASES_PAGE) {
        Updater.onFail = { why -> a.runOnUiThread { Sheet.message(a, a.s("check_updates"), a.s("install_fail") + "\n\n" + why, listOf(a.s("open_page") to { open(page) }, a.s("close") to {})) } }
        try {
            if (!a.packageManager.canRequestPackageInstalls()) {
                Updater.pending = f
                Sheet.message(a, a.s("allow_installs"), a.s("allow_msg"), listOf(
                    a.s("open_settings") to { a.startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${a.packageName}"))) },
                    a.s("cancel") to {}))
                return
            }
            Updater.pending = null
            Updater.launch(a, f)
        } catch (e: Throwable) {
            ErrorLog.write(a, "install", e)
            updateFailed("install_fail", page)
        }
    }

    private fun isLite() = Store.isLite(a)

    private fun upToDate() = Sheet.message(a, a.s("check_updates"), a.s("latest"), listOf(a.s("close") to {}))

    private fun newer(x0: String, y0: String): Boolean {
        val x = x0.split('.').map { it.toIntOrNull() ?: 0 }
        val y = y0.split('.').map { it.toIntOrNull() ?: 0 }
        for (i in 0 until maxOf(x.size, y.size)) {
            val p = x.getOrElse(i) { 0 }; val q = y.getOrElse(i) { 0 }
            if (p != q) return p > q
        }
        return false
    }
}
