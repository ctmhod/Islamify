package com.ctmhod.islamify

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.drawable.GradientDrawable
import android.location.Location
import android.location.LocationManager
import android.os.Build
import android.view.Gravity
import android.view.View
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.content.ContextCompat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

fun fmtTime(a: android.content.Context, t: Long): String {
    val f = SimpleDateFormat("h:mm a", Locale(Store.lang(a)))
    f.timeZone = TimeZone.getTimeZone(if (Store.hasCity(a)) Store.cityTz(a) else TimeZone.getDefault().id)
    return a.dg(f.format(Date(t)))
}

object CityPicker {
    /** A place found online. */
    private class Hit(val name: String, val label: String, val lat: Double, val lon: Double, val tz: String)
    /** Where the network says the phone is (no key, no permission). */
    private class IpInfo(val cc: String, val city: String, val lat: Double, val lon: Double)

    @Volatile private var ip: IpInfo? = null
    @Volatile private var ipState = 0 // 0 idle, 1 loading, 2 failed (offline)
    private val main = android.os.Handler(android.os.Looper.getMainLooper())
    private val listeners = ArrayList<() -> Unit>()
    private val ipList = HashMap<String, List<Hit>>()

    /** Finds the network country and city as soon as the app opens, so the picker never has to wait. */
    fun prefetch() {
        if (ip != null || ipState == 1) return
        ipState = 1
        Thread {
            var ok = false
            try {
                val c = java.net.URL("https://ipwho.is/?fields=success,country_code,city,latitude,longitude").openConnection() as java.net.HttpURLConnection
                c.connectTimeout = 5000; c.readTimeout = 5000
                val o = org.json.JSONObject(c.inputStream.bufferedReader().readText()); c.disconnect()
                if (o.optBoolean("success", false)) {
                    ip = IpInfo(o.optString("country_code"), o.optString("city"), o.getDouble("latitude"), o.getDouble("longitude")); ok = true
                }
            } catch (e: Throwable) { }
            ipState = if (ok) 0 else 2
            main.post { for (l in ArrayList(listeners)) l() }
        }.start()
    }

