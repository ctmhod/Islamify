## What's new

**"Display over other apps" is now optional.** Islamify no longer asks for it at first launch or anywhere on its own. The adhan screen switch is off by default. If you turn it on, a short note explains why Android asks, and if Android blocks the permission (restricted settings on apps installed outside the Play Store), a sheet shows the 3 steps and a button to the App info page. The adhan itself never needs it.

**Adhan notification is now a real alert.** Prayer notifications are high priority with a full-screen intent: a banner appears at the top when the phone is in use, and the screen wakes with the notification on the lock screen when the phone is locked. They no longer depend on the overlay permission. (Prayer alert channels were re-created for this, so Android's per-channel sound settings for prayer alerts start fresh.)

**Updates inside the app are safer.**
- The app now installs updates through Android's package installer. If an install fails, the app shows Android's exact reason instead of a vague error.
- "Open download page" is offered after any failed step (checking, downloading or installing), so there is always a way to get the APK from the release page.
- A download that is shorter than the server's file is rejected, so a cut-off file is never offered for install. (A cut-off download is what caused "App not installed as package appears to be invalid" on 0.3.37 for one tester.)

## What's fixed

**Location switch off.** The Qibla compass and the prayer times used to keep working from an old position when Location was switched off in the phone's quick settings. Now, when the phone's Location is off, both show "Location is off" with a "Turn on location" button that opens the Location settings. The page checks again when you come back. No direction or prayer times are shown from a stale position. A city you picked by hand still shows its times.
