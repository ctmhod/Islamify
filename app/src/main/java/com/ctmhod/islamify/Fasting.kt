package com.ctmhod.islamify

import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Fasting tracker: the week's days with fasted marks, quick categories (Mon/Thu, white days,
 *  Ramadan) and a log button. State is a per-day boolean in Store. */
class FastingPage(val a: MainActivity) {
    fun view(): View = ToolsTab(a).page("tool_fasting") { body() }

    private fun body(): View {
        val box = LinearLayout(a).apply { orientation = LinearLayout.VERTICAL }
        val now = System.currentTimeMillis()

        val hero = LinearLayout(a).apply {
            orientation = LinearLayout.VERTICAL
            background = a.rounded(a.col(R.color.card_b), 28)
            setPadding(a.dp(22), a.dp(20), a.dp(22), a.dp(20))
        }
        hero.addView(a.text(a.s("fs_next"), 13f, R.color.on_accent, 1))
        hero.addView(a.text(nextFast(now), 22f, R.color.lime, 2), a.lp(top = 6))
        box.addView(hero, a.lp(bottom = 16))

        // week circles
        val week = LinearLayout(a).apply {
            orientation = LinearLayout.VERTICAL
            background = a.rounded(a.col(R.color.surface), 28)
            setPadding(a.dp(22), a.dp(16), a.dp(22), a.dp(18))
        }
        week.addView(a.text(a.s("fs_week"), 17f, R.color.text, 2), a.lp(bottom = 12))
        val daysRow = LinearLayout(a).apply { orientation = LinearLayout.HORIZONTAL }
        val nameFmt = SimpleDateFormat("EEE", Locale(Store.lang(a)))
        for (off in 6 downTo 0) {
            val col = LinearLayout(a).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_HORIZONTAL }
            col.addView(a.text(nameFmt.format(Date(now - off * 86400000L)), 12f, R.color.text_dim))
            val fasted = Store.fsFasted(a, off)
            val bubble = FrameLayout(a).apply {
                background = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setColor(a.col(if (fasted) R.color.accent else R.color.surface_soft))
                }
                pressable()
                setOnClickListener { Store.fsToggle(a, off); a.openTool("fasting") }
                contentDescription = "fs_day_$off"
            }
            if (fasted) bubble.addView(a.icon(R.drawable.ic_check, R.color.on_accent, 18), FrameLayout.LayoutParams(a.dp(18), a.dp(18), Gravity.CENTER))
            else bubble.addView(a.text("·", 14f, R.color.text_dim, 2).apply { gravity = Gravity.CENTER }, FrameLayout.LayoutParams(-1, -1, Gravity.CENTER))
            col.addView(bubble, LinearLayout.LayoutParams(a.dp(34), a.dp(34)).apply { topMargin = a.dp(6) })
            daysRow.addView(col, LinearLayout.LayoutParams(0, -2, 1f))
        }
        week.addView(daysRow)
        box.addView(week, a.lp(bottom = 16))

        box.addView(cat("fs_cat_mon_thu", "fs_cat_mon_thu_sub"), a.lp(bottom = 12))
        box.addView(cat("fs_cat_white", "fs_cat_white_sub"), a.lp(bottom = 12))
        box.addView(cat("fs_cat_ramadan", "fs_cat_ramadan_sub"), a.lp(bottom = 16))

        if (!Store.fsFasted(a)) {
            box.addView(a.text(a.s("fs_cta"), 17f, R.color.on_accent, 2).apply {
                gravity = Gravity.CENTER
                background = a.rounded(a.col(R.color.accent), 28)
                setPadding(a.dp(16), a.dp(15), a.dp(16), a.dp(15))
                pressable()
                setOnClickListener { Store.fsToggle(a); a.openTool("fasting") }
                contentDescription = "fs_cta"
            })
        }
        return box
    }

    private fun nextFast(now: Long): String {
        val c = java.util.Calendar.getInstance()
        val dow = c.get(java.util.Calendar.DAY_OF_WEEK)
        val dom = c.get(java.util.Calendar.DAY_OF_MONTH)
        val toMon = ((java.util.Calendar.MONDAY - dow + 7) % 7).let { if (it == 0) 7 else it }
        val toThu = ((java.util.Calendar.THURSDAY - dow + 7) % 7).let { if (it == 0) 7 else it }
        val days = listOf(toMon, toThu, (13 - dom + 35) % 35).filter { it > 0 }
        val nearest = (days.minOrNull() ?: 7)
        val fmt = SimpleDateFormat("EEEE d MMMM", Locale(Store.lang(a)))
        return a.s("fs_on", a.dg(fmt.format(Date(now + nearest * 86400000L))))
    }

    private fun cat(t: String, s: String): View {
        val card = LinearLayout(a).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = a.rounded(a.col(R.color.surface), 24)
            setPadding(a.dp(18), a.dp(14), a.dp(18), a.dp(14))
        }
        val badge = FrameLayout(a).apply { background = a.rounded(a.col(R.color.nav_sel), 16) }
        badge.addView(a.icon(R.drawable.ic_calendar, R.color.accent, 22), FrameLayout.LayoutParams(a.dp(22), a.dp(22), Gravity.CENTER))
        card.addView(badge, LinearLayout.LayoutParams(a.dp(44), a.dp(44)))
        val tx = LinearLayout(a).apply { orientation = LinearLayout.VERTICAL }
        tx.addView(a.text(a.s(t), 16f, R.color.text, 2))
        tx.addView(a.text(a.s(s), 13f, R.color.text_dim), a.lp(top = 3))
        card.addView(tx, LinearLayout.LayoutParams(0, -2, 1f).apply { marginStart = a.dp(12) })
        return card
    }
}
