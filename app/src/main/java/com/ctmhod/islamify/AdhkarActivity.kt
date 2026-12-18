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
import androidx.recyclerview.widget.RecyclerView
import androidx.viewpager2.widget.ViewPager2
import android.content.res.ColorStateList
import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.view.animation.PathInterpolator
import kotlin.math.abs

class AdhkarActivity : BaseActivity() {
    companion object {
        // Temporary real-theme reading toggle for this screen only; never stored, reset on close.
        var tempDark: Boolean? = null
    }
    private var effDark = false
    private lateinit var ui: android.content.Context
    private lateinit var type: String
    // every dhikr card reads the same way: one size from Settings, wide lines, a basmala that stays
    // on one line, and a long text that scrolls inside the card instead of shrinking
    private val longRead get() = true
    private lateinit var list: List<Dhikr>
    private lateinit var pager: ViewPager2
    private lateinit var adapter: Adapter
    private val handler = Handler(Looper.getMainLooper())

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        type = intent.getStringExtra("type") ?: "morning"
        list = Store.load(this)[type]!!
        effDark = tempDark ?: nightNow()
        ui = if (tempDark == null) this else dayNight(effDark)

        val root = LinearLayout(ui).apply {
            orientation = LinearLayout.VERTICAL
            background = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(ui.col(R.color.bg_top), ui.col(R.color.bg_bottom)))
            setPadding(0, dp(12), 0, dp(12))
        }
        val top = LinearLayout(ui).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(dp(16), dp(8), dp(16), dp(4)) }
        val back = circleButton(ui, R.drawable.ic_back, R.color.surface, R.color.title_text, 44).apply { contentDescription = "reader_back" }
        back.rotationY = if (resources.configuration.layoutDirection == View.LAYOUT_DIRECTION_RTL) 180f else 0f
        back.setOnClickListener { finish() }
        top.addView(back)
        top.addView(ui.text(s(type), 24f, R.color.title_text, 2), LinearLayout.LayoutParams(0, -2, 1f).apply { marginStart = dp(14); marginEnd = dp(14) })
        val mode = circleButton(ui, if (effDark) R.drawable.ic_sun else R.drawable.ic_moon, R.color.surface, R.color.title_text, 44)
        mode.setOnClickListener { tempDark = !effDark; recreate() }
        top.addView(mode)
        root.addView(top)

        pager = ViewPager2(this)
        adapter = Adapter()
        pager.adapter = adapter
        pager.offscreenPageLimit = 1
        pager.orientation = ViewPager2.ORIENTATION_VERTICAL
        pager.setPageTransformer { page, pos ->
            if (pos <= -1f || pos >= 1f) {
                page.alpha = 0f
            } else if (pos <= 0f) {
                // leaving card: slides up (natural scroll) and fades
                page.alpha = 1f + pos * 0.85f
                page.scaleX = 1f + pos * 0.03f
                page.scaleY = 1f + pos * 0.03f
                page.translationY = 0f
                page.translationZ = 2f
            } else {
                // next card: waits behind, then rises into place
                page.alpha = 1f - pos * 0.8f
                val sc = 0.94f + 0.06f * (1f - pos)
                page.scaleX = sc
                page.scaleY = sc
                page.translationY = -pos * page.height + pos * dp(28)
                page.translationZ = 0f
            }
        }
        root.addView(pager, LinearLayout.LayoutParams(-1, 0, 1f))

        edgePad(root)
        setContentView(root)

        val first = list.indexOfFirst { Store.remaining(this, type, it) > 0 }
        val start = savedInstanceState?.getInt("page") ?: (if (first < 0) 0 else first)
        pager.setCurrentItem(start, false)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putInt("page", pager.currentItem)
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        if (isFinishing) tempDark = null
        super.onDestroy()
    }

    // the last two words of a card stay on the same line, so no word sits alone at the bottom
    private fun keepLastWordsTogether(t: String): String {
        val m = Regex("\\s+(\\S+)\\s*$").find(t) ?: return t
        if (m.range.first <= 0) return t
        return t.substring(0, m.range.first) + "\u00A0" + m.groupValues[1]
    }

    private fun plain(t: String) = t.replace(Regex("[\\u064B-\\u065F\\u0670\\u06D6-\\u06DC\\u06DF-\\u06E8\\u06EA-\\u06ED]"), "")
    private fun shown(t: String) = t

    private var stepping = false
    private fun step(dir: Int) {
        val target = pager.currentItem + dir
        if (stepping || target < 0 || target >= adapter.itemCount) return
        stepping = true
        val size = pager.height.toFloat()
        val anim = ValueAnimator.ofFloat(0f, -dir * size)
        anim.duration = 380
        anim.interpolator = PathInterpolator(0.3f, 0f, 0.1f, 1f)
        var last = 0f
        pager.beginFakeDrag()
        anim.addUpdateListener { a ->
            val v = a.animatedValue as Float
            pager.fakeDragBy(v - last)
            last = v
        }
        anim.addListener(object : AnimatorListenerAdapter() {
            override fun onAnimationEnd(animation: Animator) { if (pager.isFakeDragging) pager.endFakeDrag(); stepping = false }
            override fun onAnimationCancel(animation: Animator) { if (pager.isFakeDragging) pager.endFakeDrag(); stepping = false }
        })
        anim.start()
    }

    private fun idx(i: Int, n: Int): String = "\u2066${dg(i)} / ${dg(n)}\u2069"

    private inner class VH(val v: View) : RecyclerView.ViewHolder(v) {
        var indexPill: TextView? = null
        var title: TextView? = null
        var ar: TextView? = null
        var scroll: ScrollView? = null
        var basm: TextView? = null
        var div: View? = null
        var note: TextView? = null
        var counter: TextView? = null
        var bar: ProgressBar? = null
        var share: View? = null
        var copy: View? = null
        var doneTitle: TextView? = null
        var doneSub: TextView? = null
    }

    private inner class Adapter : RecyclerView.Adapter<VH>() {
        override fun getItemCount() = list.size + 1
        override fun getItemViewType(position: Int) = if (position < list.size) 0 else 1

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
            val page = FrameLayout(ui).apply {
                layoutParams = ViewGroup.LayoutParams(-1, -1)
                setPadding(dp(20), dp(8), dp(20), 0)
            }
            fun layer(startEnd: Int, top: Int, bottom: Int, alpha: Float) {
                val v = View(ui).apply { background = rounded(ui.col(R.color.surface), 32); this.alpha = alpha }
                page.addView(v, FrameLayout.LayoutParams(-1, -1).apply { setMargins(dp(startEnd), dp(top), dp(startEnd), dp(bottom)) })
            }
            layer(14, 14, 14, 0.6f)
            layer(28, 28, 0, 0.35f)
            val card = LinearLayout(ui).apply {
                orientation = LinearLayout.VERTICAL
                background = rounded(ui.col(R.color.surface), 32)
                elevation = dp(4).toFloat()
                setPadding(dp(20), dp(20), dp(20), dp(16))
            }
            page.addView(card, FrameLayout.LayoutParams(-1, -1).apply { bottomMargin = dp(28) })
            val h = VH(page)
            if (viewType == 0) {
                h.indexPill = ui.text("", 18f, R.color.on_lime, 2).apply {
                    gravity = Gravity.CENTER
                    background = rounded(ui.col(R.color.lime), 24)
                    setPadding(dp(24), dp(10), dp(24), dp(10))
                }
                card.addView(h.indexPill, LinearLayout.LayoutParams(-2, -2).apply { gravity = Gravity.CENTER_HORIZONTAL })
                // surah cards (sleep adhkar: As-Sajdah, Al-Mulk) show their name here, under the chip
                h.title = ui.text("", 22f, R.color.title_text, 2).apply { gravity = Gravity.CENTER; textDirection = View.TEXT_DIRECTION_RTL; visibility = View.GONE }
                card.addView(h.title, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(16) })
                h.basm = TextView(ui).apply {
                    typeface = Fonts.quran(context)
                    setTextColor(ui.col(R.color.accent))
                    setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 24f)
                    gravity = Gravity.CENTER
                    textDirection = View.TEXT_DIRECTION_RTL
                    visibility = View.GONE
                }
                card.addView(h.basm, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(16) })
                val box = FrameLayout(ui)
                h.ar = TextView(ui).apply {
                    typeface = Fonts.quran(context)
                    setTextColor(ui.col(R.color.text))
                    gravity = Gravity.CENTER
                    setLineSpacing(0f, 1.2f)
                    textDirection = View.TEXT_DIRECTION_RTL
                    pressable()
                }
                // the text scrolls inside the fixed card with a soft fade at both edges, no scrollbar
                val sv = ScrollView(ui).apply {
                    isFillViewport = true; clipToPadding = false; isVerticalScrollBarEnabled = false
                    isVerticalFadingEdgeEnabled = true; setFadingEdgeLength(if (type == "sleep" || type == "wake_up") dp(72) else dp(56))
                }
                sv.addView(h.ar, FrameLayout.LayoutParams(-1, -2))
                h.scroll = sv
                box.addView(sv, FrameLayout.LayoutParams(-1, -1))
                val boxPad = if (type == "sleep" || type == "wake_up") dp(14) else dp(10)
                card.addView(box, LinearLayout.LayoutParams(-1, 0, 1f).apply { topMargin = dp(14); bottomMargin = boxPad })
                if (type == "sleep" || type == "wake_up") h.ar!!.setPadding(0, dp(6), 0, dp(18))
                h.note = ui.text("", 12f, R.color.text_dim).apply { gravity = Gravity.CENTER; textDirection = View.TEXT_DIRECTION_RTL }
                card.addView(h.note, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(2); bottomMargin = dp(6) })
                h.div = View(ui).apply { setBackgroundColor(ui.col(R.color.track)) }
                card.addView(h.div, LinearLayout.LayoutParams(-1, dp(1)).apply { topMargin = dp(6) })
                h.counter = ui.text("", 17f, R.color.title_text, 2).apply { gravity = Gravity.CENTER }
                card.addView(h.counter, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(8); gravity = Gravity.CENTER_HORIZONTAL })
                h.bar = ProgressBar(ui, null, android.R.attr.progressBarStyleHorizontal).apply {
                    progressTintList = ColorStateList.valueOf(ui.col(R.color.cta_bg))
                    progressBackgroundTintList = ColorStateList.valueOf(ui.col(R.color.track))
                }
                card.addView(h.bar, LinearLayout.LayoutParams(-1, dp(8)).apply { topMargin = dp(12) })
                val row = LinearLayout(ui).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
                h.copy = circleButton(ui, R.drawable.ic_copy, R.color.surface_soft, R.color.title_text, 44)
                row.addView(h.copy)
                row.addView(ui.text(s("tap_hint"), 13f, R.color.text_dim).apply { gravity = Gravity.CENTER }, LinearLayout.LayoutParams(0, -2, 1f))
                h.share = circleButton(ui, R.drawable.ic_share, R.color.surface_soft, R.color.title_text, 44)
                row.addView(h.share, LinearLayout.LayoutParams(dp(44), dp(44)))
                card.addView(row, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(12) })
            } else {
                card.gravity = Gravity.CENTER
                val circle = FrameLayout(ui).apply {
                    background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(ui.col(R.color.lime)) }
                }
                circle.addView(ui.icon(R.drawable.ic_check, R.color.on_lime, 56), FrameLayout.LayoutParams(dp(56), dp(56), Gravity.CENTER))
                card.addView(circle, LinearLayout.LayoutParams(dp(120), dp(120)))
                h.doneTitle = ui.text("", 28f, R.color.title_text, 2).apply { gravity = Gravity.CENTER }
                card.addView(h.doneTitle, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(24) })
                h.doneSub = ui.text("", 16f, R.color.text_dim).apply { gravity = Gravity.CENTER }
                card.addView(h.doneSub, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(8) })
            }
            return h
        }

        override fun onBindViewHolder(h: VH, position: Int) {
            if (position >= list.size) {
                h.doneTitle!!.text = s("finished")
                h.doneSub!!.text = s("finished_sub", s(type))
                return
            }
            val d = list[position]
            val bsFull = "بِسْمِ اللَّهِ الرَّحْمَنِ الرَّحِيمِ"
            h.indexPill!!.text = idx(position + 1, list.size)
            h.scroll!!.scrollTo(0, 0)
            if (d.surah > 0) {
                // full surah from the app's own quran data, same reading style as the quran reader
                val sur = Quran.surahs(this@AdhkarActivity).first { it.n == d.surah }
                h.title!!.text = "\u0633\u0648\u0631\u0629 " + sur.ar
                h.title!!.visibility = View.VISIBLE
                h.basm!!.visibility = View.GONE
                androidx.core.widget.TextViewCompat.setAutoSizeTextTypeWithDefaults(h.ar!!, androidx.core.widget.TextViewCompat.AUTO_SIZE_TEXT_TYPE_NONE)
                val sp = Store.arabicSp(this@AdhkarActivity) * 25f / 29f
                h.ar!!.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, sp)
                h.ar!!.gravity = Gravity.CENTER_HORIZONTAL
                h.ar!!.setLineSpacing(0f, 1.45f)
                h.ar!!.breakStrategy = android.graphics.text.LineBreaker.BREAK_STRATEGY_BALANCED
                h.ar!!.hyphenationFrequency = android.text.Layout.HYPHENATION_FREQUENCY_NONE
                h.ar!!.layoutDirection = View.LAYOUT_DIRECTION_RTL
                val sb = android.text.SpannableStringBuilder(bsFull + "\n")
                for ((i, t) in Quran.ayahs(this@AdhkarActivity, d.surah).withIndex()) {
                    sb.append(t).append('\u00A0')
                    val st = sb.length
                    sb.append('\u00A0')
                    sb.setSpan(AyahSpan(Quran.arDigits(i + 1), ui.col(R.color.lime), ui.col(R.color.accent), ui.col(R.color.on_lime), Fonts.medium(ui)), st, st + 1, android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                    sb.append(' ')
                }
                h.ar!!.text = sb
            } else {
                h.title!!.visibility = View.GONE
                h.ar!!.gravity = Gravity.CENTER
                val full = shown(d.ar)
                val bs = "بسم الله الرحمن الرحيم"
                if (longRead) {
                    // sleep and wake-up: the size from Settings, never shrunk to fit, wide lines and a
                    // basmala of its own; a long dhikr scrolls inside the card instead of getting smaller
                    h.ar!!.setLineSpacing(0f, 1.5f)
                    androidx.core.widget.TextViewCompat.setAutoSizeTextTypeWithDefaults(h.ar!!, androidx.core.widget.TextViewCompat.AUTO_SIZE_TEXT_TYPE_NONE)
                    h.ar!!.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, Store.arabicSp(this@AdhkarActivity))
                } else {
                    h.ar!!.setLineSpacing(0f, 1.2f)
                    androidx.core.widget.TextViewCompat.setAutoSizeTextTypeUniformWithConfiguration(h.ar!!, 14, Store.arabicSp(this@AdhkarActivity).toInt(), 1, android.util.TypedValue.COMPLEX_UNIT_SP)
                }
                val pl = plain(d.ar)
                if (pl.startsWith(bs) && pl.length > bs.length + 3) {
                    var n = 0; var cut = 0
                    val src = d.ar
                    while (cut < src.length && n < bs.length) { if (plain(src[cut].toString()).isNotEmpty()) n++; cut++ }
                    // carry the diacritics that belong to the last letter over with the basmala
                    while (cut < src.length && plain(src[cut].toString()).isEmpty()) cut++
                    if (longRead) {
                        // one block, so the card stays balanced: the basmala is the first line
                        h.basm!!.visibility = View.GONE
                        h.ar!!.text = bsFull + "\n" + keepLastWordsTogether(src.substring(cut).trim())
                    } else {
                        h.basm!!.text = src.substring(0, cut).trim()
                        h.basm!!.visibility = View.VISIBLE
                        h.ar!!.text = src.substring(cut).trim()
                    }
                } else {
                    h.basm!!.visibility = View.GONE
                    var body = full
                    if (longRead) {
                        // a basmala that sits inside a longer dhikr stays in its own sentence, but it
                        // never breaks across two lines
                        val tight = bsFull.replace(' ', '\u00A0')
                        body = body.replace(bsFull, tight).replace(bs, tight)
                        // no single word left alone on the closing line of the card
                        body = keepLastWordsTogether(body)
                    }
                    h.ar!!.text = body
                }
            }
            if (d.note != null) { h.note!!.text = d.note; h.note!!.visibility = View.VISIBLE } else h.note!!.visibility = View.GONE
            h.bar!!.max = d.count
            refresh(h, d)
            val tap = View.OnClickListener { v -> count(h, d, position, v) }
            h.ar!!.setOnClickListener(tap)
            val cardV = (h.v as ViewGroup).getChildAt(2) as ViewGroup
            cardV.setOnClickListener(tap)
            cardV.getChildAt(1).setOnClickListener(tap)
            h.copy!!.setOnClickListener {
                val body = if (d.surah > 0) {
                    val sur = Quran.surahs(this@AdhkarActivity).first { it.n == d.surah }
                    "\u0633\u0648\u0631\u0629 " + sur.ar + "\n" + Quran.ayahs(this@AdhkarActivity, d.surah).joinToString(" ")
                } else d.ar
                val cm = getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
                cm.setPrimaryClip(android.content.ClipData.newPlainText("Islamify", body))
                android.widget.Toast.makeText(this@AdhkarActivity, s("copied"), android.widget.Toast.LENGTH_SHORT).show()
            }
            h.share!!.setOnClickListener {
                val body = if (d.surah > 0) {
                    val sur = Quran.surahs(this@AdhkarActivity).first { it.n == d.surah }
                    "\u0633\u0648\u0631\u0629 " + sur.ar + "\n" + Quran.ayahs(this@AdhkarActivity, d.surah).joinToString(" ")
                } else d.ar
                val send = Intent(Intent.ACTION_SEND).setType("text/plain")
                    .putExtra(Intent.EXTRA_TEXT, body + "\n\n— Islamify")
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
                step(1)
                return
            }
            Store.setRemaining(this@AdhkarActivity, type, d, rem - 1)
            refresh(h, d)
            if (rem - 1 == 0) {
                v.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                handler.postDelayed({ if (!isFinishing) step(1) }, 180)
            } else v.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
        }
    }
}
