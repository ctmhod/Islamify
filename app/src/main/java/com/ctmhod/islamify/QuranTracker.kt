package com.ctmhod.islamify

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout

/** Quran tracker: daily wird across reading (pages), memorization (verses), review and listening
 *  (minutes), with a streak. Each row taps to log one unit; the CTA logs a full wird day. */
/** Daily reading-goal pages; shared by the tracker page and the wird widget. */
const val WIRD_READ_CAP = 5

class QuranTrackerPage(val a: MainActivity) {
    private val MEM_CAP = 15
    private val REV_CAP = 1
    private val LIS_CAP = 20

    fun view(): View = ToolsTab(a).page("tool_qtrack") { body() }

    private fun body(): View {
        val box = LinearLayout(a).apply { orientation = LinearLayout.VERTICAL }
        val done = listOf(Store.qtGet(a, "read") >= WIRD_READ_CAP, Store.qtGet(a, "mem") >= MEM_CAP, Store.qtGet(a, "rev") >= 1, Store.qtGet(a, "lis") >= LIS_CAP).count { it }

        val hero = LinearLayout(a).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = a.rounded(a.col(R.color.card_b), 28)
            setPadding(a.dp(22), a.dp(20), a.dp(22), a.dp(20))
        }
        val txt = LinearLayout(a).apply { orientation = LinearLayout.VERTICAL }
        txt.addView(a.text(a.s("qt_streak"), 15f, R.color.on_accent, 1))
        txt.addView(a.text(a.s("pt_days", a.dg(Store.qtStreak(a))), 32f, R.color.lime, 2), a.lp(top = 2))
        txt.addView(a.text(a.s("pt_best", a.dg(Store.qtBest(a))), 13f, R.color.on_accent, 1), a.lp(top = 4))
        hero.addView(txt, LinearLayout.LayoutParams(0, -2, 1f))
        val ring = object : View(a) {
            override fun onDraw(c: Canvas) {
                val p1 = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = a.col(R.color.track); style = Paint.Style.STROKE; strokeWidth = a.dp(7).toFloat(); strokeCap = Paint.Cap.ROUND }
                val p2 = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = a.col(R.color.lime); style = Paint.Style.STROKE; strokeWidth = a.dp(7).toFloat(); strokeCap = Paint.Cap.ROUND }
                val m = a.dp(10).toFloat()
                val o = RectF(m, m, width - m, height - m)
                c.drawArc(o, 0f, 360f, false, p1)
                if (done > 0) c.drawArc(o, -90f, 360f * done / 4f, false, p2)
                val tp = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = a.col(R.color.lime); textSize = a.dp(20).toFloat(); textAlign = Paint.Align.CENTER; typeface = Fonts.bold(a) }
                val tp2 = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = a.col(R.color.on_accent); textSize = a.dp(11).toFloat(); textAlign = Paint.Align.CENTER; typeface = Fonts.regular(a) }
                c.drawText(a.dg(done) + "/" + a.dg(4), width / 2f, height / 2f + a.dp(2), tp)
                c.drawText(a.s("pt_ring_today"), width / 2f, height / 2f + a.dp(18), tp2)
            }
        }
        hero.addView(ring, LinearLayout.LayoutParams(a.dp(96), a.dp(96)))
        box.addView(hero, a.lp(bottom = 16))

        box.addView(a.text(a.s("qt_today"), 15f, R.color.text_dim), a.lp(bottom = 8))
        box.addView(row(R.drawable.ic_book_open, "qt_read", a.s("qt_read_v", a.dg(Store.qtGet(a, "read")), a.dg(WIRD_READ_CAP)), Store.qtGet(a, "read"), WIRD_READ_CAP) { Store.qtAdd(a, "read", 1, WIRD_READ_CAP) }, a.lp(bottom = 12))
        box.addView(row(R.drawable.ic_star, "qt_mem", a.s("qt_mem_v", a.dg(Store.qtGet(a, "mem")), a.dg(MEM_CAP)), Store.qtGet(a, "mem"), MEM_CAP) { Store.qtAdd(a, "mem", 1, MEM_CAP) }, a.lp(bottom = 12))
        box.addView(row(R.drawable.ic_repeat, "qt_review", if (Store.qtGet(a, "rev") >= REV_CAP) a.s("qt_rev_done") else a.s("qt_rev_v"), Store.qtGet(a, "rev"), REV_CAP) { Store.qtAdd(a, "rev", 1, REV_CAP) }, a.lp(bottom = 12))
        box.addView(row(R.drawable.ic_headset, "qt_listen", a.s("qt_listen_v", a.dg(Store.qtGet(a, "lis")), a.dg(LIS_CAP)), Store.qtGet(a, "lis"), LIS_CAP) { Store.qtAdd(a, "lis", 5, LIS_CAP) }, a.lp(bottom = 16))

        box.addView(a.text(a.s("qt_cta"), 17f, R.color.on_cta, 2).apply {
            gravity = Gravity.CENTER
            background = a.rounded(a.col(R.color.cta_bg), 28)
            setPadding(a.dp(16), a.dp(15), a.dp(16), a.dp(15))
            pressable()
            setOnClickListener {
                Store.qtAdd(a, "read", WIRD_READ_CAP, WIRD_READ_CAP); Store.qtAdd(a, "mem", MEM_CAP, MEM_CAP)
                Store.qtAdd(a, "rev", 1, REV_CAP); Store.qtAdd(a, "lis", LIS_CAP, LIS_CAP)
                a.openTool("qtrack")
            }
            contentDescription = "qt_cta"
        })
        return box
    }

    private fun row(iconRes: Int, titleKey: String, value: String, cur: Int, cap: Int, click: () -> Unit): View {
        val card = LinearLayout(a).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = a.rounded(a.col(R.color.surface), 24)
            setPadding(a.dp(18), a.dp(14), a.dp(18), a.dp(14))
            pressable()
            setOnClickListener { click(); a.openTool("qtrack") }
            contentDescription = "qt_$titleKey"
        }
        val badge = FrameLayout(a).apply { background = a.rounded(a.col(R.color.nav_sel), 16) }
        badge.addView(a.icon(iconRes, R.color.title_text, 24), FrameLayout.LayoutParams(a.dp(24), a.dp(24), Gravity.CENTER))
        card.addView(badge, LinearLayout.LayoutParams(a.dp(48), a.dp(48)))
        val t = LinearLayout(a).apply { orientation = LinearLayout.VERTICAL }
        t.addView(a.text(a.s(titleKey), 15f, R.color.text, 2))
        t.addView(a.text(value, 13f, R.color.text_dim), a.lp(top = 3))
        card.addView(t, LinearLayout.LayoutParams(0, -2, 1f).apply { marginStart = a.dp(12); marginEnd = a.dp(6) })
        val bar = object : View(a) {
            override fun onDraw(c: Canvas) {
                val p1 = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = a.col(R.color.track) }
                val p2 = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = a.col(R.color.cta_bg) }
                val h = a.dp(6).toFloat()
                val y = (height - h) / 2
                c.drawRoundRect(RectF(0f, y, width.toFloat(), y + h), h / 2, h / 2, p1)
                val w = width * (cur.toFloat() / cap).coerceIn(0f, 1f)
                if (w > 0) c.drawRoundRect(RectF(width - w, y, width.toFloat(), y + h), h / 2, h / 2, p2)
            }
        }
        card.addView(bar, LinearLayout.LayoutParams(a.dp(58), a.dp(24)))
        return card
    }
}
