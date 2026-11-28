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
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.content.FileProvider
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

class SettingsPage(private val a: MainActivity) {
    private val box = LinearLayout(a).apply { orientation = LinearLayout.VERTICAL; setPadding(a.dp(20), a.dp(52), a.dp(20), a.dp(120)) }

    fun view(): View {
        build()
        val sv = ScrollView(a).apply { clipToPadding = false }
        sv.addView(box, FrameLayout.LayoutParams(-1, -2))
        return sv
    }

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
        box.addView(a.text(a.s("settings"), 34f, R.color.accent, 2))
        val langs = arrayOf(a.s("arabic"), a.s("english"))
        val themes = arrayOf(a.s("theme_auto"), a.s("theme_light"), a.s("theme_dark"))
        val sizes = arrayOf(a.s("small"), a.s("medium"), a.s("large"))
        val digits = arrayOf(a.s("digits_latin"), a.s("digits_hindi"))
        header(a.s("appearance"))
        val li = if (Store.lang(a) == "ar") 0 else 1
        row(a.s("language"), langs[li]) {
            AlertDialog.Builder(a).setTitle(a.s("language"))
                .setSingleChoiceItems(langs, li) { d, which ->
                    d.dismiss()
                    Store.setLang(a, if (which == 0) "ar" else "en")
                    a.recreate()
                }.show()
        }
        row(a.s("theme"), themes[Store.themeChoice(a)]) {
            AlertDialog.Builder(a).setTitle(a.s("theme"))
                .setSingleChoiceItems(themes, Store.themeChoice(a)) { d, which ->
                    Store.setThemeChoice(a, which)
                    d.dismiss()
                    AppCompatDelegate.setDefaultNightMode(Store.nightMode(a))
                    build()
                }.show()
        }
        row(a.s("digits"), digits[if (Store.hindi(a)) 1 else 0]) {
            AlertDialog.Builder(a).setTitle(a.s("digits"))
                .setSingleChoiceItems(digits, if (Store.hindi(a)) 1 else 0) { d, which ->
                    Store.setHindi(a, which == 1); d.dismiss(); a.recreate()
                }.show()
        }
        row(a.s("tashkeel"), a.s(if (Store.tashkeel(a)) "shown" else "hidden")) {
            Store.setTashkeel(a, !Store.tashkeel(a)); build()
        }
        row(a.s("text_size"), sizes[Store.sizeChoice(a)]) {
            AlertDialog.Builder(a).setTitle(a.s("text_size"))
                .setSingleChoiceItems(sizes, Store.sizeChoice(a)) { d, which ->
                    Store.setSizeChoice(a, which); d.dismiss(); build()
                }.show()
        }
        header(a.s("ob_loc_t"))
        row(a.s("location"), if (Store.hasCity(a)) Store.cityName(a) else a.s("not_set")) {
            AlertDialog.Builder(a).setTitle(a.s("location"))
                .setItems(arrayOf(a.s("use_location"), a.s("choose_city"))) { _, w ->
                    if (w == 1) CityPicker.show(a) { build() }
                    else CityPicker.detect(a) { build() }
                }.show()
        }
        header(a.s("reminders"))
        for (k in Reminders.kinds) {
            val on = Store.remind(a, k)
            row(a.s("rem_$k"), a.s(if (on) "on" else "off")) {
                Store.setRemind(a, k, !on); Reminders.scheduleAll(a); build()
            }
        }
        run {
            val m = Store.quranMin(a)
            val cal = java.util.Calendar.getInstance().apply { set(java.util.Calendar.HOUR_OF_DAY, m / 60); set(java.util.Calendar.MINUTE, m % 60) }
            row(a.s("quran_time"), a.dg(java.text.SimpleDateFormat("h:mm a", java.util.Locale(Store.lang(a))).format(cal.time))) {
                android.app.TimePickerDialog(a, { _, h, mi ->
                    Store.setQuranMin(a, h * 60 + mi); Reminders.scheduleAll(a); build()
                }, m / 60, m % 60, false).show()
            }
        }
        header(a.s("product"))
        row(a.s("check_updates"), a.s("you_have", a.dg(version()))) { checkUpdates() }
        row(a.s("error_log"), a.s("error_log_sub")) { showLog() }
        header(a.s("about"))
        row(a.s("source_code"), "github.com/ctmhod/Islamify") { open("https://github.com/ctmhod/Islamify") }
        row(a.s("developer"), a.s("dev_sub")) { open("https://t.me/ctmhod") }
    }

    private fun version(): String = try { a.packageManager.getPackageInfo(a.packageName, 0).versionName } catch (e: Exception) { "?" }

    private fun open(url: String) {
        try { a.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) } catch (e: Exception) {
            ErrorLog.write(a, "open $url", e)
            Toast.makeText(a, a.s("no_app"), Toast.LENGTH_SHORT).show()
        }
    }

    private fun showLog() {
        val log = ErrorLog.read(a)
        val tv = TextView(a).apply {
            text = if (log.isEmpty()) a.s("no_errors") else log
            textSize = 11f
            setTextIsSelectable(true)
            setPadding(a.dp(20), a.dp(12), a.dp(20), a.dp(12))
        }
        val sv = ScrollView(a).apply { addView(tv) }
        AlertDialog.Builder(a).setTitle(a.s("error_log")).setView(sv)
            .setPositiveButton(a.s("close"), null)
            .setNeutralButton(a.s("clear")) { _, _ -> ErrorLog.clear(a) }
            .show()
    }

    private fun checkUpdates() {
        Toast.makeText(a, a.s("checking"), Toast.LENGTH_SHORT).show()
        Thread {
            try {
                val c = URL("https://api.github.com/repos/ctmhod/Islamify/releases/latest").openConnection() as HttpURLConnection
                c.connectTimeout = 8000; c.readTimeout = 8000
                c.setRequestProperty("Accept", "application/vnd.github+json")
                if (c.responseCode == 404) { a.runOnUiThread { upToDate() }; return@Thread }
                val j = JSONObject(c.inputStream.bufferedReader().use { it.readText() })
                val tag = j.getString("tag_name").trimStart('v', 'V')
                val page = j.getString("html_url")
                var apk: String? = null
                val assets = j.getJSONArray("assets")
                for (i in 0 until assets.length()) {
                    val x = assets.getJSONObject(i)
                    if (x.getString("name").let { it.endsWith(".apk") && it.contains("universal") }) apk = x.getString("browser_download_url")
                }
                a.runOnUiThread {
                    if (newer(tag, version())) {
                        val b = AlertDialog.Builder(a).setTitle(a.s("update_available"))
                            .setMessage(a.s("update_msg", a.dg(tag), a.dg(version())))
                            .setNegativeButton(a.s("later"), null)
                        if (apk != null) b.setPositiveButton(a.s("download_install")) { _, _ -> download(apk, tag) }
                        else b.setPositiveButton(a.s("open_page")) { _, _ -> open(page) }
                        b.show()
                    } else upToDate()
                }
            } catch (e: Throwable) {
                ErrorLog.write(a, "update check", e)
                a.runOnUiThread { Toast.makeText(a, a.s("cant_check"), Toast.LENGTH_LONG).show() }
            }
        }.start()
    }

    private fun download(url: String, tag: String) {
        val bar = ProgressBar(a, null, android.R.attr.progressBarStyleHorizontal).apply { max = 100; setPadding(a.dp(24), a.dp(16), a.dp(24), a.dp(8)) }
        val dialog = AlertDialog.Builder(a).setTitle(a.s("downloading", a.dg(tag))).setView(bar).setCancelable(false).create()
        dialog.show()
        Thread {
            try {
                val dir = File(a.cacheDir, "update"); dir.mkdirs()
                val out = File(dir, "Islamify-update.apk")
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
                            o.write(buf, 0, n); done += n
                            if (total > 0) {
                                val pct = (done * 100 / total).toInt()
                                if (pct != last) { last = pct; a.runOnUiThread { bar.progress = pct } }
                            }
                        }
                    }
                }
                a.runOnUiThread { dialog.dismiss(); install(out) }
            } catch (e: Throwable) {
                ErrorLog.write(a, "update download", e)
                a.runOnUiThread { dialog.dismiss(); Toast.makeText(a, a.s("dl_failed"), Toast.LENGTH_LONG).show() }
            }
        }.start()
    }

    private fun install(f: File) {
        try {
            if (!a.packageManager.canRequestPackageInstalls()) {
                AlertDialog.Builder(a).setTitle(a.s("allow_installs"))
                    .setMessage(a.s("allow_msg"))
                    .setPositiveButton(a.s("open_settings")) { _, _ ->
                        a.startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${a.packageName}")))
                    }
                    .setNegativeButton(a.s("cancel"), null).show()
                return
            }
            val uri = FileProvider.getUriForFile(a, "${a.packageName}.fileprovider", f)
            a.startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(uri, "application/vnd.android.package-archive")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (e: Throwable) {
            ErrorLog.write(a, "install", e)
            Toast.makeText(a, a.s("install_fail"), Toast.LENGTH_LONG).show()
        }
    }

    private fun upToDate() = Toast.makeText(a, a.s("latest"), Toast.LENGTH_LONG).show()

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
