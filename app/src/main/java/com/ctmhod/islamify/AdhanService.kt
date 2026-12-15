package com.ctmhod.islamify

import android.app.Notification
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationCompat

// Plays the full adhan when the prayer reminder fires with "adhan · full" chosen. Runs as a
// foreground service (mediaPlayback) so the whole adhan plays even with the screen off, and shows a
// quiet ongoing notification with a stop action the whole time.
class AdhanService : Service() {

    private var mp: MediaPlayer? = null
    private var focusReq: AudioFocusRequest? = null
    private var nid = 1500

    override fun onBind(i: Intent?): IBinder? = null

    override fun onStartCommand(i: Intent?, flags: Int, startId: Int): Int {
        Reminders.channel(this)
        nid = i?.getIntExtra("nid", 1500) ?: 1500
        if (i?.action == "stop") { stopSelf(); return START_NOT_STICKY }
        val muezzin = (i?.getIntExtra("muezzin", Store.muezzin(this)) ?: 1).coerceIn(1, Reminders.muezzinCount)
        val title = i?.getStringExtra("title") ?: s("adhan_playing")
        val stopPi = PendingIntent.getService(this, 1, Intent(this, AdhanService::class.java).setAction("stop"),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val tapPi = PendingIntent.getActivity(this, 2, Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val n: Notification = NotificationCompat.Builder(this, "adhan_fgs2")
            .setSmallIcon(R.drawable.ic_prayer)
            .setContentTitle(title)
            .setContentText(Reminders.muezzinNames(this)[muezzin - 1])
            .setContentIntent(tapPi)
            .setOngoing(true)
            .setCategory(NotificationCompat.CATEGORY_ALARM).setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .addAction(0, s("stop"), stopPi)
            .build()
        if (Build.VERSION.SDK_INT >= 34) startForeground(nid, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK)
        else startForeground(nid, n)

        val am = getSystemService(Context.AUDIO_SERVICE) as AudioManager
        try {
            if (Build.VERSION.SDK_INT >= 26) {
                val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_EXCLUSIVE)
                    .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).build())
                    .build()
                focusReq = req
                am.requestAudioFocus(req)
            } else {
                @Suppress("DEPRECATION")
                am.requestAudioFocus(null, AudioManager.STREAM_MUSIC, AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_EXCLUSIVE)
            }
        } catch (e: Throwable) { }

        val p = MediaPlayer()
        mp = p
        try {
            val afd = resources.openRawResourceFd(Reminders.adhanFullRes(this, muezzin))
            p.setDataSource(afd.fileDescriptor, afd.startOffset, afd.declaredLength)
            afd.close()
            p.setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).build())
            p.setWakeMode(applicationContext, PowerManager.PARTIAL_WAKE_LOCK)
            p.setOnCompletionListener { stopSelf() }
            p.setOnErrorListener { _, _, _ -> stopSelf(); true }
            p.prepare()
            p.start()
        } catch (e: Throwable) { stopSelf() }
        return START_STICKY
    }

    override fun onDestroy() {
        try { mp?.stop() } catch (e: Throwable) { }
        try { mp?.release() } catch (e: Throwable) { }
        mp = null
        val am = getSystemService(Context.AUDIO_SERVICE) as AudioManager
        try {
            focusReq?.let { if (Build.VERSION.SDK_INT >= 26) am.abandonAudioFocusRequest(it) }
            if (Build.VERSION.SDK_INT < 26) @Suppress("DEPRECATION") am.abandonAudioFocus(null)
        } catch (e: Throwable) { }
        super.onDestroy()
    }
}
