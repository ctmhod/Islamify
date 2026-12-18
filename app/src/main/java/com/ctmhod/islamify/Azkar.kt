package com.ctmhod.islamify

import android.content.Context

/** Which adhkar set belongs to a moment of the day, from the saved city's prayer times:
 *  wake-up from an hour before Fajr until five minutes after it, sleep from Isha until Fajr,
 *  morning from Fajr until Asr, and evening from Asr until Fajr.
 *  The windows overlap by design: wake-up wins over sleep before Fajr, and sleep wins over
 *  evening because it starts later in the night. */
object Azkar {
    const val WAKE_LEAD_MIN = 60L
    const val WAKE_TAIL_MIN = 5L

    fun current(c: Context, now: Long = System.currentTimeMillis()): String {
        val d = Prayer.day(c, 0, now)
        return when {
            now >= d.fajr - WAKE_LEAD_MIN * 60000L && now <= d.fajr + WAKE_TAIL_MIN * 60000L -> "wake_up"
            now >= d.isha || now < d.fajr -> "sleep"
            now < d.asr -> "morning"
            else -> "evening"
        }
    }
}
