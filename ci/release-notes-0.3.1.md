## Islamify 0.3.1

- Fixed "Allow location": it now asks for precise and approximate location, checks that Location is turned on in the phone, and gets a fresh fix (network and GPS) with a 25 second timeout.
- Clear messages for permission denied, location off (with a button to open Location settings, and it retries when you come back) and timeout. Each one offers "Choose a city".
- The universal APK is now named Islamify-0.3.1-universal.apk so it is listed first. In-app update still finds it.
- Replaced the Friday reminder with a daily Quran reminder (default 8:00 PM, change the time in Settings).
- Reminder switches are now clearly on (dark green track, light thumb) or off (pale track, grey thumb).
- Arabic: "تنبيهات الصلاة" label.
- All choice pickers (language, theme, number format, text size, location, city, Quran reminder time) and the update, install and error log dialogs are now modern rounded bottom sheets in the app fonts and colours, with a clear selected state and a slide-up animation. Right-to-left works.
- Updater fixed: one download at a time, a finished download is reused, old and partial files are deleted, and after you allow unknown apps the installer opens once with no loop.
