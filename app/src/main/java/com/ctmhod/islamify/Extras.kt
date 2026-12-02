package com.ctmhod.islamify

import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout

/** Screen extras (no designer mockup - built in the app's own style: a card with toggle rows,
 *  theme colors, no scrollbars): keep-screen-on options for the reading and listening screens. */
class ExtrasPage(val a: MainActivity) {
    fun view(): View = ToolsTab(a).page("tool_extras") { body() }

    private fun body(): View {
        val card = LinearLayout(a).apply {
            orientation = LinearLayout.VERTICAL
            background = a.rounded(a.col(R.color.surface), 28)
            setPadding(a.dp(22), a.dp(8), a.dp(22), a.dp(8))
        }
        card.addView(row(R.drawable.ic_book_open, "se_keep_quran", Store.seKeep(a, "quran")) { Store.setSeKeep(a, "quran", it) })
        card.addView(divider())
        card.addView(row(R.drawable.ic_adhkar, "se_keep_adhkar", Store.seKeep(a, "adhkar")) { Store.setSeKeep(a, "adhkar", it) })
        card.addView(divider())
        card.addView(row(R.drawable.ic_headset, "se_keep_listen", Store.seKeep(a, "listen")) { Store.setSeKeep(a, "listen", it) })
        return card
    }

    private fun divider(): View = View(a).apply {
        setBackgroundColor(a.col(R.color.track))
        layoutParams = LinearLayout.LayoutParams(-1, a.dp(1))
    }

    private fun row(iconRes: Int, key: String, on: Boolean, set: (Boolean) -> Unit): View {
        val r = LinearLayout(a).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(0, a.dp(12), 0, a.dp(12)) }
        val badge = FrameLayout(a).apply { background = a.rounded(a.col(R.color.nav_sel), 14) }
        badge.addView(a.icon(iconRes, R.color.title_text, 20), FrameLayout.LayoutParams(a.dp(20), a.dp(20), Gravity.CENTER))
        r.addView(badge, LinearLayout.LayoutParams(a.dp(40), a.dp(40)))
        r.addView(a.text(a.s(key), 15f, R.color.text, 2), LinearLayout.LayoutParams(0, -2, 1f).apply { marginStart = a.dp(12); marginEnd = a.dp(8) })
        val trackW = a.dp(48); val trackH = a.dp(28); val knob = a.dp(22)
        val f = FrameLayout(a).apply {
            background = GradientDrawable().apply { setColor(a.col(if (on) R.color.cta_bg else R.color.track)); cornerRadius = trackH / 2f }
            pressable()
        }
        val k = View(a).apply { background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(a.col(if (on) R.color.on_cta else R.color.text_dim)) } }
        f.addView(k, FrameLayout.LayoutParams(knob, knob).apply { gravity = Gravity.CENTER_VERTICAL or if (on) Gravity.END else Gravity.START; marginStart = a.dp(3); marginEnd = a.dp(3) })
        f.layoutParams = LinearLayout.LayoutParams(trackW, trackH)
        f.setOnClickListener { set(!on); a.openTool("extras") }
        f.contentDescription = "tgl_$key"
        r.addView(f)
        return r
    }
}
