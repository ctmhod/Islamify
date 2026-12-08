package com.ctmhod.islamify

import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.view.View
import android.widget.RemoteViews
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/** Home-screen widgets (full app only; Lite excludes this file). Dark-green cards in the app's
 *  palette, fixed ink colors (the card is dark in both system themes). Updates come from an inexact
 *  minute-granularity alarm (battery-sane, no exact-alarm permission), the boot/time receivers,
 *  and Hooks after anything that can move prayer times. */
object Widgets {
    const val ACT_TICK = "com.ctmhod.islamify.WIDGET_TICK"
    const val ACT_PRAYED = "com.ctmhod.islamify.WIDGET_PRAYED"

    private val KINDS = listOf(
        TodayWidget::class.java, NextWidget::class.java, SlimWidget::class.java, TrackerWidget::class.java,
        FastWidget::class.java, BestWidget::class.java, DhikrWidget::class.java, WirdWidget::class.java)

    private fun mgr(c: Context) = AppWidgetManager.getInstance(c)
    private fun ids(c: Context, cls: Class<*>) = mgr(c).getAppWidgetIds(ComponentName(c, cls))
    private fun col(c: Context, r: Int) = androidx.core.content.ContextCompat.getColor(c, r)

    /** Repaint every placed widget; cheap when none are placed (each update is skipped). */
    fun refresh(c: Context) {
        try {
            upd(c, TodayWidget::class.java) { todayView(c) }
            upd(c, NextWidget::class.java) { nextView(c) }
            upd(c, SlimWidget::class.java) { slimView(c) }
            upd(c, TrackerWidget::class.java) { trackerView(c) }
            upd(c, FastWidget::class.java) { fastView(c) }
            upd(c, BestWidget::class.java) { bestView(c) }
            upd(c, DhikrWidget::class.java) { dhikrView(c) }
            upd(c, WirdWidget::class.java) { wirdView(c) }
        } catch (e: Throwable) { ErrorLog.write(c, "widgets refresh", e) }
    }

    private fun upd(c: Context, cls: Class<*>, v: () -> RemoteViews) {
        val i = ids(c, cls); if (i.isNotEmpty()) mgr(c).updateAppWidget(i, v())
    }

