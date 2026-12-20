# Happy Pills 💊

[![Read in Russian](https://img.shields.io/badge/README-Русский-7665A8)](README.ru.md)

**An Android app for keeping a complicated medication schedule straight.**

## Why I made it

I got sick and came home with prescriptions for seven boxes of different pills. I couldn't take them all together. Some were due an hour or thirty minutes before a meal, some just before eating, some afterwards, and for others I had to wait two hours after taking the rest. Keeping track was getting out of hand.

I asked AI to turn the instructions into a timetable I could check. Then I asked it to help me build an app around that timetable. That's how Happy Pills came about: I wanted to see what's next, mark what I'd already taken, and know when to get another pack before I ran out.

## What it does

- Shows a daily schedule grouped by time of day. Swipe between days and mark each dose as taken.
- Sends reminders and lets you enter the last day of a course manually.
- Tracks how many tablets or capsules are left and reminds you to restock before the supply runs out.
- Reads the pack count from a photo on your device. Check the detected number before saving, or enter it by hand. You can also record the expiry date.
- Keeps records on the phone and lets you hide medicine names on the schedule.

Happy Pills tracks the instructions you enter. It doesn't check drug interactions, recommend doses, or decide which medicines can be taken together.

## Build on Windows

Install JDK 17 or newer, Python 3, PowerShell 7, and Android SDK Platform 36 with Build Tools 36.1.0. Set `JAVA_HOME` and `ANDROID_SDK_ROOT`, then run:

```powershell
pwsh -File ./build.ps1
```

The build produces `build/HappyPills-unsigned.apk`. Sign it before installing. The public build starts with an empty schedule and inventory; it is not an update for the original personal installation. The app interface is in Russian. On the phone, allow notifications and exact alarms for reminders. Samsung Now Bar availability depends on the device and system settings.

The build downloads [Tesseract4Android](https://github.com/adaptech-cz/Tesseract4Android) and [OCR language data](https://github.com/tesseract-ocr/tessdata_fast) separately and verifies their checksums. Keep signing keys, passwords and personal data out of Git.
