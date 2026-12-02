package com.ctmhod.islamify

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout

/** Digital tasbih: a big ring counter with a target, dhikr chips, vibration/sound feedback,
 *  per-day totals and session numbering. */
class TasbihPage(val a: MainActivity) {
    // the exact 6 adhkar he picked - never reword
    private val DHIKR = listOf(
        "سبحان الله", "الحمد لله", "الله أكبر",
        "استغفر الله", "لا إله إلا الله", "اللهم صل وسلم على سيدنا محمد",
    )
    private val TARGETS = listOf(33, 100, 1000, 0) // 0 = free

    fun view(): View = ToolsTab(a).page("tool_tasbih") { body() }

    private fun body(): View {
        val box = LinearLayout(a).apply { orientation = LinearLayout.VERTICAL }

        // one wide tile shows the picked dhikr; tapping it opens the picker sheet
        val sel = Store.tbDhikr(a).coerceIn(0, DHIKR.lastIndex)
        box.addView(LinearLayout(a).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            background = a.rounded(a.col(R.color.surface), 20)
            setPadding(a.dp(16), a.dp(12), a.dp(16), a.dp(12))
            pressable()
            setOnClickListener { dhikrPicker() }
            addView(a.text(DHIKR[sel], 17f, R.color.title_text, 2).apply { gravity = Gravity.CENTER })
            addView(a.text(a.s("tb_change"), 12f, R.color.text_dim).apply { gravity = Gravity.CENTER }, a.lp(top = 2))
        }, a.lp(bottom = 16))

