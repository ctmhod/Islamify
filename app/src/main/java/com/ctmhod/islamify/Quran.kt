package com.ctmhod.islamify

import android.content.Intent
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.text.Layout
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.style.ReplacementSpan
import android.view.Gravity
import android.view.View
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import org.json.JSONArray
import java.util.Calendar

class Surah(val n: Int, val ar: String, val en: String, val enTr: String, val meccan: Boolean, val count: Int, val bismillah: Boolean)

object Quran {
    private var list: List<Surah>? = null
    private var lines: Map<Int, List<String>>? = null

    fun surahs(c: android.content.Context): List<Surah> {
        list?.let { return it }
        val t = c.assets.open("surahs.json").bufferedReader(Charsets.UTF_8).use { it.readText() }
        val arr = JSONArray(t)
        val out = ArrayList<Surah>()
        for (i in 0 until arr.length()) {
            val o = arr.getJSONArray(i)
            out.add(Surah(o.getInt(0), o.getString(1), o.getString(2), o.getString(3), o.getString(4) == "makkah", o.getInt(5), o.getBoolean(6)))
        }
        list = out
        return out
    }

    fun ayahs(c: android.content.Context, n: Int): List<String> {
        if (lines == null) {
            val m = HashMap<Int, ArrayList<String>>()
            c.assets.open("quran.txt").bufferedReader(Charsets.UTF_8).useLines { seq ->
                for (l in seq) {
                    val a = l.indexOf('|'); val b = l.indexOf('|', a + 1)
                    if (a < 0 || b < 0) continue
                    m.getOrPut(l.substring(0, a).toInt()) { ArrayList() }.add(l.substring(b + 1))
                }
            }
            lines = m
        }
        return lines!![n] ?: emptyList()
    }

    private val strip = Regex("[\\u064B-\\u065F\\u0670\\u0640]")
    private val junk = Regex("[^\\p{L}\\p{N}]")
    fun norm(s: String): String = strip.replace(s.lowercase(), "")
        .replace('أ', 'ا').replace('إ', 'ا').replace('آ', 'ا').replace('ٱ', 'ا').replace('ة', 'ه').replace('ى', 'ي')
        .let { junk.replace(it, "") }

    fun latinDigits(s: String): String {
        val sb = StringBuilder()
        for (ch in s) sb.append(when (ch) { in '٠'..'٩' -> '0' + (ch - '٠'); in '۰'..'۹' -> '0' + (ch - '۰'); else -> ch })
        return sb.toString()
    }

    fun arDigits(n: Int): String {
        val sb = StringBuilder()
        for (ch in n.toString()) sb.append('٠' + (ch - '0'))
        return sb.toString()
    }

    fun search(c: android.content.Context, q: String): List<Surah> {
        val t = latinDigits(q.trim())
        if (t.isEmpty()) return emptyList()
        val all = surahs(c)
        if (t.all { it.isDigit() }) return all.filter { it.n.toString().startsWith(t) }.take(5)
        val nq = norm(t)
        if (nq.isEmpty()) return emptyList()
        fun starts(s: Surah) = norm(s.ar).removePrefix("ال").startsWith(nq) || norm(s.en).removePrefix("al").startsWith(nq)
        val hits = all.filter { norm(it.ar).contains(nq) || norm(it.en).contains(nq) || norm(it.enTr).contains(nq) }
        return (hits.filter { starts(it) } + hits.filter { !starts(it) }).take(5)
    }

    fun title(c: BaseActivity, s: Surah) = if (Store.lang(c) == "ar") s.ar else s.en
}

/** The green ayah-end medallion with the verse number. */
class AyahSpan(private val num: String, private val fill: Int, private val ring: Int, private val ink: Int, private val tf: android.graphics.Typeface) : ReplacementSpan() {
    override fun getSize(paint: Paint, text: CharSequence?, start: Int, end: Int, fm: Paint.FontMetricsInt?): Int = (paint.textSize * 0.95f).toInt()
    override fun draw(canvas: Canvas, text: CharSequence?, start: Int, end: Int, x: Float, top: Int, y: Int, bottom: Int, paint: Paint) {
        val d = paint.textSize * 0.74f
        val cx = x + paint.textSize * 0.47f
        val cy = y - paint.textSize * 0.36f
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        p.style = Paint.Style.FILL; p.color = fill
        canvas.drawCircle(cx, cy, d / 2, p)
        p.style = Paint.Style.STROKE; p.strokeWidth = paint.textSize * 0.06f; p.color = ring
        canvas.drawCircle(cx, cy, d / 2, p)
        val tp = Paint(Paint.ANTI_ALIAS_FLAG)
        tp.typeface = tf; tp.color = ink; tp.textAlign = Paint.Align.CENTER
        tp.textSize = d * (if (num.length > 2) 0.38f else 0.5f)
        val fmx = tp.fontMetrics
        canvas.drawText(num, cx, cy - (fmx.ascent + fmx.descent) / 2, tp)
    }
}

