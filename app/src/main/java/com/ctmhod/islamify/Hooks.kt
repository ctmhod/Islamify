package com.ctmhod.islamify

import android.content.Context

/** Reminder wiring only the full app has. The Lite build ships its own no-op Hooks,
 *  which is how shared screens stay identical while Lite does no background work. */
object Hooks {
    /** Create reminder channels and reschedule alarms; called from MainActivity.onResume. */
    fun onResume(a: MainActivity) {
        try { Reminders.channel(a) } catch (e: Throwable) {}
        if (Store.onboarded(a)) Thread { try { Reminders.scheduleAll(a) } catch (e: Throwable) {} }.start()
        Thread { try { PrayerModeCtl.reschedule(a) } catch (e: Throwable) {} }.start()
        Thread { try { Widgets.refresh(a); Widgets.schedule(a) } catch (e: Throwable) {} }.start()
    }

    /** Reschedule after something that can move prayer times (city change, onboarding done). */
    fun scheduled(c: Context) { Thread { try { Reminders.scheduleAll(c) } catch (e: Throwable) {} }.start(); Thread { try { Widgets.refresh(c); Widgets.schedule(c) } catch (e: Throwable) {} }.start() }
}
