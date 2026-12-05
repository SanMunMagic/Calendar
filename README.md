# NotesCal (Calendar prediction app for Samsung Calendar)

An Android app for a personal Samsung phone (tested on a Galaxy S25). It looks like a one-note
reminder app. Behind a fingerprint-locked Configuration screen it watches Samsung Calendar for new
events, decodes a playing card from the event text, and writes a "prediction" event earlier in the calendar.

## How it works

1. **Reminder screen (decoy).** The launcher screen is a single note (default `Call Girish`) and a ⚙ button.
   Nothing about monitoring is shown. The app is named "NotesCal" (bell icon).
2. **Configuration.** ⚙ opens Android's fingerprint prompt (the phone PIN/pattern works as a fallback). On success the
   Configuration screen opens with the controls (Start / Scan Now / Stop monitoring, Open Samsung Calendar, activity log)
   and the trick settings. **← Back** returns to the Reminder screen; monitoring keeps running. Configuration closes
   itself whenever it leaves the screen, so every visit needs the fingerprint again. It is blocked from
   screenshots and the Recents thumbnail.
3. **Monitoring.** After **Start Monitoring**, the app records every existing event as a baseline and ignores them.
   It then watches Android's Calendar Provider and checks each NEW one-time event.
4. **Decoding.** The code is read from the event **notes**, or from the **title** if the notes have no words.
   - Words are separated by spaces. Everything that is not a letter is ignored, so `?apple` reads as `apple`.
   - The first letter of word 1 gives the suit and the first letter of word 2 gives the rank. Case is ignored and
     everything after word 2 is ignored. Example: `aaaa bbb bbbseses mmmmasasa` gives A + B = 2 of Hearts.
   - If either letter is not a code, no prediction is made and the activity log says why. That event is not retried.
5. **Prediction.** The app creates an event in the **same calendar** as the source event:
   - **Date:** the source event's date, minus 2 calendar months (keeping the day of month, clamped to the month's last
     day), then minus 7 days. Examples: 14 Jun → 7 Apr; 31 May → 24 Mar; 30 Apr → 21 Feb (22 Feb in a leap year);
     5 Jan 2027 → 29 Oct 2026.
   - **Time:** 8:30–9:00 PM in the phone's time zone, even when the source is an all-day event.
   - **Notes:** `Today is your special day, and I think you will choose the {RANK} of {SUIT}.`
   - **Title:** empty by default (Samsung Calendar shows "(No title)").
   - The source event is never changed.
6. **No duplicates, no loops.** Every handled event ID is stored in a small local database. Predictions also carry a
   hidden marker (`CUSTOM_APP_PACKAGE`), so the app never reads its own events as input.

### Default codes (all editable in Configuration)

| Suit (word 1) | Letter |   | Rank (word 2) | Letter | Rank | Letter |
| ------------- | ------ | - | ------------- | ------ | ---- | ------ |
| Hearts        | A      |   | Ace           | C      | 8    | A      |
| Diamonds      | B      |   | 2             | B      | 9    | X      |
| Spades        | C      |   | 3             | M      | 10   | Y      |
| Clubs         | D      |   | 4             | U      | Jack | F      |
|               |        |   | 5             | N      | Queen| G      |
|               |        |   | 6             | D      | King | H      |
|               |        |   | 7             | R      |      |        |

Suit letters and rank letters may overlap (they come from different words). Duplicate letters within the suits, or
within the ranks, are rejected when saving.

### Configuration settings

Months back (2), days back (7), the 4 suit letters, the 13 rank letters, prediction start/end time (20:30–21:00),
prediction title (empty) and the message (`{RANK}` and `{SUIT}` are filled in). Settings are saved on the phone
and apply to the next event without restarting monitoring. **Reset Settings to Defaults** restores the values above.

## Code layout

| File | Responsibility |
| ---- | -------------- |
| `ReminderActivity.kt` | Decoy launcher screen and the ⚙ button |
| `AuthGate.kt` | Fingerprint / PIN prompt (replaceable only by the on-phone UI tests) |
| `ConfigurationActivity.kt` | Monitoring controls, activity log, trick settings |
| `CalendarMonitorService.kt` | Foreground service and Calendar Provider observer |
| `EventProcessor.kt` | Which events to handle; duplicate and self-processing safeguards |
| `CardDecoder.kt` | Text → card (independent of dates and the calendar) |
| `PredictionDate.kt` | Date formula and 8:30 PM time window (independent of decoding) |
| `TrickSettings.kt`, `TrickSettingsStore.kt` | Settings, validation, local storage |
| `CalendarEventRepository.kt` | Calendar Provider reads and the prediction insert |
| `ProcessedEventStore.kt` | SQLite list of handled event IDs |
| `ReminderNotification.kt`, `NoteStore.kt` | The reminder note and the matching notification |

## Build requirements

