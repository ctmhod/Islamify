package com.ctmhod.islamify

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.hardware.GeomagneticField
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.location.Location
import android.location.LocationManager
import android.os.Build
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

/** Qibla compass: a themed dial whose needle points at the qibla bearing from the phone's GPS
 *  (falling back to the saved city). The page asks for location permission before the compass
 *  starts; denying it shows a clear state with a manual-city fallback. The needle uses true
 *  north (magnetic heading + local declination) and a low-pass filter against sensor jitter. */
class QiblaPage(val a: MainActivity) {
    companion object { var active: QiblaPage? = null }

    private var heading = 0f
    private var dial: QiblaDial? = null
    private var headingText: android.widget.TextView? = null
    private val sm = a.getSystemService(Context.SENSOR_SERVICE) as SensorManager
    private var listener: SensorEventListener? = null
    private var grav: FloatArray? = null
    private var mag: FloatArray? = null
    private var filt = 0f
    private var haveFilt = false

    private var holder: FrameLayout? = null
    private var denied = false
    private var locDone = false
    private var lat = 0.0
    private var lon = 0.0
    private var hasLoc = false
    private var decl = 0f

    private val KAABA_LAT = 21.4225
    private val KAABA_LON = 39.8262

    fun view(): View {
        active = this
        val h = FrameLayout(a)
        holder = h
        if (granted() && !Store.locationOff(a)) { useStored(); fetchGps() }
        refresh()
        return ToolsTab(a).page("tool_qibla") { h }
    }

    private fun refresh() {
        dial = null
        headingText = null
        val h = holder ?: return
        h.removeAllViews()
        h.addView(body())
    }

    private fun body(): View = when {
        !granted() -> permState()
        Store.locationOff(a) -> offState()
        !hasLoc && !locDone -> infoState(a.s("locating"), null)
        !hasLoc -> infoState(a.s("qibla_no_loc"), a.s("choose_city") to { CityPicker.show(a) { refresh() } })
        else -> compassView()
    }

    // ---------- permission ----------

