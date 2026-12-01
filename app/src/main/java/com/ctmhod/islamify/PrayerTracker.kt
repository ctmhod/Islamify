package com.ctmhod.islamify

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Prayer tracker: log each of the day's five prayers, see the streak, the week, and log make-up
 *  prayers. State lives in Store (per-day 5-bit masks). */
class PrayerTrackerPage(val a: MainActivity) {

    fun view(): View = ToolsTab(a).page("tool_ptrack", hijri()) { body() }

    private fun hijri(): String = try {
        val loc = android.icu.util.ULocale("${Store.lang(a)}@calendar=islamic-umalqura;numbers=latn")
        val cal = android.icu.util.Calendar.getInstance(loc)
        val df = android.icu.text.SimpleDateFormat("EEEE d MMMM y", loc)
        df.calendar = cal
        a.dg(df.format(Date()))
    } catch (e: Throwable) { "" }

    private fun body(): View {
        val box = LinearLayout(a).apply { orientation = LinearLayout.VERTICAL }
        val now = System.currentTimeMillis()
        val day = Prayer.day(a)
        val plist = day.list()
        val mask = Store.ptMask(a)
        val doneCount = (0 until 5).count { Store.ptDone(a, it) }

        // hero: streak + today's ring
        val hero = LinearLayout(a).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = a.rounded(a.col(R.color.card_b), 28)
            setPadding(a.dp(22), a.dp(20), a.dp(22), a.dp(20))
        }
        val txt = LinearLayout(a).apply { orientation = LinearLayout.VERTICAL }
        txt.addView(a.text(a.s("pt_streak"), 15f, R.color.on_accent, 1))
        txt.addView(a.text(a.s("pt_days", a.dg(Store.ptStreak(a))), 32f, R.color.lime, 2), a.lp(top = 2))
        txt.addView(a.text(a.s("pt_best", a.dg(Store.ptBest(a))), 13f, R.color.on_accent, 1), a.lp(top = 4))
        hero.addView(txt, LinearLayout.LayoutParams(0, -2, 1f))
        val ring = object : View(a) {
            override fun onDraw(c: Canvas) {
                val p1 = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = a.col(R.color.track); style = Paint.Style.STROKE; strokeWidth = a.dp(7).toFloat(); strokeCap = Paint.Cap.ROUND }
                val p2 = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = a.col(R.color.lime); style = Paint.Style.STROKE; strokeWidth = a.dp(7).toFloat(); strokeCap = Paint.Cap.ROUND }
                val m = a.dp(10).toFloat()
                val o = RectF(m, m, width - m, height - m)
                c.drawArc(o, 0f, 360f, false, p1)
                if (doneCount > 0) c.drawArc(o, -90f, 360f * doneCount / 5f, false, p2)
                val tp = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = a.col(R.color.lime); textSize = a.dp(20).toFloat(); textAlign = Paint.Align.CENTER; typeface = Fonts.bold(a) }
                val tp2 = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = a.col(R.color.on_accent); textSize = a.dp(11).toFloat(); textAlign = Paint.Align.CENTER; typeface = Fonts.regular(a) }
                c.drawText(a.dg(doneCount) + "/" + a.dg(5), width / 2f, height / 2f + a.dp(2), tp)
                c.drawText(a.s("pt_ring_today"), width / 2f, height / 2f + a.dp(18), tp2)
            }
        }
        hero.addView(ring, LinearLayout.LayoutParams(a.dp(96), a.dp(96)))
        box.addView(hero, a.lp(bottom = 14))

        // today's prayers
        val today = LinearLayout(a).apply {
            orientation = LinearLayout.VERTICAL
            background = a.rounded(a.col(R.color.surface), 28)
            setPadding(a.dp(22), a.dp(16), a.dp(22), a.dp(12))
        }
        today.addView(a.text(a.s("pt_today"), 17f, R.color.text, 2), a.lp(bottom = 8))
        val next = Prayer.next(a, now)
        for ((i, kt) in plist.withIndex()) {
            val (k, t) = kt
            val done = Store.ptDone(a, i)
            val row = LinearLayout(a).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(0, a.dp(10), 0, a.dp(10)) }
            val titles = LinearLayout(a).apply { orientation = LinearLayout.VERTICAL }
            titles.addView(a.text(a.s(k), 17f, R.color.text, 2))
            row.addView(titles, LinearLayout.LayoutParams(0, -2, 1f))
            if (t == next.second && !done) {
                val mins = ((t - now) / 60000L).coerceAtLeast(0)
                val dur = if (mins >= 60) a.s("dur_hm", a.dg(mins / 60), a.dg(mins % 60)) else a.s("dur_m", a.dg(mins))
                titles.addView(a.text(a.s("pt_next_in", dur), 11f, R.color.on_lime, 2).apply {
                    background = a.rounded(a.col(R.color.lime), 12); setPadding(a.dp(10), a.dp(4), a.dp(10), a.dp(4))
                }, LinearLayout.LayoutParams(-2, -2).apply { topMargin = a.dp(6) })
            } else if (done) {
                titles.addView(a.text(a.s("pt_ontime"), 12f, R.color.text_dim), a.lp(top = 3))
            }
            row.addView(a.text(a.fmtClock(t), 14f, R.color.text_dim), LinearLayout.LayoutParams(-2, -2).apply { marginEnd = a.dp(12) })
            val check = FrameLayout(a).apply {
                background = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    if (done) setColor(a.col(R.color.accent)) else { setColor(a.col(R.color.surface)); setStroke(a.dp(2), a.col(R.color.track)) }
                }
                pressable()
                setOnClickListener { Store.ptToggle(a, i); a.openTool("ptrack") }
                contentDescription = "pt_$k"
            }
            if (done) check.addView(a.icon(R.drawable.ic_check, R.color.on_accent, 18), FrameLayout.LayoutParams(a.dp(18), a.dp(18), Gravity.CENTER))
            row.addView(check, LinearLayout.LayoutParams(a.dp(34), a.dp(34)))
            today.addView(row)
        }
        box.addView(today, a.lp(bottom = 14))

        // this week
        val week = LinearLayout(a).apply {
            orientation = LinearLayout.VERTICAL
            background = a.rounded(a.col(R.color.surface), 28)
            setPadding(a.dp(22), a.dp(16), a.dp(22), a.dp(18))
        }
        week.addView(a.text(a.s("pt_week"), 17f, R.color.text, 2), a.lp(bottom = 12))
        val daysRow = LinearLayout(a).apply { orientation = LinearLayout.HORIZONTAL }
        val nameFmt = SimpleDateFormat("EEE", Locale(Store.lang(a)))
        for (off in 6 downTo 0) {
            val col = LinearLayout(a).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_HORIZONTAL }
            col.addView(a.text(nameFmt.format(Date(now - off * 86400000L)), 12f, R.color.text_dim))
            val n = (0 until 5).count { Store.ptDone(a, it, off) }
            val bubble = FrameLayout(a).apply {
                background = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setColor(a.col(if (n == 5) R.color.accent else if (n > 0) R.color.nav_sel else R.color.surface_soft))
                }
            }
            bubble.addView(a.text(if (n > 0) a.dg(n) else "·", 14f, if (n == 5) R.color.on_accent else R.color.text_dim, 2).apply { gravity = Gravity.CENTER }, FrameLayout.LayoutParams(-1, -1, Gravity.CENTER))
            col.addView(bubble, LinearLayout.LayoutParams(a.dp(34), a.dp(34)).apply { topMargin = a.dp(6) })
            daysRow.addView(col, LinearLayout.LayoutParams(0, -2, 1f))
        }
        week.addView(daysRow)
        box.addView(week, a.lp(bottom = 14))

        // qada
        val qada = LinearLayout(a).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = a.rounded(a.col(R.color.surface), 28)
            setPadding(a.dp(22), a.dp(16), a.dp(22), a.dp(16))
        }
        val qt = LinearLayout(a).apply { orientation = LinearLayout.VERTICAL }
        qt.addView(a.text(a.s("pt_qada"), 16f, R.color.text, 2))
        qt.addView(a.text(a.s("pt_qada_n", a.dg(Store.ptQada(a))), 13f, R.color.text_dim), a.lp(top = 3))
        qada.addView(qt, LinearLayout.LayoutParams(0, -2, 1f))
        qada.addView(a.text(a.s("pt_qada_log"), 14f, R.color.accent, 2).apply {
            background = a.rounded(a.col(R.color.nav_sel), 18)
            setPadding(a.dp(14), a.dp(8), a.dp(14), a.dp(8))
            pressable()
            setOnClickListener { Store.ptLogQada(a); a.openTool("ptrack") }
            contentDescription = "pt_qada_log"
        })
        box.addView(qada, a.lp(bottom = 14))

        // CTA: log the current (latest passed, unlogged) prayer
        val pending = plist.withIndex().filter { it.value.second <= now && !Store.ptDone(a, it.index) }
        val cur = pending.lastOrNull()
        if (cur != null) {
            box.addView(a.text("✓  " + a.s("pt_done", a.s(cur.value.first)), 17f, R.color.on_accent, 2).apply {
                gravity = Gravity.CENTER
                background = a.rounded(a.col(R.color.accent), 28)
                setPadding(a.dp(16), a.dp(15), a.dp(16), a.dp(15))
                pressable()
                setOnClickListener { Store.ptToggle(a, cur.index); a.openTool("ptrack") }
                contentDescription = "pt_cta"
            })
        }
        return box
    }
}
