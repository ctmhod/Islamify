## What's new

**Full-screen adhan screen.** At prayer time a calm full-screen adhan page appears over other apps (prayer name, time, dismiss button), so the adhan is impossible to miss. It needs the "display over other apps" grant, which onboarding now asks for alongside the other permissions, and there is an "Adhan screen" switch in the prayer alerts sheet.

**Adhan is always the full adhan.** The short-excerpt option is gone: the adhan sound now always plays the complete adhan by your chosen muezzin, and the muezzin preview plays the full recording. The app is about 7 MB lighter.

**New voice reminders.** All spoken reminders (prayer time, approaching prayer, iqama, morning and evening adhkar, daily wird) are re-recorded in one clear voice at one comfortable volume. The iqama reminder now says "قد قامت الصلاة" with the prayer name.

**Adhkar page trimmed.** The wake-up, sleep and after-prayer cards are gone; the page now has Morning and Evening adhkar only.

## What's fixed

**Notifications now arrive.** This was the big one: prayer alerts, approaching-prayer and iqama reminders could be delayed by up to an hour or never arrive. Root causes fixed:

- Reminders now use exact alarms (with the "Alarms & reminders" grant on Android 12+), so they fire at the prayer time, not whenever a batching window opens.
- Alarms are now rescheduled when the clock or timezone changes and after app updates; before, they simply stopped.
- Turning a reminder on in settings now asks for the notification permission (Android 13+) and exact-alarm access if they are missing; previously only onboarding asked, so nothing arrived if they were skipped there.
- Prayer mode (auto-silence) alarms were silently dropped by Android because the intent never reached the receiver; prayer mode now also re-arms after reboot and time changes.

**Whole-app review:** lint is now clean (6 errors fixed, including a receiver that was declared but missing entirely, and two invalid constants that could crash the Quran reader and adhkar pages on some devices).

Note: this release is signed with the same key as always; if an install ever reports an invalid package, uninstall the old copy first and reinstall.
