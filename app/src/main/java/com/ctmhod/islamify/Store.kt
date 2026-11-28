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
                list.add(Dhikr(o.getString("id"), o.getString("ar"), o.getInt("count"), if (o.has("note")) o.getString("note") else null))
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
        return prefs(c).getInt("r_${type}_${d.id}", d.count)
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
    fun arabicSp(c: Context) = when (sizeChoice(c)) { 0 -> 20f; 2 -> 28f; else -> 24f }
}
