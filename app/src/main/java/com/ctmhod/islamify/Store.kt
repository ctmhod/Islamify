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
    fun tashkeel(c: Context) = prefs(c).getBoolean("tashkeel", true)
    fun setTashkeel(c: Context, v: Boolean) = prefs(c).edit().putBoolean("tashkeel", v).apply()

    // clock: true = 24-hour, false = 12-hour
    fun hour24(c: Context) = prefs(c).getBoolean("hour24", false)
    fun setHour24(c: Context, v: Boolean) = prefs(c).edit().putBoolean("hour24", v).apply()

    // comfortable reading: dark cards in the dhikr and Quran readers
    fun readDark(c: Context) = prefs(c).getBoolean("read_dark", false)
    fun setReadDark(c: Context, v: Boolean) = prefs(c).edit().putBoolean("read_dark", v).apply()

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
    fun obStep(c: Context) = prefs(c).getInt("ob_step", 0)
    fun setObStep(c: Context, v: Int) = prefs(c).edit().putInt("ob_step", v).apply()
}
