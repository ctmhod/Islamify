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
    private lateinit var type: String
    private lateinit var list: List<Dhikr>
    private lateinit var pager: ViewPager2
    private lateinit var adapter: Adapter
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

        setContentView(root)

        val first = list.indexOfFirst { Store.remaining(this, type, it) > 0 }
        val start = savedInstanceState?.getInt("page") ?: (if (first < 0) 0 else first)
        pager.setCurrentItem(start, false)
        pager.registerOnPageChangeCallback(object : ViewPager2.OnPageChangeCallback() {
            override fun onPageSelected(position: Int) {
                if (playingId != null && playingId != list.getOrNull(position)?.id) { stopAudio(); adapter.notifyDataSetChanged() }
            }
        })
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putInt("page", pager.currentItem)
    }

    private var player: android.media.MediaPlayer? = null
    private var playingId: String? = null
    private fun stopAudio() {
        try { player?.release() } catch (e: Throwable) {}
        player = null; playingId = null
    }
    override fun onPause() { stopAudio(); super.onPause() }
    override fun onDestroy() { stopAudio(); handler.removeCallbacksAndMessages(null); super.onDestroy() }

    private fun plain(t: String) = t.replace(Regex("[\\u064B-\\u065F\\u0670\\u06D6-\\u06DC\\u06DF-\\u06E8\\u06EA-\\u06ED]"), "")
    private fun shown(t: String) = if (Store.tashkeel(this)) t else plain(t)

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
        var ar: TextView? = null
        var basm: TextView? = null
        var div: View? = null
        var note: TextView? = null
        var counter: TextView? = null
        var bar: ProgressBar? = null
        var share: View? = null
        var play: android.widget.FrameLayout? = null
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
                h.basm = TextView(this@AdhkarActivity).apply {
                    typeface = Fonts.quran(context)
                    setTextColor(col(R.color.accent))
                    setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 24f)
                    gravity = Gravity.CENTER
                    textDirection = View.TEXT_DIRECTION_RTL
                    visibility = View.GONE
                }
                card.addView(h.basm, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(16) })
                val box = FrameLayout(this@AdhkarActivity)
                h.ar = TextView(this@AdhkarActivity).apply {
                    typeface = Fonts.quran(context)
                    setTextColor(col(R.color.text))
                    gravity = Gravity.CENTER
                    setLineSpacing(0f, 1.2f)
                    textDirection = View.TEXT_DIRECTION_RTL
                    pressable()
                }
                box.addView(h.ar, FrameLayout.LayoutParams(-1, -1))
                card.addView(box, LinearLayout.LayoutParams(-1, 0, 1f).apply { topMargin = dp(14); bottomMargin = dp(10) })
                h.note = text("", 12f, R.color.text_dim).apply { gravity = Gravity.CENTER; textDirection = View.TEXT_DIRECTION_RTL }
                card.addView(h.note, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(2); bottomMargin = dp(6) })
                h.div = View(this@AdhkarActivity).apply { setBackgroundColor(col(R.color.track)) }
                card.addView(h.div, LinearLayout.LayoutParams(-1, dp(1)).apply { topMargin = dp(6) })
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
                h.play = circleButton(this@AdhkarActivity, R.drawable.ic_play, R.color.surface_soft, R.color.accent, 44) as android.widget.FrameLayout
                row.addView(h.play)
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
                    pager.setCurrentItem(0, false)
                }
                return
            }
            val d = list[position]
            h.indexPill!!.text = idx(position + 1, list.size)
            val maxSp = Store.arabicSp(this@AdhkarActivity).toInt()
            androidx.core.widget.TextViewCompat.setAutoSizeTextTypeUniformWithConfiguration(h.ar!!, 14, maxSp, 1, android.util.TypedValue.COMPLEX_UNIT_SP)
            val full = shown(d.ar)
            val bs = "بسم الله الرحمن الرحيم"
            val pl = plain(d.ar)
            if (pl.startsWith(bs) && pl.length > bs.length + 3) {
                var n = 0; var cut = 0
                val src = if (Store.tashkeel(this@AdhkarActivity)) d.ar else pl
                while (cut < src.length && n < bs.length) { if (plain(src[cut].toString()).isNotEmpty()) n++; cut++ }
                h.basm!!.text = src.substring(0, cut).trim()
                h.basm!!.visibility = View.VISIBLE
                h.ar!!.text = src.substring(cut).trim()
            } else { h.basm!!.visibility = View.GONE; h.ar!!.text = full }
            if (d.note != null) { h.note!!.text = d.note; h.note!!.visibility = View.VISIBLE } else h.note!!.visibility = View.GONE
            h.bar!!.max = d.count
            refresh(h, d)
            val tap = View.OnClickListener { v -> count(h, d, position, v) }
            h.ar!!.setOnClickListener(tap)
            val cardV = (h.v as ViewGroup).getChildAt(2) as ViewGroup
            cardV.setOnClickListener(tap)
            cardV.getChildAt(1).setOnClickListener(tap)
            val clip = Audio.file(this@AdhkarActivity, d.id)
            h.play!!.visibility = if (clip != null) View.VISIBLE else View.INVISIBLE
            setPlayIcon(h, playingId == d.id)
            h.play!!.setOnClickListener { if (playingId == d.id) stopAudio() else playAudio(h, d) }
            h.share!!.setOnClickListener {
                val send = Intent(Intent.ACTION_SEND).setType("text/plain")
                    .putExtra(Intent.EXTRA_TEXT, d.ar + "\n\n— Islamify")
                startActivity(Intent.createChooser(send, s("share")))
            }
        }

        fun setPlayIcon(h: VH, playing: Boolean) {
            ((h.play!!.getChildAt(0)) as android.widget.ImageView).setImageResource(if (playing) R.drawable.ic_pause else R.drawable.ic_play)
        }

        /** Plays the clip once for each remaining count; every finished play counts one. */
        fun playAudio(h: VH, d: Dhikr) {
            val f = Audio.file(this@AdhkarActivity, d.id) ?: return
            stopAudio()
            playingId = d.id
            setPlayIcon(h, true)
            fun once() {
                val mp = android.media.MediaPlayer()
                player = mp
                try {
                    mp.setDataSource(f.absolutePath)
                    mp.setOnCompletionListener {
                        val rem = Store.remaining(this@AdhkarActivity, type, d)
                        if (rem > 0) { Store.setRemaining(this@AdhkarActivity, type, d, rem - 1); refresh(h, d) }
                        if (playingId == d.id && Store.remaining(this@AdhkarActivity, type, d) > 0) { mp.release(); once() }
                        else { stopAudio(); notifyDataSetChanged() }
                    }
                    mp.setOnErrorListener { _, _, _ -> ErrorLog.write(this@AdhkarActivity, "audio", RuntimeException("playback error")); stopAudio(); notifyDataSetChanged(); true }
                    mp.prepare(); mp.start()
                } catch (e: Throwable) { ErrorLog.write(this@AdhkarActivity, "audio", e); stopAudio(); notifyDataSetChanged() }
            }
            once()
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
