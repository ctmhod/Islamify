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

object Cities {
    val all: List<City> = listOf(
        City("Cairo", "القاهرة", 30.0444, 31.2357, "Africa/Cairo"),
        City("Alexandria", "الإسكندرية", 31.2001, 29.9187, "Africa/Cairo"),
        City("Giza", "الجيزة", 30.0131, 31.2089, "Africa/Cairo"),
        City("Mansoura", "المنصورة", 31.0409, 31.3785, "Africa/Cairo"),
        City("Tanta", "طنطا", 30.7865, 31.0004, "Africa/Cairo"),
        City("Asyut", "أسيوط", 27.1809, 31.1837, "Africa/Cairo"),
        City("Luxor", "الأقصر", 25.6872, 32.6396, "Africa/Cairo"),
        City("Aswan", "أسوان", 24.0889, 32.8998, "Africa/Cairo"),
        City("Port Said", "بورسعيد", 31.2653, 32.3019, "Africa/Cairo"),
        City("Suez", "السويس", 29.9668, 32.5498, "Africa/Cairo"),
        City("Hurghada", "الغردقة", 27.2579, 33.8116, "Africa/Cairo"),
        City("Sharm El-Sheikh", "شرم الشيخ", 27.9158, 34.3300, "Africa/Cairo"),
        City("Qalyubia (Banha)", "القليوبية (بنها)", 30.4660, 31.1848, "Africa/Cairo"),
        City("Sharqia (Zagazig)", "الشرقية (الزقازيق)", 30.5877, 31.5020, "Africa/Cairo"),
        City("Monufia (Shibin El Kom)", "المنوفية (شبين الكوم)", 30.5579, 31.0095, "Africa/Cairo"),
        City("Beheira (Damanhur)", "البحيرة (دمنهور)", 31.0341, 30.4682, "Africa/Cairo"),
        City("Kafr El Sheikh", "كفر الشيخ", 31.1107, 30.9388, "Africa/Cairo"),
        City("Damietta", "دمياط", 31.4165, 31.8133, "Africa/Cairo"),
        City("Ismailia", "الإسماعيلية", 30.5965, 32.2715, "Africa/Cairo"),
        City("North Sinai (Arish)", "شمال سيناء (العريش)", 31.1316, 33.7984, "Africa/Cairo"),
        City("South Sinai (El Tor)", "جنوب سيناء (الطور)", 28.2410, 33.6221, "Africa/Cairo"),
        City("Faiyum", "الفيوم", 29.3084, 30.8428, "Africa/Cairo"),
        City("Beni Suef", "بني سويف", 29.0661, 31.0994, "Africa/Cairo"),
        City("Minya", "المنيا", 28.1099, 30.7503, "Africa/Cairo"),
        City("Sohag", "سوهاج", 26.5569, 31.6948, "Africa/Cairo"),
        City("Qena", "قنا", 26.1551, 32.7160, "Africa/Cairo"),
        City("New Valley (Kharga)", "الوادي الجديد (الخارجة)", 25.4514, 30.5464, "Africa/Cairo"),
        City("Matrouh (Marsa Matruh)", "مطروح (مرسى مطروح)", 31.3543, 27.2373, "Africa/Cairo"),
        City("Makkah", "مكة المكرمة", 21.3891, 39.8579, "Asia/Riyadh"),
        City("Madinah", "المدينة المنورة", 24.5247, 39.5692, "Asia/Riyadh"),
        City("Riyadh", "الرياض", 24.7136, 46.6753, "Asia/Riyadh"),
        City("Jeddah", "جدة", 21.4858, 39.1925, "Asia/Riyadh"),
        City("Dammam", "الدمام", 26.4207, 50.0888, "Asia/Riyadh"),
        City("Taif", "الطائف", 21.2854, 40.4183, "Asia/Riyadh"),
        City("Abha", "أبها", 18.2164, 42.5053, "Asia/Riyadh"),
        City("Dubai", "دبي", 25.2048, 55.2708, "Asia/Dubai"),
        City("Abu Dhabi", "أبوظبي", 24.4539, 54.3773, "Asia/Dubai"),
        City("Sharjah", "الشارقة", 25.3463, 55.4209, "Asia/Dubai"),
        City("Doha", "الدوحة", 25.2854, 51.5310, "Asia/Qatar"),
        City("Kuwait City", "مدينة الكويت", 29.3759, 47.9774, "Asia/Kuwait"),
        City("Manama", "المنامة", 26.2285, 50.5860, "Asia/Bahrain"),
        City("Muscat", "مسقط", 23.5880, 58.3829, "Asia/Muscat"),
        City("Sanaa", "صنعاء", 15.3694, 44.1910, "Asia/Aden"),
        City("Aden", "عدن", 12.7855, 45.0187, "Asia/Aden"),
        City("Baghdad", "بغداد", 33.3152, 44.3661, "Asia/Baghdad"),
        City("Basra", "البصرة", 30.5081, 47.7835, "Asia/Baghdad"),
        City("Erbil", "أربيل", 36.1911, 44.0092, "Asia/Baghdad"),
        City("Damascus", "دمشق", 33.5138, 36.2765, "Asia/Damascus"),
        City("Aleppo", "حلب", 36.2021, 37.1343, "Asia/Damascus"),
        City("Beirut", "بيروت", 33.8938, 35.5018, "Asia/Beirut"),
        City("Amman", "عمّان", 31.9454, 35.9284, "Asia/Amman"),
        City("Jerusalem", "القدس", 31.7683, 35.2137, "Asia/Jerusalem"),
        City("Gaza", "غزة", 31.5017, 34.4668, "Asia/Gaza"),
        City("Ramallah", "رام الله", 31.9038, 35.2034, "Asia/Hebron"),
        City("Khartoum", "الخرطوم", 15.5007, 32.5599, "Africa/Khartoum"),
        City("Tripoli", "طرابلس", 32.8872, 13.1913, "Africa/Tripoli"),
        City("Benghazi", "بنغازي", 32.1167, 20.0667, "Africa/Tripoli"),
        City("Tunis", "تونس", 36.8065, 10.1815, "Africa/Tunis"),
        City("Algiers", "الجزائر", 36.7538, 3.0588, "Africa/Algiers"),
        City("Oran", "وهران", 35.6971, -0.6308, "Africa/Algiers"),
        City("Rabat", "الرباط", 34.0209, -6.8416, "Africa/Casablanca"),
        City("Casablanca", "الدار البيضاء", 33.5731, -7.5898, "Africa/Casablanca"),
        City("Marrakesh", "مراكش", 31.6295, -7.9811, "Africa/Casablanca"),
        City("Nouakchott", "نواكشوط", 18.0735, -15.9582, "Africa/Nouakchott"),
        City("Mogadishu", "مقديشو", 2.0469, 45.3182, "Africa/Mogadishu"),
        City("Istanbul", "إسطنبول", 41.0082, 28.9784, "Europe/Istanbul"),
        City("Ankara", "أنقرة", 39.9334, 32.8597, "Europe/Istanbul"),
        City("Tehran", "طهران", 35.6892, 51.3890, "Asia/Tehran"),
        City("Karachi", "كراتشي", 24.8607, 67.0011, "Asia/Karachi"),
        City("Lahore", "لاهور", 31.5204, 74.3587, "Asia/Karachi"),
        City("Islamabad", "إسلام آباد", 33.6844, 73.0479, "Asia/Karachi"),
        City("Dhaka", "دكا", 23.8103, 90.4125, "Asia/Dhaka"),
        City("Delhi", "دلهي", 28.6139, 77.2090, "Asia/Kolkata"),
        City("Jakarta", "جاكرتا", -6.2088, 106.8456, "Asia/Jakarta"),
        City("Kuala Lumpur", "كوالالمبور", 3.1390, 101.6869, "Asia/Kuala_Lumpur"),
        City("Singapore", "سنغافورة", 1.3521, 103.8198, "Asia/Singapore"),
        City("London", "لندن", 51.5074, -0.1278, "Europe/London"),
        City("Paris", "باريس", 48.8566, 2.3522, "Europe/Paris"),
        City("Berlin", "برلين", 52.5200, 13.4050, "Europe/Berlin"),
        City("Madrid", "مدريد", 40.4168, -3.7038, "Europe/Madrid"),
        City("Rome", "روما", 41.9028, 12.4964, "Europe/Rome"),
        City("Milan", "ميلانو", 45.4642, 9.1900, "Europe/Rome"),
        City("Amsterdam", "أمستردام", 52.3676, 4.9041, "Europe/Amsterdam"),
        City("Stockholm", "ستوكهولم", 59.3293, 18.0686, "Europe/Stockholm"),
        City("Moscow", "موسكو", 55.7558, 37.6173, "Europe/Moscow"),
        City("New York", "نيويورك", 40.7128, -74.0060, "America/New_York"),
        City("Washington", "واشنطن", 38.9072, -77.0369, "America/New_York"),
        City("Chicago", "شيكاغو", 41.8781, -87.6298, "America/Chicago"),
        City("Los Angeles", "لوس أنجلوس", 34.0522, -118.2437, "America/Los_Angeles"),
        City("Toronto", "تورنتو", 43.6532, -79.3832, "America/Toronto"),
        City("Sydney", "سيدني", -33.8688, 151.2093, "Australia/Sydney"),
        City("Johannesburg", "جوهانسبرغ", -26.2041, 28.0473, "Africa/Johannesburg"),
        City("Lagos", "لاغوس", 6.5244, 3.3792, "Africa/Lagos")
    )
}
