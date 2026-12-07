package com.ctmhod.islamify

import android.app.AlarmManager
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.media.AudioManager

/** Prayer mode engine: at each enabled prayer's adhan the ringer goes silent (or vibrate) for the
 *  chosen duration, then the previous ringer mode comes back. Alarms are re-armed day by day. */
object PrayerModeCtl {
    private const val ACTION_START = "com.ctmhod.islamify.PM_START"
    private const val ACTION_END = "com.ctmhod.islamify.PM_END"
    private const val ACTION_REFRESH = "com.ctmhod.islamify.PM_REFRESH"

    // explicit component: the manifest receiver has no intent-filter, so an action-only intent
    // (even with the package set) resolves to nothing and the alarm is silently dropped
    private fun pi(c: Context, action: String, req: Int): PendingIntent =
        PendingIntent.getBroadcast(c, 4000 + req, Intent(action).setClass(c, PrayerModeReceiver::class.java), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)

    fun cancelAll(c: Context) {
        val am = c.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        for (r in 0 until 16) {
            am.cancel(pi(c, ACTION_START, r * 2))
            am.cancel(pi(c, ACTION_END, r * 2 + 1))
        }
        am.cancel(pi(c, ACTION_REFRESH, 99))
    }

    /** Arms today's remaining silence windows and the midnight refresh. Safe to call often. */
    fun reschedule(c: Context) {
        cancelAll(c)
        if (!Store.pmOn(c)) return
        val am = c.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val exact = android.os.Build.VERSION.SDK_INT < 31 || am.canScheduleExactAlarms()
        fun arm(t: Long, p: PendingIntent) {
            if (exact) am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, t, p)
            else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, t, p)
        }
        val now = System.currentTimeMillis()
        val day = Prayer.day(c)
        for ((i, kt) in day.list().withIndex()) {
            val (k, t) = kt
            if (!Store.pmPrayer(c, k)) continue
            val end = t + Store.pmMins(c) * 60000L
            if (end <= now) continue
            if (t <= now) applySilence(c) else arm(t, pi(c, ACTION_START, i * 2))
            arm(end, pi(c, ACTION_END, i * 2 + 1))
        }
        // re-arm for tomorrow just after midnight
        val cal = java.util.Calendar.getInstance().apply { add(java.util.Calendar.DAY_OF_YEAR, 1); set(java.util.Calendar.HOUR_OF_DAY, 0); set(java.util.Calendar.MINUTE, 3); set(java.util.Calendar.SECOND, 0) }
        arm(cal.timeInMillis, pi(c, ACTION_REFRESH, 99))
    }

    fun applySilence(c: Context) {
        val nm = c.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (!nm.isNotificationPolicyAccessGranted) return
        val audio = c.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        Store.setPmPrevRinger(c, audio.ringerMode)
        audio.ringerMode = if (Store.pmMode(c) == 1) AudioManager.RINGER_MODE_VIBRATE else AudioManager.RINGER_MODE_SILENT
    }

    fun restore(c: Context) {
        val nm = c.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (!nm.isNotificationPolicyAccessGranted) return
        val audio = c.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        audio.ringerMode = Store.pmPrevRinger(c)
    }
}

class PrayerModeReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        when (i.action) {
            "com.ctmhod.islamify.PM_START" -> PrayerModeCtl.applySilence(c)
            "com.ctmhod.islamify.PM_END" -> PrayerModeCtl.restore(c)
            "com.ctmhod.islamify.PM_REFRESH" -> {}
        }
        PrayerModeCtl.reschedule(c)
    }
}
