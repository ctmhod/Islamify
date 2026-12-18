package com.ctmhod.islamify

import android.view.Gravity
import android.graphics.drawable.GradientDrawable
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.view.View
import java.util.Calendar

/** One suggestion shown on the "suggested for you now" card and on the best-now widget.
 *  [intent] is the deep link the card/button starts (a tab, an adhkar type, or a surah). */
class Sug(val caption: String, val icon: Int, val intent: (android.content.Context) -> android.content.Intent)

object Suggest {
    private const val MIN = 60000L

    private fun tabIntent(tab: Int): (android.content.Context) -> android.content.Intent =
        { android.content.Intent(it, MainActivity::class.java).putExtra("tab", tab) }

    private fun adhkar(a: android.content.Context, type: String, preDawn: Boolean): Sug? {
        val total = Store.load(a)[type]!!.size
        val done = Store.doneCount(a, type)
        if (done == total) { Store.markFinished(a, type); return null }
        // a set whose window runs past midnight (evening, sleep) is not offered again before Fajr
        // once it was finished the day before: its counters have already rolled over
        if ((type == "evening" || type == "sleep") && preDawn && Store.finishedYesterday(a, type)) return null
        val key = if (done == 0) "sg_read_$type" else "sg_keep_$type"
        val icon = when (type) {
            "morning" -> R.drawable.ic_sun
            "evening" -> R.drawable.ic_moon
            "sleep" -> R.drawable.ic_moon_stars
            else -> R.drawable.ic_sunrise
        }
        return Sug(a.s(key), icon) { android.content.Intent(it, AdhkarActivity::class.java).putExtra("type", type) }
    }

    fun compute(a: android.content.Context, now: Long = System.currentTimeMillis()): Sug {
        val days = listOf(Prayer.day(a, -1, now), Prayer.day(a, 0, now), Prayer.day(a, 1, now))
        // 1. prayer window: 15 min before until 15 min after; "now" is within 5 min of the time
        for (d in days) for ((k, t) in d.list()) {
            if (now >= t - 15 * MIN && now < t + 15 * MIN) {
                val key = when { now < t - 5 * MIN -> "sg_prep"; now <= t + 5 * MIN -> "sg_now"; else -> "sg_after" }
                return Sug(a.s(key, a.s(k)), R.drawable.ic_prayer, tabIntent(0))
            }
        }
        val wirdOn = Store.remind(a, "quran")
        val m = Store.quranMin(a)
        val cal = Calendar.getInstance()
        val wirdAt = Calendar.getInstance().apply { set(Calendar.HOUR_OF_DAY, m / 60); set(Calendar.MINUTE, m % 60); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0) }.timeInMillis
        val opened = Store.quranOpenedToday(a)
        // 2. daily wird time (only when the Quran reminder is on)
        if (wirdOn && !opened && now >= wirdAt && now < wirdAt + 30 * MIN) {
            return Sug(a.s("sg_wird_now"), R.drawable.ic_quran, tabIntent(2))
        }
        // 3. Friday: Surat Al-Kahf
        if (cal.get(Calendar.DAY_OF_WEEK) == Calendar.FRIDAY && !Store.kahfToday(a)) {
            return Sug(a.s("sg_kahf"), R.drawable.ic_quran) { android.content.Intent(it, QuranActivity::class.java).putExtra("n", 18) }
        }
        // 4. adhkar windows: wake-up an hour before Fajr until five minutes after it, sleep from
        // Isha until Fajr, morning after Fajr until before Asr, evening after Asr until before Fajr.
        // Wake-up wins over sleep before Fajr; sleep wins over evening, since it starts later.
        val d0 = days[1]
        val preDawn = now < d0.fajr
        val wakeUp = now >= d0.fajr - Azkar.WAKE_LEAD_MIN * MIN && now <= d0.fajr + Azkar.WAKE_TAIL_MIN * MIN
        val sleep = now >= d0.isha || preDawn
        val morning = now >= d0.fajr + 15 * MIN && now < d0.asr - 15 * MIN
        val evening = now >= d0.asr + 15 * MIN || now < d0.fajr - 15 * MIN
        if (wakeUp) adhkar(a, "wake_up", false)?.let { return it }
        if (sleep) adhkar(a, "sleep", preDawn)?.let { return it }
        if (morning) adhkar(a, "morning", false)?.let { return it }
        else if (evening) adhkar(a, "evening", preDawn)?.let { return it }
        // 5. wird reminder later in the day, then the Quran as the default
        if (wirdOn && !opened && now >= wirdAt + 30 * MIN) {
            return Sug(a.s("sg_wird_after"), R.drawable.ic_quran, tabIntent(2))
        }
        return Sug(a.s("sg_quran"), R.drawable.ic_quran, tabIntent(2))
    }

    /** Soft square card, dark green like the highlighted section card. */
    fun card(a: MainActivity, s: Sug): View {
        val box = LinearLayout(a).apply {
            orientation = LinearLayout.VERTICAL
            background = a.rounded(a.col(R.color.card_b), 28)
            setPadding(a.dp(14), a.dp(14), a.dp(14), a.dp(14))
            minimumHeight = a.dp(124)
            pressable()
            setOnClickListener { a.startActivity(s.intent(a)) }
        }
        val badge = FrameLayout(a).apply { background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(a.col(R.color.lime)) } }
        badge.addView(a.icon(s.icon, R.color.on_lime, 20), FrameLayout.LayoutParams(a.dp(20), a.dp(20), Gravity.CENTER))
        box.addView(badge, LinearLayout.LayoutParams(a.dp(36), a.dp(36)))
        box.addView(a.text(s.caption, 13f, R.color.on_accent, 2).apply { maxLines = 4 }, a.lp(top = 10))
        return box
    }

    /** Full-width dark-green strip: lime badge at the start, caption centered. */
    fun strip(a: MainActivity, s: Sug): View {
        val box = LinearLayout(a).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            background = a.rounded(a.col(R.color.card_b), 32)
            setPadding(a.dp(18), a.dp(24), a.dp(18), a.dp(20))
            minimumHeight = a.dp(84)
            pressable()
            setOnClickListener { a.startActivity(s.intent(a)) }
        }
        val badge = FrameLayout(a).apply { background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(a.col(R.color.lime)) } }
        badge.addView(a.icon(s.icon, R.color.on_lime, 22), FrameLayout.LayoutParams(a.dp(22), a.dp(22), Gravity.CENTER))
        box.addView(badge, LinearLayout.LayoutParams(a.dp(44), a.dp(44)))
        box.addView(a.text(s.caption, 15f, R.color.on_accent, 2).apply { maxLines = 3; gravity = Gravity.CENTER }, LinearLayout.LayoutParams(0, -2, 1f).apply { marginStart = a.dp(12); marginEnd = a.dp(44) })
        return box
    }
}
