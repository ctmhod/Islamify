package com.ctmhod.islamify

import android.content.Context
import androidx.appcompat.app.AppCompatDelegate
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class Dhikr(val id: String, val ar: String, val count: Int, val note: String?, val surah: Int = 0)

object Store {
    val ADHKAR_TYPES = listOf("morning", "evening", "sleep", "wake_up")

    private fun prefs(c: Context) = c.getSharedPreferences("islamify", Context.MODE_PRIVATE)

    private var cache: Map<String, List<Dhikr>>? = null

    fun load(c: Context): Map<String, List<Dhikr>> {
        cache?.let { return it }
        val text = c.assets.open("adhkar.json").bufferedReader(Charsets.UTF_8).use { it.readText() }
        val root = JSONObject(text)
        val map = HashMap<String, List<Dhikr>>()
        for (k in ADHKAR_TYPES) {
            val arr = root.getJSONArray(k)
            val list = ArrayList<Dhikr>()
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                val idd = o.getString("id")
                list.add(Dhikr(idd, o.optString("ar", ""), o.getInt("count"), if (o.has("note")) o.getString("note") else null, o.optInt("surah", 0)))
            }
            map[k] = list
        }
        cache = map
        return map
    }

    private fun today() = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())

    private fun rollDay(c: Context) {
        val p = prefs(c)
        if (p.getString("day", "") != today()) {
            val e = p.edit()
            for (k in p.all.keys) if (k.startsWith("r_")) e.remove(k)
            e.putString("day", today()).apply()
        }
    }

    fun remaining(c: Context, type: String, d: Dhikr): Int {
        rollDay(c)
        return minOf(prefs(c).getInt("r_${type}_${d.id}", d.count), d.count)
    }

    fun setRemaining(c: Context, type: String, d: Dhikr, v: Int) {
        rollDay(c)
        prefs(c).edit().putInt("r_${type}_${d.id}", v).apply()
    }

    fun doneCount(c: Context, type: String): Int = load(c)[type]!!.count { remaining(c, type, it) == 0 }

    fun reset(c: Context, type: String) {
        val e = prefs(c).edit()
        for (d in load(c)[type]!!) e.remove("r_${type}_${d.id}")
        e.apply()
    }

    // theme: 0 auto, 1 light, 2 dark
    fun dhikrIdx(c: Context) = prefs(c).getInt("dhikr_idx", -1)
    fun setDhikrIdx(c: Context, v: Int) = prefs(c).edit().putInt("dhikr_idx", v).apply()
    fun themeChoice(c: Context) = prefs(c).getInt("theme", 0)
    fun setThemeChoice(c: Context, v: Int) = prefs(c).edit().putInt("theme", v).apply()
    fun nightMode(c: Context) = when (themeChoice(c)) {
        1 -> AppCompatDelegate.MODE_NIGHT_NO
        2 -> AppCompatDelegate.MODE_NIGHT_YES
        else -> AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM
    }

    // text size: the Azkar and Quran text have their own sizes (below); the app's own frame no
    // longer has a size setting of its own.
    fun sizeChoice(c: Context) = prefs(c).getInt("size", 1)
    fun setSizeChoice(c: Context, v: Int) = prefs(c).edit().putInt("size", v).apply()
    /** Azkar text size: its own setting (0 small, 1 medium, 2 large). */
    fun azkarSizeChoice(c: Context) = prefs(c).getInt("azkar_size", 1)
    fun setAzkarSizeChoice(c: Context, v: Int) = prefs(c).edit().putInt("azkar_size", v).apply()
    fun arabicSp(c: Context) = when (azkarSizeChoice(c)) { 0 -> 25f; 2 -> 34f; else -> 29f }
    /** Quran reader text size: its own setting. Before it had one, the app's frame size drove the
     *  Quran text, so a phone that already chose a size keeps it for the Quran text. */
    fun quranSizeChoice(c: Context): Int {
        val p = prefs(c)
        if (!p.contains("quran_size")) {
            val v = p.getInt("size", 1)
            p.edit().putInt("quran_size", v).apply()
            return v
        }
        return p.getInt("quran_size", 1)
    }
    fun setQuranSizeChoice(c: Context, v: Int) = prefs(c).edit().putInt("quran_size", v).apply()
    /** Tajweed colouring in the Quran reader; off until the reader turns it on. */
    fun tajweed(c: Context) = prefs(c).getBoolean("tajweed", false)
    fun setTajweed(c: Context, v: Boolean) = prefs(c).edit().putBoolean("tajweed", v).apply()
    fun quranSp(c: Context) = when (quranSizeChoice(c)) { 0 -> 23f; 2 -> 33f; else -> 27f }

    // language: "ar" or "en". Default follows the phone, Arabic only if the phone is Arabic.
    fun lang(c: Context): String = prefs(c).getString("lang", null) ?: (if (Locale.getDefault().language == "ar") "ar" else "en")
    fun setLang(c: Context, v: String) = prefs(c).edit().putString("lang", v).apply()
    fun hindi(c: Context) = prefs(c).getBoolean("hindi", false)
    fun setHindi(c: Context, v: Boolean) = prefs(c).edit().putBoolean("hindi", v).apply()
    fun onboarded(c: Context) = prefs(c).getBoolean("onboarded", false)
    fun setOnboarded(c: Context) = prefs(c).edit().putBoolean("onboarded", true).apply()

    // clock: true = 24-hour, false = 12-hour. An explicit Settings choice always wins; without one the
    // default follows the region: the saved prayer location's country (via its timezone), else the device.
    private val H12 = setOf("AG","AL","AR","AS","AU","BB","BD","BH","BM","BN","BO","BS","BT","CA","CL","CO","CR","CU","CY","DJ","DM","DO","DZ","EC","EG","EH","ER","ET","FJ","FM","GD","GH","GM","GR","GT","GU","GY","HK","HN","IN","IQ","JM","JO","KH","KI","KN","KP","KR","KW","KY","LB","LC","LR","LS","LY","MH","MO","MP","MR","MW","MX","MY","NA","NI","NZ","OM","PA","PE","PG","PH","PK","PR","PS","PW","QA","SA","SB","SD","SG","SL","SO","SS","SV","SY","SZ","TC","TD","TN","TO","TT","TW","UM","US","UY","VC","VE","VG","VI","VU","WS","YE","ZM","AE")
    fun hour24(c: Context): Boolean {
        val p = prefs(c)
        if (p.contains("hour24")) return p.getBoolean("hour24", false)
        if (hasCity(c)) return try { android.icu.util.TimeZone.getRegion(cityTz(c)) !in H12 } catch (e: Throwable) { android.text.format.DateFormat.is24HourFormat(c) }
        return android.text.format.DateFormat.is24HourFormat(c)
    }
    fun setHour24(c: Context, v: Boolean) = prefs(c).edit().putBoolean("hour24", v).apply()

    // reminder sound per ui kind: adhkar/quran 0 silent, 1 voice; prayer 0 silent, 1 voice, 2 adhan
    fun remType(c: Context, k: String) = prefs(c).getInt("remtype_$k", 0)
    fun setRemType(c: Context, k: String, v: Int) = prefs(c).edit().putInt("remtype_$k", v).apply()
    // chosen muezzin: 1..MUEZZIN_COUNT. Reminders.MUEZZINS holds the names and the bundled
    // recordings; this constant is the same number, kept here because Lite compiles Store
    // without Reminders.kt. Keep the two in step when a muezzin is added.
    const val MUEZZIN_COUNT = 18
    fun muezzin(c: Context) = prefs(c).getInt("muezzin", 1).coerceIn(1, MUEZZIN_COUNT)
    fun setMuezzin(c: Context, v: Int) = prefs(c).edit().putInt("muezzin", v).apply()
    // adhkar reminder times (minutes of day); -1 = automatic (Fajr+20 / Asr+10)
    fun adhkarMin(c: Context, k: String) = prefs(c).getInt("adhkar_min_$k", -1)
    fun setAdhkarMin(c: Context, k: String, v: Int) = prefs(c).edit().putInt("adhkar_min_$k", v).apply()

    // location
    fun hasCity(c: Context) = prefs(c).contains("city_lat")
    fun cityName(c: Context) = prefs(c).getString("city_name", "") ?: ""
    /** Marker saved for a GPS location, so the name is translated when shown, not when saved. */
    /** True when the phone's system Location switch (quick settings) is off. */
    fun locationOff(c: Context): Boolean = try {
        val lm = c.getSystemService(android.location.LocationManager::class.java); lm != null && !lm.isLocationEnabled
    } catch (e: Throwable) { false }
    fun usesGps(c: Context) = hasCity(c) && cityName(c).let { it == MYLOC || it == "My location" || it == "موقعي" || it == "موقعي الحالي" }
    const val MYLOC = "\u0001myloc"
    fun cityDisplay(c: Context): String {
        val n = cityName(c)
        return if (n == MYLOC || n == "My location" || n == "موقعي" || n == "موقعي الحالي") c.s("my_location") else n
    }

    private fun dayStr(offset: Int): String {
        val cal = java.util.Calendar.getInstance(); cal.add(java.util.Calendar.DAY_OF_YEAR, offset)
        return SimpleDateFormat("yyyy-MM-dd", Locale.US).format(cal.time)
    }
    fun markQuranOpened(c: Context) = prefs(c).edit().putString("quran_open_day", today()).apply()
    /** Last surah opened in the reader; the wird widget's "continue reading" resumes there. */
    fun qLastSurah(c: Context) = prefs(c).getInt("q_last_surah", 1)
    fun setQLastPage(c: Context, p: Int) = prefs(c).edit().putInt("q_last_page", p).apply()
    fun qLastPage(c: Context): Int = prefs(c).getInt("q_last_page", 1)
    fun setQLastSurah(c: Context, n: Int) = prefs(c).edit().putInt("q_last_surah", n).apply()

    fun quranOpenedToday(c: Context) = prefs(c).getString("quran_open_day", "") == today()
    fun markKahf(c: Context) = prefs(c).edit().putString("kahf_day", today()).apply()
    fun kahfToday(c: Context) = prefs(c).getString("kahf_day", "") == today()
    fun markFinished(c: Context, type: String) = prefs(c).edit().putString("fin_$type", today()).apply()
    fun finishedYesterday(c: Context, type: String) = prefs(c).getString("fin_$type", "") == dayStr(-1)
    fun cityLat(c: Context) = Double.fromBits(prefs(c).getLong("city_lat", 0L))
    fun cityLon(c: Context) = Double.fromBits(prefs(c).getLong("city_lon", 0L))
    fun cityTz(c: Context) = prefs(c).getString("city_tz", java.util.TimeZone.getDefault().id) ?: "UTC"
    fun cityMethod(c: Context) = prefs(c).getString("city_method", "MWL") ?: "MWL"
    fun setCity(c: Context, name: String, lat: Double, lon: Double, tz: String) =
        prefs(c).edit().putString("city_name", name).putLong("city_lat", lat.toBits()).putLong("city_lon", lon.toBits())
            .putString("city_tz", tz).putString("city_method", Prayer.methodFor(tz)).apply()

    // reminders: morning, evening, quran, prayer
    /** The reminder switches shown to the user: one for adhkar (morning and evening together), Quran, prayer. */
    val uiKinds = listOf("adhkar", "quran", "prayer", "fast")
    fun remindUi(c: Context, k: String) = if (k == "adhkar") adhkarKinds.any { remind(c, it) } else remind(c, k)
    val adhkarKinds = listOf("wake_up", "morning", "evening", "sleep")
    fun setRemindUi(c: Context, k: String, v: Boolean) {
        if (k == "adhkar") { for (x in adhkarKinds) setRemind(c, x, v) } else setRemind(c, k, v)
    }
    fun remind(c: Context, k: String) = prefs(c).getBoolean("rem_$k", true)
    fun setRemind(c: Context, k: String, v: Boolean) = prefs(c).edit().putBoolean("rem_$k", v).apply()
    fun quranMin(c: Context) = prefs(c).getInt("quran_min", 20 * 60)
    fun setQuranMin(c: Context, v: Int) = prefs(c).edit().putInt("quran_min", v).apply()
    // "prayer is approaching" and "iqama" voice reminders: off by default (new features),
    // both gated on the master prayer toggle as well.
    fun approachOn(c: Context) = prefs(c).getBoolean("approach_on", false)
    fun setApproachOn(c: Context, v: Boolean) = prefs(c).edit().putBoolean("approach_on", v).apply()
    fun approachMin(c: Context) = prefs(c).getInt("approach_min", 15)
    fun setApproachMin(c: Context, v: Int) = prefs(c).edit().putInt("approach_min", v).apply()
    fun iqamaOn(c: Context) = prefs(c).getBoolean("iqama_on", false)
    fun setIqamaOn(c: Context, v: Boolean) = prefs(c).edit().putBoolean("iqama_on", v).apply()
    fun iqamaMin(c: Context) = prefs(c).getInt("iqama_min", 20)
    fun setIqamaMin(c: Context, v: Int) = prefs(c).edit().putInt("iqama_min", v).apply()
    // prayer sheet mode: 0 = all prayers (global controls), 1 = custom per prayer
    fun prayerSheetMode(c: Context) = prefs(c).getInt("prayer_sheet_mode", 0)
    fun setPrayerSheetMode(c: Context, v: Int) = prefs(c).edit().putInt("prayer_sheet_mode", v).apply()
    // per-prayer overrides (p = fajr..isha). -1 (or 0 for the numeric ones) means "follow the
    // global prayer setting"; a control writes an explicit value the first time it is touched.
    fun remOnP(c: Context, p: String) = prefs(c).getInt("rem_on_p_$p", -1)
    fun setRemOnP(c: Context, p: String, v: Int) = prefs(c).edit().putInt("rem_on_p_$p", v).apply()
    fun remTypeP(c: Context, p: String) = prefs(c).getInt("remtype_p_$p", -1)
    fun setRemTypeP(c: Context, p: String, v: Int) = prefs(c).edit().putInt("remtype_p_$p", v).apply()
    fun muezzinP(c: Context, p: String) = prefs(c).getInt("muezzin_p_$p", 0)
    fun setMuezzinP(c: Context, p: String, v: Int) = prefs(c).edit().putInt("muezzin_p_$p", v).apply()
    fun approachOnP(c: Context, p: String) = prefs(c).getInt("approach_on_p_$p", -1)
    fun setApproachOnP(c: Context, p: String, v: Int) = prefs(c).edit().putInt("approach_on_p_$p", v).apply()
    fun approachMinP(c: Context, p: String) = prefs(c).getInt("approach_min_p_$p", 0)
    fun setApproachMinP(c: Context, p: String, v: Int) = prefs(c).edit().putInt("approach_min_p_$p", v).apply()
    fun iqamaOnP(c: Context, p: String) = prefs(c).getInt("iqama_on_p_$p", -1)
    fun setIqamaOnP(c: Context, p: String, v: Int) = prefs(c).edit().putInt("iqama_on_p_$p", v).apply()
    fun iqamaMinP(c: Context, p: String) = prefs(c).getInt("iqama_min_p_$p", 0)
    fun setIqamaMinP(c: Context, p: String, v: Int) = prefs(c).edit().putInt("iqama_min_p_$p", v).apply()
    fun obStep(c: Context) = prefs(c).getInt("ob_step", 0)
    fun setObStep(c: Context, v: Int) = prefs(c).edit().putInt("ob_step", v).apply()

    // ---------- tools ----------

    /** True only in the Lite build (display-only, no tools tab). */
    fun isLite(c: Context) = c.packageName.endsWith(".lite")

    private fun dayKey(off: Int = 0): String = dayStr(off).replace("-", "")

    // prayer tracker: per-day 5-bit mask (fajr..isha), qada counter per month
    val PRAYERS = listOf("fajr", "dhuhr", "asr", "maghrib", "isha")
    fun ptMask(c: Context, dayOff: Int = 0) = prefs(c).getInt("pt_" + dayKey(dayOff), 0)
    fun ptDone(c: Context, p: Int, dayOff: Int = 0) = ptMask(c, dayOff) and (1 shl p) != 0
    fun ptToggle(c: Context, p: Int, dayOff: Int = 0) {
        val k = "pt_" + dayKey(dayOff)
        prefs(c).edit().putInt(k, ptMask(c, dayOff) xor (1 shl p)).apply()
    }

    /** Consecutive days ending today (or yesterday if today is still empty) with all five prayers logged. */
    fun ptStreak(c: Context): Int {
        var off = if (ptMask(c, 0) == 31) 0 else 1
        var n = 0
        while (ptMask(c, off) == 31) { n++; off++ }
        return n
    }
    fun ptBest(c: Context): Int {
        val best = prefs(c).getInt("pt_best", 0)
        val cur = ptStreak(c)
        if (cur > best) { prefs(c).edit().putInt("pt_best", cur).apply(); return cur }
        return best
    }
    fun ptQada(c: Context) = prefs(c).getInt("pt_qada_" + dayKey().substring(0, 6), 0)
    fun ptLogQada(c: Context) {
        val k = "pt_qada_" + dayKey().substring(0, 6)
        prefs(c).edit().putInt(k, ptQada(c) + 1).apply()
    }

    // quran tracker: read pages / memorized verses / review (0-2 halves) / listening minutes, per day
    fun qtGet(c: Context, k: String, dayOff: Int = 0) = prefs(c).getInt("qt_" + k + "_" + dayKey(dayOff), 0)
    fun qtSet(c: Context, k: String, v: Int) = prefs(c).edit().putInt("qt_" + k + "_" + dayKey(), v).apply()
    fun qtAdd(c: Context, k: String, v: Int, cap: Int, dayOff: Int = 0) {
        val key = "qt_" + k + "_" + dayKey(dayOff)
        prefs(c).edit().putInt(key, (qtGet(c, k, dayOff) + v).coerceAtMost(cap)).apply()
    }
    // flexible wird: each type (read pages, mem verses, rev pages, lis minutes) can be switched off and has its own daily amount
    val WIRD_KEYS = listOf("read", "mem", "rev", "lis")
    private fun wirdDef(k: String) = when (k) { "read" -> 5; "mem" -> 15; "rev" -> 5; else -> 20 }
    fun wirdMax(k: String) = when (k) { "read" -> 100; "mem" -> 200; "rev" -> 100; else -> 600 }
    fun wirdStep(k: String) = when (k) { "lis" -> 5; else -> 1 }
    fun wirdOn(c: Context, k: String) = prefs(c).getBoolean("wird_on_$k", true)
    fun setWirdOn(c: Context, k: String, v: Boolean) = prefs(c).edit().putBoolean("wird_on_$k", v).apply()
    // review used to be counted in juz under "wird_amt_rev"; it is pages now under "wird_amt_rev_p" (1 juz = 20 pages)
    private fun amtKey(k: String) = if (k == "rev") "wird_amt_rev_p" else "wird_amt_$k"
    fun wirdAmt(c: Context, k: String): Int {
        val p = prefs(c)
        if (k == "rev" && !p.contains("wird_amt_rev_p") && p.contains("wird_amt_rev")) {
            val m = (p.getInt("wird_amt_rev", 1).coerceAtLeast(1) * 20).coerceIn(1, wirdMax(k))
            p.edit().putInt("wird_amt_rev_p", m).apply()
        }
        return p.getInt(amtKey(k), wirdDef(k)).coerceIn(1, wirdMax(k))
    }
    fun setWirdAmt(c: Context, k: String, v: Int) = prefs(c).edit().putInt(amtKey(k), v.coerceIn(1, wirdMax(k))).apply()
    fun wirdEnabled(c: Context) = WIRD_KEYS.filter { wirdOn(c, it) }
    /** Listening time is credited in seconds and stored as whole minutes for today. */
    fun qtLisAddSec(c: Context, sec: Int) {
        return // wird is a manual checklist now; listening is no longer auto-counted
        @Suppress("UNREACHABLE_CODE")
        val k = "qt_lissec_" + dayKey()
        val tot = prefs(c).getInt(k, 0) + sec
        prefs(c).edit().putInt(k, tot).putInt("qt_lis_" + dayKey(), tot / 60).apply()
    }
    fun qtDayDone(c: Context, dayOff: Int = 0): Boolean {
        val on = wirdEnabled(c)
        return on.isNotEmpty() && on.all { qtGet(c, it, dayOff) >= wirdAmt(c, it) }
    }
    fun qtStreak(c: Context): Int {
        var off = if (qtDayDone(c, 0)) 0 else -1
        var n = 0
        while (qtDayDone(c, off)) { n++; off-- }
        return n
    }
    fun qtBest(c: Context): Int {
        val best = prefs(c).getInt("qt_best", 0)
        val cur = qtStreak(c)
        if (cur > best) { prefs(c).edit().putInt("qt_best", cur).apply(); return cur }
        return best
    }

    // fasting reminders: an evening-before notice for Mon/Thu and the white days
    fun fastMonThu(c: Context) = prefs(c).getBoolean("fast_monthu", true)
    fun setFastMonThu(c: Context, v: Boolean) = prefs(c).edit().putBoolean("fast_monthu", v).apply()
    fun fastWhite(c: Context) = prefs(c).getBoolean("fast_white", true)
    fun setFastWhite(c: Context, v: Boolean) = prefs(c).edit().putBoolean("fast_white", v).apply()
    fun fastRamadan(c: Context) = prefs(c).getBoolean("fast_ramadan", true)
    fun setFastRamadan(c: Context, v: Boolean) = prefs(c).edit().putBoolean("fast_ramadan", v).apply()

    // debug-only deterministic QA hook: render and schedule as if today were this Hijri date ("1448-1-12")
    fun fsDebugHijri(c: Context) = prefs(c).getString("fs_debug_hijri", "") ?: ""
    fun setFsDebugHijri(c: Context, v: String) = prefs(c).edit().putString("fs_debug_hijri", v).apply()
    fun debugNow(c: Context): Long? {
        if (0 == (c.applicationInfo.flags and android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE)) return null
        val s = fsDebugHijri(c); if (s.isEmpty()) return null
        val p = s.split("-"); if (p.size != 3) return null
        return try { Hijri.millisOf(p[0].toInt(), p[1].toInt(), p[2].toInt()) } catch (e: Throwable) { null }
    }

    /** Debug QA bookkeeping for the fasting reminder scheduling decision. */
    fun dbgFast(c: Context, day: String, cat: String, eve: String, ok: String) = prefs(c).edit()
        .putString("dbg_fast_day", day).putString("dbg_fast_cat", cat)
        .putString("dbg_fast_eve", eve).putString("dbg_fast_eve_ok", ok).apply()

    // fasting: one flag per day
    fun fsFasted(c: Context, dayOff: Int = 0) = prefs(c).getBoolean("fs_" + dayKey(dayOff), false)
    fun fsToggle(c: Context, dayOff: Int = 0) {
        val k = "fs_" + dayKey(dayOff)
        prefs(c).edit().putBoolean(k, !fsFasted(c, dayOff)).apply()
    }
    /** The first day this install kept a fasting log, as yyyyMMdd. Qada is counted from here and
     *  never from before it, so a Ramadan that went by before the app was installed is not
     *  charged to him. Written once, on the app's first run. */
    fun fsStart(c: Context): String {
        val p = prefs(c)
        val have = p.getString("fs_start", "") ?: ""
        if (have.length == 8) return have
        val key = SimpleDateFormat("yyyyMMdd", Locale.US).format(Date(debugNow(c) ?: System.currentTimeMillis()))
        p.edit().putString("fs_start", key).apply()
        return key
    }

    /** The tracking start as a Hijri day ("12 Rajab 1448"), for the line under the count. */
    fun fsStartLabel(c: Context): String {
        val d = try { SimpleDateFormat("yyyyMMdd", Locale.US).parse(fsStart(c)) } catch (e: Throwable) { null }
        return if (d == null) "" else Hijri.day(c, d.time)
    }

    /** Obligatory fast days that have gone by since the log began without being recorded: the
     *  qada the app can honestly count. Only Ramadan days are obligatory, and today is never
     *  counted as missed while it is still running. */
    fun qadaOwed(c: Context): Int {
        val from = try { SimpleDateFormat("yyyyMMdd", Locale.US).parse(fsStart(c)) } catch (e: Throwable) { null }
            ?: return 0
        val fmt = SimpleDateFormat("yyyyMMdd", Locale.US)
        val todayKey = fmt.format(Date(debugNow(c) ?: System.currentTimeMillis()))
        val cal = java.util.Calendar.getInstance()
        cal.time = from
        cal.set(java.util.Calendar.HOUR_OF_DAY, 12)
        cal.set(java.util.Calendar.MINUTE, 0)
        cal.set(java.util.Calendar.SECOND, 0)
        cal.set(java.util.Calendar.MILLISECOND, 0)
        var n = 0
        var guard = 0
        while (guard < 4000) {
            val key = fmt.format(cal.time)
            if (key >= todayKey) break
            if (Hijri.isRamadan(cal.timeInMillis) && !prefs(c).getBoolean("fs_" + key, false)) n++
            cal.add(java.util.Calendar.DAY_OF_YEAR, 1)
            guard++
        }
        return n
    }

    // tasbih
    fun tbDhikr(c: Context) = prefs(c).getInt("tb_dhikr", 0)
    fun setTbDhikr(c: Context, v: Int) = prefs(c).edit().putInt("tb_dhikr", v).apply()
    fun tbCount(c: Context) = prefs(c).getInt("tb_count", 0)
    fun setTbCount(c: Context, v: Int) = prefs(c).edit().putInt("tb_count", v).apply()
    fun tbTarget(c: Context) = prefs(c).getInt("tb_target", 33)
    fun setTbTarget(c: Context, v: Int) = prefs(c).edit().putInt("tb_target", v).apply()
    fun tbVib(c: Context) = prefs(c).getBoolean("tb_vib", true)
    fun setTbVib(c: Context, v: Boolean) = prefs(c).edit().putBoolean("tb_vib", v).apply()
    fun tbSound(c: Context) = prefs(c).getBoolean("tb_sound", false)
    fun setTbSound(c: Context, v: Boolean) = prefs(c).edit().putBoolean("tb_sound", v).apply()
    fun tbToday(c: Context) = prefs(c).getInt("tb_day_" + dayKey(), 0)
    fun tbSession(c: Context) = prefs(c).getInt("tb_session_" + dayKey(), 1)

    /** One count: session and day totals grow together. */
    fun tbTick(c: Context) {
        val e = prefs(c).edit()
        e.putInt("tb_count", tbCount(c) + 1)
        e.putInt("tb_day_" + dayKey(), tbToday(c) + 1)
        e.apply()
    }
    fun tbReset(c: Context) {
        val e = prefs(c).edit()
        e.putInt("tb_count", 0)
        e.putInt("tb_session_" + dayKey(), tbSession(c) + 1)
        e.apply()
    }

    // prayer mode
    fun pmOn(c: Context) = prefs(c).getBoolean("pm_on", false)
    fun setPmOn(c: Context, v: Boolean) = prefs(c).edit().putBoolean("pm_on", v).apply()
    fun pmPrayer(c: Context, p: String) = prefs(c).getBoolean("pm_p_" + p, true)
    fun setPmPrayer(c: Context, p: String, v: Boolean) = prefs(c).edit().putBoolean("pm_p_" + p, v).apply()
    fun pmMins(c: Context) = prefs(c).getInt("pm_mins", 20)
    fun setPmMins(c: Context, v: Int) = prefs(c).edit().putInt("pm_mins", v.coerceIn(5, 90)).apply()
    fun pmMode(c: Context) = prefs(c).getInt("pm_mode", 0) // 0 silent, 1 vibrate
    fun setPmMode(c: Context, v: Int) = prefs(c).edit().putInt("pm_mode", v).apply()
    fun pmPrevRinger(c: Context) = prefs(c).getInt("pm_prev_ringer", 2)
    fun setPmPrevRinger(c: Context, v: Int) = prefs(c).edit().putInt("pm_prev_ringer", v).apply()

    // quran listening
    fun listenReciter(c: Context) = prefs(c).getString("ln_reciter", "\u0645\u0634\u0627\u0631\u064a \u0631\u0627\u0634\u062f \u0627\u0644\u0639\u0641\u0627\u0633\u064a") ?: "\u0645\u0634\u0627\u0631\u064a \u0631\u0627\u0634\u062f \u0627\u0644\u0639\u0641\u0627\u0633\u064a"
    fun reciterEng(c: Context) = prefs(c).getString("ln_reciter_eng", "{}") ?: "{}"
    fun setReciterEng(c: Context, v: String) = prefs(c).edit().putString("ln_reciter_eng", v).apply()
    fun setListenReciter(c: Context, v: String) = prefs(c).edit().putString("ln_reciter", v).apply()
    // 0 = no repeat, 1 = repeat the surah, 2 = repeat the whole list (the old always-advance behavior)
    fun listenRepeat(c: Context) = prefs(c).getInt("ln_repeat", 2)
    fun setListenRepeat(c: Context, v: Int) = prefs(c).edit().putInt("ln_repeat", v).apply()
    fun listenSurah(c: Context) = prefs(c).getInt("ln_surah", 1)
    fun setListenSurah(c: Context, v: Int) = prefs(c).edit().putInt("ln_surah", v).apply()

    // screen extras
    fun seKeep(c: Context, k: String) = prefs(c).getBoolean("se_" + k, false)
    fun setSeKeep(c: Context, k: String, v: Boolean) = prefs(c).edit().putBoolean("se_" + k, v).apply()
}
