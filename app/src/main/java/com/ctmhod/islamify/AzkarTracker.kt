package com.ctmhod.islamify

import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ProgressBar
import java.text.SimpleDateFormat
import java.util.Date

/** Azkar tracker: today's progress across the adhkar sets, each row opening its reader.
 *  The counts are the same per-day ones the adhkar tab shows (Store.doneCount), so the two
 *  pages never disagree. */
class AzkarTrackerPage(val a: MainActivity) {

    /** The cards in the order the day runs: wake-up, morning, evening, sleep (Store.adhkarKinds),
     *  the same order the adhkar tab and the reminder settings use. */
    private fun types(): List<String> =
        Store.adhkarKinds.filter { !Store.isLite(a) || it == "morning" || it == "evening" }

    private fun iconOf(t: String): Int = when (t) {
        "morning" -> R.drawable.ic_sun
        "evening" -> R.drawable.ic_moon
        "sleep" -> R.drawable.ic_moon_stars
        else -> R.drawable.ic_sunrise
    }

    /** The set that belongs to this moment of the day (see [Azkar]). */
    private fun currentSet(): String = Azkar.current(a)

    fun view(): View = ToolsTab(a).page("tool_atrack", hijri()) { body() }

    private fun hijri(): String = try {
        val loc = android.icu.util.ULocale("${Store.lang(a)}@calendar=islamic-umalqura;numbers=latn")
        val cal = android.icu.util.Calendar.getInstance(loc)
        val df = android.icu.text.SimpleDateFormat("EEEE d MMMM y", loc)
        df.calendar = cal
        a.dg(df.format(Date()))
    } catch (e: Throwable) { "" }

    private fun open(type: String) {
        a.startActivity(Intent(a, AdhkarActivity::class.java).putExtra("type", type))
    }

