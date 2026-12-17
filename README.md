<p align="center"><img src="docs/icon.png" width="128" alt="Islamify icon"></p>

<h1 align="center">Islamify</h1>

<p align="center"><a href="https://github.com/ctmhod/Islamify/releases/latest">Latest release</a></p>

A calm Android app for the daily adhkar, with prayer times computed on your phone. Arabic and English.

## Screenshots

| Welcome | Home | Adhkar | Morning adhkar |
| --- | --- | --- | --- |
| <img src="docs/screenshots/01-welcome.png" width="240" alt="Islamify welcome screen with the Arabic and English choice"> | <img src="docs/screenshots/02-home.png" width="240" alt="Home screen with today's prayer times and the adhkar card"> | <img src="docs/screenshots/03-adhkar.png" width="240" alt="The adhkar lists: wakeup, morning, evening and sleep"> | <img src="docs/screenshots/04-morning-adhkar.png" width="240" alt="A dhikr on a full-page card with its counter"> |
| **Quran** | **Quran reader** | **Tools** | **Settings** |
| <img src="docs/screenshots/05-quran.png" width="240" alt="The surah list"> | <img src="docs/screenshots/06-quran-reader.png" width="240" alt="A mushaf page of Al-Faatiha"> | <img src="docs/screenshots/07-tools.png" width="240" alt="The tools grid"> | <img src="docs/screenshots/08-settings.png" width="240" alt="Settings: language, theme, prayer times, and the About rows"> |

## Features

- Morning and evening adhkar lists with a counter for each dhikr
- Progress is saved for the day and resets daily
- Auto, Light and Dark themes, adjustable Arabic text size
- Update check inside the app: downloads and installs the latest release
- About section in Settings: Check updates, Source code, Report issue, Contact developer (the error log appears only when Developer options are on)
- Arabic and English interface, chosen in onboarding and Settings
- Prayer times computed on the device (no account, no server), with reminders for morning and evening adhkar, a daily Quran reminder and prayer time
- City picker: nearest cities first (found from your internet connection, no permission needed), all Egyptian governorates included, and search for any city in the world (online, no account); "My location" works offline
- One setting (10 or 100) for the count of "La ilaha illa Allah wahdahu..." in the morning and evening lists
- Optional audio: import a zip of recitation clips in Settings (kept on the phone, not shipped with the app); cards with a clip get a play button
- Tashkeel (diacritics) can be shown or hidden in Settings


Requires Android 10 or later.

**[Download the APK](https://github.com/ctmhod/Islamify/releases/latest/download/Islamify.apk)**: one file, always named `Islamify.apk`, works on every device.

 Developer: Telegram @ctmhod.

## License

Islamify is free software licensed under the [MIT License](LICENSE).

## Licenses and credits

- Quran text (app/src/main/assets/quran.txt): Uthmani text from the Tanzil Project (https://tanzil.net), (C) 2007-2021 Tanzil Project, licensed under Creative Commons Attribution 3.0 (https://creativecommons.org/licenses/by/3.0/). The same notice is kept inside the data file itself, as Tanzil requires.
- Surah metadata (app/src/main/assets/surahs.json): derived from the Tanzil Project's quran-data.xml (https://tanzil.net/res/text/metadata/), (C) 2007-2021 Tanzil Project, CC BY 3.0.
- Amiri Quran font (app/src/main/assets/fonts/AmiriQuran-Regular.ttf): Amiri font by Khaled Hosny and the Amiri project (https://github.com/aliftype/amiri), licensed under the SIL Open Font License 1.1.
- Adhkar source: Hisn al-Muslim (Fortress of the Muslim). Text comes from the open dataset rn0x/Adhkar-json (https://github.com/rn0x/Adhkar-json).
- Adhan recordings (app/src/main/res/raw/adhan_full_1-18.m4a): recited by the muezzins محمد قصاص، عمر هشام، ناصر القطامي، محمد جازي، عبدالله الزيلعي، مشاري العفاسي، سيد النقشبندي، محمد صديق، نصر الدين، عبد الباسط عبد الصمد، محمد رفعت، إسلام صبحي، علي ملا، رعد الكردي، منصور الزهراني، سعد الغامدي. Recordings supplied by the app author; rights remain with their respective reciters.
- Reminder voice clips (app/src/main/res/raw/voice_*.ogg): generated with text-to-speech (Charon voice).
