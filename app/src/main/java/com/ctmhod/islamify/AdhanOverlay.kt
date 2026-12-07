package com.ctmhod.islamify

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.TextView

/** Full-screen adhan screen over other apps at prayer time. Needs the "display over other
 *  apps" grant (asked in onboarding and when the settings toggle is turned on). Shows for
 *  three minutes or until dismissed; the notification and its sound are unaffected. */
object AdhanOverlay {
    private var shown: View? = null
    private val handler = Handler(Looper.getMainLooper())
    private const val AUTO_DISMISS_MS = 3 * 60 * 1000L

    fun available(c: Context) = Build.VERSION.SDK_INT < 23 || Settings.canDrawOverlays(c)

    /** Set when the user was sent to the overlay screen; checked when the app comes back. */
    @JvmField var checkAfter = false

    fun appInfo(a: Activity) {
        try { a.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + a.packageName))) } catch (e: Throwable) {}
    }

    /** Back from the overlay screen: if Android still blocks it, explain the restricted-settings steps. */
    fun resumed(a: Activity, off: () -> Unit) {
        if (!checkAfter) return
        checkAfter = false
        if (available(a)) return
        off()
        Sheet.message(a as BaseActivity, a.s("ovl_blocked_t"), a.s("ovl_blocked"), listOf(
            a.s("open_app_info") to { appInfo(a) },
            a.s("not_now") to {}))
    }

    fun ask(a: Activity) {
        checkAfter = true
        val pkg = Uri.parse("package:" + a.packageName)
        val tries = listOf(
            Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, pkg),
            Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION),
        )
        for (i in tries) { try { a.startActivity(i); return } catch (e: Throwable) {} }
    }

    private fun dp(c: Context, v: Int) = (v * c.resources.displayMetrics.density).toInt()

    fun show(c: Context, prayer: String, title: String, body: String) {
        if (!available(c)) return  // optional: the notification and sound already work without it
        try {
            remove(c)
            val wm = c.getSystemService(Context.WINDOW_SERVICE) as WindowManager
            val ar = Store.lang(c) == "ar"
            fun col(r: Int) = androidx.core.content.ContextCompat.getColor(c, r)
            fun round(color: Int, r: Int) = GradientDrawable().apply { setColor(color); cornerRadius = dp(c, r).toFloat() }
            fun tv(t: String, sp: Float, color: Int, bold: Boolean) = TextView(c).apply {
                text = t; textSize = sp; setTextColor(color); gravity = Gravity.CENTER
                if (bold) typeface = Typeface.DEFAULT_BOLD
            }
            val root = LinearLayout(c).apply {
                orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER
                setBackgroundColor(col(R.color.bg))
                layoutDirection = if (ar) View.LAYOUT_DIRECTION_RTL else View.LAYOUT_DIRECTION_LTR
                setPadding(dp(c, 24), dp(c, 24), dp(c, 24), dp(c, 24))
            }
            val card = LinearLayout(c).apply {
                orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_HORIZONTAL
                background = round(col(R.color.surface), 28)
                setPadding(dp(c, 28), dp(c, 36), dp(c, 28), dp(c, 28))
            }
            card.addView(tv(c.s("adhan_word"), 15f, col(R.color.text_dim), false))
            card.addView(tv(c.s(prayer), 46f, col(R.color.title_text), true), LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(c, 8) })
            card.addView(tv(title, 19f, col(R.color.text), false), LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(c, 14) })
            card.addView(tv(body, 15f, col(R.color.text_dim), false), LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(c, 6) })
            val time = fmtTime(c, System.currentTimeMillis())
            card.addView(tv(time, 15f, col(R.color.text_dim), false), LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(c, 10) })
            val dismiss = tv(c.s("dismiss"), 16f, col(R.color.on_lime), true).apply {
                background = round(col(R.color.lime), 24)
                gravity = Gravity.CENTER
                setPadding(dp(c, 28), dp(c, 12), dp(c, 28), dp(c, 12))
                contentDescription = "btn_adhan_dismiss"
                setOnClickListener { remove(c) }
            }
            card.addView(dismiss, LinearLayout.LayoutParams(-2, -2).apply { topMargin = dp(c, 26) })
            root.addView(card, LinearLayout.LayoutParams(-1, -2))
            val lp = WindowManager.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                    WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                    WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON,
                PixelFormat.TRANSLUCENT,
            )
            wm.addView(root, lp)
            shown = root
            handler.postDelayed({ if (shown === root) remove(c) }, AUTO_DISMISS_MS)
        } catch (e: Throwable) { ErrorLog.write(c, "adhan screen", e) }
    }

    fun remove(c: Context) {
        val v = shown ?: return
        shown = null
        try { (c.getSystemService(Context.WINDOW_SERVICE) as WindowManager).removeView(v) } catch (e: Throwable) {}
    }
}