    /** Open-Meteo geocoding (no key). Null when the request fails (offline). */
    private fun search(q: String, ar: Boolean, cc: String?): List<Hit>? = try {
        val u = "https://geocoding-api.open-meteo.com/v1/search?count=15&format=json&language=" + (if (ar) "ar" else "en") +
            (if (cc.isNullOrEmpty()) "" else "&countryCode=$cc") + "&name=" + java.net.URLEncoder.encode(q, "UTF-8")
        val c = java.net.URL(u).openConnection() as java.net.HttpURLConnection
        c.connectTimeout = 6000; c.readTimeout = 6000
        val body = c.inputStream.bufferedReader().readText(); c.disconnect()
        val arr = org.json.JSONObject(body).optJSONArray("results")
        val out = ArrayList<Hit>()
        if (arr != null) for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            val lat = o.optDouble("latitude"); val lon = o.optDouble("longitude")
            if (lat.isNaN() || lon.isNaN()) continue
            val name = o.optString("name")
            val label = listOf(name, o.optString("admin1"), o.optString("country")).filter { it.isNotBlank() }.distinct().joinToString(if (ar) "، " else ", ")
            out.add(Hit(name, label, lat, lon, o.optString("timezone", TimeZone.getDefault().id)))
        }
        out
    } catch (e: Throwable) { null }

    private fun same(x: Hit, y: Hit) = Math.abs(x.lat - y.lat) < 0.05 && Math.abs(x.lon - y.lon) < 0.05

    fun show(a: BaseActivity, picked: () -> Unit) {
        val ar = Store.lang(a) == "ar"
        lateinit var dlg: android.app.Dialog
        lateinit var q: EditText
        val list = LinearLayout(a).apply { orientation = LinearLayout.VERTICAL }
        lateinit var fill: (String) -> Unit
        dlg = Sheet.open(a, a.s("choose_city")) { box, _ ->
            q = EditText(a).apply {
                hint = a.s("search_city"); typeface = Fonts.regular(a); textSize = 16f
                setTextColor(a.col(R.color.text)); setHintTextColor(a.col(R.color.text_dim))
                background = a.rounded(a.col(R.color.surface_soft), 20)
                setPadding(a.dp(18), a.dp(14), a.dp(18), a.dp(14))
                setSingleLine(true)
            }
            box.addView(q, a.lp(bottom = 10))
            box.addView(Sheet.scroll(a, list, 340))
        }
        dlg.window?.setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
        val onIp: () -> Unit = { if (dlg.isShowing) fill(q.text.toString()) }
        listeners.add(onIp)
        dlg.setOnDismissListener { listeners.remove(onIp) }
        fun message(t: String) {
            list.removeAllViews()
            list.addView(a.text(t, 15f, R.color.text_dim, 1).apply { gravity = Gravity.CENTER; setPadding(a.dp(12), a.dp(28), a.dp(12), a.dp(28)) }, a.lp())
        }
        fun rows(hits: List<Hit>) {
            list.removeAllViews()
            for (h in hits) {
                val row = a.text(h.label, 17f, R.color.text, 1).apply {
                    background = a.rounded(a.col(R.color.surface_soft), 18)
                    setPadding(a.dp(18), a.dp(14), a.dp(18), a.dp(14)); pressable()
                    setOnClickListener {
                        Store.setCity(a, h.name, h.lat, h.lon, h.tz)
                        Reminders.scheduleAll(a)
                        dlg.dismiss(); picked()
                    }
                }
                list.addView(row, a.lp(bottom = 6))
            }
        }
        fill = fun(f: String) {
            val n = f.trim()
            if (n.length < 2) {
                val info = ip
                if (info == null) {
                    if (ipState == 2) { message(a.s("need_internet")); ipState = 2; prefetch() } else message(a.s("loading"))
                    return
                }
                val key = (if (ar) "ar:" else "en:") + info.cc + ":" + info.city
                val cached = ipList[key]
                if (cached != null) { rows(cached); return }
                message(a.s("loading"))
                Thread {
                    val hits = if (info.city.isBlank()) emptyList() else (search(info.city, ar, info.cc) ?: emptyList())
                    val me = Hit(info.city, info.city, info.lat, info.lon, TimeZone.getDefault().id)
                    val top = hits.minByOrNull { Math.abs(it.lat - info.lat) + Math.abs(it.lon - info.lon) }?.takeIf { Math.abs(it.lat - info.lat) + Math.abs(it.lon - info.lon) < 1.0 }
                    val all = ArrayList<Hit>()
                    if (top != null) all.add(top) else if (info.city.isNotBlank()) all.add(me)
                    for (h in hits) if (all.none { same(it, h) }) all.add(h)
                    main.post { ipList[key] = all; if (dlg.isShowing && q.text.toString().trim().length < 2) rows(all) }
                }.start()
                return
            }
            message(a.s("loading"))
            list.postDelayed({
                if (q.text.toString().trim() != n) return@postDelayed
                Thread {
                    val cc = ip?.cc
                    val r1 = if (cc.isNullOrEmpty()) null else search(n, ar, cc)
                    val r2 = search(n, ar, null)
                    main.post {
                        if (!dlg.isShowing || q.text.toString().trim() != n) return@post
                        if (r1 == null && r2 == null) { message(a.s("need_internet")); return@post }
                        val all = ArrayList<Hit>()
                        for (h in (r1 ?: emptyList()) + (r2 ?: emptyList())) if (all.none { same(it, h) }) all.add(h)
                        if (all.isEmpty()) list.removeAllViews() else rows(all)
                    }
                }.start()
            }, 500)
        }
        q.addTextChangedListener(object : android.text.TextWatcher {
            override fun afterTextChanged(e: android.text.Editable?) { fill(e?.toString() ?: "") }
            override fun beforeTextChanged(s: CharSequence?, st: Int, c: Int, af: Int) {}
            override fun onTextChanged(s: CharSequence?, st: Int, b: Int, c: Int) {}
        })
        prefetch()
        fill("")
    }

    private var pending: (() -> Unit)? = null
    private var awaiting = false
    /** Called when the app comes back from the phone's Location settings. */
    fun resumed(a: BaseActivity) { if (awaiting) { awaiting = false; detect(a, pending ?: {}) } }
    private fun granted(a: BaseActivity) =
        ContextCompat.checkSelfPermission(a, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
            ContextCompat.checkSelfPermission(a, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED

    /** Detect the location. Asks for permission when needed and shows a clear dialog on every failure. */
    private fun online(a: BaseActivity): Boolean = try {
        val cm = a.getSystemService(android.net.ConnectivityManager::class.java)
        val caps = cm.getNetworkCapabilities(cm.activeNetwork)
        caps != null && caps.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_INTERNET)
    } catch (e: Throwable) { true }

    fun detect(a: BaseActivity, ok: () -> Unit) {
        pending = ok
        if (!online(a)) {
            Sheet.message(a, a.s("location"), a.s("need_internet_loc"), listOf(a.s("done_check") to {}))
            return
        }
        if (granted(a)) run(a)
        else a.requestPermissions(arrayOf(Manifest.permission.ACCESS_COARSE_LOCATION, Manifest.permission.ACCESS_FINE_LOCATION), 20)
    }

    fun onPerm(a: BaseActivity, ok: Boolean) { if (ok) run(a) else failed(a, 1) }

    private fun failed(a: BaseActivity, code: Int) {
        val msg = a.s(when (code) { 1 -> "loc_denied"; 2 -> "loc_off"; else -> "loc_timeout" })
        val first = if (code == 2) a.s("turn_on_loc") to { awaiting = true; try { a.startActivity(android.content.Intent(android.provider.Settings.ACTION_LOCATION_SOURCE_SETTINGS)) } catch (e: Throwable) {} }
        else a.s("try_again") to { detect(a, pending ?: {}) }
        Sheet.message(a, a.s("location"), msg, listOf(first, a.s("choose_city") to { show(a) { pending?.invoke() } }, a.s("cancel") to {}))
    }

    private fun run(a: BaseActivity) {
        try {
            val lm = a.getSystemService(LocationManager::class.java)
            if (Build.VERSION.SDK_INT >= 28 && !lm.isLocationEnabled) { failed(a, 2); return }
            val fine = ContextCompat.checkSelfPermission(a, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
            val provs = lm.getProviders(true).filter { it != LocationManager.PASSIVE_PROVIDER && (fine || it != LocationManager.GPS_PROVIDER) }
            var last: Location? = null
            for (p in lm.getProviders(true)) { try { val l = lm.getLastKnownLocation(p); if (l != null && (last == null || l.time > last.time)) last = l } catch (e: SecurityException) {} }
            if (provs.isEmpty()) { if (last != null) { apply(a, last) } else failed(a, 2); return }
            Toast.makeText(a, a.s("locating"), Toast.LENGTH_LONG).show()
            var finished = false
            val h = android.os.Handler(android.os.Looper.getMainLooper())
            val listeners = ArrayList<android.location.LocationListener>()
            val cancel = android.os.CancellationSignal()
            fun win(l: Location) {
                if (finished) return
                finished = true; cancel.cancel()
                for (x in listeners) try { lm.removeUpdates(x) } catch (e: Throwable) {}
                apply(a, l)
            }
            for (p in provs) {
                if (Build.VERSION.SDK_INT >= 30) {
                    lm.getCurrentLocation(p, cancel, a.mainExecutor) { l -> if (l != null) win(l) }
                } else {
                    val li = object : android.location.LocationListener {
                        override fun onLocationChanged(l: Location) { win(l) }
                        override fun onProviderEnabled(p: String) {}
                        override fun onProviderDisabled(p: String) {}
                        @Deprecated("x") override fun onStatusChanged(p: String?, s: Int, e: android.os.Bundle?) {}
                    }
                    listeners.add(li)
                    @Suppress("DEPRECATION") lm.requestSingleUpdate(p, li, android.os.Looper.getMainLooper())
                }
            }
            h.postDelayed({
                if (!finished) {
                    finished = true; cancel.cancel()
                    for (x in listeners) try { lm.removeUpdates(x) } catch (e: Throwable) {}
                    if (last != null) apply(a, last) else failed(a, 3)
                }
            }, 25000)
        } catch (e: Throwable) { ErrorLog.write(a, "locate", e); failed(a, 3) }
    }

    private fun apply(a: BaseActivity, l: Location) {
        Store.setCity(a, Store.MYLOC, l.latitude, l.longitude, TimeZone.getDefault().id)
        Reminders.scheduleAll(a)
        pending?.invoke()
    }
}

class Onboarding(private val a: MainActivity, private val finish: () -> Unit) {
    private var step = Store.obStep(a).coerceIn(0, 3)
    private val root = LinearLayout(a).apply { orientation = LinearLayout.VERTICAL; setBackgroundColor(a.col(R.color.bg)) }
    private var locStatus: TextView? = null

    fun view(): View { render(); return root }

    private fun go(n: Int) { step = n; Store.setObStep(a, n); render() }

    private fun chips(opts: List<String>, sel: Int, pick: (Int) -> Unit): View {
        val row = LinearLayout(a).apply { orientation = LinearLayout.HORIZONTAL }
        for ((i, o) in opts.withIndex()) {
            val on = i == sel
            val b = a.text(o, 15f, if (on) R.color.on_lime else R.color.text, 1).apply {
                gravity = Gravity.CENTER
                background = a.rounded(a.col(if (on) R.color.lime else R.color.surface), 20)
                setPadding(a.dp(6), a.dp(14), a.dp(6), a.dp(14)); pressable()
                setOnClickListener { pick(i) }
            }
            row.addView(b, LinearLayout.LayoutParams(0, -2, 1f).apply { marginStart = a.dp(4); marginEnd = a.dp(4) })
        }
        return row
    }

    private fun bigButton(label: String, filled: Boolean, click: () -> Unit): View = a.text(label, 18f, if (filled) R.color.on_accent else R.color.accent, 2).apply {
        gravity = Gravity.CENTER
        background = a.rounded(if (filled) a.col(R.color.accent) else 0x00000000, 32)
        setPadding(a.dp(16), a.dp(16), a.dp(16), a.dp(16)); pressable()
        setOnClickListener { click() }
    }

    private fun render() {
        root.removeAllViews()
        root.setPadding(a.dp(24), a.dp(36), a.dp(24), a.dp(16))
        // step bar
        val bar = LinearLayout(a).apply { orientation = LinearLayout.HORIZONTAL }
        for (i in 0..3) {
            val seg = View(a).apply { background = a.rounded(a.col(if (i <= step) R.color.accent else R.color.track), 3) }
            bar.addView(seg, LinearLayout.LayoutParams(0, a.dp(5), 1f).apply { marginStart = a.dp(3); marginEnd = a.dp(3) })
        }
        root.addView(bar, a.lp(bottom = 18))
        val body = LinearLayout(a).apply { orientation = LinearLayout.VERTICAL }
        val sv = ScrollView(a).apply { isFillViewport = true; isVerticalScrollBarEnabled = false; addView(body, FrameLayout.LayoutParams(-1, -2)) }
        root.addView(sv, LinearLayout.LayoutParams(-1, 0, 1f))
        when (step) { 0 -> stepLang(body); 1 -> stepLoc(body); 2 -> stepNotif(body); else -> stepApp(body) }
        val last = step == 3
        root.addView(bigButton(a.s(if (last) "start" else "continue"), true) {
            when (step) {
                0 -> go(1)
                1 -> go(2)
                2 -> if (Store.uiKinds.any { Store.remindUi(a, it) }) askNotifPermission { askBattery { go(3) } } else { Reminders.scheduleAll(a); go(3) }
                else -> { Store.setOnboarded(a); Reminders.scheduleAll(a); finish() }
            }
        }, a.lp(top = 12))
        if (step in 1..2) root.addView(bigButton(a.s("skip"), false) {
            if (step == 2) { for (k in Reminders.kinds) Store.setRemind(a, k, false) }
            go(step + 1)
        }, a.lp(top = 4))
    }

    private fun title(body: LinearLayout, t: String, d: String) {
        body.addView(a.text(t, 32f, R.color.accent, 2))
        body.addView(a.text(d, 15f, R.color.text_dim), a.lp(top = 8, bottom = 16))
    }

    private fun stepLang(body: LinearLayout) {
        body.addView(a.text(a.s("welcome"), 40f, R.color.accent, 2))
        body.addView(a.text(a.s("welcome_text"), 17f, R.color.text), a.lp(top = 14))
        body.addView(View(a), LinearLayout.LayoutParams(1, 0, 1f))
        body.addView(ImageView(a).apply { setImageResource(R.mipmap.ic_launcher_round) }, LinearLayout.LayoutParams(a.dp(96), a.dp(96)).apply { gravity = Gravity.CENTER_HORIZONTAL; topMargin = a.dp(24) })
        body.addView(a.text("Islamify", 26f, R.color.accent, 2).apply { gravity = Gravity.CENTER }, a.lp(top = 12))
        body.addView(View(a), LinearLayout.LayoutParams(1, 0, 1f))
        body.addView(a.text(a.s("ob_lang_t"), 14f, R.color.text_dim, 1), a.lp(bottom = 8, top = 16))
        val sel = if (Store.lang(a) == "ar") 0 else 1
        body.addView(chips(listOf(a.s("arabic"), a.s("english")), sel) { i ->
            val code = if (i == 0) "ar" else "en"
            if (Store.lang(a) != code) { Store.setLang(a, code); a.recreate() }
        }, a.lp(bottom = 8))
    }

    private fun cityPreview(box: LinearLayout) {
        box.removeAllViews()
        if (!Store.hasCity(a)) { box.addView(a.text(a.s("not_set"), 15f, R.color.text_dim, 1)); return }
        val d = Prayer.day(a)
        box.addView(a.text(a.s("today_times", Store.cityDisplay(a)), 14f, R.color.text_dim, 1), a.lp(bottom = 10))
        val row = LinearLayout(a).apply { orientation = LinearLayout.HORIZONTAL }
        for ((k, t) in d.list()) {
            val cell = LinearLayout(a).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER }
            cell.addView(a.text(a.s(k), 12f, R.color.text_dim, 1).apply { gravity = Gravity.CENTER })
            cell.addView(a.text(fmtTime(a, t), 13f, R.color.accent, 2).apply { gravity = Gravity.CENTER }, a.lp(top = 4))
            row.addView(cell, LinearLayout.LayoutParams(0, -2, 1f))
        }
        box.addView(row)
    }

    private fun stepLoc(body: LinearLayout) {
        title(body, a.s("ob_loc_t"), a.s("ob_loc_d"))
        val prev = LinearLayout(a).apply { orientation = LinearLayout.VERTICAL; background = a.rounded(a.col(R.color.surface), 24); setPadding(a.dp(16), a.dp(16), a.dp(16), a.dp(16)) }
        locStatus = null
        cityPreview(prev)
        body.addView(bigButton(a.s("use_location"), true) {
            CityPicker.detect(a) { cityPreview(prev) }
        }, a.lp(bottom = 8))
        body.addView(bigButton(a.s("choose_city"), false) { CityPicker.show(a) { cityPreview(prev) } }.apply {
            background = a.rounded(a.col(R.color.surface), 32)
        }, a.lp(bottom = 14))
        body.addView(prev, a.lp())
    }

    private fun stepNotif(body: LinearLayout) {
        title(body, a.s("ob_not_t"), a.s("ob_not_d"))
        for (k in Store.uiKinds) {
            val row = LinearLayout(a).apply {
                orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
                background = a.rounded(a.col(R.color.surface), 20); setPadding(a.dp(18), a.dp(12), a.dp(14), a.dp(12))
            }
            row.addView(a.text(a.s("rem_$k"), 16f, R.color.text, 1), LinearLayout.LayoutParams(0, -2, 1f))
            val pill = FrameLayout(a)
            val thumb = View(a)
            pill.addView(thumb, FrameLayout.LayoutParams(a.dp(24), a.dp(24)))
            fun paint() {
                val on = Store.remindUi(a, k)
                pill.background = GradientDrawable().apply {
                    cornerRadius = a.dp(16).toFloat()
                    setColor(a.col(if (on) R.color.accent else R.color.track))
                    setStroke(a.dp(2), a.col(if (on) R.color.accent else R.color.text_dim))
                }
                thumb.background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(a.col(if (on) R.color.on_accent else R.color.text_dim)) }
                (thumb.layoutParams as FrameLayout.LayoutParams).apply {
                    gravity = (if (on) Gravity.END else Gravity.START) or Gravity.CENTER_VERTICAL
                    marginStart = a.dp(4); marginEnd = a.dp(4)
                }
                thumb.requestLayout()
            }
            paint()
            row.addView(pill, LinearLayout.LayoutParams(a.dp(56), a.dp(32)))
            row.pressable()
            row.setOnClickListener { Store.setRemindUi(a, k, !Store.remindUi(a, k)); paint() }
            body.addView(row, a.lp(bottom = 8))
        }
    }

    private fun askNotifPermission(next: () -> Unit) {
        Reminders.channel(a)
        if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(a, "android.permission.POST_NOTIFICATIONS") != PackageManager.PERMISSION_GRANTED) {
            a.requestPermissions(arrayOf("android.permission.POST_NOTIFICATIONS"), 12)
            afterNotif = next
        } else { Reminders.scheduleAll(a); next() }
    }
    private var afterBattery: (() -> Unit)? = null
    /** Asks Android to leave Islamify unrestricted so reminders arrive on time. Same approach as Stationify, with a settings fallback. */
    private fun askBattery(next: () -> Unit) {
        val pm = a.getSystemService(android.content.Context.POWER_SERVICE) as android.os.PowerManager
        if (pm.isIgnoringBatteryOptimizations(a.packageName)) { next(); return }
        val pkg = android.net.Uri.parse("package:" + a.packageName)
        val tries = listOf(
            android.content.Intent(android.provider.Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, pkg),
            android.content.Intent(android.provider.Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS),
            android.content.Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS, pkg),
        )
        afterBattery = next; sawPause = false
        for (i in tries) { try { a.startActivity(i); return } catch (e: Throwable) {} }
        afterBattery = null; next()
    }
    /** Called when the app comes back to the front (the battery screen closed). */
    private var sawPause = false
    fun paused() { if (afterBattery != null) sawPause = true }
    fun resumed() { val n = afterBattery; if (n != null && sawPause) { afterBattery = null; sawPause = false; n() } }
    private var afterNotif: (() -> Unit)? = null
    fun onNotifResult() { Reminders.scheduleAll(a); afterNotif?.invoke(); afterNotif = null }

    private fun stepApp(body: LinearLayout) {
        title(body, a.s("ob_app_t"), a.s("ob_app_d"))
        body.addView(a.text(a.s("theme"), 14f, R.color.text_dim, 1), a.lp(bottom = 8))
        body.addView(chips(listOf(a.s("theme_auto").substringBefore(" ("), a.s("theme_light"), a.s("theme_dark")), Store.themeChoice(a)) { i ->
            Store.setThemeChoice(a, i)
            AppCompatDelegate.setDefaultNightMode(Store.nightMode(a))
            render()
        }, a.lp(bottom = 20))
        body.addView(a.text(a.s("digits"), 14f, R.color.text_dim, 1), a.lp(bottom = 8))
        body.addView(chips(listOf("1 2 3", "١ ٢ ٣"), if (Store.hindi(a)) 1 else 0) { i ->
            Store.setHindi(a, i == 1); render()
        }, a.lp(bottom = 20))
        body.addView(a.text(a.s("text_size"), 14f, R.color.text_dim, 1), a.lp(bottom = 8))
        body.addView(chips(listOf(a.s("small"), a.s("medium"), a.s("large")), Store.sizeChoice(a)) { i ->
            Store.setSizeChoice(a, i); render()
        }, a.lp(bottom = 20))
        body.addView(a.text(a.s("rem_type"), 14f, R.color.text_dim, 1), a.lp(bottom = 8))
        body.addView(chips(listOf(a.s("rt_silent"), a.s("rt_voice")), if (Store.remType(a, "prayer") == 1) 1 else 0) { i ->
            for (k in listOf("prayer", "adhkar", "quran")) Store.setRemType(a, k, i)
            render()
        })
    }
}
