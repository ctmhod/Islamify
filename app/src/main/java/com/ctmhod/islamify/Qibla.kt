package com.ctmhod.islamify

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

/** Qibla compass: a themed dial that rotates with the phone; the Kaaba marker sits at the qibla
 *  bearing from the user's stored location. */
class QiblaPage(val a: MainActivity) {
    private var heading = 0f
    private var dial: QiblaDial? = null
    private var headingText: android.widget.TextView? = null
    private val sm = a.getSystemService(Context.SENSOR_SERVICE) as SensorManager
    private var listener: SensorEventListener? = null

    private val KAABA_LAT = 21.4225
    private val KAABA_LON = 39.8262

    fun view(): View = ToolsTab(a).page("tool_qibla") { body() }

    private fun body(): View {
        val box = LinearLayout(a).apply { orientation = LinearLayout.VERTICAL }

        if (!Store.hasCity(a)) {
            box.addView(a.text(a.s("qibla_no_loc"), 15f, R.color.text_dim), a.lp(bottom = 12))
        }
        val lat = Store.cityLat(a); val lon = Store.cityLon(a)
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

    private fun startSensors() {
        if (listener != null) return
        val rot = sm.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR) ?: return
        val l = object : SensorEventListener {
            override fun onSensorChanged(e: SensorEvent) {
                val rm = FloatArray(9)
                SensorManager.getRotationMatrixFromVector(rm, e.values)
                val o = FloatArray(3)
                SensorManager.getOrientation(rm, o)
                val az = ((Math.toDegrees(o[0].toDouble()) + 360) % 360).toFloat()
                var d = az - heading
                if (d > 180) d -= 360
                if (d < -180) d += 360
                if (kotlin.math.abs(d) < 1f) return
                heading = az
                dial?.heading = az
                dial?.invalidate()
                headingText?.text = a.s("qibla_now", a.dg(az.toInt()))
            }
            override fun onAccuracyChanged(s: Sensor?, acc: Int) {}
        }
        listener = l
        sm.registerListener(l, rot, SensorManager.SENSOR_DELAY_UI)
    }

    private fun stopSensors() { listener?.let { sm.unregisterListener(it) }; listener = null }

    /** Themed dial: tick ring, Arabic cardinal letters (ش ق ج غ), a top arrow, and the Kaaba marker
     *  pinned at the qibla bearing. The whole card content rotates against the heading. */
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
            // tick ring (static, card does not rotate; the needle does)
            for (i in 0 until 72) {
                val ang = Math.toRadians(i * 5.0)
                val inner = if (i % 18 == 0) r - a.dp(14) else r - a.dp(8)
                c.drawLine(
                    (cx + inner * sin(ang)).toFloat(), (cy - inner * cos(ang)).toFloat(),
                    (cx + r * sin(ang)).toFloat(), (cy - r * cos(ang)).toFloat(), pTick)
            }
            // cardinal letters at N E S W (static)
            val letters = arrayOf("ش", "ق", "ج", "غ")
            val pText = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = a.col(R.color.text_dim); textSize = a.dp(18).toFloat(); textAlign = Paint.Align.CENTER
                typeface = Fonts.bold(a)
            }
            for (i in 0 until 4) {
                val ang = Math.toRadians(i * 90.0)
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
