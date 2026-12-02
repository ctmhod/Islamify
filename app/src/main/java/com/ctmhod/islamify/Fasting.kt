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
 *  Ramadan) and a log button. State is a per-day boolean in Store. Next-fast and Ramadan state
 *  follow the Hijri calendar (Umm al-Qura) plus the Gregorian weekday. */
class FastingPage(val a: MainActivity) {
    fun view(): View {
        val now = Store.debugNow(a) ?: System.currentTimeMillis()
        return ToolsTab(a).page("tool_fasting", Hijri.line(a, now)) { body(now) }
    }

    private fun body(now: Long): View {
        val box = LinearLayout(a).apply { orientation = LinearLayout.VERTICAL }
        val ramadan = Hijri.isRamadan(now)

        val hero = LinearLayout(a).apply {
            orientation = LinearLayout.VERTICAL
            background = a.rounded(a.col(R.color.card_b), 28)
            setPadding(a.dp(22), a.dp(20), a.dp(22), a.dp(20))
        }
        hero.addView(a.text(a.s(if (ramadan) "fs_ramadan" else "fs_next"), 13f, R.color.on_accent, 1))
        if (ramadan) {
            hero.addView(a.text(a.s("fs_ramadan_day", a.dg(Hijri.ymd(now)[2])), 22f, R.color.lime, 2), a.lp(top = 6))
        } else {
            val (name, off, isWhite) = nextFast(now)
            hero.addView(a.text(name, 22f, R.color.lime, 2), a.lp(top = 6))
            hero.addView(a.text(rel(off), 13f, R.color.on_accent, 1), a.lp(top = 2))
            val w = Hijri.daysToWhiteDay(now)
            if (w >= 0 && !isWhite) {
                hero.addView(a.text(if (w == 0) a.s("fs_white_today") else a.s("fs_white_next", a.dg(w)), 13f, R.color.on_accent, 1), a.lp(top = 2))
            }
        }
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

        box.addView(cat(a.s("fs_mon_thu"), a.s("fs_mon_thu_sub")), a.lp(bottom = 12))
        box.addView(cat(a.s("fs_white"), a.s("fs_white_sub")), a.lp(bottom = 12))
        val ramadanSub = if (ramadan) a.s("fs_ramadan_day", a.dg(Hijri.ymd(now)[2]))
            else a.s("fs_ramadan_left", a.dg(Hijri.daysToRamadan(now)))
        box.addView(cat(a.s("fs_ramadan"), ramadanSub), a.lp(bottom = 16))

        if (!Store.fsFasted(a)) {
            box.addView(a.text(a.s("fs_cta"), 17f, R.color.on_cta, 2).apply {
                gravity = Gravity.CENTER
                background = a.rounded(a.col(R.color.cta_bg), 28)
                setPadding(a.dp(16), a.dp(15), a.dp(16), a.dp(15))
                pressable()
                setOnClickListener { Store.fsToggle(a); a.openTool("fasting") }
                contentDescription = "fs_cta"
            })
        }
        return box
    }

    private fun rel(off: Int) = when (off) {
        0 -> a.s("fs_today")
        1 -> a.s("fs_tomorrow")
        else -> a.s("fs_in_days", a.dg(off))
    }

    /** The nearest coming fast: a white day (Hijri 13/14/15), Ramadan 1st, or a Mon/Thu, whichever is first. */
    private fun nextFast(now: Long): Triple<String, Int, Boolean> {
        val c = java.util.Calendar.getInstance().apply { timeInMillis = now }
        val dow = c.get(java.util.Calendar.DAY_OF_WEEK)
        val toMon = (java.util.Calendar.MONDAY - dow + 7) % 7
        val toThu = (java.util.Calendar.THURSDAY - dow + 7) % 7
        val w = Hijri.daysToWhiteDay(now)
        val r = Hijri.daysToRamadan(now)
        val fmt = SimpleDateFormat("EEEE", Locale(Store.lang(a)))
        val cand = ArrayList<Triple<String, Int, Boolean>>()
        cand.add(Triple(fmt.format(Date(now + toMon * 86400000L)), toMon, false))
        cand.add(Triple(fmt.format(Date(now + toThu * 86400000L)), toThu, false))
        if (w >= 0) cand.add(Triple(a.s("fs_white"), w, true))
        if (r > 0) cand.add(Triple(a.s("fs_ramadan"), r, false))
        return cand.minWith(compareBy({ it.second }, { if (it.third) 0 else 1 }))
    }

    private fun cat(t: String, s: String): View {
        val card = LinearLayout(a).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = a.rounded(a.col(R.color.surface), 24)
            setPadding(a.dp(18), a.dp(14), a.dp(18), a.dp(14))
        }
        val badge = FrameLayout(a).apply { background = a.rounded(a.col(R.color.nav_sel), 16) }
        badge.addView(a.icon(R.drawable.ic_calendar, R.color.title_text, 22), FrameLayout.LayoutParams(a.dp(22), a.dp(22), Gravity.CENTER))
        card.addView(badge, LinearLayout.LayoutParams(a.dp(44), a.dp(44)))
        val tx = LinearLayout(a).apply { orientation = LinearLayout.VERTICAL }
        tx.addView(a.text(t, 16f, R.color.text, 2))
        tx.addView(a.text(s, 13f, R.color.text_dim), a.lp(top = 3))
        card.addView(tx, LinearLayout.LayoutParams(0, -2, 1f).apply { marginStart = a.dp(12) })
        return card
    }
}