- Android Studio with Android SDK Platform 36 installed.
- JDK 25 (the JetBrains Runtime bundled with Android Studio works: set `JAVA_HOME` to `C:\Program Files\Android\Android Studio\jbr`). The app bytecode still targets Java 17.
- Gradle 9.9.3 (the included bootstrap script downloads it once and generates the standard Gradle Wrapper files).
- Android Gradle Plugin 9.5.3, which compiles Kotlin itself (built-in Kotlin; no separate Kotlin plugin).

### Build in Android Studio

1. On Windows, run the one-time wrapper bootstrap in PowerShell from the project folder: `Set-ExecutionPolicy -Scope Process Bypass` followed by `.\bootstrap-gradle.ps1`. This downloads Gradle 9.9.3 and generates the standard wrapper JAR/scripts. (On macOS/Linux, run `./bootstrap-gradle.sh`.)
2. Extract/open the `CalendarMonitorPOC` folder in Android Studio.
3. Allow Gradle sync to complete. If asked, install Android SDK Platform 36 and Build Tools.
4. Connect the Samsung phone using USB debugging or Wireless debugging.
5. Select the phone as the run target and click **Run**.
6. Alternatively, build the APK from **Build → Build Bundle(s) / APK(s) → Build APK(s)**.

The expected debug APK path is:

`app/build/outputs/apk/debug/app-debug.apk`

### Build from Cursor terminal (Windows)

From the project folder, run this once in PowerShell. It downloads Gradle 9.9.3 and generates the standard Gradle Wrapper files (including `gradlew.bat` and `gradle-wrapper.jar`) in this project:

```powershell
Set-ExecutionPolicy -Scope Process Bypass
.\bootstrap-gradle.ps1
```

Then run:

```powershell
.\gradlew.bat test
.\gradlew.bat assembleDebug
.\gradlew.bat installDebug   # phone connected
```

The wrapper downloads/uses Gradle 9.9.3. Set `JAVA_HOME` to a JDK 25 (e.g. Android Studio's bundled `jbr`) before running it, and select the same JDK in Android Studio's Gradle JDK setting. On macOS/Linux, run `chmod +x bootstrap-gradle.sh && ./bootstrap-gradle.sh` once, then `./gradlew test assembleDebug`.

## Tests

- `.\gradlew.bat test` runs the PC tests: the date formula (leap years, 29th/30th/31st, year changes), all suits and
  ranks, punctuation and case rules, invalid codes, settings validation, duplicate prevention, self-processing and retries.
- `.\gradlew.bat connectedAndroidTest` runs the two screen tests on the connected phone: going back to the Reminder
  screen keeps monitoring running, and reopening Configuration does not restart it. These tests replace the fingerprint
  prompt with an always-approve stand-in (an automated test cannot touch the sensor). The installed app always uses the
  real prompt. **Note:** this task uninstalls the app when it finishes, which clears its settings and baseline; run
  `.\gradlew.bat installDebug` afterwards.

## Using it on the phone

1. Open **NotesCal**, tap ⚙ and unlock with your fingerprint.
2. Tap **1. Start Monitoring** and allow Calendar (and notification) access. Wait for **Baseline ready** in the log.
3. Tap **← Back**. Monitoring continues; the notification reads "Reminder · Call Girish".
4. In Samsung Calendar, create a new one-time event with the code in its notes (or title). The prediction appears on
   the calculated date at 8:30 PM. The Configuration log shows the decoded card and the date.
5. Use **Scan Now** if a change was missed, and **Stop Monitoring** when finished.

## Things to know

- **Any new event is decoded while monitoring is on**, including invites that sync in from other accounts. About 1 in 13
  random two-word texts happens to decode, so keep monitoring off when you are not performing.
- The foreground notification must stay visible (Android requirement). It is worded as a pinned reminder and uses a
  low-importance channel, so Samsung shows it under *Silent notifications* without a status-bar icon.
- Battery: for long sessions set the app's battery usage to **Unrestricted** (Settings → Apps → NotesCal → Battery).
  If Android kills the service, monitoring pauses until it is started again.
- Recurring events and changed occurrences of recurring events are ignored.
- The app has no Internet permission. Calendar data and settings stay on the phone.

## Permissions

`READ_CALENDAR`, `WRITE_CALENDAR` (read new events, write predictions), `FOREGROUND_SERVICE`,
`FOREGROUND_SERVICE_SPECIAL_USE`, `POST_NOTIFICATIONS` (the visible monitoring notification), `USE_BIOMETRIC`
(fingerprint lock on Configuration). Requires Android 11 or later.

## Android references

- Calendar Provider overview: https://developer.android.com/identity/providers/calendar-provider
- CalendarContract API: https://developer.android.com/reference/android/provider/CalendarContract
- ContentResolver `registerContentObserver`: https://developer.android.com/reference/android/content/ContentResolver#registerContentObserver(android.net.Uri,boolean,android.database.ContentObserver)
- ContentObserver API: https://developer.android.com/reference/android/database/ContentObserver
- BiometricPrompt: https://developer.android.com/reference/android/hardware/biometrics/BiometricPrompt
- Foreground service types: https://developer.android.com/develop/background-work/services/fgs/service-types
