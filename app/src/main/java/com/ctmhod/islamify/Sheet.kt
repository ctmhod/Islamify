package com.ctmhod.islamify

import android.app.Dialog
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.Window
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

/** Bottom sheets in the app's own look. Used for every choice, message and picker. */
object Sheet {
    fun open(a: BaseActivity, title: String?, cancelable: Boolean = true, body: (LinearLayout, () -> Unit) -> Unit): Dialog {
        val d = Dialog(a)
        d.requestWindowFeature(Window.FEATURE_NO_TITLE)
        val sheet = LinearLayout(a).apply {
            orientation = LinearLayout.VERTICAL
            background = GradientDrawable().apply {
                setColor(a.col(R.color.surface))
                val r = a.dp(28).toFloat()
                cornerRadii = floatArrayOf(r, r, r, r, 0f, 0f, 0f, 0f)
            }
            setPadding(a.dp(20), a.dp(10), a.dp(20), a.dp(24))
        }
        sheet.addView(View(a).apply { background = a.rounded(a.col(R.color.track), 3) }, LinearLayout.LayoutParams(a.dp(40), a.dp(5)).apply { gravity = Gravity.CENTER_HORIZONTAL; bottomMargin = a.dp(14) })
        if (title != null) sheet.addView(a.text(title, 22f, R.color.title_text, 2), a.lp(bottom = 14))
        body(sheet) { d.dismiss() }
        d.setContentView(sheet)
        d.setCancelable(cancelable)
        d.window?.apply {
            setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            setGravity(Gravity.BOTTOM)
            setDimAmount(0.45f)
            setWindowAnimations(R.style.SheetAnim)
            decorView.setPadding(0, 0, 0, 0)
            // paint the sheet to the very bottom edge; without this the nav-bar / gesture strip
            // stays dimmed activity grey under the sheet (the dialog stops above the inset)
            androidx.core.view.WindowCompat.setDecorFitsSystemWindows(this, false)
            statusBarColor = Color.TRANSPARENT
            navigationBarColor = Color.TRANSPARENT
        }
        androidx.core.view.ViewCompat.setOnApplyWindowInsetsListener(sheet) { v, insets ->
            val bars = insets.getInsets(androidx.core.view.WindowInsetsCompat.Type.systemBars())
            v.setPadding(a.dp(20), a.dp(10), a.dp(20), a.dp(24) + bars.bottom)
            insets
        }
        d.setOnShowListener { androidx.core.view.ViewCompat.requestApplyInsets(sheet) }
        d.show()
        return d
    }

    fun button(a: BaseActivity, label: String, primary: Boolean, click: () -> Unit): TextView =
        a.text(label, 17f, if (primary) R.color.on_cta else R.color.title_text, 2).apply {
            gravity = Gravity.CENTER
            background = if (primary) a.rounded(a.col(R.color.cta_bg), 28) else a.rounded(a.col(R.color.surface_soft), 28)
            setPadding(a.dp(16), a.dp(15), a.dp(16), a.dp(15))
            pressable()
            setOnClickListener { click() }
        }

    /** One tap picks. [sel] is the selected index or -1 for a plain menu. */
    fun choose(a: BaseActivity, title: String, opts: List<String>, sel: Int, maxDp: Int = 0, onPick: (Int) -> Unit) {
        open(a, title) { sheet, close ->
            val box = LinearLayout(a).apply { orientation = LinearLayout.VERTICAL }
            sheet.addView(if (maxDp > 0) scroll(a, box, maxDp) else box)
            for ((i, o) in opts.withIndex()) {
                val on = i == sel
                val row = LinearLayout(a).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    background = a.rounded(a.col(if (on) R.color.nav_sel else R.color.surface_soft), 20)
                    setPadding(a.dp(18), a.dp(16), a.dp(16), a.dp(16))
                    pressable()
                    setOnClickListener { close(); onPick(i) }
                }
                row.addView(a.text(o, 17f, if (on) R.color.title_text else R.color.text, if (on) 2 else 1), LinearLayout.LayoutParams(0, -2, 1f))
                if (on) row.addView(a.icon(R.drawable.ic_check, R.color.title_text, 22))
                box.addView(row, a.lp(bottom = 8))
            }
        }
    }

    /** Message with stacked buttons. The first button is the main one. */
    fun message(a: BaseActivity, title: String, msg: String, buttons: List<Pair<String, () -> Unit>>, cancelable: Boolean = true) {
        open(a, title, cancelable) { box, close ->
            box.addView(a.text(msg, 16f, R.color.text_dim), a.lp(bottom = 18))
            for ((i, b) in buttons.withIndex()) box.addView(button(a, b.first, i == 0) { close(); b.second() }, a.lp(bottom = 8))
        }
    }

    fun scroll(a: BaseActivity, inner: View, maxDp: Int): View {
        val sv = object : ScrollView(a) {
            override fun onMeasure(w: Int, h: Int) = super.onMeasure(w, View.MeasureSpec.makeMeasureSpec(a.dp(maxDp), View.MeasureSpec.AT_MOST))
        }
        sv.isVerticalScrollBarEnabled = false
        sv.addView(inner, FrameLayout.LayoutParams(-1, -2))
        return sv
    }
}

/** On/off pill with a clear state: dark green with a light dot when on, pale with a grey dot when off. */
fun BaseActivity.settingsPill(on: Boolean): View {
    val a = this
    val f = FrameLayout(a)
    f.background = GradientDrawable().apply {
        cornerRadius = a.dp(16).toFloat()
        setColor(a.col(if (on) R.color.cta_bg else R.color.track))
        setStroke(a.dp(2), a.col(if (on) R.color.title_text else R.color.text_dim))
    }
    val t = View(a).apply { background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(a.col(if (on) R.color.on_cta else R.color.text_dim)) } }
    f.addView(t, FrameLayout.LayoutParams(a.dp(22), a.dp(22), (if (on) Gravity.END else Gravity.START) or Gravity.CENTER_VERTICAL).apply { marginStart = a.dp(4); marginEnd = a.dp(4) })
    f.layoutParams = LinearLayout.LayoutParams(a.dp(56), a.dp(32))
    return f
}