class QuranActivity : BaseActivity() {
    companion object {
        // Temporary real-theme reading toggle for this screen only; never stored, reset on close.
        var tempDark: Boolean? = null
        // Scroll offset carried across the recreate() the mode toggle triggers
        var keepScroll: Int = -1
    }
    private var svRef: ScrollView? = null

    override fun onDestroy() {
        if (isFinishing) tempDark = null
        super.onDestroy()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val n = intent.getIntExtra("n", 1).coerceIn(1, 114)
        Store.setQLastSurah(this, n)
        val sur = Quran.surahs(this)[n - 1]
        Store.markQuranOpened(this)
        if (n == 18) Store.markKahf(this)
        val effDark = tempDark ?: nightNow()
        val ui = if (tempDark == null) this else dayNight(effDark)
        val root = LinearLayout(ui).apply {
            orientation = LinearLayout.VERTICAL
            background = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(ui.col(R.color.bg_top), ui.col(R.color.bg_bottom)))
            setPadding(0, dp(12), 0, 0)
        }
        // Drop the header below the status bar, matching the adhkar session screen
        androidx.core.view.ViewCompat.setOnApplyWindowInsetsListener(root) { v, insets ->
            val i = insets.getInsets(androidx.core.view.WindowInsetsCompat.Type.statusBars())
            v.setPadding(0, dp(12) + i.top, 0, 0)
            androidx.core.view.WindowInsetsCompat.CONSUMED
        }
        // header: back at the start edge, title centered, reading-mode toggle at the end edge
        val top = FrameLayout(ui).apply { setPadding(dp(16), dp(8), dp(16), dp(8)) }
        // Keep the buttons at their full 44dp circle (wrap_content would collapse them)
        val bs = dp(44)
        val back = circleButton(ui, R.drawable.ic_back, R.color.surface, R.color.title_text, 44).apply { contentDescription = "reader_back" }
        back.rotationY = if (resources.configuration.layoutDirection == View.LAYOUT_DIRECTION_RTL) 180f else 0f
        back.setOnClickListener { finish() }
        top.addView(back, FrameLayout.LayoutParams(bs, bs, Gravity.START or Gravity.CENTER_VERTICAL))
        val ar = Store.lang(this) == "ar"
        val tcol = LinearLayout(ui).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_HORIZONTAL }
        tcol.addView(ui.text(if (ar) s("surah_n", sur.ar) else sur.en, 22f, R.color.title_text, 2).apply {
            gravity = Gravity.CENTER; setSingleLine(true); ellipsize = android.text.TextUtils.TruncateAt.END
        })
        tcol.addView(ui.text(s(if (sur.meccan) "meccan" else "medinan") + " - " + s("verses_n", dg(sur.count)), 13f, R.color.text_dim, 1).apply { gravity = Gravity.CENTER }, ui.lp(top = 2))
        top.addView(tcol, FrameLayout.LayoutParams(-2, -2, Gravity.CENTER).apply { marginStart = dp(52); marginEnd = dp(52) })
        val mode = circleButton(ui, if (effDark) R.drawable.ic_sun else R.drawable.ic_moon, R.color.surface, R.color.title_text, 44)
        mode.contentDescription = "reader_mode"
        mode.setOnClickListener { keepScroll = svRef?.scrollY ?: -1; android.util.Log.i("QuranScroll", "save $keepScroll"); tempDark = !effDark; recreate() }
        top.addView(mode, FrameLayout.LayoutParams(bs, bs, Gravity.END or Gravity.CENTER_VERTICAL))
        root.addView(top)

        val ay = Quran.ayahs(this, n)
        val sp = Store.arabicSp(this) * 25f / 29f
        // the text column that scrolls inside the fixed card
        val body = LinearLayout(ui).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(20), dp(20), dp(20), dp(28)) }
        if (sur.bismillah) {
            body.addView(TextView(ui).apply {
                text = "بِسْمِ ٱللَّهِ ٱلرَّحْمَـٰنِ ٱلرَّحِيمِ"
                setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, sp)
                setTextColor(ui.col(R.color.text)); typeface = Fonts.quran(context); gravity = Gravity.CENTER
            }, ui.lp(bottom = 10))
        }
        val sb = SpannableStringBuilder()
        for ((i, t) in ay.withIndex()) {
            sb.append(t).append('\u00A0')
            val st = sb.length
            sb.append('\u00A0')
            sb.setSpan(AyahSpan(Quran.arDigits(i + 1), ui.col(R.color.lime), ui.col(R.color.accent), ui.col(R.color.on_lime), Fonts.medium(ui)), st, st + 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            sb.append(' ')
        }
        val tv = TextView(ui).apply {
            text = sb
            setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, sp)
            setTextColor(ui.col(R.color.text)); typeface = Fonts.quran(context)
            setLineSpacing(0f, 1.25f)
            textDirection = View.TEXT_DIRECTION_RTL
            layoutDirection = View.LAYOUT_DIRECTION_RTL
            gravity = Gravity.CENTER_HORIZONTAL
            breakStrategy = android.text.Layout.BREAK_STRATEGY_BALANCED
            hyphenationFrequency = android.text.Layout.HYPHENATION_FREQUENCY_NONE
            setTextIsSelectable(false)
        }
        body.addView(tv, ui.lp())
        // one wide fixed card: the soft rounded top and bottom edges stay put
        // while the verses scroll inside it with a soft fade at both edges
        val sv = ScrollView(ui).apply {
            clipToPadding = false; isVerticalScrollBarEnabled = false
            isVerticalFadingEdgeEnabled = true; setFadingEdgeLength(dp(56))
        }
        svRef = sv
        sv.addView(body, FrameLayout.LayoutParams(-1, -2))
        val card = FrameLayout(ui).apply { background = ui.rounded(ui.col(R.color.surface), 28) }
        card.addView(sv, FrameLayout.LayoutParams(-1, -1))
        // opened from the daily wird: a bar with today's progress; reading counts pages as the surah is scrolled,
        // memorization and review have a Done button
        val wk = intent.getStringExtra("wird")
        if (false && wk != null && Store.wirdOn(this, wk)) {
            val amt = Store.wirdAmt(this, wk)
            val bar = LinearLayout(ui).apply {
                orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
                background = ui.rounded(ui.col(R.color.card_b), 22)
                setPadding(dp(16), dp(10), dp(12), dp(10))
            }
            val label = ui.text("", 14f, R.color.on_accent, 2)
            bar.addView(label, LinearLayout.LayoutParams(0, -2, 1f))
            val names = mapOf("read" to "qt_read", "mem" to "qt_mem", "rev" to "qt_review")
            fun refreshBar() {
                val cur = Store.qtGet(this, wk).coerceAtMost(amt)
                label.text = s("qt_today_wird", s(names[wk] ?: "qt_read")) + "  -  " + s("qt_amt_v", dg(cur), dg(amt), s("qt_unit_$wk"))
            }
            refreshBar()
            if (wk == "read") {
                val pagesInSurah = (sur.count / 10.3f).coerceAtLeast(0.3f)
                var awarded = 0
                fun check() {
                    val range = body.height - sv.height
                    val frac = if (range <= 0) 1f else (sv.scrollY.toFloat() / range).coerceIn(0f, 1f)
                    val target = if (frac >= 0.97f) Math.ceil(pagesInSurah.toDouble()).toInt().coerceAtLeast(1) else Math.round(frac * pagesInSurah)
                    if (target > awarded) { Store.qtAdd(this, "read", target - awarded, amt); awarded = target; refreshBar() }
                    if (frac >= 0.97f && n < 114) Store.setQLastSurah(this, n + 1)
                }
                sv.viewTreeObserver.addOnScrollChangedListener { check() }
                sv.post { check() }
            } else {
                bar.addView(Sheet.button(this, s("qt_done_btn"), true) {
                    Store.qtAdd(this, wk, amt, amt); refreshBar()
                    android.widget.Toast.makeText(this, s("qt_done_msg"), android.widget.Toast.LENGTH_SHORT).show()
                }, LinearLayout.LayoutParams(-2, -2).apply { marginStart = dp(8) })
            }
            root.addView(bar, LinearLayout.LayoutParams(-1, -2).apply { marginStart = dp(14); marginEnd = dp(14); topMargin = dp(2); bottomMargin = dp(6) })
        }
        root.addView(card, LinearLayout.LayoutParams(-1, 0, 1f).apply {
            marginStart = dp(14); marginEnd = dp(14); topMargin = dp(4)
            // Lift the card's bottom edge a touch so it clears the gesture bar
            bottomMargin = dp(28)
        })
        setContentView(root)
        val want = keepScroll
        keepScroll = -1
        if (want > 0) {
            sv.viewTreeObserver.addOnGlobalLayoutListener(object : android.view.ViewTreeObserver.OnGlobalLayoutListener {
                override fun onGlobalLayout() {
                    if (body.height <= 0 || sv.height <= 0) return
                    sv.viewTreeObserver.removeOnGlobalLayoutListener(this)
                    sv.scrollTo(0, want)
                    android.util.Log.i("QuranScroll", "restore $want actual ${sv.scrollY}")
                }
            })
        }
    }
}

