## Islamify v0.1.1

### What's new
- Update inside the app: Settings > Check for updates now downloads the latest release with a progress bar and hands it to Android to install.
- Every dhikr card now has a counter button at the bottom as well as the top, so long adhkar never hide the counter. After you finish one, the list scrolls the next one to the top.
- New icon background: the crescent and mosque on pure black, centered with no tile edge.
- README screenshots of every page.

### Tested (emulator, Android 12, debug build)
- Install, launch, no crash. Home, morning (23) and evening (21) lists, counting, progress saved across app restart, rotation, Settings, Dark theme, text size, error log.
- Update flow on an older build: update-available dialog, download with progress bar, then Android's "allow installs" prompt.
- Launcher icon in the app drawer.

### Not tested
- The final install tap of an update (QA builds use a different signature than release builds), physical devices, other Arabic fonts.

Android 10 or later. English interface, Arabic adhkar text.
