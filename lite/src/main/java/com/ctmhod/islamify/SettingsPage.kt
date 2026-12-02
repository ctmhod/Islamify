package com.ctmhod.islamify

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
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
                val tag = f.name.removePrefix("IslamifyLite-").removeSuffix(".part").removeSuffix(".apk")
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
    fun launch(a: BaseActivity, f: File) {
        if (launched) return
        launched = true
        android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({ launched = false }, 4000)
        val uri = FileProvider.getUriForFile(a, "${a.packageName}.fileprovider", f)
        a.startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(uri, "application/vnd.android.package-archive")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}

/** Lite settings: appearance, prayer-time settings, about. No reminders section -
 *  Lite is display-only and has nothing to remind about. */
class SettingsPage(private val a: MainActivity) {
    private val box = LinearLayout(a).apply { orientation = LinearLayout.VERTICAL; setPadding(a.dp(20), a.dp(52), a.dp(20), a.dp(120)) }

    fun view(): View {
        build()
        val sv = ScrollView(a).apply { clipToPadding = false; isVerticalScrollBarEnabled = false }
        sv.addView(box, FrameLayout.LayoutParams(-1, -2))
        a.blurOnScroll(sv)
        return sv
    }

    /** Only the full app hosts settings inside the tools scaffold; Lite keeps it as a tab.
     *  This stub just keeps the shared tools code compiling. */
    fun body(): View = view()

    private fun header(sv: String) = box.addView(a.text(sv, 13f, R.color.text_dim, 2).apply { setPadding(a.dp(6), a.dp(20), a.dp(6), a.dp(8)) })

    private fun row(title: String, value: String?, click: (() -> Unit)?) {
        val r = LinearLayout(a).apply {
            orientation = LinearLayout.VERTICAL
            background = a.rounded(a.col(R.color.surface), 20)
            setPadding(a.dp(18), a.dp(16), a.dp(18), a.dp(16))
            if (click != null) { pressable(); setOnClickListener { click() } }
        }
        r.addView(a.text(title, 16f, R.color.text, 1))
        if (value != null) r.addView(a.text(value, 13f, R.color.text_dim), a.lp(top = 4))
        box.addView(r, a.lp(bottom = 8))
    }

