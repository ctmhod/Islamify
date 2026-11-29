package com.ctmhod.islamify

import android.app.Application
import androidx.appcompat.app.AppCompatDelegate

class App : Application() {
    override fun onCreate() {
        super.onCreate()
        ErrorLog.install(this)
        AppCompatDelegate.setDefaultNightMode(Store.nightMode(this))
        Updater.cleanup(this)
    }
}
