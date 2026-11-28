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
                runOnUiThread {
                    if (newer(tag, version())) {
                        AlertDialog.Builder(this).setTitle("Update available")
                            .setMessage("Version $tag is out. You have ${version()}.")
                            .setPositiveButton("Open download page") { _, _ -> open(page) }
                            .setNegativeButton("Later", null).show()
                    } else upToDate()
                }
            } catch (e: Throwable) {
                ErrorLog.write(this, "update check", e)
                runOnUiThread { Toast.makeText(this, "Could not check. Are you online?", Toast.LENGTH_LONG).show() }
            }
        }.start()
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
