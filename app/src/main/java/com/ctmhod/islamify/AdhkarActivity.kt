package com.ctmhod.islamify

import android.content.Intent
import android.content.res.Configuration
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.TextView
import androidx.appcompat.app.AppCompatDelegate
import androidx.recyclerview.widget.RecyclerView
import androidx.viewpager2.widget.ViewPager2
import android.content.res.ColorStateList
import kotlin.math.abs

class AdhkarActivity : BaseActivity() {
    private lateinit var type: String
    private lateinit var list: List<Dhikr>
    private lateinit var pager: ViewPager2
    private lateinit var adapter: Adapter
    private lateinit var autoPill: TextView
    private val handler = Handler(Looper.getMainLooper())

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        type = intent.getStringExtra("type") ?: "morning"
        list = Store.load(this)[type]!!

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(col(R.color.bg_top), col(R.color.bg_bottom)))
            setPadding(0, dp(12), 0, dp(12))
        }
        val top = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(dp(16), dp(8), dp(16), dp(4)) }
        val back = circleButton(this, R.drawable.ic_back, R.color.surface, R.color.accent, 44)
        back.rotationY = if (resources.configuration.layoutDirection == View.LAYOUT_DIRECTION_RTL) 180f else 0f
        back.setOnClickListener { finish() }
        top.addView(back)
        top.addView(text(s(type), 24f, R.color.accent, 2), LinearLayout.LayoutParams(0, -2, 1f).apply { marginStart = dp(14) })
        root.addView(top)

        pager = ViewPager2(this)
        adapter = Adapter()
        pager.adapter = adapter
        pager.offscreenPageLimit = 1
        pager.setPageTransformer { page, pos ->
            val p = abs(pos).coerceAtMost(1f)
            page.scaleX = 0.92f + 0.08f * (1 - p)
            page.scaleY = 0.92f + 0.08f * (1 - p)
            page.alpha = 1f - 0.5f * p
        }
        root.addView(pager, LinearLayout.LayoutParams(-1, 0, 1f))

        val bottom = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(dp(16), dp(8), dp(16), dp(4)) }
        val moon = circleButton(this, R.drawable.ic_moon, R.color.surface, R.color.accent, 52)
        moon.setOnClickListener {
            val dark = (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
            Store.setThemeChoice(this, if (dark) 1 else 2)
            AppCompatDelegate.setDefaultNightMode(Store.nightMode(this))
        }
        autoPill = text("", 15f, R.color.accent, 1).apply {
            gravity = Gravity.CENTER
            background = rounded(col(R.color.surface), 28)
            setPadding(dp(12), dp(16), dp(12), dp(16))
            pressable()
            setOnClickListener { Store.setAutoSwitch(this@AdhkarActivity, !Store.autoSwitch(this@AdhkarActivity)); refreshAuto() }
        }
        val aa = circleButton(this, R.drawable.ic_text, R.color.surface, R.color.accent, 52)
        aa.setOnClickListener { Store.setSizeChoice(this, (Store.sizeChoice(this) + 1) % 3); adapter.notifyDataSetChanged() }
        bottom.addView(moon)
        bottom.addView(autoPill, LinearLayout.LayoutParams(0, -2, 1f).apply { marginStart = dp(10); marginEnd = dp(10) })
        bottom.addView(aa)
        root.addView(bottom)
        setContentView(root)
        refreshAuto()

        val first = list.indexOfFirst { Store.remaining(this, type, it) > 0 }
        val start = savedInstanceState?.getInt("page") ?: (if (first < 0) 0 else first)
        pager.setCurrentItem(start, false)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putInt("page", pager.currentItem)
    }

    override fun onDestroy() { handler.removeCallbacksAndMessages(null); super.onDestroy() }

    private fun refreshAuto() { autoPill.text = s(if (Store.autoSwitch(this)) "auto_on" else "auto_off") }

    private fun idx(i: Int, n: Int): String = "\u2066${dg(i)} / ${dg(n)}\u2069"

    private inner class VH(val v: View) : RecyclerView.ViewHolder(v) {
        var indexPill: TextView? = null
        var ar: TextView? = null
        var note: TextView? = null
        var counter: TextView? = null
        var bar: ProgressBar? = null
        var share: View? = null
        var doneTitle: TextView? = null
        var doneSub: TextView? = null
        var again: TextView? = null
    }

    private inner class Adapter : RecyclerView.Adapter<VH>() {
        override fun getItemCount() = list.size + 1
        override fun getItemViewType(position: Int) = if (position < list.size) 0 else 1

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
            val page = FrameLayout(this@AdhkarActivity).apply {
                layoutParams = ViewGroup.LayoutParams(-1, -1)
                setPadding(dp(20), dp(8), dp(20), 0)
            }
            fun layer(startEnd: Int, top: Int, bottom: Int, alpha: Float) {
                val v = View(this@AdhkarActivity).apply { background = rounded(col(R.color.surface), 32); this.alpha = alpha }
                page.addView(v, FrameLayout.LayoutParams(-1, -1).apply { setMargins(dp(startEnd), dp(top), dp(startEnd), dp(bottom)) })
            }
            layer(14, 14, 14, 0.6f)
            layer(28, 28, 0, 0.35f)
            val card = LinearLayout(this@AdhkarActivity).apply {
                orientation = LinearLayout.VERTICAL
                background = rounded(col(R.color.surface), 32)
                elevation = dp(4).toFloat()
                setPadding(dp(20), dp(20), dp(20), dp(16))
            }
            page.addView(card, FrameLayout.LayoutParams(-1, -1).apply { bottomMargin = dp(28) })
            val h = VH(page)
            if (viewType == 0) {
                h.indexPill = text("", 18f, R.color.on_lime, 2).apply {
                    gravity = Gravity.CENTER
                    background = rounded(col(R.color.lime), 24)
                    setPadding(dp(24), dp(10), dp(24), dp(10))
                }
                card.addView(h.indexPill, LinearLayout.LayoutParams(-2, -2).apply { gravity = Gravity.CENTER_HORIZONTAL })
                val sv = ScrollView(this@AdhkarActivity).apply { isFillViewport = true; isVerticalScrollBarEnabled = false }
                val inner = LinearLayout(this@AdhkarActivity).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER; setPadding(0, dp(16), 0, dp(16)) }
                h.ar = TextView(this@AdhkarActivity).apply {
                    typeface = Fonts.quran(context)
                    setTextColor(col(R.color.text))
                    gravity = Gravity.CENTER
                    setLineSpacing(0f, 1.55f)
                    textDirection = View.TEXT_DIRECTION_RTL
                    pressable()
                }
                h.note = text("", 13f, R.color.text_dim).apply { gravity = Gravity.CENTER; textDirection = View.TEXT_DIRECTION_RTL }
                inner.addView(h.ar, LinearLayout.LayoutParams(-1, -2))
                inner.addView(h.note, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(16) })
                sv.addView(inner, FrameLayout.LayoutParams(-1, -2))
                card.addView(sv, LinearLayout.LayoutParams(-1, 0, 1f))
                h.counter = text("", 17f, R.color.accent, 2).apply { gravity = Gravity.CENTER }
                card.addView(h.counter, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(8); gravity = Gravity.CENTER_HORIZONTAL })
                h.bar = ProgressBar(this@AdhkarActivity, null, android.R.attr.progressBarStyleHorizontal).apply {
                    progressTintList = ColorStateList.valueOf(col(R.color.accent))
                    progressBackgroundTintList = ColorStateList.valueOf(col(R.color.track))
                }
                card.addView(h.bar, LinearLayout.LayoutParams(-1, dp(8)).apply { topMargin = dp(12) })
                val row = LinearLayout(this@AdhkarActivity).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
                h.share = circleButton(this@AdhkarActivity, R.drawable.ic_share, R.color.surface_soft, R.color.accent, 44)
                row.addView(h.share)
                row.addView(text(s("tap_hint"), 13f, R.color.text_dim).apply { gravity = Gravity.CENTER }, LinearLayout.LayoutParams(0, -2, 1f))
                row.addView(View(this@AdhkarActivity), LinearLayout.LayoutParams(dp(44), dp(44)))
                card.addView(row, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(12) })
            } else {
                card.gravity = Gravity.CENTER
                val circle = FrameLayout(this@AdhkarActivity).apply {
                    background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(col(R.color.lime)) }
                }
                circle.addView(icon(R.drawable.ic_check, R.color.on_lime, 56), FrameLayout.LayoutParams(dp(56), dp(56), Gravity.CENTER))
                card.addView(circle, LinearLayout.LayoutParams(dp(120), dp(120)))
                h.doneTitle = text("", 28f, R.color.accent, 2).apply { gravity = Gravity.CENTER }
                card.addView(h.doneTitle, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(24) })
                h.doneSub = text("", 16f, R.color.text_dim).apply { gravity = Gravity.CENTER }
                card.addView(h.doneSub, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(8) })
                h.again = text("", 17f, R.color.on_accent, 2).apply {
                    gravity = Gravity.CENTER
                    background = rounded(col(R.color.accent), 28)
                    setPadding(dp(28), dp(14), dp(28), dp(14))
                    pressable()
                }
                card.addView(h.again, LinearLayout.LayoutParams(-2, -2).apply { topMargin = dp(28); gravity = Gravity.CENTER_HORIZONTAL })
            }
            return h
        }

        override fun onBindViewHolder(h: VH, position: Int) {
            if (position >= list.size) {
                h.doneTitle!!.text = s("finished")
                h.doneSub!!.text = s("finished_sub", s(type))
                h.again!!.text = s("again")
                h.again!!.setOnClickListener {
                    Store.reset(this@AdhkarActivity, type)
                    notifyDataSetChanged()
                    pager.setCurrentItem(0, true)
                }
                return
            }
            val d = list[position]
            h.indexPill!!.text = idx(position + 1, list.size)
            h.ar!!.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, Store.arabicSp(this@AdhkarActivity))
            h.ar!!.text = d.ar
            if (d.note != null) { h.note!!.text = d.note; h.note!!.visibility = View.VISIBLE } else h.note!!.visibility = View.GONE
            h.bar!!.max = d.count
            refresh(h, d)
            val tap = View.OnClickListener { v -> count(h, d, position, v) }
            h.ar!!.setOnClickListener(tap)
            val cardV = (h.v as ViewGroup).getChildAt(2) as ViewGroup
            cardV.setOnClickListener(tap)
            val svV = cardV.getChildAt(1) as ViewGroup
            svV.setOnClickListener(tap)
            svV.getChildAt(0).setOnClickListener(tap)
            h.share!!.setOnClickListener {
                val send = Intent(Intent.ACTION_SEND).setType("text/plain")
                    .putExtra(Intent.EXTRA_TEXT, d.ar + "\n\n— Islamify")
                startActivity(Intent.createChooser(send, s("share")))
            }
        }

        private fun refresh(h: VH, d: Dhikr) {
            val rem = Store.remaining(this@AdhkarActivity, type, d)
            val done = d.count - rem
            h.counter!!.text = s("tap_count", dg(done), dg(d.count))
            h.bar!!.progress = done
        }

        private fun count(h: VH, d: Dhikr, position: Int, v: View) {
            val rem = Store.remaining(this@AdhkarActivity, type, d)
            if (rem <= 0) {
                if (position < list.size) pager.setCurrentItem(position + 1, true)
                return
            }
            Store.setRemaining(this@AdhkarActivity, type, d, rem - 1)
            refresh(h, d)
            if (rem - 1 == 0) {
                v.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                if (Store.autoSwitch(this@AdhkarActivity)) handler.postDelayed({ if (!isFinishing) pager.setCurrentItem(position + 1, true) }, 350)
            } else v.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
        }
    }
}
