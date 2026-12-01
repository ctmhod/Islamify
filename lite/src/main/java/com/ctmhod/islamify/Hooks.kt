package com.ctmhod.islamify

import android.content.Context

/** Lite is display-only: no channels, no alarms, no background work. The full app's
 *  Hooks does the reminder wiring these call sites expect. */
object Hooks {
    fun onResume(a: MainActivity) {}
    fun scheduled(c: Context) {}
}
