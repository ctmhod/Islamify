package com.ctmhod.islamify

import android.content.Context
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.style.ForegroundColorSpan

/**
 * Tajweed colouring for the Quran reader.
 *
 * Data: quran-tajweed (cpfair/quran-tajweed), CC BY 4.0. Its annotations are
 * code-point offsets into the Tanzil Uthmani text; ci/build-tajweed.py maps them
 * onto this app's own Quran text and ci/validate-tajweed.py checks the result.
 * Asset line: surah|ayah|rule:start-end,rule:start-end,...
 *
 * The colours follow the printed tajweed mushaf (Dar al-Maarifah): red for the
 * madd, green for the ghunnah and the ikhfa, grey for the idgham and what is
 * written but not pronounced, blue for the qalqalah.
 */
object Tajweed {
    // Keep in sync with RULES in ci/build-tajweed.py and ci/validate-tajweed.py.
    private val RULES = arrayOf(
        "madd_6", "madd_muttasil", "madd_munfasil", "madd_246", "madd_2",
        "ghunnah", "ikhfa", "ikhfa_shafawi", "idghaam_ghunnah", "idghaam_shafawi",
        "qalqalah", "iqlab", "hamzat_wasl", "lam_shamsiyyah", "silent",
        "idghaam_no_ghunnah", "idghaam_mutajanisayn", "idghaam_mutaqaribayn",
        "tafkhim_ra"
    )

    // One colour per rule above: madd shades, then green for the nasal rules,
    // sky blue for the qalqalah, then grey for the silent letters.
    private val LIGHT = intArrayOf(
        0xFF8E1616.toInt(), 0xFFC62828.toInt(), 0xFFC62828.toInt(), 0xFFE53935.toInt(), 0xFF8D6E63.toInt(),
        0xFF2E7D32.toInt(), 0xFF2E7D32.toInt(), 0xFF2E7D32.toInt(),
        0xFF757575.toInt(), 0xFF757575.toInt(),
        0xFF1565C0.toInt(),
        0xFF757575.toInt(), 0xFF757575.toInt(), 0xFF757575.toInt(), 0xFF757575.toInt(),
        0xFF757575.toInt(), 0xFF757575.toInt(), 0xFF757575.toInt(),
        0xFFEF6C00.toInt()
    )
    private val DARK = intArrayOf(
        0xFFFF8A80.toInt(), 0xFFFF8A80.toInt(), 0xFFFF8A80.toInt(), 0xFFFF9E80.toInt(), 0xFFBCAAA4.toInt(),
        0xFF81C784.toInt(), 0xFF81C784.toInt(), 0xFF81C784.toInt(),
        0xFFB0BEC5.toInt(), 0xFFB0BEC5.toInt(),
        0xFF64B5F6.toInt(),
        0xFFB0BEC5.toInt(), 0xFFB0BEC5.toInt(), 0xFFB0BEC5.toInt(), 0xFFB0BEC5.toInt(),
        0xFFB0BEC5.toInt(), 0xFFB0BEC5.toInt(), 0xFFB0BEC5.toInt(),
        0xFFFFB74D.toInt()
    )

    /** surah * 1000 + ayah -> [rule, start, end, rule, start, end, ...] */
    private var spans: HashMap<Int, IntArray>? = null

    private fun load(c: Context): HashMap<Int, IntArray> {
        spans?.let { return it }
        val m = HashMap<Int, IntArray>(6300)
        try {
            c.assets.open("tajweed.txt").bufferedReader(Charsets.UTF_8).useLines { seq ->
                for (line in seq) {
                    if (line.isEmpty()) continue
                    val p = line.split('|')
                    if (p.size < 3) continue
                    val s = p[0].toIntOrNull() ?: continue
                    val a = p[1].toIntOrNull() ?: continue
                    val parts = p[2].split(',')
                    val out = IntArray(parts.size * 3)
                    var n = 0
                    for (part in parts) {
                        val c1 = part.indexOf(':')
                        val c2 = part.indexOf('-')
                        if (c1 < 0 || c2 < c1) continue
                        val r = part.substring(0, c1).toIntOrNull() ?: continue
                        val st = part.substring(c1 + 1, c2).toIntOrNull() ?: continue
                        val en = part.substring(c2 + 1).toIntOrNull() ?: continue
                        if (r < 0 || r >= RULES.size || en <= st) continue
                        out[n++] = r; out[n++] = st; out[n++] = en
                    }
                    if (n > 0) m[s * 1000 + a] = out.copyOf(n)
                }
            }
        } catch (e: Throwable) {
            ErrorLog.write(c, "tajweed asset", e)
        }
        spans = m
        return m
    }

    /** The eight legend colours, in the printed mushaf's order: the four madd levels,
     *  then ghunnah and ikhfa, idgham and what is not pronounced, qalqalah, tafkhim al-ra. */
    fun legendColors(dark: Boolean): IntArray {
        val pal = if (dark) DARK else LIGHT
        return intArrayOf(pal[0], pal[1], pal[3], pal[4], pal[5], pal[11], pal[10], pal[18])
    }

    /** A harakah or a Quranic mark: it is drawn on the letter it belongs to. */
    private fun isMark(ch: Char) = when (ch) {
        in '\u064B'..'\u065F', '\u0670', in '\u06D6'..'\u06ED', '\u0640' -> true
        else -> false
    }

    /** Colour the ayah already appended to [sb] at [start]. No-op for an ayah the data lacks. */
    fun apply(c: Context, sb: SpannableStringBuilder, start: Int, surah: Int, ayah: Int, dark: Boolean) {
        val arr = load(c)[surah * 1000 + ayah] ?: return
        val pal = if (dark) DARK else LIGHT
        var i = 0
        while (i + 2 < arr.size) {
            val r = arr[i]
            var st = arr[i + 1]
            val en = arr[i + 2]
            i += 3
            val to = start + en
            if (st < 0 || to > sb.length) continue
            // a span that sits on marks only (a superscript alef, a maddah) colours the
            // letter that carries it, the way the printed mushaf does
            var marksOnly = st < en
            for (k in st until en) if (!isMark(sb[start + k])) { marksOnly = false; break }
            if (marksOnly) {
                while (st > 0 && isMark(sb[start + st - 1])) st--
                if (st > 0) st--
            }
            if (start + st >= to) continue
            sb.setSpan(ForegroundColorSpan(pal[r]), start + st, to, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        }
    }
}