    private fun granted(): Boolean =
        ContextCompat.checkSelfPermission(a, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
            ContextCompat.checkSelfPermission(a, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED

    fun onPerm(ok: Boolean) {
        denied = !ok
        if (ok) { useStored(); fetchGps() }
        refresh()
    }

    private fun permState(): View {
        val box = stateBox()
        box.addView(a.icon(R.drawable.ic_compass, R.color.title_text, 56), LinearLayout.LayoutParams(a.dp(56), a.dp(56)).apply { bottomMargin = a.dp(18) })
        // Permanently denied (no more system dialog): send the user to the phone settings.
        val noDialog = denied && !ActivityCompat.shouldShowRequestPermissionRationale(a, Manifest.permission.ACCESS_FINE_LOCATION)
        box.addView(a.text(a.s(if (denied) "qibla_denied" else "qibla_perm"), 15f, R.color.text).apply {
            gravity = Gravity.CENTER; setLineSpacing(0f, 1.4f)
        }, a.lp(bottom = 20))
        box.addView(pill(a.s(if (noDialog) "qibla_open_settings" else "qibla_allow"), true) {
            if (noDialog) try {
                a.startActivity(android.content.Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS).setData(android.net.Uri.parse("package:" + a.packageName)))
            } catch (e: Throwable) {}
            else a.requestPermissions(arrayOf(Manifest.permission.ACCESS_COARSE_LOCATION, Manifest.permission.ACCESS_FINE_LOCATION), 30)
        }, a.lp(bottom = 12))
        if (denied) box.addView(pill(a.s("choose_city"), false) { CityPicker.show(a) { refresh() } })
        return box
    }

    /** System Location switch is off: no direction from a stale or saved position. */
    private fun offState(): View {
        val box = stateBox()
        box.addView(a.icon(R.drawable.ic_compass, R.color.title_text, 56), LinearLayout.LayoutParams(a.dp(56), a.dp(56)).apply { bottomMargin = a.dp(18) })
        box.addView(a.text(a.s("loc_is_off"), 20f, R.color.text, 2).apply { gravity = Gravity.CENTER }, a.lp(bottom = 10))
        box.addView(a.text(a.s("loc_is_off_hint"), 14f, R.color.text_dim).apply { gravity = Gravity.CENTER; setLineSpacing(0f, 1.3f) }, a.lp(bottom = 20))
        box.addView(pill(a.s("turn_on_loc"), true) {
            try { a.startActivity(android.content.Intent(android.provider.Settings.ACTION_LOCATION_SOURCE_SETTINGS)) } catch (e: Throwable) {}
        })
        return box
    }

    /** Back from the phone settings (or any resume): re-check the Location switch. */
    fun resumed() {
        if (holder == null || !granted()) return
        if (Store.locationOff(a)) { hasLoc = false; locDone = false }
        else if (!hasLoc) { locDone = false; useStored(); fetchGps() }
        refresh()
    }

    private fun infoState(msg: String, action: Pair<String, () -> Unit>?): View {
        val box = stateBox()
        box.addView(a.icon(R.drawable.ic_compass, R.color.title_text, 56), LinearLayout.LayoutParams(a.dp(56), a.dp(56)).apply { bottomMargin = a.dp(18) })
        box.addView(a.text(msg, 15f, R.color.text_dim).apply { gravity = Gravity.CENTER }, a.lp(bottom = if (action != null) 20 else 0))
        if (action != null) box.addView(pill(action.first, true) { action.second() })
        return box
    }

    private fun stateBox(): LinearLayout = LinearLayout(a).apply {
        orientation = LinearLayout.VERTICAL
        gravity = Gravity.CENTER_HORIZONTAL
        setPadding(a.dp(28), a.dp(48), a.dp(28), a.dp(28))
    }

    private fun pill(label: String, primary: Boolean, tap: () -> Unit): View =
        a.text(label, 15f, if (primary) R.color.on_lime else R.color.text, 1).apply {
            gravity = Gravity.CENTER
            background = a.rounded(a.col(if (primary) R.color.lime else R.color.surface), 20)
            setPadding(a.dp(22), a.dp(14), a.dp(22), a.dp(14)); pressable()
            setOnClickListener { tap() }
        }

    // ---------- location ----------

    private fun setLoc(la: Double, lo: Double) {
        lat = la; lon = lo; hasLoc = true
        decl = GeomagneticField(la.toFloat(), lo.toFloat(), 0f, System.currentTimeMillis()).declination
    }

    private fun useStored() { if (!hasLoc && Store.hasCity(a)) setLoc(Store.cityLat(a), Store.cityLon(a)) }

    /** Fresh GPS fix; a recent last-known location applies instantly, the single update refines it. */
    private fun fetchGps() {
        try {
            val lm = a.getSystemService(LocationManager::class.java) ?: return
            var last: Location? = null
            for (p in lm.getProviders(true)) { try { val l = lm.getLastKnownLocation(p); if (l != null && (last == null || l.time > last.time)) last = l } catch (e: SecurityException) {} }
            if (last != null && System.currentTimeMillis() - last!!.time < 15 * 60_000L) setLoc(last!!.latitude, last!!.longitude)
            if (Build.VERSION.SDK_INT >= 28 && !lm.isLocationEnabled) { locDone = true; return }
            val fine = ContextCompat.checkSelfPermission(a, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
            val provs = lm.getProviders(true).filter { it != LocationManager.PASSIVE_PROVIDER && (fine || it != LocationManager.GPS_PROVIDER) }
            if (provs.isEmpty()) { locDone = true; return }
            var done = false
            val h = android.os.Handler(android.os.Looper.getMainLooper())
            val cancel = android.os.CancellationSignal()
            val listeners = ArrayList<android.location.LocationListener>()
            fun win(l: Location) {
                if (done) return
                done = true; locDone = true; cancel.cancel()
                for (x in listeners) try { lm.removeUpdates(x) } catch (e: Throwable) {}
                setLoc(l.latitude, l.longitude)
                refresh()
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
            h.postDelayed({ if (!done) { done = true; locDone = true; cancel.cancel(); for (x in listeners) try { lm.removeUpdates(x) } catch (e: Throwable) {}; refresh() } }, 10_000)
        } catch (e: SecurityException) { locDone = true }
    }

    // ---------- compass ----------

    private fun compassView(): View {
        val box = LinearLayout(a).apply { orientation = LinearLayout.VERTICAL }

        val bearing = qiblaBearing(lat, lon)
        val distKm = haversine(lat, lon, KAABA_LAT, KAABA_LON)
        if (Store.hasCity(a)) box.addView(a.text(Store.cityDisplay(a), 14f, R.color.text_dim), a.lp(bottom = 12))

        // compass card
        val card = LinearLayout(a).apply {
            orientation = LinearLayout.VERTICAL
            background = a.rounded(a.col(R.color.surface), 28)
            setPadding(a.dp(22), a.dp(22), a.dp(22), a.dp(18))
        }
        val d = QiblaDial(a, bearing)
        dial = d
        card.addView(d, LinearLayout.LayoutParams(-1, a.dp(300)))
        val ht = a.text(a.s("qibla_now", a.dg(0)), 15f, R.color.text_dim).apply { gravity = Gravity.CENTER }
        headingText = ht
        card.addView(ht, a.lp(top = 10))
        box.addView(card, a.lp(bottom = 14))

        // bearing + distance cards
        val row = LinearLayout(a).apply { orientation = LinearLayout.HORIZONTAL }
        row.addView(statCard(a.s("qibla_bearing"), a.dg(bearing.toInt()) + "°"), LinearLayout.LayoutParams(0, -2, 1f).apply { marginEnd = a.dp(10) })
        row.addView(statCard(a.s("qibla_dist"), a.s("qibla_km", a.dg(distKm.toInt()))), LinearLayout.LayoutParams(0, -2, 1f))
        box.addView(row, a.lp(bottom = 14))

        // tip card
        val tip = LinearLayout(a).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = a.rounded(a.col(R.color.nav_sel), 24)
            setPadding(a.dp(18), a.dp(16), a.dp(18), a.dp(16))
        }
        tip.addView(a.text(a.s("qibla_tip"), 14f, R.color.text), LinearLayout.LayoutParams(0, -2, 1f))
        tip.addView(a.icon(R.drawable.ic_info, R.color.title_text, 22), LinearLayout.LayoutParams(a.dp(22), a.dp(22)).apply { marginStart = a.dp(10) })
        box.addView(tip)

        return box
    }

    private fun statCard(label: String, value: String): View {
        val c = LinearLayout(a).apply {
            orientation = LinearLayout.VERTICAL
            background = a.rounded(a.col(R.color.surface), 24)
            setPadding(a.dp(18), a.dp(16), a.dp(18), a.dp(16))
        }
        c.addView(a.text(label, 13f, R.color.text_dim))
        c.addView(a.text(value, 26f, R.color.title_text, 2), a.lp(top = 6))
        return c
    }

    private fun qiblaBearing(lat: Double, lon: Double): Float {
        val phiK = Math.toRadians(KAABA_LAT)
        val phi = Math.toRadians(lat)
        val dLon = Math.toRadians(KAABA_LON - lon)
        val y = sin(dLon)
        val x = cos(phi) * kotlin.math.tan(phiK) - sin(phi) * cos(dLon)
        return ((Math.toDegrees(atan2(y, x)) + 360) % 360).toFloat()
    }

    private fun haversine(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val r = 6371.0
        val dLat = Math.toRadians(lat2 - lat1)
        val dLon = Math.toRadians(lon2 - lon1)
        val h = sin(dLat / 2) * sin(dLat / 2) + cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) * sin(dLon / 2) * sin(dLon / 2)
        return 2 * r * kotlin.math.asin(kotlin.math.sqrt(h))
    }

    // ---------- sensors ----------

    private fun startSensors() {
        if (listener != null) return
        val rot = sm.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR) ?: sm.getDefaultSensor(Sensor.TYPE_GEOMAGNETIC_ROTATION_VECTOR)
        val l = object : SensorEventListener {
            override fun onSensorChanged(e: SensorEvent) {
                when (e.sensor.type) {
                    Sensor.TYPE_ROTATION_VECTOR, Sensor.TYPE_GEOMAGNETIC_ROTATION_VECTOR -> {
                        val rm = FloatArray(9)
                        SensorManager.getRotationMatrixFromVector(rm, e.values)
                        val o = FloatArray(3)
                        SensorManager.getOrientation(rm, o)
                        onAz(((Math.toDegrees(o[0].toDouble()) + 360) % 360).toFloat())
                    }
                    Sensor.TYPE_ACCELEROMETER -> { grav = e.values.clone(); onGravMag() }
                    Sensor.TYPE_MAGNETIC_FIELD -> { mag = e.values.clone(); onGravMag() }
                }
            }
            override fun onAccuracyChanged(s: Sensor?, acc: Int) {}
        }
        listener = l
        if (rot != null) sm.registerListener(l, rot, SensorManager.SENSOR_DELAY_UI)
        else {
            sm.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)?.let { sm.registerListener(l, it, SensorManager.SENSOR_DELAY_UI) }
            sm.getDefaultSensor(Sensor.TYPE_MAGNETIC_FIELD)?.let { sm.registerListener(l, it, SensorManager.SENSOR_DELAY_UI) }
        }
    }

    private fun onGravMag() {
        val g = grav ?: return; val m = mag ?: return
        val rm = FloatArray(9); val i = FloatArray(9)
        if (!SensorManager.getRotationMatrix(rm, i, g, m)) return
        val o = FloatArray(3)
        SensorManager.getOrientation(rm, o)
        onAz(((Math.toDegrees(o[0].toDouble()) + 360) % 360).toFloat())
    }

    /** Magnetic azimuth in, true heading out: applies the local declination, then a low-pass
     *  filter so the needle settles instead of twitching with sensor noise. */
    private fun onAz(magAz: Float) {
        val az = (magAz + decl + 360) % 360
        if (!haveFilt) { filt = az; haveFilt = true } else {
            var d = az - filt
            if (d > 180) d -= 360; if (d < -180) d += 360
            if (abs(d) < 0.1f) return
            filt = (filt + d * 0.18f + 360) % 360
        }
        var dh = filt - heading
        if (dh > 180) dh -= 360; if (dh < -180) dh += 360
        if (abs(dh) < 0.5f) return
        heading = filt
        dial?.heading = filt
        dial?.invalidate()
        headingText?.text = a.s("qibla_now", a.dg(filt.toInt()))
    }

    private fun stopSensors() { listener?.let { sm.unregisterListener(it) }; listener = null }

    /** Themed dial: tick ring, Arabic cardinal letters (ش ق ج غ) that track the real directions,
     *  a top arrow, and the Kaaba marker pinned at the qibla bearing. */
    inner class QiblaDial(c: Context, private val qibla: Float) : View(c) {
        var heading = 0f

        override fun onAttachedToWindow() { super.onAttachedToWindow(); startSensors() }
        override fun onDetachedFromWindow() { stopSensors(); super.onDetachedFromWindow() }
        private val pTick = Paint(Paint.ANTI_ALIAS_FLAG)
        private val pArrow = Paint(Paint.ANTI_ALIAS_FLAG)
        private val pLine = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeWidth = a.dp(5).toFloat(); strokeCap = Paint.Cap.ROUND }
        private val arrow = Path()

        override fun onDraw(c: Canvas) {
            val cx = width / 2f
            val cy = height / 2f
            val r = Math.min(cx, cy) - a.dp(28)
            pTick.color = a.col(R.color.text_dim)
            pTick.strokeWidth = a.dp(1).toFloat()
            // tick ring (static; the letters and needle rotate against the heading)
            for (i in 0 until 72) {
                val ang = Math.toRadians(i * 5.0)
                val inner = if (i % 18 == 0) r - a.dp(14) else r - a.dp(8)
                c.drawLine(
                    (cx + inner * sin(ang)).toFloat(), (cy - inner * cos(ang)).toFloat(),
                    (cx + r * sin(ang)).toFloat(), (cy - r * cos(ang)).toFloat(), pTick)
            }
            // cardinal letters, rotated by -heading so they always mark the real directions
            val letters = arrayOf("ش", "ق", "ج", "غ")
            val pText = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = a.col(R.color.text_dim); textSize = a.dp(18).toFloat(); textAlign = Paint.Align.CENTER
                typeface = Fonts.bold(a)
            }
            for (i in 0 until 4) {
                val ang = Math.toRadians(i * 90.0 - heading)
                val rr = r - a.dp(30)
                val x = (cx + rr * sin(ang)).toFloat()
                val y = (cy - rr * cos(ang)).toFloat() + a.dp(6)
                c.drawText(letters[i], x, y, pText)
            }
            // top arrow marking "straight ahead"
            pArrow.color = a.col(R.color.title_text)
            arrow.reset()
            val ay = cy - r + a.dp(2)
            arrow.moveTo(cx, ay - a.dp(8))
            arrow.lineTo(cx - a.dp(7), ay - a.dp(20))
            arrow.lineTo(cx + a.dp(7), ay - a.dp(20))
            arrow.close()
            c.drawPath(arrow, pArrow)
            // qibla needle: rotates with (qibla bearing - heading)
            val na = Math.toRadians((qibla - heading).toDouble())
            val nx = (cx + (r - a.dp(44)) * sin(na)).toFloat()
            val ny = (cy - (r - a.dp(44)) * cos(na)).toFloat()
            pLine.color = a.col(R.color.title_text)
            c.drawLine(cx, cy, nx, ny, pLine)
            // hub
            val pHub = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = a.col(R.color.title_text) }
            c.drawCircle(cx, cy, a.dp(10).toFloat(), pHub)
            val pHubIn = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = a.col(R.color.lime) }
            c.drawCircle(cx, cy, a.dp(4).toFloat(), pHubIn)
            // kaaba marker at the needle end
            val pK = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = a.col(R.color.lime) }
            c.drawCircle(nx, ny, a.dp(20).toFloat(), pK)
            val dr = androidx.core.content.ContextCompat.getDrawable(a, R.drawable.ic_kaaba)!!.mutate()
            dr.setTint(a.col(R.color.on_lime))
            val s = a.dp(12)
            dr.setBounds((nx - s).toInt(), (ny - s).toInt(), (nx + s).toInt(), (ny + s).toInt())
            dr.draw(c)
        }
    }
}
