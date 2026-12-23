# Happy Pills 💊

[![Read in Russian](https://img.shields.io/badge/README-Русский-7665A8)](README.ru.md)

**An Android app for keeping a complicated medication schedule straight.**

## Screenshots

| Schedule | All entries | Medicine cabinet | Dark theme |
| :---: | :---: | :---: | :---: |
| <a href="docs/screenshots/schedule.png"><img src="docs/screenshots/schedule.png" width="155" alt="Schedule"></a> | <a href="docs/screenshots/all-entries.png"><img src="docs/screenshots/all-entries.png" width="155" alt="All entries"></a> | <a href="docs/screenshots/cabinet.png"><img src="docs/screenshots/cabinet.png" width="155" alt="Medicine cabinet"></a> | <a href="docs/screenshots/dark.png"><img src="docs/screenshots/dark.png" width="155" alt="Dark theme"></a> |

*Demo data. Select an image to enlarge it.*

## Why I made it

I got sick and came home with prescriptions for seven boxes of different pills. I couldn't take them all together. Some were due an hour or thirty minutes before a meal, some just before eating, some afterwards, and for others I had to wait two hours after taking the rest. Keeping track was getting out of hand.

I asked AI to turn the instructions into a timetable I could check. Then I asked it to help me build an app around that timetable. That's how Happy Pills came about: I wanted to see what's next, mark what I'd already taken, and know when to get another pack before I ran out.

Then I decided to sort out my medicine cabinet. Why keep a list of medicines in one place and dig through boxes to check what's left and when it expires? So I added a cabinet to Happy Pills. Now I can check what I already have before buying anything for a new course.

## What it does

- Groups the daily medication schedule by time of day, sends reminders, and lets you mark or undo a dose.
- Tracks stock and expiry for each pack, works out whether there is enough for the course, and reminds you to restock. For liquids, enter the total already used in mL or calibrated spoon measures.
- Adds packs by barcode, package photo or manual entry. Check suggested details before saving.

Happy Pills tracks the instructions you enter. It doesn't check drug interactions, recommend doses, or decide which medicines can be taken together. For questions about treatment, talk to your doctor. Neither AI advice nor Happy Pills is a substitute for medical care.

### From prescription to shopping list

Add your doctor's instructions as a PDF, photo or pasted text. Happy Pills matches medicine names against what's already in your schedule and cabinet. Add new items manually; importing a document doesn't change doses, dates or reminders.

If your schedule, course end date and remaining stock are known, the report shows what is already in your medicine cabinet, what will last the full course, what to double-check and how much to buy: for example, 6 tablets, 2 ampoules or 300 mL of suspension. You can copy the list. Happy Pills does the maths. The pharmacy trip is still yours, preferably on foot if it's nearby.

### Import and export the cabinet

Scroll to the bottom of **Cabinet** and choose **Export** or **Import**. Choose **JSON** for medicine and pack data only, or **ZIP** for the same data in `cabinet.json` plus saved pack photos in `photos/`. These files contain **only the medicine cabinet**, not your schedule, dose history, reminders, or doctor's documents. Nothing is sent automatically.

The JSON format is `happy-pills-cabinet`, version `1`. Its `medicines` list contains each medicine's name and separate `packages` entries. Each entry can hold the unit (`pcs`, `ml`, `g`, `doses`, or `drops`), full pack size, remaining amount and expiry (`YYYY-MM` or `YYYY-MM-DD`), plus optional label details and barcode. Unknown quantities or dates can be `null`. In a ZIP, each optional `photo` field points to an image in `photos/`.

In the Russian interface, enter an expiry as `MM.YYYY` or `DD.MM.YYYY`; the exported file uses ISO order. For example, `05.2028` becomes `2028-05`.

You can use an export as a template for an AI chat to turn photos into a draft. Review the labels, quantities, and dates before importing. Happy Pills leaves possible duplicates unchecked and adds only the packs you select. It doesn't overwrite existing records. Treat these files as private and share them only if you choose.

### App updates

Settings shows the installed version and a **Check for updates** button. Happy Pills checks the public GitHub release when opened or resumed after about an hour, without keeping a background timer running. If a newer stable release has an uploaded APK, a yellow notice offers to open the release page. An interrupted or unavailable check is retried on a later return. Older releases are never offered as updates. The app does not download or install APKs itself, and no cabinet, schedule or health data is included in the release request. Android asks you to confirm installation.

## Reference data, OCR and privacy

- **Medicine reference:** the bundled [Chestny ZNAK / MDLP public GTIN catalog](https://xn--80aaani3am7aog.xn--80ajghhoc2aj1c8b.xn--p1ai/bi/opendata/7731376812-MDLPGtins) matches product barcodes locally. It can download an updated public snapshot; it doesn't send barcode queries or medicine records. The app also links to the [Russian Ministry of Health's State Register of Medicines (GRLS)](https://grls.minzdrav.gov.ru/grls.aspx) for manual checks.
- **On-device OCR:** a compact hybrid uses PaddleOCR PP-OCRv6 Tiny for text detection and Latin script, and PP-OCRv5 East-Slavic for Cyrillic. Tesseract remains a Russian/English fallback. Recognized names, printed strength and package quantities are suggestions to verify before saving; conflicting or unreadable values remain unfilled. No photo is sent to a cloud AI service.
- **Privacy:** I wanted medication records, schedules and pack photos to stay on the phone. There's no account, cloud sync or analytics. Android app backup is disabled, exports are initiated by the user, and the schedule has an option to hide medicine names. A fresh install starts empty.

## What about supplements?

The reference catalog is for medicines. I don't have access to a supplement database I can integrate, so for now you'll need to enter supplements manually. Know of a public source with barcode data I can use? [Drop me a link in Issues](https://github.com/sirdimitry/happy-pills/issues).

Happy Pills is free. If it helps you check your medicine cabinet, spot expired pills and clear them out, a GitHub star would make my day. Not on the prescription, of course.

**[Download the Android APK](https://github.com/sirdimitry/happy-pills/releases/latest)**

## Build on Windows

Install JDK 17 or newer, Python 3, PowerShell 7, and Android SDK Platform 36 with Build Tools 36.1.0. Set `JAVA_HOME` and `ANDROID_SDK_ROOT`, then run:

```powershell
pwsh -File ./build.ps1
```

The build produces `build/HappyPills-unsigned.apk`. Sign it before installing. The public build starts with an empty schedule and inventory; it is not an update for the original personal installation. The app supports English and Russian. On the phone, allow notifications and exact alarms for reminders. Samsung Now Bar availability depends on the device and system settings.

The build downloads [Tesseract4Android](https://github.com/adaptech-cz/Tesseract4Android), [OCR language data](https://github.com/tesseract-ocr/tessdata_fast), PaddleOCR models, ONNX Runtime, ZXing and the pinned MDLP snapshot separately and verifies their checksums. Keep signing keys, passwords and personal data out of Git.
