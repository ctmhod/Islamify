package com.ctmhod.islamify

import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout

/** Prayer mode (quiet mode): schedule silent/vibrate during prayers. The schedule itself is applied
 *  by PrayerModeReceiver via alarms; this page is the controls. */
class PrayerModePage(val a: MainActivity) {
    fun view(): View = ToolsTab(a).page("tool_pmode") { body() }

    private fun body(): View {
        PrayerModeCtl.reschedule(a)
        val box = LinearLayout(a).apply { orientation = LinearLayout.VERTICAL }

        // master card
        val on = Store.pmOn(a)
        val master = LinearLayout(a).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = a.rounded(a.col(R.color.card_b), 28)
            setPadding(a.dp(22), a.dp(18), a.dp(22), a.dp(18))
        }
        val badge = FrameLayout(a).apply { background = a.rounded(a.col(R.color.lime), 16) }
        badge.addView(a.icon(R.drawable.ic_bell_off, R.color.accent, 24), FrameLayout.LayoutParams(a.dp(24), a.dp(24), Gravity.CENTER))
        master.addView(badge, LinearLayout.LayoutParams(a.dp(48), a.dp(48)))
        val t = LinearLayout(a).apply { orientation = LinearLayout.VERTICAL }
        t.addView(a.text(a.s("pm_title"), 18f, R.color.on_accent, 2))
        t.addView(a.text(a.s("pm_desc"), 13f, R.color.on_accent, 1), a.lp(top = 3))
        master.addView(t, LinearLayout.LayoutParams(0, -2, 1f).apply { marginStart = a.dp(14); marginEnd = a.dp(10) })
        master.addView(toggle(on, R.color.lime, R.color.on_lime) { Store.setPmOn(a, it); PrayerModeCtl.reschedule(a) })
        box.addView(master, a.lp(bottom = 16))

