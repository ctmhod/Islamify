package com.ctmhod.islamify

import android.content.Context
import java.util.Calendar
import java.util.TimeZone
import kotlin.math.*

/** Prayer times computed on the device (no server). Standard solar formulas. */
class Day(val fajr: Long, val sunrise: Long, val dhuhr: Long, val asr: Long, val maghrib: Long, val isha: Long, val approx: Boolean) {
    fun list() = listOf("fajr" to fajr, "dhuhr" to dhuhr, "asr" to asr, "maghrib" to maghrib, "isha" to isha)
}

object Prayer {
    // method: fajr angle, isha angle (or minutes after maghrib when ishaMin > 0)
    private class M(val fajr: Double, val isha: Double, val ishaMin: Int)
    private fun method(id: String) = when (id) {
        "EGY" -> M(19.5, 17.5, 0)
        "UMQ" -> M(18.5, 0.0, 90)
        "KAR" -> M(18.0, 18.0, 0)
        "ISNA" -> M(15.0, 15.0, 0)
        else -> M(18.0, 17.0, 0)
    }

    fun methodFor(tz: String): String = when {
        tz == "Africa/Cairo" -> "EGY"
        tz in listOf("Asia/Riyadh", "Asia/Dubai", "Asia/Qatar", "Asia/Kuwait", "Asia/Bahrain", "Asia/Muscat") -> "UMQ"
        tz in listOf("Asia/Karachi", "Asia/Kolkata", "Asia/Dhaka") -> "KAR"
        tz.startsWith("America/") -> "ISNA"
        else -> "MWL"
    }

    private fun rad(d: Double) = Math.toRadians(d)
    private fun deg(r: Double) = Math.toDegrees(r)
    private fun fixA(a: Double): Double { var x = a % 360.0; if (x < 0) x += 360.0; return x }
    private fun fixH(a: Double): Double { var x = a % 24.0; if (x < 0) x += 24.0; return x }

    private fun julian(y: Int, m: Int, d: Int): Double {
        var yy = y; var mm = m
        if (mm <= 2) { yy -= 1; mm += 12 }
        val a = floor(yy / 100.0)
        val b = 2 - a + floor(a / 4.0)
        return floor(365.25 * (yy + 4716)) + floor(30.6001 * (mm + 1)) + d + b - 1524.5
    }

    private fun sun(jd: Double): DoubleArray {
        val D = jd - 2451545.0
        val g = fixA(357.529 + 0.98560028 * D)
        val q = fixA(280.459 + 0.98564736 * D)
        val L = fixA(q + 1.915 * sin(rad(g)) + 0.020 * sin(rad(2 * g)))
        val e = 23.439 - 0.00000036 * D
        val ra = fixH(deg(atan2(cos(rad(e)) * sin(rad(L)), cos(rad(L)))) / 15.0)
        val eqt = q / 15.0 - ra
        val decl = deg(asin(sin(rad(e)) * sin(rad(L))))
        return doubleArrayOf(decl, eqt)
    }

    private fun mid(jd: Double, t: Double): Double = fixH(12 - sun(jd + t)[1])

    private fun angleTime(jd: Double, lat: Double, angle: Double, t: Double, ccw: Boolean): Double {
        val decl = sun(jd + t)[0]
        val v = (-sin(rad(angle)) - sin(rad(decl)) * sin(rad(lat))) / (cos(rad(decl)) * cos(rad(lat)))
        if (v < -1 || v > 1) return Double.NaN
        val h = deg(acos(v)) / 15.0
        return mid(jd, t) + (if (ccw) -h else h)
    }

    private fun asrTime(jd: Double, lat: Double, t: Double): Double {
        val decl = sun(jd + t)[0]
        val alt = -deg(atan(1.0 / (1 + tan(rad(abs(lat - decl))))))
        return angleTime(jd, lat, alt, t, false)
    }

    /** Hours of day (local) for the given calendar date. */
    fun compute(y: Int, m: Int, d: Int, lat: Double, lon: Double, tzHours: Double, methodId: String): DoubleArray {
        val mt = method(methodId)
        val jd = julian(y, m, d) - lon / (15.0 * 24.0)
        var t = doubleArrayOf(5 / 24.0, 6 / 24.0, 12 / 24.0, 13 / 24.0, 18 / 24.0, 18 / 24.0)
        var r = DoubleArray(6)
        for (pass in 0 until 2) {
            r[0] = angleTime(jd, lat, mt.fajr, t[0], true)
            r[1] = angleTime(jd, lat, 0.833, t[1], true)
            r[2] = mid(jd, t[2])
            r[3] = asrTime(jd, lat, t[3])
            r[4] = angleTime(jd, lat, 0.833, t[4], false)
            r[5] = if (mt.ishaMin > 0) r[4] + mt.ishaMin / 60.0 else angleTime(jd, lat, mt.isha, t[5], false)
            t = DoubleArray(6) { if (r[it].isNaN()) t[it] else r[it] / 24.0 }
        }
        val adj = tzHours - lon / 15.0
        return DoubleArray(6) { r[it] + adj }
    }

    fun hasLocation(c: Context) = Store.hasCity(c)

    /** Prayer times for the day containing [now] + [dayOffset] days. Falls back to fixed hours without a location. */
    fun day(c: Context, dayOffset: Int = 0, now: Long = System.currentTimeMillis()): Day {
        val tz = TimeZone.getTimeZone(if (Store.hasCity(c)) Store.cityTz(c) else TimeZone.getDefault().id)
        val cal = Calendar.getInstance(tz)
        cal.timeInMillis = now
        cal.add(Calendar.DAY_OF_YEAR, dayOffset)
        cal.set(Calendar.HOUR_OF_DAY, 0); cal.set(Calendar.MINUTE, 0); cal.set(Calendar.SECOND, 0); cal.set(Calendar.MILLISECOND, 0)
        val start = cal.timeInMillis
        fun at(h: Double) = start + (h * 3600000.0).toLong()
        if (!Store.hasCity(c)) {
            return Day(at(5.0), at(6.25), at(12.0), at(15.5), at(18.0), at(19.5), true)
        }
        val noon = Calendar.getInstance(tz).apply { timeInMillis = start + 12 * 3600000L }
        val tzHours = tz.getOffset(noon.timeInMillis) / 3600000.0
        val r = compute(cal.get(Calendar.YEAR), cal.get(Calendar.MONTH) + 1, cal.get(Calendar.DAY_OF_MONTH), Store.cityLat(c), Store.cityLon(c), tzHours, Store.cityMethod(c))
        val fb = doubleArrayOf(5.0, 6.25, 12.0, 15.5, 18.0, 19.5)
        val h = DoubleArray(6) { if (r[it].isNaN()) fb[it] else r[it] }
        return Day(at(h[0]), at(h[1]), at(h[2]), at(h[3]), at(h[4]), at(h[5]), false)
    }

    /** Next prayer after [now]: key and time. */
    fun next(c: Context, now: Long = System.currentTimeMillis()): Pair<String, Long> {
        for (off in 0..1) {
            val d = day(c, off, now)
            for ((k, t) in d.list()) if (t > now) return k to t
        }
        return "fajr" to now + 3600000L
    }
}

class City(val en: String, val ar: String, val lat: Double, val lon: Double, val tz: String)
