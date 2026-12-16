package com.ctmhod.islamify

import android.content.Context
import android.content.res.Configuration
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

fun Context.dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()
fun Context.col(id: Int): Int = ContextCompat.getColor(this, id)

fun Context.rounded(color: Int, radiusDp: Int): GradientDrawable = GradientDrawable().apply {
    setColor(color)
    cornerRadius = dp(radiusDp).toFloat()
}

object Fonts {
    private val cache = HashMap<String, Typeface>()
    private fun f(c: Context, name: String): Typeface = cache.getOrPut(name) { Typeface.createFromAsset(c.applicationContext.assets, "fonts/$name") }
    fun regular(c: Context) = f(c, "IBMPlexSansArabic-Regular.ttf")
    fun medium(c: Context) = f(c, "IBMPlexSansArabic-Medium.ttf")
    fun bold(c: Context) = f(c, "IBMPlexSansArabic-Bold.ttf")
    fun quran(c: Context) = f(c, "AmiriQuran-Regular.ttf")
}

/** weight: 0 regular, 1 medium, 2 bold */
fun Context.text(s: String, sp: Float, colorRes: Int, weight: Int = 0): TextView = TextView(this).apply {
    text = s
    setTextSize(TypedValue.COMPLEX_UNIT_SP, sp)
    setTextColor(col(colorRes))
    typeface = when (weight) { 2 -> Fonts.bold(context); 1 -> Fonts.medium(context); else -> Fonts.regular(context) }
    includeFontPadding = false
    setLineSpacing(0f, 1.2f)
}


/** Last system-bar insets seen. A fresh dispatch is not guaranteed on every cold start (it can
 *  arrive late or not at all), so views built later start from these and a re-dispatch is requested. */
object Bars { @Volatile var top = -1; @Volatile var left = 0; @Volatile var right = 0 }

/** Pad a content root for edge-to-edge (targetSdk 35+): status bar on top, nav bar on bottom.
 *  [contentTop] is the top padding the screens below already add themselves: the status bar only adds
 *  what that padding does not already cover, so the title sits at the same height on every launch. */
fun AppCompatActivity.edgePad(root: View, contentTop: Int = 0) {
    fun apply(v: View, top: Int, l: Int, r: Int, bottom: Int) {
        val t = if (contentTop > 0) maxOf(0, top + (8 * resources.displayMetrics.density).toInt() - contentTop) else top
        v.setPadding(l, t, r, bottom)
    }
    androidx.core.view.ViewCompat.setOnApplyWindowInsetsListener(root) { v, insets ->
        val i = insets.getInsets(androidx.core.view.WindowInsetsCompat.Type.systemBars())
        // Bottom: only a tappable nav bar (3-button) takes space; the gesture pill never does,
        // so both flavors place the tab bar the same distance above the screen edge.
        val bottom = insets.getInsets(androidx.core.view.WindowInsetsCompat.Type.tappableElement()).bottom
        Bars.top = i.top; Bars.left = i.left; Bars.right = i.right
        apply(v, i.top, i.left, i.right, bottom)
        androidx.core.view.WindowInsetsCompat.CONSUMED
    }
    if (Bars.top >= 0) apply(root, Bars.top, Bars.left, Bars.right, 0)
    root.post { androidx.core.view.ViewCompat.requestApplyInsets(root) }
}

fun Context.icon(res: Int, tintRes: Int, sizeDp: Int = 24): ImageView = ImageView(this).apply {
    setImageResource(res)
    setColorFilter(col(tintRes))
    layoutParams = LinearLayout.LayoutParams(dp(sizeDp), dp(sizeDp))
}

fun Context.lp(w: Int = LinearLayout.LayoutParams.MATCH_PARENT, h: Int = LinearLayout.LayoutParams.WRAP_CONTENT, top: Int = 0, bottom: Int = 0) =
    LinearLayout.LayoutParams(w, h).apply { topMargin = dp(top); bottomMargin = dp(bottom) }

fun View.pressable() {
    isClickable = true
    isFocusable = true
}

fun circleButton(c: Context, iconRes: Int, bgRes: Int = R.color.surface, tint: Int = R.color.title_text, sizeDp: Int = 48): View {
    val f = android.widget.FrameLayout(c)
    f.background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(c.col(bgRes)) }
    val i = ImageView(c).apply { setImageResource(iconRes); setColorFilter(c.col(tint)) }
    f.addView(i, android.widget.FrameLayout.LayoutParams(c.dp(24), c.dp(24), Gravity.CENTER))
    f.layoutParams = LinearLayout.LayoutParams(c.dp(sizeDp), c.dp(sizeDp))
    f.pressable()
    return f
}

/** Formats a time-of-day per the user's 12/24-hour choice, in the app language and digits. */
fun Context.fmtClock(ms: Long, tz: TimeZone? = null): String {
    val f = SimpleDateFormat(if (Store.hour24(this)) "H:mm" else "h:mm a", Locale(Store.lang(this)))
    // prayer times are computed in the saved city's zone, so they are shown in that zone too;
    // a device on another zone (the emulator runs on UTC) otherwise showed every time two hours early
    f.timeZone = tz ?: if (Store.hasCity(this)) TimeZone.getTimeZone(Store.cityTz(this)) else TimeZone.getDefault()
    return dg(f.format(Date(ms)))
}

/** True when the app is currently in night mode. */
fun Context.nightNow(): Boolean =
    resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES

/** A copy of this context forced into day or night, so theme colors resolve to that mode (temporary reading-screen toggle). */
fun Context.dayNight(night: Boolean): Context {
    val cfg = Configuration(resources.configuration)
    cfg.uiMode = (cfg.uiMode and Configuration.UI_MODE_NIGHT_MASK.inv()) or
        (if (night) Configuration.UI_MODE_NIGHT_YES else Configuration.UI_MODE_NIGHT_NO)
    return createConfigurationContext(cfg)
}

open class BaseActivity : AppCompatActivity() {
    /** The phone CALL key has no meaning here; consuming it avoids an Android framework crash. */
    override fun dispatchKeyEvent(event: android.view.KeyEvent): Boolean {
        if (event.keyCode == android.view.KeyEvent.KEYCODE_CALL) return true
        return super.dispatchKeyEvent(event)
    }

    override fun attachBaseContext(base: Context) {
        val l = Locale(Store.lang(base))
        Locale.setDefault(l)
        val cfg = Configuration(base.resources.configuration)
        cfg.setLocale(l)
        cfg.setLayoutDirection(l)
        super.attachBaseContext(base.createConfigurationContext(cfg))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // The theme starts black (no white flash at launch); from here on use the normal app colours.
        val bg = androidx.core.content.ContextCompat.getColor(this, R.color.bg)
        window.setBackgroundDrawable(android.graphics.drawable.ColorDrawable(bg))
        window.statusBarColor = bg
        window.navigationBarColor = bg
    }
}