/** The Quran tab: search with live suggestions, then every surah in order. */
class QuranTab(private val a: MainActivity) {
    private fun medallion(num: String): View {
        val f = FrameLayout(a).apply { background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(a.col(R.color.nav_sel)) } }
        f.addView(a.text(num, 15f, R.color.title_text, 2).apply { gravity = Gravity.CENTER }, FrameLayout.LayoutParams(-1, -2, Gravity.CENTER))
        return f
    }

    private fun open(s: Surah) { a.startActivity(Intent(a, QuranActivity::class.java).putExtra("n", s.n)) }

    private fun row(s: Surah, big: Boolean): View {
        val r = LinearLayout(a).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            background = if (big) a.rounded(a.col(R.color.surface), 26) else null
            setPadding(a.dp(14), a.dp(if (big) 12 else 8), a.dp(14), a.dp(if (big) 12 else 8))
            pressable(); setOnClickListener { open(s) }
        }
        r.addView(medallion(a.dg(s.n)), LinearLayout.LayoutParams(a.dp(44), a.dp(44)))
        val t = LinearLayout(a).apply { orientation = LinearLayout.VERTICAL }
        val ar = Store.lang(a) == "ar"
        t.addView(a.text(if (ar) s.ar else s.en, 19f, R.color.text, 2).apply { if (ar) typeface = Fonts.quran(a) })
        if (big) t.addView(a.text(a.s(if (s.meccan) "meccan" else "medinan") + " - " + a.s("verses_n", a.dg(s.count)), 13f, R.color.text_dim, 1), a.lp(top = 3))
        else if (!ar) t.addView(a.text(s.enTr, 13f, R.color.text_dim, 1), a.lp(top = 2))
        r.addView(t, LinearLayout.LayoutParams(0, -2, 1f).apply { marginStart = a.dp(14); marginEnd = a.dp(8) })
        return r
    }

    fun fill(root: LinearLayout) {
        val input = EditText(a).apply {
            hint = a.s("quran_search"); typeface = Fonts.regular(a); textSize = 16f
            setTextColor(a.col(R.color.text)); setHintTextColor(a.col(R.color.text_dim))
            background = a.rounded(a.col(R.color.surface), 28)
            setPadding(a.dp(20), a.dp(16), a.dp(20), a.dp(16))
            setSingleLine(true)
            imeOptions = android.view.inputmethod.EditorInfo.IME_FLAG_NO_EXTRACT_UI
        }
        root.addView(input, a.lp(bottom = 10))
        val sug = LinearLayout(a).apply {
            orientation = LinearLayout.VERTICAL
            background = a.rounded(a.col(R.color.surface), 26)
            setPadding(a.dp(6), a.dp(6), a.dp(6), a.dp(6)); visibility = View.GONE
        }
        root.addView(sug, a.lp(bottom = 12))
        input.addTextChangedListener(object : android.text.TextWatcher {
            override fun afterTextChanged(e: android.text.Editable?) {
                sug.removeAllViews()
                val q = e?.toString() ?: ""
                if (q.isBlank()) { sug.visibility = View.GONE; return }
                val hits = Quran.search(a, q)
                if (hits.isEmpty()) sug.addView(a.text(a.s("no_results"), 15f, R.color.text_dim, 1).apply { setPadding(a.dp(14), a.dp(14), a.dp(14), a.dp(14)) })
                else for (h in hits) sug.addView(row(h, false))
                sug.visibility = View.VISIBLE
            }
            override fun beforeTextChanged(s: CharSequence?, st: Int, c: Int, af: Int) {}
            override fun onTextChanged(s: CharSequence?, st: Int, b: Int, c: Int) {}
        })
        // build the first screenful now and the rest in small chunks, so opening the tab
        // doesn't lay out all 114 rows on the main thread at once. The chunks stop on their
        // own when this page has been replaced (its root is detached by render()).
        val surahs = Quran.surahs(a)
        var idx = 0
        while (idx < surahs.size && idx < 14) { root.addView(row(surahs[idx], true), a.lp(bottom = 8)); idx++ }
        if (idx < surahs.size) {
            val h = android.os.Handler(android.os.Looper.getMainLooper())
            h.post(object : Runnable {
                override fun run() {
                    if (!root.isAttachedToWindow) return
                    var n = 0
                    while (idx < surahs.size && n < 10) { root.addView(row(surahs[idx], true), a.lp(bottom = 8)); idx++; n++ }
                    if (idx < surahs.size) h.post(this)
                }
            })
        }
    }
}