    private fun build() {
        box.removeAllViews()
        box.addView(a.text(a.s("settings"), 34f, R.color.title_text, 2))
        val langs = arrayOf(a.s("arabic"), a.s("english"))
        val themes = arrayOf(a.s("theme_auto"), a.s("theme_light"), a.s("theme_dark"))
        val sizes = arrayOf(a.s("small"), a.s("medium"), a.s("large"))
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
        row(a.s("text_size"), sizes[Store.sizeChoice(a)]) {
            Sheet.choose(a, a.s("text_size"), sizes.toList(), Store.sizeChoice(a)) { which ->
                Store.setSizeChoice(a, which); build()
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
        header(a.s("about"))
        row(a.s("check_updates"), a.s("you_have", a.dg(version()))) { checkUpdates() }
        row(a.s("source_code"), "github.com/ctmhod/Islamify") { open("https://github.com/ctmhod/Islamify") }
        row(a.s("report_issue"), "github.com/ctmhod/Islamify/issues") { open("https://github.com/ctmhod/Islamify/issues/new") }
        row(a.s("developer"), a.s("dev_sub")) { open("https://t.me/ctmhod") }
        val devOptions = try { android.provider.Settings.Global.getInt(a.contentResolver, android.provider.Settings.Global.DEVELOPMENT_SETTINGS_ENABLED, 0) == 1 } catch (e: Exception) { false }
        if (devOptions) row(a.s("error_log"), a.s("error_log_sub")) { showLog() }
    }

    private fun version(): String = try { a.packageManager.getPackageInfo(a.packageName, 0).versionName ?: "?" } catch (e: Exception) { "?" }

    private fun open(url: String) {
        try { a.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) } catch (e: Throwable) {}
    }

    private fun showLog() {
        val log = ErrorLog.read(a)
        Sheet.open(a, a.s("error_log")) { box, close ->
            val t = a.text(if (log.isBlank()) a.s("no_errors") else log, 13f, R.color.text)
            box.addView(Sheet.scroll(a, t, 320), a.lp(bottom = 10))
            box.addView(Sheet.button(a, a.s("copy"), false) {
                val cm = a.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
                cm.setPrimaryClip(android.content.ClipData.newPlainText("Islamify Lite error log", log))
                Toast.makeText(a, a.s("copied"), Toast.LENGTH_SHORT).show()
            }, a.lp(bottom = 8))
            box.addView(Sheet.button(a, a.s("clear"), false) { ErrorLog.clear(a); close() })
        }
    }

    private fun checkUpdates() {
        Toast.makeText(a, a.s("checking"), Toast.LENGTH_SHORT).show()
        Thread {
            try {
                var tag = ""; var page = ""; var apk: String? = null
                try {
                    val c = URL("https://api.github.com/repos/ctmhod/Islamify/releases/latest").openConnection() as HttpURLConnection
                    c.connectTimeout = 8000; c.readTimeout = 8000
                    c.setRequestProperty("Accept", "application/vnd.github+json")
                    if (c.responseCode == 404) { a.runOnUiThread { upToDate() }; return@Thread }
                    if (c.responseCode != 200) throw java.io.IOException("api ${c.responseCode}")
                    val j = JSONObject(c.inputStream.bufferedReader().use { it.readText() })
                    tag = j.getString("tag_name").trimStart('v', 'V')
                    page = j.getString("html_url")
                    val assets = j.getJSONArray("assets")
                    for (i in 0 until assets.length()) {
                        val x = assets.getJSONObject(i)
                        if (x.getString("name").let { it.endsWith(".apk") && it.contains("lite") }) apk = x.getString("browser_download_url")
                    }
                } catch (e: java.io.IOException) {
                    // GitHub's API has a low anonymous rate limit. Fall back to the release page redirect.
                    val c = URL("https://github.com/ctmhod/Islamify/releases/latest").openConnection() as HttpURLConnection
                    c.instanceFollowRedirects = false; c.connectTimeout = 8000; c.readTimeout = 8000
                    val loc = c.getHeaderField("Location") ?: throw e
                    val t = loc.substringAfterLast("/tag/", "")
                    if (t.isEmpty()) throw e
                    tag = t.trimStart('v', 'V'); page = loc
                    apk = "https://github.com/ctmhod/Islamify/releases/download/$t/Islamify-$tag-lite.apk"
                }
                a.runOnUiThread {
                    if (newer(tag, version())) {
                        Sheet.message(a, a.s("check_updates"), a.s("new_version"), listOf(
                            (if (apk != null) a.s("download") else a.s("open_page")) to { if (apk != null) download(apk, tag) else open(page) },
                            a.s("close") to {}))
                    } else upToDate()
                }
            } catch (e: Throwable) {
                ErrorLog.write(a, "update check", e)
                a.runOnUiThread { Toast.makeText(a, a.s("cant_check"), Toast.LENGTH_LONG).show() }
            }
        }.start()
    }

    private fun download(url: String, tag: String) {
        if (Updater.busy) { Toast.makeText(a, a.s("downloading", "").removeSuffix("%"), Toast.LENGTH_SHORT).show(); return }
        val dir0 = File(a.cacheDir, "update"); dir0.mkdirs()
        val ready = File(dir0, "IslamifyLite-$tag.apk")
        dir0.listFiles()?.forEach { if (it.name != ready.name) it.delete() }
        if (ready.exists() && ready.length() > 100_000) { install(ready); return }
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
                val out = File(dir, "IslamifyLite-$tag.apk.part")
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
                val fin = File(dir, "IslamifyLite-$tag.apk"); out.renameTo(fin)
                Updater.busy = false
                a.runOnUiThread { dialog.dismiss(); install(fin) }
            } catch (e: Throwable) {
                ErrorLog.write(a, "update download", e)
                Updater.busy = false
                File(a.cacheDir, "update").listFiles()?.forEach { if (it.name.endsWith(".part")) it.delete() }
                a.runOnUiThread { dialog.dismiss(); if (!cancelled.get()) Toast.makeText(a, a.s("dl_failed"), Toast.LENGTH_LONG).show() }
            }
        }.start()
    }

    private fun install(f: File) {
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
            Toast.makeText(a, a.s("install_fail"), Toast.LENGTH_LONG).show()
        }
    }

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
