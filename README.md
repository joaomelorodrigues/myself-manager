# Myself

Personal Android app that reads health data from Health Connect (where Samsung Health syncs) and uploads one JSON file per Europe/Lisbon calendar day to a Synology NAS.

It is meant for one phone, installed by sideloading. It is not published to the Play Store.

## What it uploads

Each file is named `health_YYYY-MM-DD.json` and is written to the destination folder (default `/MyHealth/Samsung Health`). Timestamps are ISO-8601 with the Europe/Lisbon offset. Every record includes its unit and the source app package (`origin.sourcePackage`), which for Samsung Health is usually `com.sec.android.app.shealth`.

| Health Connect type | JSON group |
| --- | --- |
| Steps | `records.steps` |
| Distance | `records.distance` |
| Active calories burned | `records.activeCalories` |
| Total calories burned | `records.totalCalories` |
| Exercise sessions (type, duration, title, notes, segments, laps; GPS route is not exported) | `records.exerciseSessions` |
| Heart rate samples | `records.heartRate` |
| Resting heart rate | `records.restingHeartRate` |
| Heart rate variability (RMSSD) | `records.heartRateVariabilityRmssd` |
| Sleep sessions and stages | `records.sleepSessions` |
| Weight | `records.weight` |
| Body fat | `records.bodyFat` |
| Lean body mass | `records.leanBodyMass` |
| Height | `records.height` |
| Oxygen saturation | `records.oxygenSaturation` |
| Blood pressure | `records.bloodPressure` |
| Respiratory rate | `records.respiratoryRate` |
| Nutrition | `records.nutrition` |
| Hydration | `records.hydration` |

`summary` has total steps, distance, active and total calories, sleep duration and stage minutes (clipped to that Lisbon day), resting heart rate, average HRV, the workout list, and the latest weight and body fat. Step, distance, and calorie totals use Health Connect's aggregate for that day when it is available, so two apps writing the same steps are not double-counted. The raw records are still all listed.

The app also requests `READ_HEALTH_DATA_IN_BACKGROUND` (scheduled sync while the app is closed) and `READ_HEALTH_DATA_HISTORY` (backfill older than 30 days).

## Setup on the phone

1. In **Samsung Health**, open **Settings → Health Connect** (wording varies slightly by version) and turn on sync for every data type you want in the backup. Samsung Health has to be allowed to write into Health Connect before this app can read it.
2. Install **Health Connect** from the Play Store if the phone does not already have it (Android 14 and later include it as a system app; older phones need the Play Store app).
3. Copy `health-sync.apk` to the phone and install it. When Android asks, allow install from unknown sources for the app you used to open the file (Files, Chrome, or your file manager).
4. Open **Myself**. If Health Connect is missing or needs an update, use the button in **Definições**.
5. Tap **Grant access** and allow every requested type, including **history** and **background read**. The system can also open the in-app rationale screen (`PermissionsRationaleActivity`) from Health Connect's permission UI.
6. Tap the settings icon. Enter the NAS URL, the DSM username and password, and the folder (default `/MyHealth/Samsung Health`). There is no built-in address. Leave **Trust self-signed certificate** on if the NAS uses its own certificate. That trust applies only to the host in the URL, not to other sites. Save. A local `nas.properties` file is only a private note; see `nas.properties.example`.
7. Connect the phone to a network that can reach the NAS. Tap **Test NAS connection**. If the DSM account has 2-step verification, the app asks once for the current authenticator code. It signs in with that code, `enable_device_token=yes`, and device name `Myself` (changeable in Definições), then stores the returned device id in the Android Keystore. Later syncs send `device_id` and do not ask again. A success line means login and logout worked.
8. If DSM says the saved device token was revoked, the main screen says so. Tap **Enter one-time code** and enter a new code. Until then, scheduled syncs keep the JSON on the phone and do not retry the login in a loop.
9. Tap **Sync now**. The first run exports today and yesterday. **Backfill** re-reads the last 7, 30, 90, or 365 Lisbon days and skips days with no records. **All history** finds the earliest record (from 2015-01-01) and uploads every Lisbon day through yesterday. History permission is required past 30 days. If it is missing, Health Connect only returns about 30 days before the first grant. Tap **Allow past data** and turn that on in Health Connect.
10. **Saúde** shows sleep, steps, heart, body and the food log. It reads Health Connect first and, if that day is not on the phone, the NAS files `health_YYYY-MM-DD.json` and `/MyHealth/Food Log/food_YYYY-MM-DD.json`. Tap **Treino** or **Ver planos**. The recommended plan is the 12-week full-body block. Also included: upper/lower (4 days), push/pull/legs (6 days), a 5×5 strength plan, and a 2-day busy week. Sessions upload to `/MyHealth/Treinos/` as `treino_YYYY-MM-DD_<day>.json`, with `planId` and `planName`. The bundled meal plan is a sample, not a personal profile. Animations are © Gym visual — https://gymvisual.com/ ; exercise text is from the MIT exercises-dataset.
11. Tap **Allow background activity** and accept the system battery dialog so the 6-hour sync and the run around 06:00 Europe/Lisbon are not deferred.