        // per-prayer toggles
        val card = LinearLayout(a).apply {
            orientation = LinearLayout.VERTICAL
            background = a.rounded(a.col(R.color.surface), 28)
            setPadding(a.dp(22), a.dp(8), a.dp(22), a.dp(8))
        }
        val plist = Prayer.day(a).list()
        for ((i, kt) in plist.withIndex()) {
            val (k, t) = kt
            val row = LinearLayout(a).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(0, a.dp(12), 0, a.dp(12)) }
            val tx = LinearLayout(a).apply { orientation = LinearLayout.VERTICAL }
            tx.addView(a.text(a.s(k), 16f, R.color.text, 2))
            tx.addView(a.text(a.fmtClock(t), 13f, R.color.text_dim), a.lp(top = 2))
            row.addView(tx, LinearLayout.LayoutParams(0, -2, 1f))
            row.addView(toggle(Store.pmPrayer(a, k)) { Store.setPmPrayer(a, k, it); PrayerModeCtl.reschedule(a) })
            card.addView(row)
            if (i < plist.size - 1) card.addView(View(a).apply { setBackgroundColor(a.col(R.color.track)); layoutParams = LinearLayout.LayoutParams(-1, a.dp(1)) })
        }
        box.addView(card, a.lp(bottom = 16))

        // duration
        val dur = LinearLayout(a).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = a.rounded(a.col(R.color.surface), 24)
            setPadding(a.dp(20), a.dp(14), a.dp(20), a.dp(14))
        }
        val dt = LinearLayout(a).apply { orientation = LinearLayout.VERTICAL }
        dt.addView(a.text(a.s("pm_dur"), 16f, R.color.text, 2))
        dt.addView(a.text(a.s("pm_dur_sub"), 13f, R.color.text_dim), a.lp(top = 2))
        dur.addView(dt, LinearLayout.LayoutParams(0, -2, 1f))
        val cur = Store.pmMins(a)
        dur.addView(a.text("-", 22f, R.color.title_text, 2).apply { pressable(); setOnClickListener { Store.setPmMins(a, cur - 5); PrayerModeCtl.reschedule(a); a.openTool("pmode") }; contentDescription = "pm_minus" }, LinearLayout.LayoutParams(a.dp(40), -2).apply { gravity = Gravity.CENTER })
        dur.addView(a.text(a.s("dur_m", a.dg(cur)), 16f, R.color.text, 2).apply { gravity = Gravity.CENTER }, LinearLayout.LayoutParams(a.dp(76), -2))
        dur.addView(a.text("+", 22f, R.color.title_text, 2).apply { pressable(); setOnClickListener { Store.setPmMins(a, cur + 5); PrayerModeCtl.reschedule(a); a.openTool("pmode") }; contentDescription = "pm_plus" }, LinearLayout.LayoutParams(a.dp(40), -2).apply { gravity = Gravity.CENTER })
        box.addView(dur, a.lp(bottom = 16))

        // mode choice
        val mode = LinearLayout(a).apply {
            orientation = LinearLayout.VERTICAL
            background = a.rounded(a.col(R.color.surface), 24)
            setPadding(a.dp(20), a.dp(16), a.dp(20), a.dp(16))
        }
        mode.addView(a.text(a.s("pm_mode"), 16f, R.color.text, 2), a.lp(bottom = 10))
        val chips = LinearLayout(a).apply { orientation = LinearLayout.HORIZONTAL }
        for (m in listOf(0 to "silent", 1 to "vibrate")) {
            val sel = Store.pmMode(a) == m.first
            chips.addView(a.text(a.s("pm_mode_" + m.second), 14f, if (sel) R.color.on_accent else R.color.text_dim, 2).apply {
                background = a.rounded(a.col(if (sel) R.color.accent else R.color.track), 18)
                setPadding(a.dp(16), a.dp(9), a.dp(16), a.dp(9))
                pressable()
                setOnClickListener { Store.setPmMode(a, m.first); PrayerModeCtl.reschedule(a); a.openTool("pmode") }
                contentDescription = "pm_mode_" + m.second
            }, LinearLayout.LayoutParams(-2, -2).apply { marginEnd = a.dp(10) })
        }
        mode.addView(chips)
        box.addView(mode, a.lp(bottom = 16))

        // DND permission
        val nm = a.getSystemService(android.app.Activity.NOTIFICATION_SERVICE) as android.app.NotificationManager
        if (!nm.isNotificationPolicyAccessGranted) {
            val dnd = LinearLayout(a).apply {
                orientation = LinearLayout.VERTICAL
                background = a.rounded(a.col(R.color.surface), 24)
                setPadding(a.dp(20), a.dp(16), a.dp(20), a.dp(18))
            }
            val hdr = LinearLayout(a).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
            val ib = FrameLayout(a).apply { background = a.rounded(a.col(R.color.nav_sel), 16) }
            ib.addView(a.icon(R.drawable.ic_info, R.color.title_text, 22), FrameLayout.LayoutParams(a.dp(22), a.dp(22), Gravity.CENTER))
            hdr.addView(ib, LinearLayout.LayoutParams(a.dp(44), a.dp(44)))
            hdr.addView(a.text(a.s("pm_dnd"), 16f, R.color.text, 2), LinearLayout.LayoutParams(0, -2, 1f).apply { marginStart = a.dp(12) })
            dnd.addView(hdr, a.lp(bottom = 10))
            dnd.addView(a.text(a.s("pm_dnd_btn"), 15f, R.color.on_cta, 2).apply {
                gravity = Gravity.CENTER
                background = a.rounded(a.col(R.color.cta_bg), 22)
                setPadding(a.dp(14), a.dp(12), a.dp(14), a.dp(12))
                pressable()
                setOnClickListener {
                    try { a.startActivity(android.content.Intent(android.provider.Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS)) }
                    catch (e: Throwable) {
                        try { a.startActivity(android.content.Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS).setData(android.net.Uri.parse("package:" + a.packageName))) } catch (e2: Throwable) {}
                    }
                }
                contentDescription = "pm_dnd_btn"
            })
            box.addView(dnd)
        }
        return box
    }

    private fun toggle(on: Boolean, onTrack: Int = R.color.cta_bg, onKnob: Int = R.color.on_accent, set: (Boolean) -> Unit): View {
        val trackW = a.dp(48); val trackH = a.dp(28); val knob = a.dp(22)
        val f = FrameLayout(a).apply {
            background = GradientDrawable().apply { setColor(a.col(if (on) onTrack else R.color.track)); cornerRadius = trackH / 2f }
            pressable()
        }
        val k = View(a).apply { background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(a.col(if (on) onKnob else R.color.text_dim)) } }
        f.addView(k, FrameLayout.LayoutParams(knob, knob).apply { gravity = Gravity.CENTER_VERTICAL or if (on) Gravity.END else Gravity.START; marginStart = a.dp(3); marginEnd = a.dp(3) })
        f.layoutParams = LinearLayout.LayoutParams(trackW, trackH)
        f.setOnClickListener { set(!on); a.openTool("pmode") }
        f.contentDescription = "tgl_pmode"
        return f
    }
}