    private fun body(): View {
        val box = LinearLayout(a).apply { orientation = LinearLayout.VERTICAL }
        val types = types()
        val total = types.sumOf { Store.load(a)[it]!!.size }
        val done = types.sumOf { Store.doneCount(a, it) }
        val now = currentSet()
        fun needs(t: String) = Store.doneCount(a, t) < Store.load(a)[t]!!.size
        // the set for this part of the day is the one to read now; a finished set is not marked
        val focus = if (needs(now)) now else null

        // hero: today's overall progress
        val hero = LinearLayout(a).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = a.rounded(a.col(R.color.card_b), 28)
            setPadding(a.dp(22), a.dp(20), a.dp(22), a.dp(20))
        }
        val txt = LinearLayout(a).apply { orientation = LinearLayout.VERTICAL }
        txt.addView(a.text(a.s("at_today"), 15f, R.color.on_accent, 1))
        txt.addView(a.text(a.dg(done) + "/" + a.dg(total), 32f, R.color.lime, 2), a.lp(top = 2))
        txt.addView(a.text(a.s("at_resets"), 13f, R.color.on_accent, 1), a.lp(top = 4))
        hero.addView(txt, LinearLayout.LayoutParams(0, -2, 1f))
        val ring = object : View(a) {
            override fun onDraw(c: Canvas) {
                val p1 = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = a.col(R.color.track); style = Paint.Style.STROKE; strokeWidth = a.dp(7).toFloat(); strokeCap = Paint.Cap.ROUND }
                val p2 = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = a.col(R.color.lime); style = Paint.Style.STROKE; strokeWidth = a.dp(7).toFloat(); strokeCap = Paint.Cap.ROUND }
                val m = a.dp(10).toFloat()
                val o = RectF(m, m, width - m, height - m)
                c.drawArc(o, 0f, 360f, false, p1)
                if (done > 0) c.drawArc(o, -90f, 360f * done / total.coerceAtLeast(1), false, p2)
                val tp = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = a.col(R.color.lime); textSize = a.dp(19).toFloat(); textAlign = Paint.Align.CENTER; typeface = Fonts.bold(a) }
                val tp2 = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = a.col(R.color.on_accent); textSize = a.dp(11).toFloat(); textAlign = Paint.Align.CENTER; typeface = Fonts.regular(a) }
                c.drawText(a.dg(done * 100 / total.coerceAtLeast(1)) + "%", width / 2f, height / 2f + a.dp(2), tp)
                c.drawText(a.s("at_done"), width / 2f, height / 2f + a.dp(18), tp2)
            }
        }
        hero.addView(ring, LinearLayout.LayoutParams(a.dp(96), a.dp(96)))
        box.addView(hero, a.lp(bottom = 16))

        // one row per set, opening its reader
        box.addView(a.text(a.s("adhkar"), 15f, R.color.text_dim), a.lp(bottom = 8))
        for (t in types) box.addView(row(t, Store.load(a)[t]!!.size, Store.doneCount(a, t), t == focus), a.lp(bottom = 12))

        // CTA: the set that still needs reading, the one for this part of the day first
        val next = (listOf(now) + types.filter { it != now }).firstOrNull { needs(it) }
        if (next != null) {
            box.addView(a.text("\u2713  " + a.s("at_read", a.s(next)), 17f, R.color.on_cta, 2).apply {
                gravity = Gravity.CENTER
                background = a.rounded(a.col(R.color.cta_bg), 28)
                setPadding(a.dp(16), a.dp(15), a.dp(16), a.dp(15))
                pressable()
                setOnClickListener { open(next) }
                contentDescription = "at_cta"
            })
        }
        return box
    }

    private fun row(type: String, total: Int, done: Int, focus: Boolean): View {
        val finished = done >= total
        val card = LinearLayout(a).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = a.rounded(a.col(if (focus) R.color.card_b else R.color.surface), 24)
            setPadding(a.dp(18), a.dp(14), a.dp(18), a.dp(14))
            pressable()
            setOnClickListener { open(type) }
            contentDescription = "at_$type"
        }
        val badge = FrameLayout(a).apply { background = a.rounded(a.col(if (finished) R.color.lime else R.color.nav_sel), 16) }
        badge.addView(
            a.icon(if (finished) R.drawable.ic_check else iconOf(type), if (finished) R.color.on_lime else R.color.title_text, 24),
            FrameLayout.LayoutParams(a.dp(24), a.dp(24), Gravity.CENTER)
        )
        card.addView(badge, LinearLayout.LayoutParams(a.dp(48), a.dp(48)))
        val col = LinearLayout(a).apply { orientation = LinearLayout.VERTICAL }
        val nameRow = LinearLayout(a).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        nameRow.addView(a.text(a.s(type), 15f, if (focus) R.color.on_accent else R.color.text, 2))
        if (focus) nameRow.addView(a.text(a.s("up_next"), 11f, R.color.on_lime, 2).apply {
            background = a.rounded(a.col(R.color.lime), 12); setPadding(a.dp(10), a.dp(3), a.dp(10), a.dp(3))
        }, LinearLayout.LayoutParams(-2, -2).apply { marginStart = a.dp(8) })
        col.addView(nameRow)
        col.addView(
            a.text(if (finished) a.s("all_done") else a.s("done_of", a.dg(done), a.dg(total)), 13f, if (focus) R.color.on_accent else R.color.text_dim),
            a.lp(top = 3)
        )
        val bar = ProgressBar(a, null, android.R.attr.progressBarStyleHorizontal).apply {
            max = total
            progress = done
            progressTintList = ColorStateList.valueOf(a.col(R.color.lime))
            progressBackgroundTintList = ColorStateList.valueOf(if (focus) 0x33FFFFFF else a.col(R.color.track))
        }
        col.addView(bar, a.lp(h = 6, top = 8))
        card.addView(col, LinearLayout.LayoutParams(0, -2, 1f).apply { marginStart = a.dp(12); marginEnd = a.dp(8) })
        card.addView(a.icon(R.drawable.ic_chevron, if (focus) R.color.on_accent else R.color.text_dim, 20))
        return card
    }
}
