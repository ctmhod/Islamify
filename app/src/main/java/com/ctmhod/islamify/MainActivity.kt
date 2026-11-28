package com.ctmhod.islamify

import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import android.content.Intent
import android.content.res.ColorStateList
import androidx.appcompat.app.AppCompatActivity
import java.util.Calendar

class MainActivity : AppCompatActivity() {
    private lateinit var scroll: ScrollView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        scroll = ScrollView(this).apply { isFillViewport = true; setBackgroundColor(col(R.color.bg)) }
        setContentView(scroll)
    }

    override fun onResume() {
        super.onResume()
        try {
            build()
        } catch (e: Throwable) {
            ErrorLog.write(this, "MainActivity.build", e)
        }
    }

    private fun isMorningNow(): Boolean {
        val h = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        return h in 3..14
    }

    private fun build() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(28), dp(20), dp(24))
        }
        root.addView(text("Islamify", 34f, R.color.text, true))
        root.addView(text("Morning and evening adhkar", 15f, R.color.text_dim), lp(top = 2, bottom = 24))

        val morning = isMorningNow()
        root.addView(sectionCard("morning", "Morning Adhkar", "أذكار الصباح", morning), lp(bottom = 14))
        root.addView(sectionCard("evening", "Evening Adhkar", "أذكار المساء", !morning), lp(bottom = 14))

        val spacer = View(this)
        root.addView(spacer, LinearLayout.LayoutParams(1, 0, 1f))

        val settings = text("Settings", 16f, R.color.accent, true).apply {
            gravity = Gravity.CENTER
            setPadding(dp(16), dp(14), dp(16), dp(14))
            pressable()
            setOnClickListener { startActivity(Intent(this@MainActivity, SettingsActivity::class.java)) }
        }
        root.addView(settings, lp(top = 8))

        scroll.removeAllViews()
        scroll.addView(root, android.widget.FrameLayout.LayoutParams(android.widget.FrameLayout.LayoutParams.MATCH_PARENT, android.widget.FrameLayout.LayoutParams.MATCH_PARENT))
    }

    private fun sectionCard(type: String, title: String, arabic: String, highlight: Boolean): View {
        val total = Store.load(this)[type]!!.size
        val done = Store.doneCount(this, type)
        val bgColor = if (highlight) col(R.color.accent) else col(R.color.surface)
        val fg = if (highlight) R.color.on_accent else R.color.text
        val dim = if (highlight) R.color.on_accent else R.color.text_dim

        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = rounded(bgColor, 24)
            setPadding(dp(22), dp(22), dp(22), dp(22))
            pressable()
            setOnClickListener {
                startActivity(Intent(this@MainActivity, AdhkarActivity::class.java).putExtra("type", type))
            }
        }
        val top = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        top.addView(text(title, 22f, fg, true), LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        val ar = text(arabic, 22f, fg)
        top.addView(ar)
        card.addView(top)
        val status = if (done == total) "All done for today" else if (highlight) "$done of $total done  ·  Up next" else "$done of $total done"
        card.addView(text(status, 14f, dim).apply { alpha = 0.85f }, lp(top = 6, bottom = 14))
        val bar = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
            max = total
            progress = done
            progressTintList = ColorStateList.valueOf(if (highlight) col(R.color.on_accent) else col(R.color.accent))
            progressBackgroundTintList = ColorStateList.valueOf(if (highlight) 0x44000000 else col(R.color.track))
        }
        card.addView(bar, lp(h = dp(6)))
        return card
    }
}
