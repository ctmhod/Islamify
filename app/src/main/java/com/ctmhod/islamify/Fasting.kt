package com.ctmhod.islamify

import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Fasting: today's status on the primary card, suhoor and iftar from today's prayer times, the
 *  qada counter, this week's days, and the three sunnah fasts with their alerts. State is a per-day
 *  flag plus a qada count per Hijri year in Store; the Hijri side follows Umm al-Qura. */
class FastingPage(val a: MainActivity) {
    fun view(): View {
        val now = Store.debugNow(a) ?: System.currentTimeMillis()
        return ToolsTab(a).page("tool_fasting", Hijri.line(a, now)) { body(now) }
    }

    private fun card(bg: Int, radius: Int): LinearLayout = LinearLayout(a).apply {
        orientation = LinearLayout.VERTICAL
        background = a.rounded(a.col(bg), radius)
        setPadding(a.dp(20), a.dp(18), a.dp(20), a.dp(18))
    }

    private fun divider() = View(a).apply { setBackgroundColor(a.col(R.color.track)) }

    private fun body(now: Long): View {
        val box = LinearLayout(a).apply { orientation = LinearLayout.VERTICAL }
        val fasted = Store.fsFasted(a)
        val ramadan = Hijri.isRamadan(now)

        // today's status, on the primary colour
        val hero = card(R.color.card_b, 28)
        hero.addView(a.text(a.s("fs_status_t"), 13f, R.color.on_cta, 1))
        hero.addView(a.text(a.s(if (fasted) "fs_fasted" else "fs_not_fasted"), 24f, R.color.on_cta, 2), a.lp(top = 6))
        if (ramadan) {
            hero.addView(a.text(a.s("fs_ramadan_day", a.dg(Hijri.ymd(now)[2])), 13f, R.color.on_cta, 1), a.lp(top = 6))
        } else {
            val (name, off, _) = nextFast(now)
            hero.addView(a.text(a.s("fs_on", name + " — " + rel(off)), 13f, R.color.on_cta, 1), a.lp(top = 6))
        }
        box.addView(hero, a.lp(bottom = 14))

        // suhoor and iftar, from today's prayer times
        val d = Prayer.day(a, 0, now)
        val sc = card(R.color.surface, 24)
        sc.addView(a.text(a.s("fs_suhoor_iftar"), 17f, R.color.text, 2), a.lp(bottom = 6))
        sc.addView(timeRow(a.s("fs_suhoor_ends"), a.fmtClock(d.fajr)))
        sc.addView(divider(), LinearLayout.LayoutParams(-1, a.dp(1)))
        sc.addView(timeRow(a.s("fs_iftar"), a.fmtClock(d.maghrib)))
        box.addView(sc, a.lp(bottom = 14))

        // qada counter
        val qc = card(R.color.surface, 24)
        qc.addView(a.text(a.s("fs_qada"), 17f, R.color.text, 2))
        val count = a.text("", 24f, R.color.text, 2).apply { gravity = Gravity.CENTER }
        val qadaLabel = a.text("", 13f, R.color.text_dim).apply { gravity = Gravity.CENTER }
        val minus = step("−", "fs_qada_minus")
        val plus = step("+", "fs_qada_plus")
        fun paint() {
            val n = Store.qadaCount(a)
            count.text = a.dg(n)
            qadaLabel.text = a.s("fs_qada_n", a.dg(n), a.dg(Store.qadaYear(a)))
            minus.alpha = if (n <= 0) 0.4f else 1f
        }
        paint()
        minus.setOnClickListener { Store.setQadaCount(a, Store.qadaCount(a) - 1); paint() }
        plus.setOnClickListener { Store.setQadaCount(a, Store.qadaCount(a) + 1); paint() }
        val ctl = LinearLayout(a).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        ctl.addView(minus, LinearLayout.LayoutParams(a.dp(46), a.dp(46)))
        ctl.addView(count, LinearLayout.LayoutParams(0, -2, 1f))
        ctl.addView(plus, LinearLayout.LayoutParams(a.dp(46), a.dp(46)))
        qc.addView(ctl, a.lp(top = 10))
        qc.addView(qadaLabel, a.lp(top = 4, bottom = 2))
        box.addView(qc, a.lp(bottom = 14))

        // this week
        val week = card(R.color.surface, 24)
        week.addView(a.text(a.s("fs_week"), 17f, R.color.text, 2), a.lp(bottom = 12))
        val daysRow = LinearLayout(a).apply { orientation = LinearLayout.HORIZONTAL }
        // single-letter day names: the full Arabic names do not fit a seventh of the row.
        // The row runs Saturday first, the way an Arabic week does, and today is the highlighted one.
        val names = if (Store.lang(a) == "ar") arrayOf("ح", "ن", "ث", "ر", "خ", "ج", "س")
            else arrayOf("S", "M", "T", "W", "T", "F", "S")
        val cal = java.util.Calendar.getInstance()
        cal.timeInMillis = now
        val sinceSat = (cal.get(java.util.Calendar.DAY_OF_WEEK) - java.util.Calendar.SATURDAY + 7) % 7
        for (i in 0..6) {
            val off = sinceSat - i   // i = 0 is Saturday, i = sinceSat is today
            cal.timeInMillis = now - off * 86400000L
            val dow = cal.get(java.util.Calendar.DAY_OF_WEEK) - 1
            val col = LinearLayout(a).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_HORIZONTAL }
            // full column width with centered text: a wrapped TextView sat slightly right of its circle
            col.addView(
                a.text(names[dow], 12f, if (off == 0) R.color.accent else R.color.text_dim, 2).apply {
                    maxLines = 1
                    gravity = Gravity.CENTER
                },
                LinearLayout.LayoutParams(-1, -2)
            )
            val on = Store.fsFasted(a, off)
            val future = off < 0
            val bubble = FrameLayout(a).apply {
                background = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setColor(a.col(if (on) R.color.accent else R.color.surface_soft))
                }
                contentDescription = "fs_day_$off"
                if (!future) {
                    pressable()
                    setOnClickListener { Store.fsToggle(a, off); a.openTool("fasting") }
                } else alpha = 0.45f
            }
            if (on) bubble.addView(a.icon(R.drawable.ic_check, R.color.on_accent, 18), FrameLayout.LayoutParams(a.dp(18), a.dp(18), Gravity.CENTER))
            else bubble.addView(a.text("·", 14f, R.color.text_dim, 2).apply { gravity = Gravity.CENTER }, FrameLayout.LayoutParams(-1, -1, Gravity.CENTER))
            col.addView(bubble, LinearLayout.LayoutParams(a.dp(34), a.dp(34)).apply { topMargin = a.dp(6) })
            daysRow.addView(col, LinearLayout.LayoutParams(0, -2, 1f))
        }
        week.addView(daysRow)
        box.addView(week, a.lp(bottom = 14))

        // the three sunnah fasts, one card with a row each
        val cats = card(R.color.surface, 24)
        val ramadanSub = if (ramadan) a.s("fs_ramadan_day", a.dg(Hijri.ymd(now)[2]))
            else a.s("fs_ramadan_left", a.dg(Hijri.daysToRamadan(now)))
        cats.addView(catRow(a.s("fs_mon_thu"), a.s("fs_mon_thu_sub"), "fs_row_mon_thu", {
            Store.fastMonThu(a)
        }, { v -> Store.setFastMonThu(a, v) }))
        cats.addView(divider(), LinearLayout.LayoutParams(-1, a.dp(1)))
        cats.addView(catRow(a.s("fs_white"), a.s("fs_white_sub"), "fs_row_white", {
            Store.fastWhite(a)
        }, { v -> Store.setFastWhite(a, v) }))
        cats.addView(divider(), LinearLayout.LayoutParams(-1, a.dp(1)))
        cats.addView(catRow(a.s("fs_ramadan"), ramadanSub, "fs_row_ramadan", {
            Store.fastRamadan(a)
        }, { v -> Store.setFastRamadan(a, v) }))
        box.addView(cats, a.lp(bottom = 16))

        // the log button: full width, and it undoes the day when it is already logged
        box.addView(a.text(a.s(if (fasted) "fs_undo" else "fs_cta"), 17f, R.color.on_cta, 2).apply {
            gravity = Gravity.CENTER
            background = a.rounded(a.col(if (fasted) R.color.text_dim else R.color.cta_bg), 28)
            setPadding(a.dp(16), a.dp(15), a.dp(16), a.dp(15))
            pressable()
            setOnClickListener { Store.fsToggle(a); a.openTool("fasting") }
            contentDescription = "fs_cta"
        })
        return box
    }

    private fun timeRow(label: String, time: String): View {
        val r = LinearLayout(a).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, a.dp(12), 0, a.dp(12))
        }
        r.addView(a.text(label, 16f, R.color.text, 1), LinearLayout.LayoutParams(0, -2, 1f))
        r.addView(a.text(time, 17f, R.color.accent, 2))
        return r
    }

    private fun step(label: String, desc: String): android.widget.TextView = a.text(label, 22f, R.color.title_text, 2).apply {
        gravity = Gravity.CENTER
        background = a.rounded(a.col(R.color.surface_soft), 23)
        pressable()
        contentDescription = desc
    }

    /** One sunnah fast row: name, what it is, and a chevron; tapping opens its alert switch. */
    private fun catRow(title: String, sub: String, desc: String, on: () -> Boolean, set: (Boolean) -> Unit): View {
        val r = LinearLayout(a).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, a.dp(14), 0, a.dp(14))
            pressable(); contentDescription = desc
            setOnClickListener { alertSheet(title, sub, desc, on, set) }
        }
        val tx = LinearLayout(a).apply { orientation = LinearLayout.VERTICAL }
        tx.addView(a.text(title, 16f, R.color.text, 1))
        tx.addView(a.text(sub, 13f, R.color.text_dim), a.lp(top = 3))
        r.addView(tx, LinearLayout.LayoutParams(0, -2, 1f))
        r.addView(a.text("\u2039", 20f, R.color.text_dim))
        return r
    }

    /** The alert switch for one sunnah fast. */
    private fun alertSheet(title: String, sub: String, desc: String, on: () -> Boolean, set: (Boolean) -> Unit) {
        Sheet.open(a, title) { box, close ->
            val card = LinearLayout(a).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                background = a.rounded(a.col(R.color.surface_soft), 20)
                setPadding(a.dp(18), a.dp(14), a.dp(18), a.dp(14))
            }
            val tx = LinearLayout(a).apply { orientation = LinearLayout.VERTICAL }
            tx.addView(a.text(sub, 14f, R.color.text_dim))
            card.addView(tx, LinearLayout.LayoutParams(0, -2, 1f))
            val pillBox = FrameLayout(a)
            fun paint() {
                pillBox.removeAllViews()
                val p = a.settingsPill(on())
                p.pressable(); p.contentDescription = "fs_tgl_" + desc
                p.setOnClickListener { set(!on()); Hooks.scheduled(a); paint() }
                pillBox.addView(p)
            }
            paint()
            card.addView(pillBox)
            box.addView(card)
            box.addView(Sheet.button(a, a.s("close"), true) { close() }, a.lp(top = 14))
        }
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
}
