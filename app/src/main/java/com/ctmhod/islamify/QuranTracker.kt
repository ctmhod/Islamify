package com.ctmhod.islamify

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout

/** Quran tracker: daily wird across reading (pages), memorization (verses), review and listening
 *  (minutes), with a streak. Each row is a manual checkbox; the CTA ticks all. */
/** Daily reading-goal pages; shared by the tracker page and the wird widget. */
class QuranTrackerPage(val a: MainActivity) {
    private val icons = mapOf("read" to R.drawable.ic_book_open, "mem" to R.drawable.ic_star, "rev" to R.drawable.ic_repeat, "lis" to R.drawable.ic_headset)
    private val titles = mapOf("read" to "qt_read", "mem" to "qt_mem", "rev" to "qt_review", "lis" to "qt_listen")

    fun view(): View { ListenCtl.flushWird(a); return ToolsTab(a).page("tool_qtrack") { body() } }

    private fun cur(k: String) = Store.qtGet(a, k).coerceAtMost(Store.wirdAmt(a, k))
    private fun valueText(k: String) = a.dg(Store.wirdAmt(a, k)) + " " + a.s("qt_unit_$k")

    private fun editSheet() {
        Sheet.open(a, a.s("qt_edit")) { sheet, close ->
            sheet.addView(a.text(a.s("qt_edit_sub"), 14f, R.color.text_dim), a.lp(bottom = 14))
            val box = LinearLayout(a).apply { orientation = LinearLayout.VERTICAL }
            sheet.addView(Sheet.scroll(a, box, 400))
            fun build() {
                box.removeAllViews()
                for (k in Store.WIRD_KEYS) {
                    val on = Store.wirdOn(a, k)
                    val card = LinearLayout(a).apply {
                        orientation = LinearLayout.VERTICAL
                        background = a.rounded(a.col(R.color.surface_soft), 22)
                        setPadding(a.dp(14), a.dp(10), a.dp(14), a.dp(10))
                    }
                    val r = LinearLayout(a).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
                    val badge = FrameLayout(a).apply { background = a.rounded(a.col(R.color.nav_sel), 14) }
                    badge.addView(a.icon(icons[k]!!, R.color.title_text, 20), FrameLayout.LayoutParams(a.dp(20), a.dp(20), Gravity.CENTER))
                    r.addView(badge, LinearLayout.LayoutParams(a.dp(40), a.dp(40)))
                    val t = LinearLayout(a).apply { orientation = LinearLayout.VERTICAL }
                    t.addView(a.text(a.s(titles[k]!!), 15f, R.color.text, 2))
                    t.addView(a.text(a.s("qt_by_$k"), 12f, R.color.text_dim), a.lp(top = 2))
                    r.addView(t, LinearLayout.LayoutParams(0, -2, 1f).apply { marginStart = a.dp(10); marginEnd = a.dp(6) })
                    val pill = a.settingsPill(on)
                    pill.isClickable = true; pill.contentDescription = "wird_${k}_switch"
                    pill.setOnClickListener { Store.setWirdOn(a, k, !on); build() }
                    r.addView(pill, LinearLayout.LayoutParams(a.dp(56), a.dp(32)).apply { marginStart = a.dp(10) })
                    card.addView(r)
                    if (on) {
                        fun stepBtn(label: String, d: Int) = a.text(label, 20f, R.color.title_text, 2).apply {
                            gravity = Gravity.CENTER; background = a.rounded(a.col(R.color.nav_sel), 16); pressable()
                            setOnClickListener { Store.setWirdAmt(a, k, Store.wirdAmt(a, k) + d * Store.wirdStep(k)); build() }
                            contentDescription = "wird_${k}_" + (if (d > 0) "plus" else "minus")
                        }
                        val st = LinearLayout(a).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER }
                        st.addView(stepBtn("\u2212", -1), LinearLayout.LayoutParams(a.dp(36), a.dp(36)))
                        st.addView(a.text(a.dg(Store.wirdAmt(a, k)) + " " + a.s("qt_unit_$k"), 15f, R.color.title_text, 2).apply { gravity = Gravity.CENTER; minWidth = a.dp(90) })
                        st.addView(stepBtn("+", 1), LinearLayout.LayoutParams(a.dp(36), a.dp(36)))
                        card.addView(st, a.lp(top = 8))
                    }
                    box.addView(card, a.lp(bottom = 10))
                }
            }
            build()
            sheet.addView(Sheet.button(a, a.s("qt_save"), true) { close(); a.openTool("qtrack") }.apply { contentDescription = "wird_save" }, a.lp(top = 6))
        }
    }

    private fun body(): View {
        val box = LinearLayout(a).apply { orientation = LinearLayout.VERTICAL }
        val on = Store.wirdEnabled(a)
        val done = on.count { Store.qtGet(a, it) >= Store.wirdAmt(a, it) }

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
                if (done > 0) c.drawArc(o, -90f, 360f * done / on.size.coerceAtLeast(1), false, p2)
                val tp = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = a.col(R.color.lime); textSize = a.dp(20).toFloat(); textAlign = Paint.Align.CENTER; typeface = Fonts.bold(a) }
                val tp2 = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = a.col(R.color.on_accent); textSize = a.dp(11).toFloat(); textAlign = Paint.Align.CENTER; typeface = Fonts.regular(a) }
                c.drawText(a.dg(done) + "/" + a.dg(on.size), width / 2f, height / 2f + a.dp(2), tp)
                c.drawText(a.s("pt_ring_today"), width / 2f, height / 2f + a.dp(18), tp2)
            }
        }
        hero.addView(ring, LinearLayout.LayoutParams(a.dp(96), a.dp(96)))
        box.addView(hero, a.lp(bottom = 16))

        box.addView(Sheet.button(a, "\u270E  " + a.s("qt_edit"), false) { editSheet() }.apply { contentDescription = "qt_edit" }, a.lp(bottom = 14))
        box.addView(a.text(a.s("qt_today"), 15f, R.color.text_dim), a.lp(bottom = 8))
        if (on.isEmpty()) box.addView(a.text(a.s("qt_none"), 15f, R.color.text_dim), a.lp(bottom = 16))
        for (k in on) box.addView(row(icons[k]!!, titles[k]!!, valueText(k), cur(k), Store.wirdAmt(a, k)) { Store.qtSet(a, k, if (Store.qtGet(a, k) >= Store.wirdAmt(a, k)) 0 else Store.wirdAmt(a, k)); a.openTool("qtrack") }, a.lp(bottom = 12))
        if (on.isNotEmpty()) box.addView(a.text(a.s("qt_cta"), 17f, R.color.on_cta, 2).apply {
            gravity = Gravity.CENTER
            background = a.rounded(a.col(R.color.cta_bg), 28)
            setPadding(a.dp(16), a.dp(15), a.dp(16), a.dp(15))
            pressable()
            setOnClickListener {
                for (k in on) Store.qtAdd(a, k, Store.wirdAmt(a, k), Store.wirdAmt(a, k))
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
            setOnClickListener { click() }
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
                val d = cur >= cap
                val r = Math.min(width, height) / 2f - a.dp(2)
                val cx = width / 2f; val cy = height / 2f
                if (d) {
                    c.drawCircle(cx, cy, r, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = a.col(R.color.cta_bg) })
                    val pk = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = a.col(R.color.on_cta); style = Paint.Style.STROKE; strokeWidth = a.dp(3).toFloat(); strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND }
                    val path = android.graphics.Path()
                    path.moveTo(cx - r * 0.45f, cy); path.lineTo(cx - r * 0.1f, cy + r * 0.38f); path.lineTo(cx + r * 0.48f, cy - r * 0.35f)
                    c.drawPath(path, pk)
                } else {
                    c.drawCircle(cx, cy, r, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = a.col(R.color.track); style = Paint.Style.STROKE; strokeWidth = a.dp(3).toFloat() })
                }
            }
        }
        bar.contentDescription = "wird_check_" + (if (cur >= cap) "on" else "off")
        card.addView(bar, LinearLayout.LayoutParams(a.dp(34), a.dp(34)))
        return card
    }
}
