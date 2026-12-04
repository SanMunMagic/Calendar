# Calendar Monitor POC (Android / Samsung Calendar)

A deliberately small Android proof of concept for a personal Samsung phone.

## What it does

1. You open **Calendar Monitor POC** and tap **Start Monitoring**.
2. The app asks for Android calendar read/write permission (and notification permission on Android 13+).
3. It records a baseline of events that already exist. Existing events are ignored.
4. It registers a `ContentObserver` on Android's shared Calendar Provider event table.
5. When a new, one-time event is saved in Samsung Calendar (or another calendar app using the same Android provider), the POC reads its **title** and date/time.
6. It inserts a new event into the **same calendar** exactly one calendar day later.
7. The new title is prefixed with `POC NEXT DAY: ` so it is easy to identify. The original description is copied into the generated event's description.

Example: a new event titled `Test message` on 10 December at 10:30–11:15 should create `POC NEXT DAY: Test message` on 11 December at 10:30–11:15.

For all-day events, the date moves forward by one UTC calendar day. For timed events, the local wall-clock time is preserved in the event's timezone, including across daylight-saving transitions.

## What this POC does not do

- It does not decode the mentalism/card code yet.
- It does not read text while you are typing. It reads the saved event after Calendar Provider reports a change.
- It does not inspect or automate Samsung Calendar's screen.
- It does not process recurring events.
- It does not copy attendees, reminders, conferencing links, attachments, or recurrence rules.
- It is not guaranteed to run forever if Android or Samsung kills the process. The foreground service and persistent notification improve reliability, but this must be tested on the actual phone.

## Project structure

```text
CalendarMonitorPOC/
├── app/
│   ├── build.gradle.kts
│   └── src/
│       ├── main/
│       │   ├── AndroidManifest.xml
│       │   ├── java/com/vistahive/calendarpoc/
│       │   │   ├── MainActivity.kt
│       │   │   ├── CalendarMonitorService.kt
│       │   │   ├── CalendarEventRepository.kt
│       │   │   ├── ProcessedEventStore.kt
│       │   │   ├── AppStateStore.kt
│       │   │   └── DateShift.kt
│       │   └── res/
│       │       ├── drawable/ic_stat_calendar.xml
│       │       └── values/styles.xml
│       └── test/java/com/vistahive/calendarpoc/DateShiftTest.kt
├── gradle/wrapper/gradle-wrapper.properties
├── bootstrap-gradle.ps1
├── bootstrap-gradle.sh
├── build.gradle.kts
├── settings.gradle.kts
├── gradle.properties
└── README.md
```

## Build requirements

- Android Studio with Android SDK Platform 36 installed.
- JDK 17.
- Gradle 8.13 (the included bootstrap script downloads it once and generates the standard Gradle Wrapper files).
- Android Gradle Plugin 8.13.2 and Kotlin Android plugin 2.2.20 are configured in the project.

### Build in Android Studio

1. On Windows, run the one-time wrapper bootstrap in PowerShell from the project folder: `Set-ExecutionPolicy -Scope Process Bypass` followed by `.\bootstrap-gradle.ps1`. This downloads Gradle 8.13 and generates the standard wrapper JAR/scripts. (On macOS/Linux, run `./bootstrap-gradle.sh`.)
2. Extract/open the `CalendarMonitorPOC` folder in Android Studio.
3. Allow Gradle sync to complete. If asked, install Android SDK Platform 36 and Build Tools.
4. Connect the Samsung phone using USB debugging or Wireless debugging.
5. Select the phone as the run target and click **Run**.
6. Alternatively, build the APK from **Build → Build Bundle(s) / APK(s) → Build APK(s)**.

The expected debug APK path is:

`app/build/outputs/apk/debug/app-debug.apk`

### Build from Cursor terminal (Windows)

From the project folder, run this once in PowerShell. It downloads Gradle 8.13 and generates the standard Gradle Wrapper files (including `gradlew.bat` and `gradle-wrapper.jar`) in this project:

```powershell
Set-ExecutionPolicy -Scope Process Bypass
.\bootstrap-gradle.ps1
```

Then run:

```powershell
.\gradlew.bat test
.\gradlew.bat assembleDebug
```

The wrapper downloads/uses Gradle 8.13. JDK 17 must be selected in Android Studio's Gradle JDK setting. On macOS/Linux, run `chmod +x bootstrap-gradle.sh && ./bootstrap-gradle.sh` once, then `./gradlew test assembleDebug`.

## Test on the Samsung phone

1. Install and launch the app.
2. Tap **Start Monitoring**.
3. Grant **Calendar** read and write access. Grant notifications too, so the ongoing foreground-service notification is visible.
4. Wait until the activity log says `Baseline ready`.
5. Open Samsung Calendar. Create a NEW, one-time test event in a calendar that allows editing. For example:
   - Date: 10 December 2026
   - Title: `POC TEST - Hello`
   - Time: 10:30 AM to 11:15 AM
