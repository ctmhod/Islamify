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
    val kinds = listOf("morning", "evening", "quran", "prayer", "approach", "iqama", "fast", "wake_up", "sleep")
    val prayers = listOf("fajr", "dhuhr", "asr", "maghrib", "isha")

    // Effective per-prayer settings: an explicit override wins, otherwise the global prayer
    // settings apply (the per-prayer sheets write overrides only for the controls the user touches).
    fun effOn(c: Context, p: String) = when (Store.remOnP(c, p)) { 0 -> false; 1 -> true; else -> Store.remind(c, "prayer") }
    fun effType(c: Context, p: String) = Store.remTypeP(c, p).let { if (it in 0..2) it else Store.remType(c, "prayer") }
    fun effMuezzin(c: Context, p: String) = Store.muezzinP(c, p).let { if (it in 1..MUEZZINS.size) it else Store.muezzin(c) }
    fun effApprOn(c: Context, p: String) = when (Store.approachOnP(c, p)) { 0 -> false; 1 -> true; else -> Store.approachOn(c) }
    fun effApprMin(c: Context, p: String) = Store.approachMinP(c, p).let { if (it > 0) it else Store.approachMin(c) }
    fun effIqamaOn(c: Context, p: String) = when (Store.iqamaOnP(c, p)) { 0 -> false; 1 -> true; else -> Store.iqamaOn(c) }
    fun effIqamaMin(c: Context, p: String) = Store.iqamaMinP(c, p).let { if (it > 0) it else Store.iqamaMin(c) }
    private const val CH = "reminders"

    private fun pi(c: Context, kind: String, extra: String?, flags: Int = PendingIntent.FLAG_UPDATE_CURRENT): PendingIntent? {
        val i = Intent(c, ReminderReceiver::class.java).putExtra("kind", kind).putExtra("extra", extra ?: "")
        return PendingIntent.getBroadcast(c, kinds.indexOf(kind) + 100, i, flags or PendingIntent.FLAG_IMMUTABLE)
    }

    private fun nextTime(c: Context, kind: String): Pair<Long, String>? {
        val now = Store.debugNow(c) ?: System.currentTimeMillis()
        when (kind) {
            // fasting: fire at maghrib (the evening) before each coming Mon/Thu or white day;
            // inside Ramadan every day is a fast, announced the evening before when the Ramadan switch is on
            "fast" -> {
                val monThu = Store.fastMonThu(c); val white = Store.fastWhite(c); val ramadan = Store.fastRamadan(c)
                val cal = Calendar.getInstance()
                for (off in 1..45) {
                    cal.timeInMillis = now; cal.add(Calendar.DAY_OF_YEAR, off)
                    cal.set(Calendar.HOUR_OF_DAY, 12); cal.set(Calendar.MINUTE, 0); cal.set(Calendar.SECOND, 0); cal.set(Calendar.MILLISECOND, 0)
                    val dm = cal.timeInMillis
                    val dow = cal.get(Calendar.DAY_OF_WEEK)
                    val cat = if (Hijri.isRamadan(dm)) { if (ramadan) "ramadan" else continue }
                        else if (monThu && (dow == Calendar.MONDAY || dow == Calendar.THURSDAY)) "monthu"
                        else if (white && Hijri.isWhiteDay(dm)) "white" else continue
                    val eve = Prayer.day(c, off - 1, now).maghrib
                    if (eve <= now) continue
                    if (0 != (c.applicationInfo.flags and android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE)) {
                        val ymd = Hijri.ymd(dm); val ey = Hijri.ymd(eve)
                        val g = Calendar.getInstance().apply { timeInMillis = eve; add(Calendar.DAY_OF_YEAR, 1) }
                        val d2 = Calendar.getInstance().apply { timeInMillis = dm }
                        val ok = g.get(Calendar.DAY_OF_YEAR) == d2.get(Calendar.DAY_OF_YEAR) && g.get(Calendar.YEAR) == d2.get(Calendar.YEAR)
                        Store.dbgFast(c, "${ymd[0]}-${ymd[1] + 1}-${ymd[2]}", cat, "${ey[0]}-${ey[1] + 1}-${ey[2]}", if (ok) "1" else "0")
                    }
                    return eve to ""
                }
            }
            "morning", "evening", "wake_up", "sleep" -> for (off in 0..2) {
                val d = Prayer.day(c, off, now)
                val cm = Store.adhkarMin(c, kind)
                val t = if (cm >= 0) Calendar.getInstance().apply { timeInMillis = now; add(Calendar.DAY_OF_YEAR, off); set(Calendar.HOUR_OF_DAY, cm / 60); set(Calendar.MINUTE, cm % 60); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0) }.timeInMillis
                    // the start of each set's window (Azkar): wake-up an hour before Fajr, sleep at Isha
                    else when (kind) { "morning" -> d.fajr + 20 * 60000L; "wake_up" -> d.fajr - Azkar.WAKE_LEAD_MIN * 60000L; "sleep" -> d.isha; else -> d.asr + 10 * 60000L }
                if (t > now) return t to ""
            }
            "quran" -> {
                val m = Store.quranMin(c)
                val cal = Calendar.getInstance().apply { set(Calendar.HOUR_OF_DAY, m / 60); set(Calendar.MINUTE, m % 60); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0) }
                if (cal.timeInMillis <= now) cal.add(Calendar.DAY_OF_YEAR, 1)
                return cal.timeInMillis to ""
            }
            "prayer" -> for (off in 0..2) {
                val d = Prayer.day(c, off, now)
                for (kt in d.list()) if (effOn(c, kt.first) && kt.second > now) return kt.second to kt.first
            }
            // approach: lead minutes before the coming prayer; if already inside the lead
            // window, move on to the next prayer. iqama: offset minutes after the prayer.
            "approach", "iqama" -> for (off in 0..2) {
                val d = Prayer.day(c, off, now)
                for (kt in d.list()) {
                    val p = kt.first
                    if (!effOn(c, p)) continue
                    if (kind == "approach") {
                        if (!effApprOn(c, p)) continue
                        val t = kt.second - effApprMin(c, p) * 60000L
                        if (t > now) return t to p
                    } else {
                        if (!effIqamaOn(c, p)) continue
                        val t = kt.second + effIqamaMin(c, p) * 60000L
                        if (t > now) return t to p
                    }
                }
            }
        }
        return null
    }

    /** Whether a reminder kind should be scheduled at all, honoring per-prayer overrides. */
    fun enabled(c: Context, k: String): Boolean = when (k) {
        "prayer" -> prayers.any { effOn(c, it) }
        "approach" -> prayers.any { effOn(c, it) && effApprOn(c, it) }
        "iqama" -> prayers.any { effOn(c, it) && effIqamaOn(c, it) }
        "fast" -> Store.remind(c, "fast") && (Store.fastMonThu(c) || Store.fastWhite(c) || Store.fastRamadan(c))
        "wake_up", "sleep" -> !Store.isLite(c) && Store.remind(c, k)
        else -> Store.remind(c, k)
    }

    /** Per-fire check: a prayer whose own settings changed after its alarm was scheduled must not fire. */
    fun shouldFire(c: Context, k: String, p: String): Boolean = when (k) {
        "prayer" -> effOn(c, p)
        "approach" -> effOn(c, p) && effApprOn(c, p)
        "iqama" -> effOn(c, p) && effIqamaOn(c, p)
        else -> enabled(c, k)
    }

    /** Localized "15 minutes" / "15 دقيقة" with the Arabic dual/plural forms handled. */
    fun mins(c: Context, m: Int): String = when {
        Store.lang(c) != "ar" -> "$m min"
        m == 1 -> "دقيقة واحدة"
        m == 2 -> "دقيقتين"
        m in 3..10 -> "$m دقائق"
        else -> "$m دقيقة"
    }

    // one entry per bundled adhan_full_N.m4a; the length must match Store.MUEZZIN_COUNT
    val MUEZZINS = listOf("محمد قصاص", "عمر هشام", "ناصر القطامي", "محمد جازي", "عبدالله الزيلعي", "مشاري العفاسي",
        "سيد النقشبندي", "محمد صديق", "نصر الدين", "عبد الباسط عبد الصمد", "محمد رفعت", "إسلام صبحي",
        "علي ملا", "رعد الكردي", "منصور الزهراني", "محمود الحصري", "عبدالمجيد السريحي", "سعد الغامدي")
    val MUEZZINS_EN = listOf("Mohamed Kassas", "Omar Hisham", "Nasser Al-Qatami", "Mohammed Jazi", "Abdullah Al-Zaylai", "Mishary Alafasy",
        "Sayyid Al-Naqshbandi", "Mohamed Seddik", "Nasr Al-Din", "Abdul Basit Abdul Samad", "Mohamed Refaat", "Islam Sobhi",
        "Ali Mulla", "Raad Al-Kurdi", "Mansour Al-Zahrani", "Mahmoud Al-Husary", "Abdulmajeed Al-Suraihi", "Saad Al-Ghamdi")
    /** How many adhan recordings the app bundles; the chosen muezzin is 1-based over these lists. */
    val muezzinCount get() = MUEZZINS.size
    /** Display names follow the app language: English names in English, Arabic otherwise. */
    fun muezzinNames(c: Context) = if (Store.lang(c) == "en") MUEZZINS_EN else MUEZZINS
    private fun raw(c: Context, name: String) = c.resources.getIdentifier(name, "raw", c.packageName)
    fun adhanFullRes(c: Context, i: Int) = raw(c, "adhan_full_$i")
    private fun uri(c: Context, res: Int) = android.net.Uri.parse("android.resource://${c.packageName}/$res")

    /** Channel id for a reminder kind under the current type choice. */
    fun channelId(c: Context, kind: String, extra: String = ""): String = when (kind) {
        "prayer" -> when (effType(c, extra)) {
            1 -> "rma_prayer_voiceh_$extra"   // HIGH importance: heads-up + full-screen intent (the old DEFAULT channels cannot be raised in place)
            2 -> "rma_prayer_alert"
            else -> "rma_prayer_silent"
        }
        "morning", "evening", "wake_up", "sleep" -> if (Store.remType(c, "adhkar") == 1) "rma_${kind}_voice" else "rma_adhkar_mute"
        "approach", "iqama" -> "rma_${kind}_voice_$extra"
        "fast" -> "rma_fast_def"
        else -> if (Store.remType(c, "quran") == 1) "rma_quran_voice" else "rma_quran_mute"
    }

    fun channel(c: Context) {
        if (Build.VERSION.SDK_INT < 26) return
        val nm = c.getSystemService(NotificationManager::class.java)
        val aa = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).build()
        fun mk(id: String, name: String, imp: Int, res: Int = 0, sys: Boolean = false) {
            if (nm.getNotificationChannel(id) != null) return
            val ch = NotificationChannel(id, name, imp)
            // sys leaves the channel's sound untouched: a fresh channel defaults to the phone's
            // normal notification sound. res = 0 without sys means a truly silent channel.
            if (!sys) { if (res != 0) ch.setSound(uri(c, res), aa) else ch.setSound(null, null) }
            nm.createNotificationChannel(ch)
        }
        val low = NotificationManager.IMPORTANCE_LOW; val def = NotificationManager.IMPORTANCE_DEFAULT
        mk("rma_prayer_silent", c.s("prayer"), low)
        val high = NotificationManager.IMPORTANCE_HIGH
        mk("rma_prayer_alert", c.s("prayer"), high)  // adhan played by the service: silent channel, but heads-up/full-screen
        for (p in prayers) try { nm.deleteNotificationChannel("rma_prayer_voice_$p") } catch (e: Throwable) {}
        for (p in prayers) {
            mk("rma_prayer_voiceh_$p", c.s("prayer") + " - " + c.s(p), high, raw(c, "voice_$p"))
            mk("rma_approach_voice_$p", c.s("approach") + " - " + c.s(p), def, raw(c, "approach_$p"))
            mk("rma_iqama_voice_$p", c.s("iqama") + " - " + c.s(p), def, raw(c, "iqama_$p"))
        }
        // adhkar/quran/fast reminders are normal alerting notifications on the phone's default
        // notification sound. New channel ids: the old *_silent LOW channels keep their stored
        // importance on existing installs, so they are deleted and replaced, not edited.
        try { nm.deleteNotificationChannel("rma_adhkar_silent") } catch (e: Throwable) {}
        try { nm.deleteNotificationChannel("rma_quran_silent") } catch (e: Throwable) {}
        try { nm.deleteNotificationChannel("rma_fast_silent") } catch (e: Throwable) {}
        mk("rma_adhkar_def", c.s("adhkar"), def, sys = true)
        // the content reminder choice is صامت / صوت: type 0 is a truly silent channel, like the prayer one
        mk("rma_adhkar_mute", c.s("adhkar"), low)
        mk("rma_morning_voice", c.s("morning"), def, raw(c, "voice_morning"))
        mk("rma_evening_voice", c.s("evening"), def, raw(c, "voice_evening"))
        mk("rma_wake_up_voice", c.s("wake_up"), def, raw(c, "voice_morning"))
        mk("rma_sleep_voice", c.s("sleep"), def, raw(c, "voice_evening"))
        mk("rma_quran_def", c.s("quran"), def, sys = true)
        mk("rma_quran_mute", c.s("quran"), low)
        mk("rma_fast_def", c.s("rem_fast"), def, sys = true)
        mk("rma_quran_voice", c.s("quran"), def, raw(c, "voice_wird"))
        // the adhan is played by the service, so this channel has no sound of its own; DEFAULT importance
        // keeps its Stop notification in the alerting group of the shade (the old LOW channel listed it under Silent)
        try { nm.deleteNotificationChannel("adhan_fgs") } catch (e: Throwable) {}
        mk("adhan_fgs2", c.s("adhan_playing"), def)
        // the old shared "reminders" channel is left alone on upgrade; it just stops being used
    }

    /** Exact alarms keep prayer reminders on time even while the device idles; granted by default
     *  before Android 12, afterwards the user allows "Alarms & reminders" once (ensurePerms).
     *  Without it we still schedule, inexactly, so nothing silently stops. */
    fun exactMissing(c: Context): Boolean {
        if (Build.VERSION.SDK_INT < 31) return false
        return !(c.getSystemService(Context.ALARM_SERVICE) as AlarmManager).canScheduleExactAlarms()
    }

    fun notifMissing(c: Context) = Build.VERSION.SDK_INT >= 33 &&
        ContextCompat.checkSelfPermission(c, android.Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED

    private var askedExact = false

    /** Ask for whatever a just-enabled reminder still needs: the notification permission (Android
     *  13+) and, once per session, the Alarms & reminders screen (Android 12+) so reminders fire
     *  exactly at the prayer time instead of whenever a batched window opens. */
    fun ensurePerms(a: android.app.Activity) {
        if (notifMissing(a)) {
            try { a.requestPermissions(arrayOf(android.Manifest.permission.POST_NOTIFICATIONS), 77) } catch (e: Throwable) {}
        }
        if (!askedExact && exactMissing(a)) {
            askedExact = true
            try { a.startActivity(Intent(android.provider.Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, android.net.Uri.parse("package:" + a.packageName))) }
            catch (e: Throwable) { try { a.startActivity(Intent(android.provider.Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM)) } catch (e2: Throwable) {} }
        }
    }

    fun scheduleAll(c: Context) {
        val am = c.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val exact = !exactMissing(c)
        // with no saved location the prayer times are placeholders, so prayer-time alerts must not fire
        val noCity = !Store.hasCity(c)
        for (k in kinds) {
            try {
                if (noCity && (k == "prayer" || k == "approach" || k == "iqama")) { pi(c, k, null)?.let { am.cancel(it) }; continue }
                if (!enabled(c, k)) { pi(c, k, null)?.let { am.cancel(it) }; continue }
                val n = nextTime(c, k)
                android.util.Log.i("IslamifySched", "kind=$k next=${n?.first} extra=${n?.second} exact=$exact")
                if (n == null) continue
                val p = pi(c, k, n.second)!!
                if (exact) am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, n.first, p)
                else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, n.first, p)
            } catch (e: Throwable) { ErrorLog.write(c, "schedule $k", e) }
        }
    }

    fun post(c: Context, kind: String, extra: String) {
        channel(c)
        val (title, body) = when (kind) {
            "morning" -> c.s("n_morning_t") to c.s("n_morning_b")
            "evening" -> c.s("n_evening_t") to c.s("n_evening_b")
            "wake_up" -> c.s("n_wake_up_t") to c.s("n_wake_up_b")
            "sleep" -> c.s("n_sleep_t") to c.s("n_sleep_b")
            "quran" -> c.s("n_quran_t") to c.s("n_quran_b")
            "fast" -> c.s("n_fast_t") to c.s("n_fast_b")
            "approach" -> c.s("n_approach_t", c.s(extra)) to c.s("n_approach_b", mins(c, effApprMin(c, extra)))
            "iqama" -> c.s("n_iqama_t", c.s(extra)) to c.s("n_iqama_b")
            else -> c.s("n_prayer_t", c.s(extra)) to c.s("n_prayer_b")
        }
        val ui = if (kind == "prayer" || kind == "approach" || kind == "iqama" || kind == "fast") "prayer" else if (kind == "quran") "quran" else "adhkar"
        if (kind == "prayer" && effType(c, extra) == 2) {
            try { ContextCompat.startForegroundService(c, Intent(c, AdhanService::class.java).putExtra("muezzin", effMuezzin(c, extra)).putExtra("title", title)) } catch (e: Throwable) { ErrorLog.write(c, "adhan", e) }
        }
        val open = PendingIntent.getActivity(c, 7, Intent(c, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val nb = NotificationCompat.Builder(c, channelId(c, kind, extra))
            .setSmallIcon(when (ui) { "adhkar" -> R.drawable.ic_adhkar; "quran" -> R.drawable.ic_quran; else -> R.drawable.ic_prayer }).setPriority(NotificationCompat.PRIORITY_DEFAULT).setContentTitle(title).setContentText(body)
            .setContentIntent(open).setAutoCancel(true)
        if (kind == "prayer") {
            nb.setPriority(NotificationCompat.PRIORITY_HIGH).setCategory(NotificationCompat.CATEGORY_ALARM)
        }
        val n = nb.build()
        try { c.getSystemService(NotificationManager::class.java).notify(200 + kinds.indexOf(kind), n) } catch (e: Throwable) { ErrorLog.write(c, "notify", e) }
    }
}

/** Reschedules reminders when wall-clock time moves (time/timezone/date change) or the app is
 *  updated, so prayer alarms never fire at stale times. Boot is handled by ReminderReceiver. */
class ReminderRefreshReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        try { Reminders.scheduleAll(c) } catch (e: Throwable) { ErrorLog.write(c, "refresh", e) }
        try { PrayerModeCtl.reschedule(c) } catch (e: Throwable) { ErrorLog.write(c, "refresh pmode", e) }
    }
}

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        try {
            if (i.action == Intent.ACTION_BOOT_COMPLETED) { Reminders.scheduleAll(c); try { PrayerModeCtl.reschedule(c) } catch (e: Throwable) {} ; return }
            val kind = i.getStringExtra("kind") ?: return
            if (kind !in Reminders.kinds) return
            val extra = i.getStringExtra("extra") ?: ""
            if (Reminders.shouldFire(c, kind, extra)) Reminders.post(c, kind, extra)
            Reminders.scheduleAll(c)
        } catch (e: Throwable) { ErrorLog.write(c, "receiver", e) }
    }
}
