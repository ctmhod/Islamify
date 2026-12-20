package com.ctmhod.islamify

import android.content.Context
import android.icu.util.ULocale

/** Umm al-Qura Hijri calendar helpers shared by the page headers and the fasting logic. */
object Hijri {
    private fun cal(): android.icu.util.Calendar =
        android.icu.util.Calendar.getInstance(ULocale("en@calendar=islamic-umalqura;numbers=latn"))

    /** [year, month (0-based), day-of-month] for [now]. */
    fun ymd(now: Long): IntArray {
        val c = cal(); c.timeInMillis = now
        return intArrayOf(
            c.get(android.icu.util.Calendar.YEAR),
            c.get(android.icu.util.Calendar.MONTH),
            c.get(android.icu.util.Calendar.DAY_OF_MONTH)
        )
    }

    fun isRamadan(now: Long) = ymd(now)[1] == 8
    fun isWhiteDay(now: Long) = ymd(now)[2] in 13..15

    /** Days until the next white day (0 when today is one), -1 when none found. */
    fun daysToWhiteDay(now: Long): Int {
        val c = cal(); c.timeInMillis = now
        for (off in 0..40) {
            if (c.get(android.icu.util.Calendar.DAY_OF_MONTH) in 13..15) return off
            c.add(android.icu.util.Calendar.DAY_OF_YEAR, 1)
        }
        return -1
    }

    /** Days until Ramadan 1st (0 when already in Ramadan), -1 when none found. */
    fun daysToRamadan(now: Long): Int {
        val c = cal(); c.timeInMillis = now
        if (c.get(android.icu.util.Calendar.MONTH) == 8) return 0
        for (off in 1..400) {
            c.add(android.icu.util.Calendar.DAY_OF_YEAR, 1)
            if (c.get(android.icu.util.Calendar.MONTH) == 8) return off
        }
        return -1
    }

    /** The Hijri date line under page headers, e.g. "Tuesday 21 Rabi al-Thani 1448". */
    fun line(c: Context, now: Long = System.currentTimeMillis()): String = try {
        val loc = ULocale("${Store.lang(c)}@calendar=islamic-umalqura;numbers=latn")
        val ic = android.icu.util.Calendar.getInstance(loc); ic.timeInMillis = now
        val df = android.icu.text.SimpleDateFormat("EEEE d MMMM y", loc); df.calendar = ic
        c.dg(df.format(java.util.Date(now)))
    } catch (e: Throwable) { ErrorLog.write(c, "hijri", e); "" }

    /** The Hijri day on its own, without the weekday: "12 Rajab 1448". */
    fun day(c: Context, now: Long = System.currentTimeMillis()): String = try {
        val loc = ULocale("${Store.lang(c)}@calendar=islamic-umalqura;numbers=latn")
        val ic = android.icu.util.Calendar.getInstance(loc); ic.timeInMillis = now
        val df = android.icu.text.SimpleDateFormat("d MMMM y", loc); df.calendar = ic
        c.dg(df.format(java.util.Date(now)))
    } catch (e: Throwable) { "" }

    /** Millis (noon local) of a Hijri date; [m] is 1-based. Used by the debug QA hook. */
    fun millisOf(y: Int, m: Int, d: Int): Long {
        val c = cal(); c.set(y, m - 1, d, 12, 0); return c.timeInMillis
    }
}
