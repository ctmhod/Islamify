package com.ctmhod.islamify

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.View
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import com.google.android.material.appbar.MaterialToolbar
import org.json.JSONObject
import java.io.File
import android.content.pm.PackageManager
import android.provider.Settings
import android.widget.ProgressBar
import androidx.core.content.FileProvider
import java.net.HttpURLConnection
import java.net.URL

class SettingsActivity : AppCompatActivity() {
    private lateinit var box: LinearLayout

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setBackgroundColor(col(R.color.bg)) }
        val tb = MaterialToolbar(this).apply {
            setBackgroundColor(col(R.color.bg)); setTitleTextColor(col(R.color.text)); title = "Settings"
        }
        root.addView(tb)
        setSupportActionBar(tb)
        supportActionBar?.setDisplayHomeAsUpEnabled(true)
        tb.navigationIcon?.setTint(col(R.color.text))
        val sv = ScrollView(this)
        box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(16), dp(4), dp(16), dp(24)) }
        sv.addView(box)
        root.addView(sv)
        setContentView(root)
        build()
    }

    override fun onSupportNavigateUp(): Boolean { finish(); return true }

    private fun header(s: String) = box.addView(text(s.uppercase(), 12f, R.color.accent, true).apply { setPadding(dp(6), dp(18), 0, dp(8)) })

    private fun row(title: String, value: String?, click: (() -> Unit)?) {
        val r = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = rounded(col(R.color.surface), 16)
            setPadding(dp(18), dp(14), dp(18), dp(14))
            if (click != null) { pressable(); setOnClickListener { click() } }
        }
        r.addView(text(title, 16f, R.color.text))
        if (value != null) r.addView(text(value, 13f, R.color.text_dim), lp(top = 2))
        box.addView(r, lp(bottom = 8))
    }

    private fun build() {
        box.removeAllViews()
        val themes = arrayOf("Auto (follow system)", "Light", "Dark")
        val sizes = arrayOf("Small", "Medium", "Large")
        header("Appearance")
        row("Theme", themes[Store.themeChoice(this)]) {
            AlertDialog.Builder(this).setTitle("Theme")
                .setSingleChoiceItems(themes, Store.themeChoice(this)) { d, which ->
                    Store.setThemeChoice(this, which)
                    d.dismiss()
                    AppCompatDelegate.setDefaultNightMode(Store.nightMode(this))
                    build()
                }.show()
        }
        row("Arabic text size", sizes[Store.sizeChoice(this)]) {
            AlertDialog.Builder(this).setTitle("Arabic text size")
                .setSingleChoiceItems(sizes, Store.sizeChoice(this)) { d, which ->
                    Store.setSizeChoice(this, which); d.dismiss(); build()
                }.show()
        }
        header("Product")
        row("Check for updates", "You have version ${version()}") { checkUpdates() }
        row("Error log", "View or clear recent errors") { showLog() }
        header("About")
        row("Source of the adhkar", "Hisn al-Muslim (Fortress of the Muslim), text from the open dataset rn0x/Adhkar-json", null)
        row("Source code", "github.com/ctmhod/Islamify") { open("https://github.com/ctmhod/Islamify") }
        row("Developer", "Telegram @ctmhod") { open("https://t.me/ctmhod") }
        row("Version", version(), null)
    }

    private fun version(): String = try { packageManager.getPackageInfo(packageName, 0).versionName } catch (e: Exception) { "?" }

    private fun open(url: String) {
        try { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) } catch (e: Exception) {
            ErrorLog.write(this, "open $url", e)
            Toast.makeText(this, "No app can open this link", Toast.LENGTH_SHORT).show()
        }
    }

    private fun showLog() {
        val log = ErrorLog.read(this)
        val tv = TextView(this).apply {
            text = if (log.isEmpty()) "No errors recorded." else log
            textSize = 11f
            setTextIsSelectable(true)
            setPadding(dp(20), dp(12), dp(20), dp(12))
        }
        val sv = ScrollView(this).apply { addView(tv) }
        AlertDialog.Builder(this).setTitle("Error log").setView(sv)
            .setPositiveButton("Close", null)
            .setNeutralButton("Clear") { _, _ -> ErrorLog.clear(this) }
            .show()
    }

    private fun checkUpdates() {
        Toast.makeText(this, "Checking...", Toast.LENGTH_SHORT).show()
        Thread {
            try {
                val c = URL("https://api.github.com/repos/ctmhod/Islamify/releases/latest").openConnection() as HttpURLConnection
                c.connectTimeout = 8000; c.readTimeout = 8000
                c.setRequestProperty("Accept", "application/vnd.github+json")
                if (c.responseCode == 404) { runOnUiThread { upToDate() }; return@Thread }
                val j = JSONObject(c.inputStream.bufferedReader().use { it.readText() })
                val tag = j.getString("tag_name").trimStart('v', 'V')
                val page = j.getString("html_url")
                var apk: String? = null
                val assets = j.getJSONArray("assets")
                for (i in 0 until assets.length()) {
                    val a = assets.getJSONObject(i)
                    if (a.getString("name").endsWith("-universal.apk")) apk = a.getString("browser_download_url")
                }
                runOnUiThread {
                    if (newer(tag, version())) {
                        val b = AlertDialog.Builder(this).setTitle("Update available")
                            .setMessage("Version $tag is out. You have ${version()}.")
                            .setNegativeButton("Later", null)
                        if (apk != null) b.setPositiveButton("Download and install") { _, _ -> download(apk, tag) }
                        else b.setPositiveButton("Open download page") { _, _ -> open(page) }
                        b.show()
                    } else upToDate()
                }
            } catch (e: Throwable) {
                ErrorLog.write(this, "update check", e)
                runOnUiThread { Toast.makeText(this, "Could not check. Are you online?", Toast.LENGTH_LONG).show() }
            }
        }.start()
    }

    private fun download(url: String, tag: String) {
        val bar = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply { max = 100; setPadding(dp(24), dp(16), dp(24), dp(8)) }
        val dialog = AlertDialog.Builder(this).setTitle("Downloading $tag").setView(bar).setCancelable(false).create()
        dialog.show()
        Thread {
            try {
                val dir = File(cacheDir, "update"); dir.mkdirs()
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
                                if (pct != last) { last = pct; runOnUiThread { bar.progress = pct } }
                            }
                        }
                    }
                }
                runOnUiThread { dialog.dismiss(); install(out) }
            } catch (e: Throwable) {
                ErrorLog.write(this, "update download", e)
                runOnUiThread { dialog.dismiss(); Toast.makeText(this, "Download failed. Check your connection and try again.", Toast.LENGTH_LONG).show() }
            }
        }.start()
    }

    private fun install(f: File) {
        try {
            if (!packageManager.canRequestPackageInstalls()) {
                AlertDialog.Builder(this).setTitle("Allow installs")
                    .setMessage("Android needs your permission to let Islamify install the update. Allow it on the next screen, then come back and tap Check for updates again.")
                    .setPositiveButton("Open settings") { _, _ ->
                        startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:$packageName")))
                    }
                    .setNegativeButton("Cancel", null).show()
                return
            }
            val uri = FileProvider.getUriForFile(this, "$packageName.fileprovider", f)
            startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(uri, "application/vnd.android.package-archive")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (e: Throwable) {
            ErrorLog.write(this, "install", e)
            Toast.makeText(this, "Could not start the install", Toast.LENGTH_LONG).show()
        }
    }

    private fun upToDate() = Toast.makeText(this, "You are on the latest version", Toast.LENGTH_LONG).show()

    private fun newer(a: String, b: String): Boolean {
        val x = a.split('.').map { it.toIntOrNull() ?: 0 }
        val y = b.split('.').map { it.toIntOrNull() ?: 0 }
        for (i in 0 until maxOf(x.size, y.size)) {
            val p = x.getOrElse(i) { 0 }; val q = y.getOrElse(i) { 0 }
            if (p != q) return p > q
        }
        return false
    }
}