        // counter card
        // the counter card itself is the tap target - nothing else on the page counts
        val card = LinearLayout(a).apply {
            orientation = LinearLayout.VERTICAL
            background = a.rounded(a.col(R.color.surface), 28)
            setPadding(a.dp(22), a.dp(18), a.dp(22), a.dp(22))
            pressable()
            setOnClickListener { tick() }
        }
        val meta = LinearLayout(a).apply { orientation = LinearLayout.HORIZONTAL }
        val left = LinearLayout(a).apply { orientation = LinearLayout.VERTICAL }
        left.addView(a.text(a.s("tb_session") + " " + a.dg(Store.tbSession(a)), 13f, R.color.text_dim))
        meta.addView(left, LinearLayout.LayoutParams(0, -2, 1f))
        val right = LinearLayout(a).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.END }
        right.addView(a.text(a.s("tb_today_total"), 15f, R.color.text, 2))
        // setPaddingRelative: plain setPadding(left,...) lands on the outer edge in RTL,
        // so the count sat flush against the label in Arabic
        right.addView(a.text(a.s("tb_count_w", a.dg(Store.tbToday(a))), 14f, R.color.title_text, 2).apply { setPaddingRelative(a.dp(8), 0, 0, 0) })
        meta.addView(right)
        card.addView(meta, a.lp(bottom = 8))

        val target = Store.tbTarget(a)
        val count = Store.tbCount(a)
        val ring = object : View(a) {
            private val pBg = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND }
            private val pFg = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND }
            private val oval = RectF()
            override fun onDraw(c: Canvas) {
                val m = a.dp(14).toFloat()
                val w = width - 2 * m
                oval.set(m, m, m + w, m + w)
                pBg.color = a.col(R.color.track); pBg.strokeWidth = a.dp(10).toFloat()
                pFg.color = a.col(R.color.cta_bg); pFg.strokeWidth = a.dp(10).toFloat()
                c.drawArc(oval, 0f, 360f, false, pBg)
                if (target > 0) {
                    val frac = (count % target).toFloat() / target
                    if (count > 0 && frac == 0f) c.drawArc(oval, -90f, 360f, false, pFg)
                    else if (frac > 0f) c.drawArc(oval, -90f, frac * 360f, false, pFg)
                }
            }
        }
        val ringWrap = FrameLayout(a)
        ringWrap.addView(ring, FrameLayout.LayoutParams(-1, -1))
        val center = LinearLayout(a).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER }
        center.addView(a.text(a.dg(count), 52f, R.color.title_text, 2).apply { gravity = Gravity.CENTER })
        if (target > 0) center.addView(a.text(a.s("tb_of", a.dg(target)), 15f, R.color.text_dim).apply { gravity = Gravity.CENTER }, a.lp(top = 6))
        ringWrap.addView(center, FrameLayout.LayoutParams(-1, -1))
        card.addView(ringWrap, LinearLayout.LayoutParams(a.dp(230), a.dp(230)).apply { gravity = Gravity.CENTER_HORIZONTAL })

        box.addView(card, a.lp(bottom = 14))

        // target picker
        val goalCard = LinearLayout(a).apply {
            orientation = LinearLayout.VERTICAL
            background = a.rounded(a.col(R.color.surface), 28)
            setPadding(a.dp(22), a.dp(16), a.dp(22), a.dp(18))
        }
        goalCard.addView(a.text(a.s("tb_goal"), 17f, R.color.text, 2), a.lp(bottom = 10))
        val row = LinearLayout(a).apply { orientation = LinearLayout.HORIZONTAL }
        for (t in TARGETS) {
            val sel = Store.tbTarget(a) == t
            row.addView(a.text(if (t == 0) "∞" else a.dg(t), 15f, if (sel) R.color.on_accent else R.color.text, 2).apply {
                gravity = Gravity.CENTER
                background = a.rounded(a.col(if (sel) R.color.accent else R.color.surface_soft), 22)
                setPadding(0, a.dp(10), 0, a.dp(10))
                pressable()
                setOnClickListener { Store.setTbTarget(a, t); a.openTool("tasbih") }
            }, LinearLayout.LayoutParams(0, -2, 1f).apply { marginEnd = a.dp(8) })
        }
        goalCard.addView(row)
        box.addView(goalCard, a.lp(bottom = 14))

        // feedback toggles
        val fb = LinearLayout(a).apply {
            orientation = LinearLayout.VERTICAL
            background = a.rounded(a.col(R.color.surface), 28)
            setPadding(a.dp(22), a.dp(8), a.dp(22), a.dp(8))
        }
        fb.addView(toggleRow(R.drawable.ic_vibrate, "tb_vibrate", Store.tbVib(a)) { Store.setTbVib(a, it) })
        fb.addView(toggleRow(R.drawable.ic_volume, "tb_sound", Store.tbSound(a)) { Store.setTbSound(a, it) })
        box.addView(fb, a.lp(bottom = 14))

        // history + reset
        val btns = LinearLayout(a).apply { orientation = LinearLayout.HORIZONTAL }
        btns.addView(a.text(a.s("tb_log"), 16f, R.color.title_text, 2).apply {
            gravity = Gravity.CENTER
            background = a.rounded(a.col(R.color.nav_sel), 28)
            setPadding(0, a.dp(14), 0, a.dp(14))
            pressable()
            setOnClickListener { showLog() }
        }, LinearLayout.LayoutParams(0, -2, 1f).apply { marginEnd = a.dp(10) })
        btns.addView(a.text(a.s("tb_reset"), 16f, R.color.title_text, 2).apply {
            gravity = Gravity.CENTER
            background = a.rounded(a.col(R.color.surface), 28)
            setPadding(0, a.dp(14), 0, a.dp(14))
            pressable()
            setOnClickListener { Store.tbReset(a); a.openTool("tasbih") }
        }, LinearLayout.LayoutParams(0, -2, 1f))
        box.addView(btns)
        return box
    }

    private fun dhikrPicker() {
        Sheet.open(a, a.s("tb_dhikr")) { box, close ->
            val sel = Store.tbDhikr(a).coerceIn(0, DHIKR.lastIndex)
            for (i in DHIKR.indices) {
                box.addView(a.text(DHIKR[i], 16f, if (i == sel) R.color.on_accent else R.color.text, 2).apply {
                    gravity = Gravity.CENTER
                    background = a.rounded(a.col(if (i == sel) R.color.accent else R.color.surface_soft), 20)
                    setPadding(a.dp(16), a.dp(14), a.dp(16), a.dp(14))
                    pressable()
                    setOnClickListener { Store.setTbDhikr(a, i); Store.setTbCount(a, 0); close(); a.openTool("tasbih") }
                }, a.lp(bottom = 8))
            }
        }
    }

    private fun toggleRow(iconRes: Int, key: String, on: Boolean, set: (Boolean) -> Unit): View {
        val row = LinearLayout(a).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(0, a.dp(10), 0, a.dp(10)) }
        val badge = FrameLayout(a).apply { background = a.rounded(a.col(R.color.nav_sel), 14) }
        badge.addView(a.icon(iconRes, R.color.title_text, 20), FrameLayout.LayoutParams(a.dp(20), a.dp(20), Gravity.CENTER))
        row.addView(badge, LinearLayout.LayoutParams(a.dp(40), a.dp(40)))
        row.addView(a.text(a.s(key), 16f, R.color.text, 2), LinearLayout.LayoutParams(0, -2, 1f).apply { marginStart = a.dp(12) })
        row.addView(switch(on) { set(it); a.openTool("tasbih") })
        return row
    }

    private fun switch(on: Boolean, onChange: (Boolean) -> Unit): View {
        val trackW = a.dp(48); val trackH = a.dp(28); val knob = a.dp(22)
        val f = FrameLayout(a).apply {
            background = GradientDrawable().apply {
                setColor(a.col(if (on) R.color.cta_bg else R.color.track))
                cornerRadius = trackH / 2f
            }
            pressable()
        }
        val k = View(a).apply {
            background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(a.col(if (on) R.color.on_cta else R.color.text_dim)) }
        }
        f.addView(k, FrameLayout.LayoutParams(knob, knob).apply {
            gravity = Gravity.CENTER_VERTICAL or if (on) Gravity.END else Gravity.START
            marginStart = a.dp(3); marginEnd = a.dp(3)
        })
        f.layoutParams = LinearLayout.LayoutParams(trackW, trackH)
        f.setOnClickListener { onChange(!on) }
        f.contentDescription = "tgl_tasbih"
        return f
    }

    private fun tick() {
        Store.tbTick(a)
        if (Store.tbVib(a)) {
            val target = Store.tbTarget(a)
            val done = target > 0 && Store.tbCount(a) % target == 0
            // short tap pulse; a firm double buzz when the target completes
            buzz(if (done) longArrayOf(0, 90, 60, 90) else longArrayOf(30))
        }
        if (Store.tbSound(a)) {
            try {
                val tg = android.media.ToneGenerator(android.media.AudioManager.STREAM_MUSIC, 60)
                tg.startTone(android.media.ToneGenerator.TONE_PROP_ACK, 70)
                a.window.decorView.postDelayed({ tg.release() }, 120)
            } catch (e: Throwable) { ErrorLog.write(a, "tasbih", e) }
        }
        a.openTool("tasbih")
    }

    private fun buzz(timings: LongArray) {
        try {
            val v = (if (Build.VERSION.SDK_INT >= 31) a.getSystemService(VibratorManager::class.java)?.defaultVibrator
                else a.getSystemService(Vibrator::class.java)) ?: return
            if (!v.hasVibrator()) return
            if (Build.VERSION.SDK_INT >= 26) v.vibrate(VibrationEffect.createWaveform(timings, -1))
            else { @Suppress("DEPRECATION") v.vibrate(timings[0]) }
        } catch (e: Throwable) { ErrorLog.write(a, "tasbih", e) }
    }

    private fun showLog() {
        Sheet.open(a, a.s("tb_log")) { box, close ->
            var any = false
            for (off in 0..30) {
                val v = a.getSharedPreferences("islamify", 0).getInt("tb_day_" + dayKeyOf(off), 0)
                if (v > 0) {
                    any = true
                    box.addView(a.text(dayLabel(off) + ": " + a.s("tb_count_w", a.dg(v)), 15f, R.color.text), a.lp(bottom = 8))
                }
            }
            if (!any) box.addView(a.text("—", 15f, R.color.text_dim))
            box.addView(Sheet.button(a, a.s("back"), false) { close() }, a.lp(top = 12))
        }
    }

    private fun dayKeyOf(off: Int): String {
        val f = java.text.SimpleDateFormat("yyyyMMdd", java.util.Locale.US)
        return f.format(java.util.Date(System.currentTimeMillis() - off * 86400000L))
    }

    private fun dayLabel(off: Int): String {
        val f = java.text.SimpleDateFormat("EEEE d MMMM", java.util.Locale(Store.lang(a)))
        return a.dg(f.format(java.util.Date(System.currentTimeMillis() - off * 86400000L)))
    }
}
