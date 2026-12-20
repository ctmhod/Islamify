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

    /** Madani mushaf pages: page|surah|ayah|juz|verse count. Returns rows of [page, surah, ayah, juz, count]. */
    private var pageRows: List<IntArray>? = null
    fun pages(c: android.content.Context): List<IntArray> {
        pageRows?.let { return it }
        val out = ArrayList<IntArray>()
        c.assets.open("pages.txt").bufferedReader(Charsets.UTF_8).useLines { seq ->
            for (l in seq) { val p = l.trim().split('|'); if (p.size >= 5) out.add(IntArray(5) { p[it].toInt() }) }
        }
        pageRows = out
        return out
    }

    private var flat: List<IntArray>? = null  // [surah, ayah] for all 6236 verses in order
    private fun flatVerses(c: android.content.Context): List<IntArray> {
        flat?.let { return it }
        val out = ArrayList<IntArray>(6236)
        for (s in surahs(c)) for (a in 1..ayahs(c, s.n).size) out.add(intArrayOf(s.n, a))
        flat = out
        return out
    }

    /** The verses on a page (1..604) as [surah, ayah] pairs. */
    fun pageVerses(c: android.content.Context, page: Int): List<IntArray> {
        val rows = pages(c)
        var start = 0
        for (i in 0 until page - 1) start += rows[i][4]
        return flatVerses(c).subList(start, start + rows[page - 1][4])
    }

    /** First page that contains the start of a surah. */
    fun pageOfSurah(c: android.content.Context, n: Int): Int {
        var idx = 0
        for (s in surahs(c)) { if (s.n == n) break; idx += ayahs(c, s.n).size }
        var acc = 0
        for (r in pages(c)) { acc += r[4]; if (acc > idx) return r[0] }
        return 604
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
        var keepPage: Int = -1
    }
    private var titleView: TextView? = null
    private var subView: TextView? = null
    private var curPage = 1

    override fun onDestroy() {
        if (isFinishing) tempDark = null
        super.onDestroy()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val n = intent.getIntExtra("n", 1).coerceIn(1, 114)
        val sur = Quran.surahs(this)[n - 1]
        Store.markQuranOpened(this)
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
            Bars.top = maxOf(Bars.top, i.top)
            v.setPadding(0, dp(12) + i.top, 0, 0)
            androidx.core.view.WindowInsetsCompat.CONSUMED
        }
        if (Bars.top >= 0) root.setPadding(0, dp(12) + Bars.top, 0, 0)
        root.post { androidx.core.view.ViewCompat.requestApplyInsets(root) }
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
        titleView = ui.text(if (ar) s("surah_n", sur.ar) else sur.en, 22f, R.color.title_text, 2).apply {
            // a title with several surah names may use two centered lines; it is never cut
            gravity = Gravity.CENTER; setSingleLine(false); maxLines = 2
        }
        tcol.addView(titleView)
        subView = ui.text("", 13f, R.color.text_dim, 1).apply { gravity = Gravity.CENTER }
        tcol.addView(subView, ui.lp(top = 2))
        top.addView(tcol, FrameLayout.LayoutParams(-2, -2, Gravity.CENTER).apply { marginStart = dp(52); marginEnd = dp(52) })
        val mode = circleButton(ui, if (effDark) R.drawable.ic_sun else R.drawable.ic_moon, R.color.surface, R.color.title_text, 44)
        mode.contentDescription = "reader_mode"
        mode.setOnClickListener { keepPage = curPage; tempDark = !effDark; recreate() }
        top.addView(mode, FrameLayout.LayoutParams(bs, bs, Gravity.END or Gravity.CENTER_VERTICAL))
        root.addView(top)

        val ar2 = ar
        val sp = Store.quranSp(this)
        val tajweedOn = Store.tajweed(this)
        val pageCount = 604
        val allSurahs = Quran.surahs(this)
        val startPage = (if (keepPage > 0) keepPage else intent.getIntExtra("page", Quran.pageOfSurah(this, n))).coerceIn(1, pageCount)
        val jumpFlag = !intent.hasExtra("page") && keepPage <= 0
        var jumpOnce = jumpFlag
        keepPage = -1
        val fitPage = false  // small size just uses a smaller font; pages may scroll
        val bismillahText = "بِسْمِ ٱللَّهِ ٱلرَّحْمَـٰنِ ٱلرَّحِيمِ"
        fun quranTv(kind: Int, surah: Int): TextView = TextView(ui).apply {
            setTextColor(ui.col(if (kind == 0) R.color.accent else R.color.text))
            typeface = if (kind == 0) Fonts.medium(ui) else Fonts.quran(context)
            setLineSpacing(0f, if (kind == 2) 1.25f else 1.1f)
            textDirection = View.TEXT_DIRECTION_RTL
            layoutDirection = View.LAYOUT_DIRECTION_RTL
            gravity = Gravity.CENTER_HORIZONTAL
            breakStrategy = android.graphics.text.LineBreaker.BREAK_STRATEGY_BALANCED
            hyphenationFrequency = android.text.Layout.HYPHENATION_FREQUENCY_NONE
            tag = intArrayOf(kind, surah)
        }
        fun applySize(box: LinearLayout, z: Float) {
            for (k in 0 until box.childCount) {
                val tv = box.getChildAt(k) as TextView
                val kind = (tv.tag as IntArray)[0]
                tv.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, if (kind == 0) z * 0.8f else z)
            }
        }
        fun buildPage(box: LinearLayout, p: Int) {
            box.removeAllViews()
            var run: SpannableStringBuilder? = null
            fun flush() {
                val r = run ?: return
                val tv = quranTv(2, 0); tv.text = r
                box.addView(tv, LinearLayout.LayoutParams(-1, -2))
                run = null
            }
            for (v in Quran.pageVerses(this, p)) {
                val s0 = allSurahs[v[0] - 1]
                if (v[1] == 1) {
                    flush()
                    val b = quranTv(0, v[0]); b.text = if (ar2) "سورة " + s0.ar else s0.en
                    b.background = ui.rounded(androidx.core.graphics.ColorUtils.setAlphaComponent(ui.col(R.color.lime), 90), 16)
                    b.setPadding(dp(12), dp(8), dp(12), dp(8))
                    box.addView(b, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(10); bottomMargin = dp(6) })
                    if (s0.bismillah) {
                        val bm = quranTv(1, v[0]); bm.text = bismillahText
                        box.addView(bm, LinearLayout.LayoutParams(-1, -2))
                    }
                }
                val sb = run ?: SpannableStringBuilder().also { run = it }
                val ayahText = Quran.ayahs(this, v[0])[v[1] - 1]
                val base = sb.length
                sb.append(ayahText)
                // tajweed colours the ayah in place; an ayah the data lacks stays plain
                if (tajweedOn) Tajweed.apply(this, sb, base, v[0], v[1], effDark)
                sb.append('\u00A0')
                val st = sb.length
                sb.append('\u00A0')
                sb.setSpan(AyahSpan(Quran.arDigits(v[1]), ui.col(R.color.lime), ui.col(R.color.accent), ui.col(R.color.on_lime), Fonts.medium(ui)), st, st + 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                sb.append(' ')
            }
            flush()
        }
        // Small size: shrink the text per page until the whole page fits on screen with no scrolling
        fun fitText(box: LinearLayout, sv: ScrollView) {
            val w = sv.width; val h = sv.height
            if (w <= 0 || h <= 0) return
            var z = sp
            while (z > 11f) {
                applySize(box, z)
                box.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED))
                if (box.measuredHeight <= h) break
                z -= 0.5f
            }
            box.requestLayout()
        }
        val pager = androidx.viewpager2.widget.ViewPager2(ui).apply {
            layoutDirection = View.LAYOUT_DIRECTION_RTL
            offscreenPageLimit = 1
        }
        pager.adapter = object : androidx.recyclerview.widget.RecyclerView.Adapter<androidx.recyclerview.widget.RecyclerView.ViewHolder>() {
            override fun getItemCount() = pageCount
            override fun onCreateViewHolder(parent: android.view.ViewGroup, viewType: Int): androidx.recyclerview.widget.RecyclerView.ViewHolder {
                val box = LinearLayout(ui).apply {
                    orientation = LinearLayout.VERTICAL
                    layoutDirection = View.LAYOUT_DIRECTION_RTL
                    if (fitPage) setPadding(dp(14), dp(8), dp(14), dp(8)) else setPadding(dp(20), dp(14), dp(20), dp(28))
                }
                val sv = ScrollView(ui).apply { isVerticalScrollBarEnabled = false; layoutDirection = View.LAYOUT_DIRECTION_LTR }
                sv.addView(box, FrameLayout.LayoutParams(-1, -2))
                sv.layoutParams = androidx.recyclerview.widget.RecyclerView.LayoutParams(-1, -1)
                return object : androidx.recyclerview.widget.RecyclerView.ViewHolder(sv) {}
            }
            override fun onBindViewHolder(h: androidx.recyclerview.widget.RecyclerView.ViewHolder, position: Int) {
                val sv = h.itemView as ScrollView
                val box = sv.getChildAt(0) as LinearLayout
                buildPage(box, position + 1)
                applySize(box, sp)
                sv.scrollTo(0, 0)
                if (fitPage) sv.post { fitText(box, sv) }
                if (jumpOnce && position + 1 == startPage) {
                    jumpOnce = false
                    for (k in 0 until box.childCount) {
                        val t = box.getChildAt(k).tag as IntArray
                        if (t[0] == 0 && t[1] == n && k > 0) { val c = box.getChildAt(k); sv.post { sv.scrollTo(0, (c.top - dp(8)).coerceAtLeast(0)) } }
                    }
                }
            }
        }
        val card = FrameLayout(ui).apply { background = ui.rounded(ui.col(R.color.surface), 28) }
        card.addView(pager, FrameLayout.LayoutParams(-1, -1))
        val pageRows = Quran.pages(this)
        fun onPage(p: Int) {
            curPage = p
            val first = Quran.pageVerses(this, p).last()[0]
            // all surahs on the page, in page order, names only
            val onPageSurahs = Quran.pageVerses(this, p).map { it[0] }.distinct().map { allSurahs[it - 1] }
            titleView?.text = if (ar2) onPageSurahs.mapIndexed { i, x -> (if (i > 0) " و" else "") + x.ar }.joinToString("")
                              else onPageSurahs.joinToString(", ") { it.en }
            titleView?.let { tv ->
                val len = tv.text.length
                tv.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, if (len <= 14) 22f else if (len <= 24) 18f else 16f)
            }
            subView?.text = if (ar2) "صفحة " + Quran.arDigits(p) + " - الجزء " + Quran.arDigits(pageRows[p - 1][3])
                            else "Page $p - Juz ${pageRows[p - 1][3]}"
            Store.setQLastSurah(this, first)
            Store.setQLastPage(this, p)
            if (Quran.pageVerses(this, p).any { it[0] == 18 }) Store.markKahf(this)
        }
        pager.registerOnPageChangeCallback(object : androidx.viewpager2.widget.ViewPager2.OnPageChangeCallback() {
            override fun onPageSelected(position: Int) { onPage(position + 1) }
        })
        pager.setCurrentItem(startPage - 1, false)
        onPage(startPage)
        root.addView(card, LinearLayout.LayoutParams(-1, 0, 1f).apply {
            marginStart = dp(14); marginEnd = dp(14); topMargin = dp(4)
            // Lift the card's bottom edge a touch so it clears the gesture bar
            bottomMargin = dp(if (tajweedOn) 6 else 28)
        })
        if (tajweedOn) {
            // what the colours mean, under the page, only while the colouring is on
            val cols = Tajweed.legendColors(effDark)
            val words = arrayOf(
                s("lg_madd6"), s("lg_madd45"), s("lg_madd246"), s("lg_madd2"),
                s("lg_ghunna"), s("lg_idgham"), s("lg_qalqalah"), s("lg_tafkhim")
            )
            val key = LinearLayout(ui).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(10), dp(2), dp(10), dp(10))
            }
            for (r in 0 until 2) {
                val row = LinearLayout(ui).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER }
                for (c in 0 until 4) {
                    val i = r * 4 + c
                    val cell = LinearLayout(ui).apply {
                        orientation = LinearLayout.HORIZONTAL
                        gravity = Gravity.CENTER_VERTICAL
                    }
                    val dot = View(ui).apply { background = ui.rounded(cols[i], 8) }
                    cell.addView(dot, LinearLayout.LayoutParams(dp(8), dp(8)).apply { marginEnd = dp(4) })
                    cell.addView(TextView(ui).apply {
                        text = words[i]
                        setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 10f)
                        setTextColor(ui.col(R.color.text_dim))
                        typeface = Fonts.regular(ui)
                    })
                    row.addView(cell, LinearLayout.LayoutParams(-2, -2).apply { marginStart = dp(7); marginEnd = dp(7) })
                }
                key.addView(row, LinearLayout.LayoutParams(-1, -2).apply { gravity = Gravity.CENTER_HORIZONTAL })
            }
            root.addView(key, LinearLayout.LayoutParams(-1, -2))
        }
        setContentView(root)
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

    /** A search result for a mushaf page number: shows the page, its surah(s) and juz; opens that page. */
    private fun pageRow(p: Int): View {
        val ar = Store.lang(a) == "ar"
        val vs = Quran.pageVerses(a, p)
        val names = vs.map { it[0] }.distinct().map { Quran.surahs(a)[it - 1] }
        val juz = Quran.pages(a)[p - 1][3]
        val r = LinearLayout(a).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            setPadding(a.dp(14), a.dp(8), a.dp(14), a.dp(8))
            pressable(); setOnClickListener {
                a.startActivity(Intent(a, QuranActivity::class.java).putExtra("n", vs[0][0]).putExtra("page", p))
            }
        }
        r.addView(medallion(a.dg(p)), LinearLayout.LayoutParams(a.dp(44), a.dp(44)))
        val t = LinearLayout(a).apply { orientation = LinearLayout.VERTICAL }
        t.addView(a.text(if (ar) "صفحة " + Quran.arDigits(p) else "Page $p", 19f, R.color.text, 2))
        val sub = (if (ar) names.joinToString(" - ") { it.ar } else names.joinToString(", ") { it.en }) +
            (if (ar) " - الجزء " + Quran.arDigits(juz) else " - Juz $juz")
        t.addView(a.text(sub, 13f, R.color.text_dim, 1), a.lp(top = 2))
        r.addView(t, LinearLayout.LayoutParams(0, -2, 1f).apply { marginStart = a.dp(14); marginEnd = a.dp(8) })
        return r
    }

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
                // a number 1..604 is also a mushaf page: the page result goes on top
                val pg = Quran.latinDigits(q.trim()).let { t -> if (t.isNotEmpty() && t.all { it.isDigit() } && t.length <= 3) t.toInt() else 0 }
                if (pg in 1..604) sug.addView(pageRow(pg))
                if (hits.isEmpty() && pg !in 1..604) sug.addView(a.text(a.s("no_results"), 15f, R.color.text_dim, 1).apply { setPadding(a.dp(14), a.dp(14), a.dp(14), a.dp(14)) })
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
