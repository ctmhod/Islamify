package com.ctmhod.islamify

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import java.util.Calendar

object Reminders {
    val kinds = listOf("morning", "evening", "quran", "prayer")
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
                val t = if (kind == "morning") d.fajr + 20 * 60000L else d.asr + 10 * 60000L
                if (t > now) return t to ""
            }
            "quran" -> {
                val m = Store.quranMin(c)
                val cal = Calendar.getInstance().apply { set(Calendar.HOUR_OF_DAY, m / 60); set(Calendar.MINUTE, m % 60); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0) }
                if (cal.timeInMillis <= now) cal.add(Calendar.DAY_OF_YEAR, 1)
                return cal.timeInMillis to ""
            }
            "prayer" -> { val n = Prayer.next(c, now); return n.second to n.first }
        }
        return null
    }

    fun channel(c: Context) {
        if (Build.VERSION.SDK_INT >= 26) {
            val nm = c.getSystemService(NotificationManager::class.java)
            nm.createNotificationChannel(NotificationChannel(CH, c.s("reminders"), NotificationManager.IMPORTANCE_DEFAULT))
        }
    }

    fun scheduleAll(c: Context) {
        val am = c.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        for (k in kinds) {
            try {
                if (!Store.remind(c, k)) { pi(c, k, null)?.let { am.cancel(it) }; continue }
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
            else -> c.s("n_prayer_t", c.s(extra)) to c.s("n_prayer_b")
        }
        val open = PendingIntent.getActivity(c, 7, Intent(c, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val n = NotificationCompat.Builder(c, CH)
            .setSmallIcon(R.drawable.ic_prayer).setContentTitle(title).setContentText(body)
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
            if (Store.remind(c, kind)) Reminders.post(c, kind, i.getStringExtra("extra") ?: "")
            Reminders.scheduleAll(c)
        } catch (e: Throwable) { ErrorLog.write(c, "receiver", e) }
    }
}
