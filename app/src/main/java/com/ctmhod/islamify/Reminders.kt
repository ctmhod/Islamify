package com.ctmhod.islamify

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.os.Build
import androidx.core.content.ContextCompat
import androidx.core.app.NotificationCompat
import java.util.Calendar

object Reminders {
    // order is stable: PendingIntent request codes and notification ids derive from the index
    val kinds = listOf("morning", "evening", "quran", "prayer", "approach", "iqama")
    private const val CH = "reminders"

    private fun pi(c: Context, kind: String, extra: String?, flags: Int = PendingIntent.FLAG_UPDATE_CURRENT): PendingIntent? {
        val i = Intent(c, ReminderReceiver::class.java).putExtra("kind", kind).putExtra("extra", extra ?: "")
        return PendingIntent.getBroadcast(c, kinds.indexOf(kind) + 100, i, flags or PendingIntent.FLAG_IMMUTABLE)
    }

    private fun nextTime(c: Context, kind: String): Pair<Long, String>? {
        val now = System.currentTimeMillis()
        when (kind) {
            "morning", "evening" -> for (off in 0..2) {
                val d = Prayer.day(c, off, now)
                val cm = Store.adhkarMin(c, kind)
                val t = if (cm >= 0) Calendar.getInstance().apply { timeInMillis = now; add(Calendar.DAY_OF_YEAR, off); set(Calendar.HOUR_OF_DAY, cm / 60); set(Calendar.MINUTE, cm % 60); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0) }.timeInMillis
                    else if (kind == "morning") d.fajr + 20 * 60000L else d.asr + 10 * 60000L
                if (t > now) return t to ""
            }
            "quran" -> {
                val m = Store.quranMin(c)
                val cal = Calendar.getInstance().apply { set(Calendar.HOUR_OF_DAY, m / 60); set(Calendar.MINUTE, m % 60); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0) }
                if (cal.timeInMillis <= now) cal.add(Calendar.DAY_OF_YEAR, 1)
                return cal.timeInMillis to ""
            }
            "prayer" -> { val n = Prayer.next(c, now); return n.second to n.first }
            // approach: lead minutes before the coming prayer; if already inside the lead
            // window, move on to the next prayer. iqama: offset minutes after the prayer.
            "approach", "iqama" -> {
                val delta = (if (kind == "approach") -Store.approachMin(c) else Store.iqamaMin(c)) * 60000L
                for (off in 0..2) {
                    val d = Prayer.day(c, off, now)
                    for (kt in d.list()) { val t = kt.second + delta; if (t > now) return t to kt.first }
                }
            }
        }
        return null
    }

    /** Whether a reminder kind should fire: approach and iqama also follow the master prayer toggle. */
    fun enabled(c: Context, k: String): Boolean = when (k) {
        "approach" -> Store.remind(c, "prayer") && Store.approachOn(c)
        "iqama" -> Store.remind(c, "prayer") && Store.iqamaOn(c)
        else -> Store.remind(c, k)
    }

    /** Localized "15 minutes" / "15 دقيقة" with the Arabic dual/plural forms handled. */
    fun mins(c: Context, m: Int): String = when {
        Store.lang(c) != "ar" -> "$m min"
        m == 1 -> "دقيقة واحدة"
        m == 2 -> "دقيقتين"
        m in 3..10 -> "$m دقائق"
        else -> "$m دقيقة"
    }

    val MUEZZINS = listOf("محمد قصاص", "عمر هشام", "ناصر القطامي", "محمد جازي", "عبدالله الزيلعي", "مشاري العفاسي",
        "سيد النقشبندي", "محمد صديق", "نصر الدين", "عبد الباسط عبد الصمد", "محمد رفعت", "إسلام صبحي",
        "علي ملا", "رعد الكردي", "منصور الزهراني")
    private fun raw(c: Context, name: String) = c.resources.getIdentifier(name, "raw", c.packageName)
    fun adhanFullRes(c: Context, i: Int) = raw(c, "adhan_full_$i")
    fun adhanExRes(c: Context, i: Int) = raw(c, "adhan_ex_$i")
    private fun uri(c: Context, res: Int) = android.net.Uri.parse("android.resource://${c.packageName}/$res")

    /** Channel id for a reminder kind under the current type choice. */
    fun channelId(c: Context, kind: String, extra: String = ""): String = when (kind) {
        "prayer" -> when (Store.remType(c, "prayer")) {
            1 -> "rm_prayer_voice_$extra"
            2 -> if (Store.adhanFull(c)) "rm_prayer_silent" else "rm_prayer_adhan_${Store.muezzin(c)}"
            else -> "rm_prayer_silent"
        }
        "morning", "evening" -> if (Store.remType(c, "adhkar") == 1) "rm_${kind}_voice" else "rm_adhkar_silent"
        "approach", "iqama" -> "rm_${kind}_voice_$extra"
        else -> if (Store.remType(c, "quran") == 1) "rm_quran_voice" else "rm_quran_silent"
    }

    fun channel(c: Context) {
        if (Build.VERSION.SDK_INT < 26) return
        val nm = c.getSystemService(NotificationManager::class.java)
        val aa = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_NOTIFICATION).build()
        fun mk(id: String, name: String, imp: Int, res: Int = 0) {
            if (nm.getNotificationChannel(id) != null) return
            val ch = NotificationChannel(id, name, imp)
            if (res != 0) ch.setSound(uri(c, res), aa) else ch.setSound(null, null)
            nm.createNotificationChannel(ch)
        }
        val low = NotificationManager.IMPORTANCE_LOW; val def = NotificationManager.IMPORTANCE_DEFAULT
        mk("rm_prayer_silent", c.s("prayer"), low)
        for (p in listOf("fajr", "dhuhr", "asr", "maghrib", "isha")) {
            mk("rm_prayer_voice_$p", c.s("prayer") + " - " + c.s(p), def, raw(c, "voice_$p"))
            mk("rm_approach_voice_$p", c.s("approach") + " - " + c.s(p), def, raw(c, "approach_$p"))
            mk("rm_iqama_voice_$p", c.s("iqama") + " - " + c.s(p), def, raw(c, "iqama_$p"))
        }
        for (i in 1..15) mk("rm_prayer_adhan_$i", c.s("prayer") + " - " + MUEZZINS[i - 1], NotificationManager.IMPORTANCE_HIGH, adhanExRes(c, i))
        mk("rm_adhkar_silent", c.s("adhkar"), low)
        mk("rm_morning_voice", c.s("morning"), def, raw(c, "voice_morning"))
        mk("rm_evening_voice", c.s("evening"), def, raw(c, "voice_evening"))
        mk("rm_quran_silent", c.s("quran"), low)
        mk("rm_quran_voice", c.s("quran"), def, raw(c, "voice_wird"))
        mk("adhan_fgs", c.s("adhan_playing"), low)
        // the old shared "reminders" channel is left alone on upgrade; it just stops being used
    }

    fun scheduleAll(c: Context) {
        val am = c.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        for (k in kinds) {
            try {
                if (!enabled(c, k)) { pi(c, k, null)?.let { am.cancel(it) }; continue }
                val n = nextTime(c, k) ?: continue
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, n.first, pi(c, k, n.second)!!)
            } catch (e: Throwable) { ErrorLog.write(c, "schedule $k", e) }
        }
    }

    fun post(c: Context, kind: String, extra: String) {
        channel(c)
        val (title, body) = when (kind) {
            "morning" -> c.s("n_morning_t") to c.s("n_morning_b")
            "evening" -> c.s("n_evening_t") to c.s("n_evening_b")
            "quran" -> c.s("n_quran_t") to c.s("n_quran_b")
            "approach" -> c.s("n_approach_t", c.s(extra)) to c.s("n_approach_b", mins(c, Store.approachMin(c)))
            "iqama" -> c.s("n_iqama_t", c.s(extra)) to c.s("n_iqama_b")
            else -> c.s("n_prayer_t", c.s(extra)) to c.s("n_prayer_b")
        }
        val ui = if (kind == "prayer") "prayer" else if (kind == "quran") "quran" else "adhkar"
        if (kind == "prayer" && Store.remType(c, "prayer") == 2 && Store.adhanFull(c)) {
            try { ContextCompat.startForegroundService(c, Intent(c, AdhanService::class.java).putExtra("muezzin", Store.muezzin(c)).putExtra("title", title)) } catch (e: Throwable) { ErrorLog.write(c, "adhan", e) }
        }
        val open = PendingIntent.getActivity(c, 7, Intent(c, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val n = NotificationCompat.Builder(c, channelId(c, kind, extra))
            .setSmallIcon(R.drawable.ic_prayer).setPriority(NotificationCompat.PRIORITY_DEFAULT).setContentTitle(title).setContentText(body)
            .setContentIntent(open).setAutoCancel(true).build()
        try { c.getSystemService(NotificationManager::class.java).notify(200 + kinds.indexOf(kind), n) } catch (e: Throwable) { ErrorLog.write(c, "notify", e) }
    }
}

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        try {
            if (i.action == Intent.ACTION_BOOT_COMPLETED) { Reminders.scheduleAll(c); return }
            val kind = i.getStringExtra("kind") ?: return
            if (kind !in Reminders.kinds) return
            if (Reminders.enabled(c, kind)) Reminders.post(c, kind, i.getStringExtra("extra") ?: "")
            Reminders.scheduleAll(c)
        } catch (e: Throwable) { ErrorLog.write(c, "receiver", e) }
    }
}
