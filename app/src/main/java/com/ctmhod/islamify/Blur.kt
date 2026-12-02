package com.ctmhod.islamify

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.os.Build
import android.view.View
import android.widget.FrameLayout

/**
 * Frosted-glass container for the floating tab bar: the bar's items are its children
 * and it paints the frosted background beneath them.
 *
 * On Android 12+ (API 31) it snapshots the part of the page content sitting directly
 * behind the bar, downscales and blurs it, then paints it under a translucent scrim,
 * so cards scrolling under the bar show through softly. Below API 31 the full app
 * paints only the more opaque fallback scrim (translucent fallback, no blur); Lite
 * uses the same software snapshot there too, so its bar is frosted on every version.
 */
class BlurBehindView(context: Context) : FrameLayout(context) {

    init { setWillNotDraw(false) }

    /** The view whose content appears behind the bar (the page container). */
    var source: View? = null

    private var corner = 0f
    private var scrimBlur = 0
    private var scrimFallback = 0
    private var strokeColor = 0
    private var pageBg = 0

    private var bmp: Bitmap? = null
    private var pixels: IntArray = IntArray(0)
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 2f }
    private val rect = RectF()
    private var dirty = true

    fun configure(cornerPx: Float, scrim: Int, fallback: Int, stroke: Int, behind: Int) {
        corner = cornerPx
        scrimBlur = scrim
        scrimFallback = fallback
        strokeColor = stroke
        pageBg = behind
        refresh()
    }

    /** Marks the snapshot stale; the next draw re-captures the content behind the bar. */
    fun refresh() {
        dirty = true
        invalidate()
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        bmp = null
        refresh()
    }

    // Painted before the children, so the bar's icons and labels sit on the frost.
    // clipToOutline on this view cuts the paint (and children) to the rounded pill.
    override fun onDraw(canvas: Canvas) {
        if (dirty) {
            snapshot()
            dirty = false
        }
        rect.set(0f, 0f, width.toFloat(), height.toFloat())
        val realBlur = realBlur()
        val b = bmp
        if (realBlur && b != null) canvas.drawBitmap(b, null, rect, paint)
        canvas.drawColor(if (realBlur) scrimBlur else scrimFallback)
        if (strokeColor != 0) {
            strokePaint.color = strokeColor
            rect.inset(1f, 1f)
            canvas.drawRoundRect(rect, corner, corner, strokePaint)
        }
        super.onDraw(canvas)
    }

    private fun snapshot() {
        val src = source ?: return
        if (!realBlur() || width <= 0 || height <= 0) return
        val scale = 1f / 8f
        val w = (width * scale).toInt().coerceAtLeast(1)
        val h = (height * scale).toInt().coerceAtLeast(1)
        var b = bmp
        if (b == null || b.width != w || b.height != h) {
            b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            bmp = b
            pixels = IntArray(w * h)
        }
        b.eraseColor(pageBg)
        val c = Canvas(b)
        c.scale(scale, scale)
        val locThis = IntArray(2).also { getLocationOnScreen(it) }
        val locSrc = IntArray(2).also { src.getLocationOnScreen(it) }
        // src draws at its layout position inside its parent; shift so the region behind this view fills the bitmap
        c.translate((locSrc[0] - src.left - locThis[0]).toFloat(), (locSrc[1] - src.top - locThis[1]).toFloat())
        try { src.draw(c) } catch (e: Throwable) { return }
        b.getPixels(pixels, 0, w, 0, 0, w, h)
        boxBlur(pixels, w, h, 6)
        boxBlur(pixels, w, h, 6)
        b.setPixels(pixels, 0, w, 0, 0, w, h)
    }

    /** The snapshot path is pure software, so Lite can frost on any API level. */
    private fun realBlur() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S || Store.isLite(context)

    companion object {
        /** Two sliding-window box blur passes read like a Gaussian at this tiny scale. */
        private fun boxBlur(px: IntArray, w: Int, h: Int, radius: Int) {
            if (w < 2 || h < 2) return
            val div = radius * 2 + 1
            val tmp = IntArray(px.size)
            // horizontal
            for (y in 0 until h) {
                val row = y * w
                var r = 0; var g = 0; var b = 0
                for (x in -radius..radius) {
                    val i = px[row + x.coerceIn(0, w - 1)]
                    r += i shr 16 and 0xFF; g += i shr 8 and 0xFF; b += i and 0xFF
                }
                for (x in 0 until w) {
                    tmp[row + x] = Color.rgb(r / div, g / div, b / div)
                    val add = px[row + (x + radius + 1).coerceAtMost(w - 1)]
                    val sub = px[row + (x - radius).coerceAtLeast(0)]
                    r += (add shr 16 and 0xFF) - (sub shr 16 and 0xFF)
                    g += (add shr 8 and 0xFF) - (sub shr 8 and 0xFF)
                    b += (add and 0xFF) - (sub and 0xFF)
                }
            }
            // vertical
            for (x in 0 until w) {
                var r = 0; var g = 0; var b = 0
                for (y in -radius..radius) {
                    val i = tmp[y.coerceIn(0, h - 1) * w + x]
                    r += i shr 16 and 0xFF; g += i shr 8 and 0xFF; b += i and 0xFF
                }
                for (y in 0 until h) {
                    px[y * w + x] = Color.rgb(r / div, g / div, b / div)
                    val add = tmp[(y + radius + 1).coerceAtMost(h - 1) * w + x]
                    val sub = tmp[(y - radius).coerceAtLeast(0) * w + x]
                    r += (add shr 16 and 0xFF) - (sub shr 16 and 0xFF)
                    g += (add shr 8 and 0xFF) - (sub shr 8 and 0xFF)
                    b += (add and 0xFF) - (sub and 0xFF)
                }
            }
        }
    }
}