    /** QA hook (qa_widgets intent extra): render every widget's RemoteViews to a real View and
     *  dump PNGs into filesDir/widget_shots - pixel proof of the widget cards, which the
     *  structural checks can't see. Returns the number of PNGs written. */
    fun renderAll(c: Context): Int {
        val dir = java.io.File(c.filesDir, "widget_shots").apply { deleteRecursively(); mkdirs() }
        val views = linkedMapOf(
            "today" to { todayView(c) }, "next" to { nextView(c) }, "slim" to { slimView(c) },
            "tracker" to { trackerView(c) }, "fast" to { fastView(c) }, "best" to { bestView(c) },
            "dhikr" to { dhikrView(c) }, "wird" to { wirdView(c) })
        var n = 0
        // apply with a plain platform theme on the app context: the activity's inflater
        // carries AppCompat's Factory2 even through a theme wrapper, and its
        // AppCompatImageView substitution breaks RemoteViews actions (the launcher
        // never substitutes, so this only bites in-app rendering)
        val plain = android.view.ContextThemeWrapper(c.applicationContext, android.R.style.Theme_DeviceDefault)
        for ((name, make) in views) {
            try {
                val v = make().apply(plain, null)
                val w = c.resources.displayMetrics.widthPixels
                v.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
                    View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED))
                v.layout(0, 0, v.measuredWidth, v.measuredHeight)
                val b = Bitmap.createBitmap(v.measuredWidth, v.measuredHeight.coerceAtLeast(1), Bitmap.Config.ARGB_8888)
                v.draw(Canvas(b))
                java.io.File(dir, name + ".png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
                n++
            } catch (e: Throwable) {
                ErrorLog.write(c, "widget render " + name, e)
                try { java.io.File(dir, name + ".err").writeText(android.util.Log.getStackTraceString(e)) } catch (_: Throwable) {}
            }
        }
        return n
    }

    /** Inexact tick within ~90s of the next minute or prayer change; no wakeup, Doze batches it.
     *  Cancels itself when no widgets are placed anymore. */
    fun schedule(c: Context) {
        val am = c.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val any = KINDS.any { ids(c, it).isNotEmpty() }
        if (!any) { am.cancel(tickPi(c)); return }
        val now = System.currentTimeMillis()
        val minute = now / 60000 * 60000 + 62000
        val nextP = try { Prayer.next(c, now).second + 1000 } catch (e: Throwable) { Long.MAX_VALUE }
        am.setWindow(AlarmManager.RTC, minOf(minute, nextP), 90000, tickPi(c))
    }

    private fun tickPi(c: Context) = PendingIntent.getBroadcast(c, 1,
        Intent(ACT_TICK).setClass(c, WidgetTick::class.java),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)

    private fun open(c: Context, req: Int, i: Intent): PendingIntent = PendingIntent.getActivity(c, req,
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)

    private fun mainIntent(c: Context, tab: Int) = Intent(c, MainActivity::class.java).putExtra("tab", tab)

    // ---------- shared text helpers ----------

    /** "in 38 min" / "in 3 h 20 min" countdown chip text. */
    private fun left(c: Context, ms: Long): String {
        val m = (ms / 60000).toInt().coerceAtLeast(0)
        return if (m < 60) c.s("w_in_min", c.dg(m)) else c.s("w_in_hr", c.dg(m / 60), c.dg(m % 60))
    }

    /** "10 h 26 min" iftar countdown. */
    private fun hm(c: Context, ms: Long): String {
        val m = (ms / 60000).toInt().coerceAtLeast(0)
        return c.s("w_hm", c.dg(m / 60), c.dg(m % 60))
    }

    private fun daysAfter(c: Context, n: Int): String = when {
        n == 1 -> c.s("w_tomorrow")
        n == 2 -> c.s("w_after_2")
        n in 3..10 -> c.s("w_after_days", c.dg(n))
        else -> c.s("w_after_days2", c.dg(n))
    }

    // ---------- 1. today's times (4x2) ----------

    private fun todayView(c: Context): RemoteViews {
        val v = RemoteViews(c.packageName, R.layout.widget_today)
        v.setOnClickPendingIntent(R.id.wt_root, open(c, 10, mainIntent(c, 0)))
        v.setTextViewText(R.id.wt_title, c.s("w_today_t"))
        v.setTextViewText(R.id.wt_city, Store.cityDisplay(c))
        val d = Prayer.day(c, 0)
        val next = Prayer.next(c).first
        val white = android.graphics.Color.WHITE
        val dim = col(c, R.color.wcard_dim)
        val lime = col(c, R.color.wcard_ink)
        d.list().forEachIndexed { i, (k, t) ->
            val n = c.resources.getIdentifier("wt_n$i", "id", c.packageName)
            val tt = c.resources.getIdentifier("wt_t$i", "id", c.packageName)
            val sel = k == next
            v.setTextViewText(n, c.s(k))
            v.setTextViewText(tt, c.fmtClock(t))
            v.setTextColor(n, if (sel) lime else dim)
            v.setTextColor(tt, if (sel) lime else white)
        }
        return v
    }

    // ---------- 2. next prayer card (2x1) ----------

    private fun nextView(c: Context): RemoteViews {
        val v = RemoteViews(c.packageName, R.layout.widget_next)
        v.setOnClickPendingIntent(R.id.wn_root, open(c, 20, mainIntent(c, 0)))
        val now = System.currentTimeMillis()
        val (k, t) = Prayer.next(c, now)
        v.setTextViewText(R.id.wn_label, c.s("w_next_t"))
        v.setTextViewText(R.id.wn_name, c.s(k))
        v.setTextViewText(R.id.wn_time, c.fmtClock(t))
        v.setTextViewText(R.id.wn_chip, left(c, t - now))
        return v
    }

    // ---------- 3. next prayer slim bar (4x1) ----------

    private fun slimView(c: Context): RemoteViews {
        val v = RemoteViews(c.packageName, R.layout.widget_slim)
        v.setOnClickPendingIntent(R.id.wsl_root, open(c, 30, mainIntent(c, 0)))
        val now = System.currentTimeMillis()
        val (k, t) = Prayer.next(c, now)
        v.setTextViewText(R.id.wsl_name, c.s(k))
        v.setTextViewText(R.id.wsl_hijri, Hijri.line(c, now))
        v.setTextViewText(R.id.wsl_time, c.fmtClock(t))
        v.setTextViewText(R.id.wsl_chip, left(c, t - now))
        return v
    }

    // ---------- 4. prayer tracker (4x2) ----------

    private fun trackerView(c: Context): RemoteViews {
        val v = RemoteViews(c.packageName, R.layout.widget_tracker)
        val d = Prayer.day(c, 0)
        val list = d.list()
        var done = 0; var next = -1
        list.forEachIndexed { i, _ -> if (Store.ptDone(c, i)) done++ else if (next < 0) next = i }
        v.setTextViewText(R.id.wpt_title, c.s("pt_today"))
        v.setTextViewText(R.id.wpt_count, c.s("w_pt_count", c.dg(done), c.dg(5)))
        val dim = col(c, R.color.wcard_dim)
        val lime = col(c, R.color.wcard_ink)
        list.forEachIndexed { i, (k, _) ->
            val iv = c.resources.getIdentifier("wpt_i$i", "id", c.packageName)
            val nv = c.resources.getIdentifier("wpt_n$i", "id", c.packageName)
            val st = if (Store.ptDone(c, i)) 2 else if (i == next) 1 else 0
            v.setImageViewBitmap(iv, dotBitmap(c, st))
            v.setTextViewText(nv, c.s(k))
            v.setTextColor(nv, if (st == 2) lime else dim)
        }
        if (next < 0) {
            v.setTextViewText(R.id.wpt_btn, c.s("w_all_prayed"))
            v.setOnClickPendingIntent(R.id.wpt_btn, open(c, 41, mainIntent(c, 0)))
        } else {
            v.setTextViewText(R.id.wpt_btn, "✓ " + c.s("w_prayed", c.s(list[next].first)))
            val pi = PendingIntent.getBroadcast(c, 42 + next,
                Intent(ACT_PRAYED).setClass(c, WidgetTick::class.java).putExtra("p", next),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
            v.setOnClickPendingIntent(R.id.wpt_btn, pi)
        }
        v.setOnClickPendingIntent(R.id.wpt_root, open(c, 40, Intent(c, MainActivity::class.java).putExtra("tab", 3).putExtra("tool", "ptrack")))
        return v
    }

    /** Tracker dot: 2 = prayed (lime fill, dark check), 1 = next (lime ring), 0 = upcoming (faint ring). */
    private fun dotBitmap(c: Context, st: Int): Bitmap {
        val s = 84
        val b = Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888)
        val cv = Canvas(b)
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        val lime = col(c, R.color.wchip)
        when (st) {
            2 -> {
                p.style = Paint.Style.FILL; p.color = lime
                cv.drawCircle(s / 2f, s / 2f, s / 2f - 2, p)
                p.style = Paint.Style.STROKE; p.strokeWidth = s * 0.09f; p.strokeCap = Paint.Cap.ROUND; p.color = col(c, R.color.wchip_ink)
                val path = Path()
                path.moveTo(s * 0.30f, s * 0.53f); path.lineTo(s * 0.45f, s * 0.68f); path.lineTo(s * 0.72f, s * 0.35f)
                cv.drawPath(path, p)
            }
            1 -> {
                p.style = Paint.Style.STROKE; p.strokeWidth = s * 0.08f; p.color = lime
                cv.drawCircle(s / 2f, s / 2f, s / 2f - p.strokeWidth, p)
            }
            else -> {
                p.style = Paint.Style.STROKE; p.strokeWidth = s * 0.06f; p.color = android.graphics.Color.argb(70, 255, 255, 255)
                cv.drawCircle(s / 2f, s / 2f, s / 2f - p.strokeWidth, p)
            }
        }
        return b
    }

    // ---------- 5. fasting (2x2) ----------

    private fun isFastDay(now: Long): Boolean {
        val cal = Calendar.getInstance().apply { timeInMillis = now }
        val dow = cal.get(Calendar.DAY_OF_WEEK)
        return Hijri.isRamadan(now) || Hijri.isWhiteDay(now) || dow == Calendar.MONDAY || dow == Calendar.THURSDAY
    }

    /** The nearest coming fast (tomorrow or later): Ramadan day, white day, or a Mon/Thu. Same
     *  rule set as the fasting page's hero. */
    private fun nextFast(c: Context, now: Long): Pair<String, Int> {
        val cand = ArrayList<Pair<String, Int>>()
        if (Hijri.isRamadan(now) && Hijri.isRamadan(now + 86400000L)) cand.add(c.s("fs_ramadan") to 1)
        val cal = Calendar.getInstance().apply { timeInMillis = now }
        val dow = cal.get(Calendar.DAY_OF_WEEK)
        val fmt = SimpleDateFormat("EEEE", Locale(Store.lang(c)))
        for (d in listOf(Calendar.MONDAY, Calendar.THURSDAY)) {
            val to = (d - dow + 7) % 7
            if (to > 0) cand.add(fmt.format(Date(now + to * 86400000L)) to to)
        }
        val w = Hijri.daysToWhiteDay(now); if (w > 0) cand.add(c.s("fs_white") to w)
        val r = Hijri.daysToRamadan(now); if (r > 0) cand.add(c.s("fs_ramadan") to r)
        return cand.minByOrNull { it.second } ?: (c.s("fs_ramadan") to 1)
    }

    private fun fastView(c: Context): RemoteViews {
        val v = RemoteViews(c.packageName, R.layout.widget_fast)
        v.setOnClickPendingIntent(R.id.wf_root, open(c, 50, Intent(c, MainActivity::class.java).putExtra("tab", 3).putExtra("tool", "fasting")))
        val now = System.currentTimeMillis()
        val d = Prayer.day(c, 0)
        if (isFastDay(now) && now < d.maghrib) {
            v.setViewVisibility(R.id.wf_next, View.GONE)
            v.setViewVisibility(R.id.wf_now, View.VISIBLE)
            v.setTextViewText(R.id.wf_badge, c.s("w_fasting_now"))
            v.setTextViewText(R.id.wf_lbl2, c.s("w_iftar_in"))
            v.setTextViewText(R.id.wf_left, hm(c, d.maghrib - now))
            val span = (d.maghrib - d.fajr).coerceAtLeast(1)
            val prog = ((now - d.fajr) * 100 / span).toInt().coerceIn(0, 100)
            v.setProgressBar(R.id.wf_bar, 100, prog, false)
            v.setTextViewText(R.id.wf_fajr, c.s("fajr") + " " + c.fmtClock(d.fajr))
            v.setTextViewText(R.id.wf_iftar, c.s("w_iftar") + " " + c.fmtClock(d.maghrib))
        } else {
            v.setViewVisibility(R.id.wf_next, View.VISIBLE)
            v.setViewVisibility(R.id.wf_now, View.GONE)
            val (label, days) = nextFast(c, now)
            v.setTextViewText(R.id.wf_lbl, c.s("fs_next"))
            v.setTextViewText(R.id.wf_day, label)
            v.setTextViewText(R.id.wf_chip, daysAfter(c, days))
        }
        return v
    }

    // ---------- 6. best right now (4x2) ----------

    private fun bestView(c: Context): RemoteViews {
        val v = RemoteViews(c.packageName, R.layout.widget_best)
        val s = Suggest.compute(c)
        v.setTextViewText(R.id.wb_chip, c.s("w_best"))
        v.setTextViewText(R.id.wb_time, c.fmtClock(System.currentTimeMillis()))
        v.setImageViewResource(R.id.wb_icon, s.icon)
        v.setTextViewText(R.id.wb_caption, s.caption)
        v.setTextViewText(R.id.wb_btn, c.s("start"))
        val pi = open(c, 60, s.intent(c))
        v.setOnClickPendingIntent(R.id.wb_root, pi)
        v.setOnClickPendingIntent(R.id.wb_btn, pi)
        return v
    }

    // ---------- 7. dhikr of the hour (4x2) ----------

    private fun dhikrView(c: Context): RemoteViews {
        val v = RemoteViews(c.packageName, R.layout.widget_dhikr)
        v.setOnClickPendingIntent(R.id.wd_root, open(c, 70, mainIntent(c, 1)))
        v.setTextViewText(R.id.wd_title, c.s("w_dhikr_h"))
        v.setTextViewText(R.id.wd_chip, c.s("w_hourly"))
        val all = ArrayList<Dhikr>()
        for (t in listOf("morning", "evening")) Store.load(c)[t]?.let { all.addAll(it) }
        if (all.isNotEmpty()) {
            val idx = ((System.currentTimeMillis() / 3600000) % all.size).toInt()
            v.setTextViewText(R.id.wd_text, all[idx].ar)
            for (i in 0..3) {
                val id = c.resources.getIdentifier("wd_d$i", "id", c.packageName)
                v.setImageViewResource(id, if (idx % 4 == i) R.drawable.widget_dot_on else R.drawable.widget_dot_off)
            }
        }
        return v
    }

    // ---------- 8. daily wird (2x2) ----------

    private fun wirdView(c: Context): RemoteViews {
        val v = RemoteViews(c.packageName, R.layout.widget_wird)
        val on = Store.wirdEnabled(c)
        v.setTextViewText(R.id.ww_title, c.s("w_wird"))
        if (on.size == 1 && on[0] == "read") {
            val amt = Store.wirdAmt(c, "read"); val done = Store.qtGet(c, "read").coerceAtMost(amt)
            v.setTextViewText(R.id.ww_pages, c.s("w_pages", c.dg(done), c.dg(amt)))
            v.setImageViewBitmap(R.id.ww_ring, ringBitmap(c, done, amt))
        } else {
            val done = on.count { Store.qtGet(c, it) >= Store.wirdAmt(c, it) }
            v.setTextViewText(R.id.ww_pages, c.s("w_types", c.dg(done), c.dg(on.size)))
            v.setImageViewBitmap(R.id.ww_ring, ringBitmap(c, done, on.size.coerceAtLeast(1)))
        }
        v.setTextViewText(R.id.ww_btn, c.s("w_continue"))
        val pi = open(c, 80, Intent(c, QuranActivity::class.java).putExtra("n", Store.qLastSurah(c)))
        v.setOnClickPendingIntent(R.id.ww_root, pi)
        v.setOnClickPendingIntent(R.id.ww_btn, pi)
        return v
    }

    /** Wird progress ring with "done/cap" in the middle (RemoteViews can't draw, so we hand it a bitmap). */
    private fun ringBitmap(c: Context, done: Int, cap: Int): Bitmap {
        val s = 168
        val b = Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888)
        val cv = Canvas(b)
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        val stroke = s * 0.10f
        val pad = stroke / 2 + 2
        val rect = RectF(pad, pad, s - pad, s - pad)
        p.style = Paint.Style.STROKE; p.strokeWidth = stroke; p.strokeCap = Paint.Cap.ROUND
        p.color = android.graphics.Color.argb(60, 255, 255, 255)
        cv.drawArc(rect, 0f, 360f, false, p)
        p.color = col(c, R.color.wchip)
        cv.drawArc(rect, -90f, 360f * done.coerceAtMost(cap) / cap, false, p)
        p.style = Paint.Style.FILL; p.color = android.graphics.Color.WHITE
        p.textSize = s * 0.26f; p.textAlign = Paint.Align.CENTER; p.isFakeBoldText = true
        cv.drawText(c.dg("$done/$cap"), s / 2f, s / 2f - (p.descent() + p.ascent()) / 2, p)
        return b
    }
}

