package com.ctmhod.islamify

import android.app.Application
import androidx.appcompat.app.AppCompatDelegate

class App : Application() {
    override fun onCreate() {
        super.onCreate()
        CityPicker.prefetch()
        ErrorLog.install(this)
        AppCompatDelegate.setDefaultNightMode(Store.nightMode(this))
        Updater.cleanup(this)
        // The audio pack feature was removed: free the space any imported clips used.
        try { java.io.File(filesDir, "audio").deleteRecursively() } catch (e: Throwable) {}
    }
}
