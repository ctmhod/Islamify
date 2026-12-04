package com.ctmhod.islamify

import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder

/** Foreground service behind the Quran player notification: keeps the process alive while a
 *  surah plays with the screen off, and carries the prev / play-pause / next button taps. */
class ListenService : Service() {
    companion object { @Volatile var running = false }

    override fun onBind(i: Intent?): IBinder? = null

    override fun onCreate() { super.onCreate(); running = true }

    override fun onDestroy() { running = false; super.onDestroy() }

    override fun onStartCommand(i: Intent?, flags: Int, startId: Int): Int {
        val c = applicationContext
        ListenCtl.attach(c)
        when (i?.action) {
            "prev" -> ListenCtl.skip(c, -1)
            "next" -> ListenCtl.skip(c, 1)
            "toggle" -> ListenCtl.togglePause()
        }
        val n = ListenNotif.build(c)
        if (Build.VERSION.SDK_INT >= 29) startForeground(ListenNotif.NID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK)
        else startForeground(ListenNotif.NID, n)
        if (ListenCtl.cur == null) stopSelf()
        return START_NOT_STICKY
    }
}