/** Shared provider behavior: any placement change repaints everything and re-arms the tick. */
abstract class WidgetProvider : AppWidgetProvider() {
    override fun onUpdate(c: Context, m: AppWidgetManager, ids: IntArray) { Widgets.refresh(c); Widgets.schedule(c) }
    override fun onEnabled(c: Context) { Widgets.refresh(c); Widgets.schedule(c) }
    override fun onDisabled(c: Context) { Widgets.schedule(c) }
}

class TodayWidget : WidgetProvider()
class NextWidget : WidgetProvider()
class SlimWidget : WidgetProvider()
class TrackerWidget : WidgetProvider()
class FastWidget : WidgetProvider()
class BestWidget : WidgetProvider()
class DhikrWidget : WidgetProvider()
class WirdWidget : WidgetProvider()

/** Minute tick, tracker button, and the boot/time broadcasts that keep widget data fresh. */
class WidgetTick : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        try {
            if (i.action == Widgets.ACT_PRAYED) {
                val p = i.getIntExtra("p", -1)
                if (p in 0..4 && !Store.ptDone(c, p)) Store.ptToggle(c, p)
            }
            Widgets.refresh(c)
            Widgets.schedule(c)
        } catch (e: Throwable) { ErrorLog.write(c, "widget tick", e) }
    }
}