If the NAS is unreachable, the JSON stays on the phone and the next run retries it. A successful upload removes the local copy. The main screen keeps the last success time, the last error, and how many days are still queued. Recent syncs shows the last 50 runs, with a Lisbon time, a Success / Failed / Partial chip, and the trigger. A backfill is one row with its summary. Repeated identical failures collapse into one row with a count. **Clear** empties that list after a confirmation and leaves last success and last error in place.

## Schedule

WorkManager runs two jobs, both requiring a network connection and using exponential backoff (starting at 15 minutes) when the NAS cannot be reached:

- every 6 hours
- every 24 hours, first aligned to the next 06:00 Europe/Lisbon

Each run re-exports today and yesterday, so a late Samsung Health sync is picked up, and retries any older day whose upload has not succeeded. Background runs send the saved device id. A revoked token or a missing one-time code is not retried in a loop; the error stays on screen and the files remain queued until you enter a new code.

**All history** is a separate expedited job that promotes itself to a foreground data sync, with a progress notification (current day, days done out of the total, files uploaded). It reads in the foreground, follows Health Connect page tokens, and backs off when Health Connect returns a rate limit. One File Station session is reused for the whole run and is refreshed with the saved device token if it expires. Each day is uploaded as soon as it is built and removed from the phone after the NAS accepts it. Days with no records are skipped and counted. A cursor on the phone (`backfill-cursor.json`) lets the job continue after it is killed or the phone reboots. When it finishes it uploads `backfill_summary.json` next to the day files, with the earliest date, the earliest date per data type, how many days were uploaded, how many were empty, and any errors. The same screen shows that summary.

## Build

Requirements: JDK 17 or newer, Android SDK platform **37.2** (or newer 37.x), build-tools 37.

```bash
echo "sdk.dir=$HOME/android-sdk" > local.properties
./gradlew test assembleRelease
```

JVM screenshots of Hoje, Planos, the plan detail, the workout, Progresso, and Definições are recorded by `UiShots` into `build/outputs` or the path passed to Roborazzi (`/opt/cursor/artifacts/screenshots` in this environment). They use Robolectric native graphics, so they do not need an emulator.

`local.properties` is gitignored.

Uploads use the File Station version `SYNO.API.Info` reports (2 or 3). `api`, `version`, `method`, and `_sid` stay on the query string only. The multipart body is exactly `path`, `create_parents=true`, `overwrite`, then the file. Version 3 sends `overwrite=overwrite`; version 2 sends `overwrite=true`. The path is the raw folder string, including the space in `Samsung Health`, and it is not placed on the query string. A bare 400 or 401, including `{"error":{"code":401},"success":false}`, is retried once with the other version and its matching overwrite value. Both DSM bodies stay in the sync log. The app creates the destination folder (`force_parent=true`) and ignores "already exists".

Unit tests cover Lisbon-day JSON (grouping, units, source package, summary, sleep clipped at midnight, DST day length), the history cursor (resume after a killed run, empty days skipped, failed uploads kept), and the Synology File Station calls (API info, login, folder create, multipart upload field order with the overwrite value for the version actually used, the raw path with a space, logout, one-time-code login that stores a device id, later login with `device_id` and no code, revoked device token, rejected code, bad password, host lock for the self-signed trust client). They use MockWebServer, not a phone.

Release builds run R8 and resource shrinking. The APK includes only the `arm64-v8a` native library. Keep rules cover the Health Connect rationale activity, `SyncWorker`, kotlinx.serialization, Health Connect protobuf, OkHttp, and EncryptedSharedPreferences / Tink. Gson is not a dependency; JSON uses kotlinx.serialization.

### Release keystore

The keystore and its passwords are not in git. Generate one locally:

```bash
mkdir -p keystore
keytool -genkeypair -v \
  -keystore keystore/health-sync-release.jks \
  -alias healthsync \
  -keyalg RSA -keysize 2048 -validity 10000 \
  -storepass 'choose-a-password' \
  -keypass 'choose-a-password' \
  -dname "CN=Health Sync, OU=Personal, O=Personal, L=Lisbon, C=PT"
```

Copy `keystore.properties.example` to `keystore.properties` and set `storePassword`, `keyPassword`, and `storeFile`. `assembleRelease` then signs the APK. Keep the same keystore for updates. A new key means uninstalling the old app first, which deletes the on-phone queue.

Without `keystore.properties`, `assembleDebug` still produces a debug-signed APK.

The release APK from a signed build is:

```text
app/build/outputs/apk/release/app-release.apk
```

## What this project cannot verify here

There is no phone, Health Connect provider, Samsung Health, or NAS in this environment. The unit tests and the Gradle build are what get checked. On a real phone you still need to confirm the permission screens, a live File Station upload, and that Samsung Health is actually writing the types you care about into Health Connect.
