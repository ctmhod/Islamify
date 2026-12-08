package com.ctmhod.islamify

import android.app.Activity
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.drawable.Icon
import android.media.MediaMetadata
import android.media.session.MediaSession
import android.media.session.PlaybackState
import android.os.Build

/** The Quran player in the notification shade and on the lock screen: surah title, reciter,
 *  previous / play-pause / next, driven by a MediaSession so headset and system media controls
 *  work too. State always comes from ListenCtl. */
object ListenNotif {
    const val CH = "listen_media"
    const val NID = 1600
    private var session: MediaSession? = null

    /** Android 13+ hides notifications until the user allows them. */
    fun ask(a: Activity) {
        if (Build.VERSION.SDK_INT >= 33 && a.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED)
            a.requestPermissions(arrayOf(android.Manifest.permission.POST_NOTIFICATIONS), 91)
    }

    /** Call after every playback state change: starts, refreshes or removes the notification. */
    fun update(c: Context) {
        val app = c.applicationContext
        if (ListenCtl.cur == null) {
            try { session?.isActive = false } catch (e: Throwable) {}
            app.stopService(Intent(app, ListenService::class.java))
            return
        }
        if (ListenService.running) {
            try { app.getSystemService(NotificationManager::class.java).notify(NID, build(app)) } catch (e: Throwable) {}
        } else {
            try { app.startForegroundService(Intent(app, ListenService::class.java)) } catch (e: Throwable) {}
        }
    }

    private fun ensure(c: Context): MediaSession {
        session?.let { return it }
        val s = MediaSession(c.applicationContext, "Islamify")
        @Suppress("DEPRECATION")
        s.setFlags(MediaSession.FLAG_HANDLES_MEDIA_BUTTONS or MediaSession.FLAG_HANDLES_TRANSPORT_CONTROLS)
        s.setCallback(object : MediaSession.Callback() {
            override fun onPlay() { if (ListenCtl.paused) ListenCtl.togglePause() }
            override fun onPause() { if (!ListenCtl.paused) ListenCtl.togglePause() }
            override fun onSkipToNext() { ListenCtl.skip(c.applicationContext, 1) }
            override fun onSkipToPrevious() { ListenCtl.skip(c.applicationContext, -1) }
            override fun onSeekTo(pos: Long) { try { ListenCtl.player?.seekTo(pos.toInt()); update(c) } catch (e: Throwable) {} }
        })
        session = s
        return s
    }

    private fun act(c: Context, action: String, code: Int): PendingIntent =
        PendingIntent.getService(c, code, Intent(c, ListenService::class.java).setAction(action),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)

    fun build(c: Context): Notification {
        val ar = Store.lang(c) == "ar"
        val nm = c.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CH, if (ar) "مشغل القرآن" else "Quran player", NotificationManager.IMPORTANCE_LOW))
        val n = (ListenCtl.cur?.second ?: 1).coerceIn(1, 114)
        val sr = Quran.surahs(c)[n - 1]
        val title = if (ar) sr.ar else sr.en
        val reciter = ListenCtl.display(c, Store.listenReciter(c))
        val playing = !ListenCtl.paused
        val s = ensure(c)
        val md = MediaMetadata.Builder()
            .putString(MediaMetadata.METADATA_KEY_TITLE, title)
            .putString(MediaMetadata.METADATA_KEY_ARTIST, reciter)
        val dur = ListenCtl.duration()
        if (dur > 0) md.putLong(MediaMetadata.METADATA_KEY_DURATION, dur.toLong())
        s.setMetadata(md.build())
        s.setPlaybackState(PlaybackState.Builder()
            .setActions(PlaybackState.ACTION_PLAY or PlaybackState.ACTION_PAUSE or PlaybackState.ACTION_PLAY_PAUSE or
                PlaybackState.ACTION_SKIP_TO_NEXT or PlaybackState.ACTION_SKIP_TO_PREVIOUS or PlaybackState.ACTION_SEEK_TO)
            .setState(if (playing) PlaybackState.STATE_PLAYING else PlaybackState.STATE_PAUSED, ListenCtl.position().toLong(), 1f)
            .build())
        s.isActive = true
        val tap = PendingIntent.getActivity(c, 3, Intent(c, MainActivity::class.java).putExtra("tool", "listen").addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        fun action(res: Int, label: String, a: String, code: Int) =
            Notification.Action.Builder(Icon.createWithResource(c, res), label, act(c, a, code)).build()
        return Notification.Builder(c, CH)
            .setSmallIcon(R.drawable.ic_prayer)
            .setContentTitle(title)
            .setContentText(reciter)
            .setContentIntent(tap)
            .setOngoing(playing)
            .setOnlyAlertOnce(true)
            .setShowWhen(false)
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .addAction(action(android.R.drawable.ic_media_previous, if (ar) "السابق" else "Previous", "prev", 11))
            .addAction(if (playing) action(android.R.drawable.ic_media_pause, if (ar) "إيقاف مؤقت" else "Pause", "toggle", 12)
                       else action(android.R.drawable.ic_media_play, if (ar) "تشغيل" else "Play", "toggle", 12))
            .addAction(action(android.R.drawable.ic_media_next, if (ar) "التالي" else "Next", "next", 13))
            .setStyle(Notification.MediaStyle().setMediaSession(s.sessionToken).setShowActionsInCompactView(0, 1, 2))
            .build()
    }
}
