package com.ctmhod.islamify

import android.content.Context
import androidx.appcompat.app.AppCompatDelegate
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class Dhikr(val id: String, val ar: String, val count: Int, val note: String?)

object Store {
    private fun prefs(c: Context) = c.getSharedPreferences("islamify", Context.MODE_PRIVATE)

    private var cache: Map<String, List<Dhikr>>? = null

    fun load(c: Context): Map<String, List<Dhikr>> {
        cache?.let { return it }
        val text = c.assets.open("adhkar.json").bufferedReader(Charsets.UTF_8).use { it.readText() }
        val root = JSONObject(text)
        val map = HashMap<String, List<Dhikr>>()
        for (k in listOf("morning", "evening")) {
            val arr = root.getJSONArray(k)
            val list = ArrayList<Dhikr>()
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                val idd = o.getString("id")
                list.add(Dhikr(idd, o.getString("ar"), o.getInt("count"), if (o.has("note")) o.getString("note") else null))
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

    // text size: 0 small, 1 medium, 2 large
    fun sizeChoice(c: Context) = prefs(c).getInt("size", 1)
    fun setSizeChoice(c: Context, v: Int) = prefs(c).edit().putInt("size", v).apply()
    fun arabicSp(c: Context) = when (sizeChoice(c)) { 0 -> 24f; 2 -> 34f; else -> 29f }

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
    // chosen muezzin 1..15 and adhan length (false = short excerpt, true = full)
    fun muezzin(c: Context) = prefs(c).getInt("muezzin", 1).coerceIn(1, 15)
    fun setMuezzin(c: Context, v: Int) = prefs(c).edit().putInt("muezzin", v).apply()
    fun adhanFull(c: Context) = prefs(c).getBoolean("adhan_full", false)
    fun setAdhanFull(c: Context, v: Boolean) = prefs(c).edit().putBoolean("adhan_full", v).apply()
    // adhkar reminder times (minutes of day); -1 = automatic (Fajr+20 / Asr+10)
    fun adhkarMin(c: Context, k: String) = prefs(c).getInt("adhkar_min_$k", -1)
    fun setAdhkarMin(c: Context, k: String, v: Int) = prefs(c).edit().putInt("adhkar_min_$k", v).apply()

    // location
    fun hasCity(c: Context) = prefs(c).contains("city_lat")
    fun cityName(c: Context) = prefs(c).getString("city_name", "") ?: ""
    /** Marker saved for a GPS location, so the name is translated when shown, not when saved. */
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
    val uiKinds = listOf("adhkar", "quran", "prayer")
    fun remindUi(c: Context, k: String) = if (k == "adhkar") remind(c, "morning") || remind(c, "evening") else remind(c, k)
    fun setRemindUi(c: Context, k: String, v: Boolean) {
        if (k == "adhkar") { setRemind(c, "morning", v); setRemind(c, "evening", v) } else setRemind(c, k, v)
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
    fun adhanFullP(c: Context, p: String) = prefs(c).getInt("adhanfull_p_$p", -1)
    fun setAdhanFullP(c: Context, p: String, v: Int) = prefs(c).edit().putInt("adhanfull_p_$p", v).apply()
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
}