6. Save the event and return to Calendar Monitor POC. The companion app should log a successful copy.
7. Open Samsung Calendar on 11 December 2026. Look for `POC NEXT DAY: POC TEST - Hello`.
8. Repeat with an all-day event and a different calendar (for example, the Samsung account calendar versus a Google calendar) to understand which calendar sources are writable.
9. Use **Scan Now** if the provider change notification was missed.
10. Tap **Stop Monitoring** when finished.

**Important:** After granting permissions and starting monitoring, wait for `Baseline ready` before creating the test event. This prevents old calendar entries from being treated as new entries.

## Samsung-specific test notes

- The app reads the Android Calendar Provider (`CalendarContract.Events.CONTENT_URI`). It does not depend on the Samsung Calendar package name.
- The source event and generated event use the same `CALENDAR_ID`. If that calendar is read-only or its sync provider refuses inserts, the activity log will show the insertion error. Try a calendar that you can edit in Samsung Calendar.
- If the source is a Google-synced calendar, check whether Google's **Share Calendar data with other apps** setting allows third-party apps to access those events. That setting can affect Calendar Provider visibility: https://support.google.com/calendar/answer/16089827
- Samsung Calendar versions, account types, and One UI/Android versions can behave differently. Successful build does not prove that a particular Samsung calendar source notifies the observer or accepts inserted events. The S25 device test is the acceptance test for this POC.
- Battery controls differ by One UI version. For a longer test, set this POC app's battery usage to **Unrestricted** (Settings → Apps → Calendar Monitor POC → Battery, if that option exists). This is a test aid, not a guarantee that Android will never stop the service.
- The app shows a persistent foreground-service notification while monitoring. Android requires foreground services to be user-visible; this is not designed to be hidden from the phone owner.

## Permissions and privacy

The app requests:

- `READ_CALENDAR`: inspect event titles and dates.
- `WRITE_CALENDAR`: insert the next-day event.
- `FOREGROUND_SERVICE` and `FOREGROUND_SERVICE_SPECIAL_USE`: maintain the user-started monitor with a visible notification on newer Android versions.
- `POST_NOTIFICATIONS`: show the notification on Android 13+.

There is no Internet permission, backend, analytics, or remote upload. Calendar event data stays on the device. The app can read calendar information from every calendar exposed by the Android Calendar Provider while permission is granted, so keep it installed only on the personal test phone and revoke Calendar permission or uninstall it when finished.

## Known technical limits / next iteration

- A `ContentObserver` is a change signal, not a guaranteed event-by-event delivery queue. The POC debounces changes and queries the provider after the save.
- The monitor uses a foreground service with Android's `specialUse` type because continuous Calendar Provider observation does not fit the standard media/location/data-transfer service categories. The subtype is declared in the manifest. This is intended for direct personal testing/sideloading; a future Google Play release would need a separate policy review and may not qualify for this foreground-service use.
- The POC scans the provider's current events and filters by IDs recorded in a small local SQLite tracking database. It ignores existing events at first start and skips its own generated events, deleted rows, and recurring events.
- If the operating system terminates the service, monitoring pauses until the app/service is started again. Test behaviour after screen-off, battery saver, and a few hours of idle time on the S25.

## Cursor instructions

The repository is intentionally dependency-light and uses a native Kotlin `Activity`, `Service`, `ContentObserver`, `CalendarContract`, and SQLite. Do not replace the Calendar Provider integration with accessibility scraping or UI automation.

Before changing code, build and install this exact baseline. Verify these acceptance criteria on a physical Samsung phone:

1. Existing events are not duplicated on first start.
2. One new single event produces exactly one next-day event.
3. The generated event appears in Samsung Calendar and is saved in the same calendar as the source event.
4. The generated event is not copied again (no infinite chain).
5. **Scan Now** retries a failed insert without creating duplicates.
6. Stop Monitoring removes the foreground notification and stops observing.
7. Run `gradle test` and `gradle assembleDebug` successfully.

Do not add the secret code parser, language support, prediction text, or mentalism UI until this basic provider-monitoring POC has passed on the Samsung S25.

## Android references

- Calendar Provider overview: https://developer.android.com/identity/providers/calendar-provider
- CalendarContract API: https://developer.android.com/reference/android/provider/CalendarContract
- ContentResolver `registerContentObserver`: https://developer.android.com/reference/android/content/ContentResolver#registerContentObserver(android.net.Uri,boolean,android.database.ContentObserver)
- ContentObserver API: https://developer.android.com/reference/android/database/ContentObserver
- Foreground service types: https://developer.android.com/develop/background-work/services/fgs/service-types
#   C a l e n d a r  
 