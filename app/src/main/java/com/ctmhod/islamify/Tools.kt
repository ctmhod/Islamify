package com.ctmhod.islamify

import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView

/** The tools tab: a grid of feature cards; each card opens its page inside the tab (the blur tab bar
 *  stays visible, per the approved mockups), with a back arrow returning to the grid. Settings opens
 *  from the gear on the grid's start edge. */
class ToolsTab(val a: MainActivity) {

    fun view(): View {
        val scr = a.toolScreen
        return when (scr) {
            null -> grid()
            "settings" -> page("settings") { SettingsPage(a).body() }
            "qibla" -> QiblaPage(a).view()
            "set_adhkar" -> page("cs_adhkar", null, "settings") { SettingsPage(a).body() }
            "set_quran" -> page("cs_quran", null, "settings") { SettingsPage(a).body() }
            "set_prayer" -> page("cs_prayer", null, "settings") { SettingsPage(a).body() }
            "set_fast" -> page("cs_fast", null, "settings") { SettingsPage(a).body() }
            "atrack" -> AzkarTrackerPage(a).view()
            "ptrack" -> PrayerTrackerPage(a).view()
            "qtrack" -> QuranTrackerPage(a).view()
            "fasting" -> FastingPage(a).view()
            "listen" -> ListenPage(a).view()
            "tasbih" -> TasbihPage(a).view()
            "pmode" -> PrayerModePage(a).view()
            else -> ExtrasPage(a).view()
        }
    }

    /** Wraps a sub-page so it scrolls without a scrollbar and keeps the blur tab bar snapshot fresh. */
    private fun wrap(inner: LinearLayout): View {
        val sv = ScrollView(a).apply { isFillViewport = true; clipToPadding = false; isVerticalScrollBarEnabled = false }
        sv.addView(inner, FrameLayout.LayoutParams(-1, -2))
        a.blurOnScroll(sv)
        return sv
    }

    /** A sub-page: title row with the back arrow on the end edge, then the page body. */
    fun page(titleKey: String, body: () -> View): View = page(titleKey, null, null, body)
    fun page(titleKey: String, sub: String?, body: () -> View): View = page(titleKey, sub, null, body)

    /** [backTo] is the screen the back arrow returns to; null returns to the tools grid. */
    fun page(titleKey: String, sub: String?, backTo: String?, body: () -> View): View {
        // the header stays pinned; only the body scrolls (the back arrow is always reachable)
        val root = LinearLayout(a).apply { orientation = LinearLayout.VERTICAL; setPadding(a.dp(20), a.dp(52), a.dp(20), 0) }
        root.addView(backHeader(a.s(titleKey), sub, backTo), a.lp(bottom = 20))
        val inner = LinearLayout(a).apply { orientation = LinearLayout.VERTICAL; setPadding(0, 0, 0, a.dp(120)) }
        inner.addView(body())
        val sv = ScrollView(a).apply { isFillViewport = true; clipToPadding = false; isVerticalScrollBarEnabled = false }
        sv.addView(inner, FrameLayout.LayoutParams(-1, -2))
        a.blurOnScroll(sv)
        root.addView(sv, LinearLayout.LayoutParams(-1, 0, 1f))
        return root
    }

    /** Title on the start side, round back button on the end side (matches the feature mockups). */
    fun backHeader(title: String, sub: String? = null, backTo: String? = null): View {
        val row = LinearLayout(a).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        val col = LinearLayout(a).apply { orientation = LinearLayout.VERTICAL }
        col.addView(a.text(title, 34f, R.color.title_text, 2))
        if (sub != null) col.addView(a.text(sub, 14f, R.color.text_dim), a.lp(top = 4))
        row.addView(col, LinearLayout.LayoutParams(0, -2, 1f))
        val back = circleButton(a, R.drawable.ic_back, R.color.surface, R.color.title_text, 48).apply {
            contentDescription = "tools_back"
            setOnClickListener { a.openTool(backTo) }
        }
        row.addView(back, LinearLayout.LayoutParams(a.dp(48), a.dp(48)).apply { marginStart = a.dp(12) })
        return row
    }

    private fun grid(): View {
        val root = LinearLayout(a).apply { orientation = LinearLayout.VERTICAL; setPadding(a.dp(20), a.dp(52), a.dp(20), a.dp(120)) }
        // title + settings gear on the end edge
        val top = LinearLayout(a).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        top.addView(a.text(a.s("tools"), 34f, R.color.title_text, 2), LinearLayout.LayoutParams(0, -2, 1f))
        val gear = circleButton(a, R.drawable.ic_settings, R.color.surface, R.color.title_text, 48).apply {
            contentDescription = "tools_settings"
            setOnClickListener { a.openTool("settings") }
        }
        top.addView(gear, LinearLayout.LayoutParams(a.dp(48), a.dp(48)))
        root.addView(top, a.lp(bottom = 24))

        // trackers first (adhkar, prayer, quran, fasting), then the rest
        val cards = listOf(
            Quint(R.drawable.ic_adhkar, "tool_atrack", "tool_atrack_sub", "atrack"),
            Quint(R.drawable.ic_prayer, "tool_ptrack", "tool_ptrack_sub", "ptrack"),
            Quint(R.drawable.ic_quran, "tool_qtrack", "tool_qtrack_sub", "qtrack"),
            Quint(R.drawable.ic_moon_stars, "tool_fasting", "tool_fasting_sub", "fasting"),
            Quint(R.drawable.ic_compass, "tool_qibla", "tool_qibla_sub", "qibla"),
            Quint(R.drawable.ic_headset, "tool_listen", "tool_listen_sub", "listen"),
            Quint(R.drawable.ic_adhkar, "tool_tasbih", "tool_tasbih_sub", "tasbih"),
            Quint(R.drawable.ic_bell_off, "tool_pmode", "tool_pmode_sub", "pmode"),
            Quint(R.drawable.ic_phone, "tool_extras", "tool_extras_sub", "extras"),
        )
        for (c in cards) root.addView(card(c.icon, a.s(c.title), a.s(c.sub)) { a.openTool(c.id) }, a.lp(bottom = 14))
        return wrap(root)
    }

    private data class Quint(val icon: Int, val title: String, val sub: String, val id: String)

    /** One grid card: icon in a lime square on the start side, title + subtitle, chevron on the end side. */
    private fun card(iconRes: Int, title: String, sub: String, click: () -> Unit): View {
        val card = LinearLayout(a).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = a.rounded(a.col(R.color.surface), 28)
            setPadding(a.dp(18), a.dp(18), a.dp(18), a.dp(18))
            pressable()
            setOnClickListener { click() }
        }
        val badge = FrameLayout(a).apply { background = a.rounded(a.col(R.color.nav_sel), 16) }
        badge.addView(a.icon(iconRes, R.color.title_text, 26), FrameLayout.LayoutParams(a.dp(26), a.dp(26), Gravity.CENTER))
        card.addView(badge, LinearLayout.LayoutParams(a.dp(52), a.dp(52)))
        val titles = LinearLayout(a).apply { orientation = LinearLayout.VERTICAL }
        titles.addView(a.text(title, 18f, R.color.text, 2))
        titles.addView(a.text(sub, 13f, R.color.text_dim), a.lp(top = 4))
        card.addView(titles, LinearLayout.LayoutParams(0, -2, 1f).apply { marginStart = a.dp(14); marginEnd = a.dp(8) })
        card.addView(a.icon(R.drawable.ic_chevron, R.color.text_dim, 22))
        return card
    }
}
