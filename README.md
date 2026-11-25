# Myself

Personal app for Android and iPhone. It reads health data from the phone's health store and uploads one JSON file per Europe/Lisbon calendar day to a Synology NAS. On Android the store is Health Connect, where Samsung Health syncs. On iPhone it is Apple Health (HealthKit). It also has the training, nutrition, Mente and Rede modules.

It is one Kotlin Multiplatform project with a Compose Multiplatform UI: the same code and screens build for both platforms. [docs/MULTIPLATFORM.md](docs/MULTIPLATFORM.md) explains where code goes.

It is meant for one person's phones. Android installs by sideloading the APK; the iPhone installs from Xcode (see [iPhone](#iphone)). It is not published to either store.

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
7. Connect the phone to a network that can reach the NAS. Tap **Test NAS connection**. If the DSM account has 2-step verification, the app asks once for the current authenticator code. It signs in with that code, `enable_device_token=yes`, and device name `Myself` (changeable in Definições), then stores the returned device id in the Android Keystore. Later syncs send `device_id` and do not ask again. A success line means login and logout worked, and it clears the last NAS error on the main screen and in Definições (a later failed sync shows again).
8. If DSM says the saved device token was revoked, the main screen says so. Tap **Enter one-time code** and enter a new code. Until then, scheduled syncs keep the JSON on the phone and do not retry the login in a loop.
9. Tap **Sync now**. The first run exports today and yesterday. **Backfill** re-reads the last 7, 30, 90, or 365 Lisbon days and skips days with no records. **All history** finds the earliest record (from 2015-01-01) and uploads every Lisbon day through yesterday. Both look at the NAS folder first and skip every day whose `health_YYYY-MM-DD.json` is already there, so a reinstall or a new phone does not send the history again. Today and yesterday are always sent, because they can still change, and so is a day still queued on the phone. History permission is required past 30 days. If it is missing, Health Connect only returns about 30 days before the first grant. Tap **Allow past data** and turn that on in Health Connect.
10. **Saúde** shows sleep, steps, heart, body and the food log. It reads Health Connect first and, if that day is not on the phone, the NAS files `health_YYYY-MM-DD.json` and `/MyHealth/Food Log/food_YYYY-MM-DD.json`. Tap **Treino** or **Ver planos**. The app starts with no plan: in place of the workout, Hoje and Treino show **Cria o teu plano de treino**, with **Criar plano** (the editor, see [Your own plans](#your-own-plans)) and **Ver planos prontos** (the library). Until you pick one there are no workout reminders and Nutrição marks no gym days. A phone updated from an earlier version keeps the plan it was training: the plan in `treino-active.json`, or, with no file but workouts saved, the plan of the latest workout (the gym plan, from 9 November, for the first ones). There are two 12-week plans, one for the gym (recommended) and one for home, both on Monday, Wednesday and Friday plus Saturday. **Corpo inteiro no ginásio**: three full-body sessions of about an hour (5 min bike or incline walk, a mobility drill, two main lifts, two secondary lifts, two accessories, core, a stretch) and Saturday zone-2 cardio (30–40 min). Every week has a squat, a hinge, single-leg work and a horizontal and vertical push and pull, about 10–15 hard sets per major muscle group. Phases: base and technique (weeks 1–3), hypertrophy (4–7), deload (8), strength with deadlift, barbell row and military press (9–11), and a test week (12). **Corpo inteiro em casa** (**Em casa · sem máquinas**, body weight and at most a chair, a wall, a step or a towel): three full-body strength days of about 50–60 min and a Saturday of intervals and core; each phase swaps in harder versions (split squat → Bulgarian → pistol, push-up → decline → archer). The plan page has a chip per phase with its exercises, doses and session length. Timed sets ("30 s", "30 s por lado", "5 min") have a countdown in the player and save `seconds` per set. The nine earlier plans left the library; an active one moves to the new plan of the same kind and keeps its start date (a plan that would already be over starts again this Monday), and sessions saved with them keep their exercises, animations and history. Sessions upload to `/MyHealth/Treinos/` as `treino_YYYY-MM-DD_<day>.json`, with `planId` and `planName`. You can also build your own plan from the whole exercise catalogue, or copy one of the two and change it (see [Your own plans](#your-own-plans)). The bundled meal plan is a sample, not a personal profile. Animations are © Gym visual — https://gymvisual.com/ ; exercise text is from the MIT exercises-dataset.
11. Tap **Allow background activity** and accept the system battery dialog so the 6-hour sync and the run around 06:00 Europe/Lisbon are not deferred.

If the NAS is unreachable, the JSON stays on the phone and the next run retries it. A successful upload removes the local copy. The main screen keeps the last success time, the last error, and how many days are still queued. Recent syncs shows the last 50 runs, with a Lisbon time, a Success / Failed / Partial chip, and the trigger. A backfill is one row with its summary. Repeated identical failures collapse into one row with a count. **Clear** empties that list after a confirmation and leaves last success and last error in place.

## Your own plans

**Planos → Os meus planos → Criar plano** builds a plan from the whole exercise catalogue: the 1,324 exercises of the public [exercises-dataset](https://github.com/hasaneyldrm/exercises-dataset). **Copiar o do ginásio** or **Copiar o de casa** (while you have no plans of your own), or **Duplicar e editar** on a library plan's page, start from that plan instead, with its days, exercises and doses in the phase shown.

- **Editor.** Name, length (1 to 52 weeks, or **Sem fim**), the weekdays you train (one day per weekday, each with its own name such as "Treino A") and, per day, an ordered list of exercises. Tap an exercise for its sets, reps or time ("8–10", "12", "8/lado", "30 s", "30 s por lado", "5 min"), rest and an optional note; the arrows move it up or down. A day's **⋯** menu renames it, moves it to another weekday, marks it as easy cardio (like zone 2: not a gym day for nutrition, left out of the average session length), duplicates it onto the next free weekday or removes it. Session lengths follow every change, with the same estimate as the library plans. **Guardar plano** says what is still missing (a name, a day, a day with no exercises, reps or time without a number). **Começar este plano** has the same "Começar hoje / Outro dia" choice as the library plans. The bin deletes the plan after a confirmation; if it was the active plan, you are left with no plan (no other plan takes its place) and a short note says so. The **⋯** menu sits a step lighter than the day card, with rounded corners, a hairline edge and an icon per action; **Duplicar dia** says which weekday it copies to, or that there is none free, and **Tirar do plano** is in coral and asks first when the day has exercises.
- **Catalogue.** Search by the English name, or in Portuguese: body part, equipment, muscle and common movement names (agachamento, supino, remada, prancha, peso morto…). Chips filter by zone (Peito, Costas, Ombros, Braços, Pernas, Abdominais, Cardio, Pescoço), equipment (Peso corporal, Halteres, Barra, Cabo, Máquina, Elástico, Kettlebell…) and target muscle, and each row only offers chips that still have exercises. Tick several exercises and add them together, or open one for its animation, muscles and steps and **Adicionar ao Treino A**. Exercise names and steps stay in English, as the dataset has them; everything around them is in Portuguese. An exercise copied from a library plan keeps its Portuguese name and steps.
- **Animations.** The ~180 GIFs the library plans use ship with the app. Every other exercise ships with its 180×180 thumbnail, and its GIF is downloaded from the dataset on GitHub (`raw.githubusercontent.com/hasaneyldrm/exercises-dataset/main/videos/<file>.gif`) the first time it is shown, then kept in `exercise-gifs/` in the app's files folder. A bundled GIF is never downloaded. While a GIF downloads, the thumbnail shows with "A carregar a animação"; without internet it says "Sem ligação: a animação aparece quando houver internet." Saving or starting a plan downloads all its GIFs in the background; the plan page and the editor show "A preparar as animações: 7 de 10", then "Pronto para treinar sem internet" (or how many are missing, with **Tentar de novo**). These downloads use a plain HTTPS client, not the NAS client.
- **Storage.** `treino-planos.json` in the app's files folder, and `customPlans` in the backup (older backups import as before and leave the phone's plans alone). At runtime each plan is an ordinary training plan (`planId` `meu-…`, day ids `U…`), found by `programById` through a registry that loads at app start and after every save, delete and import. So Hoje, Treino, the plan page, the player (reps and timed sets), durations, the week strip, reminders, nutrition gym days, history, Progresso and the NAS upload (`treino_YYYY-MM-DD_<day>.json`) work as for the library plans. A deleted plan that has saved sessions stays hidden in the file, so those sessions keep their day names; an exercise that left a plan, or a plan that is gone altogether (a phone restored from the NAS), is found again by its catalogue id.
- **Catalogue file.** `tools/catalog/build_catalog.py` writes `files/catalog/exercises.json` (id, English name, body part, equipment, target, other muscles, English steps, media name; 851 KB) and copies the 1,324 thumbnails into `files/catalog/thumbs/` (8.5 MB, JPEG as published). The instructions to re-run it are at the top of the script.

Animations and thumbnails are © Gym visual — https://gymvisual.com/, used at 180×180 with that credit: "Animações © Gym visual — gymvisual.com" under the catalogue, the plan pages and the editor, and "© Gym visual" on each animation. The exercise data is MIT.

## Galaxy Watch (Wear OS)

Treino also runs on a Wear OS watch (built for the Galaxy Watch6 Classic). The phone stays the source of truth: it keeps the plan, the history and the NAS upload; the watch trains from a copy.

- **From the phone.** Whenever the plan or the history changes (start or change a plan, finish a workout, a sync), the phone puts the active plan at `/myself/treino/plano` in the Wearable Data Layer: every workout of the plan in this week's phase, each exercise with its dose, its sets filled from last time and the progression hint, as Treino would open it. The exercise animations follow as assets of `/myself/treino/gifs` (bundled ones from the app, the others from the GIF cache, downloaded first if needed). The watch keeps them in `gifs/`, so a workout at the gym needs neither the phone nor the internet.
- **On the watch.** Início lists the plan's workouts with the suggested one first. A workout shows **Começar** first, then its exercises with their animations. The set screen is built around the exercise's animation, large, with kg and reps from last time beside it (moved with the bezel or a swipe) and **Feito**. The rest counts down around the edge beside the next exercise's animation; timed sets count down beside theirs and say which side on two-sided ones. Tapping the name or the animation shows the exercise's muscles and steps. The ✕ beside the animation cancels the exercise. Swiping right shows the whole workout as on the phone: **Terminar treino** on top, then every exercise (done ✓, cancelled ✕, the current one in lime), then one more set, undo and **Descartar**. Tapping any exercise opens it, done or not, without finishing the one before; a done one offers one more set or **Seguinte**. The app never vibrates (the bezel's scroll ticks are off too) and has no ambient screen: when the watch dims it shows the watch face, the workout keeps going in a foreground service, and its icon on the watch face brings it back.
- **Back to the phone.** A finished workout goes to `/myself/treino/sessao/<date>_<day>`. The phone saves it as `treino_<date>_<day>.json` (unless it already has that workout finished later), deletes the item so the watch knows it arrived, sends a fresh plan and uploads to the NAS. With the phone away the workout waits on the watch ("1 treino à espera do telemóvel").
- **Install.** The watch app has the phone app's `applicationId` and must be signed with the same key, or the Data Layer keeps them apart. On the watch: **Definições → Sobre o relógio → Informações do software**, tap **Versão do software** five times; then **Opções de programador → Depuração ADB** and **Depurar por Wi-Fi** (watch and Mac on the same Wi-Fi), **Emparelhar novo dispositivo**, and:

```bash
adb pair <ip>:<pairing port>        # the code the watch shows
adb connect <ip>:<port>
adb -s <ip>:<port> install -r wear/build/outputs/apk/debug/wear-debug.apk
```

## iPhone

The iPhone app has the same screens and modules and writes the same `health_YYYY-MM-DD.json` files. Its data comes from Apple Health, so on an iPhone the source is the Watch, the iPhone itself, or any app writing to Health, not Samsung Health.

1. Open `iosApp/iosApp.xcodeproj` in Xcode. The project is generated from `iosApp/project.yml` (`cd iosApp && xcodegen generate` after editing it).
2. Under **Signing & Capabilities**, pick your team. A free Apple ID works for a 7-day install; a paid Apple Developer Program membership (99 €/year) gives a 1-year install, TestFlight, and is the safe choice for the HealthKit capability.
3. Choose the iPhone and **Run**. The first build compiles the Kotlin framework through Gradle (`:shared:embedAndSignAppleFrameworkForXcode`), which takes a few minutes.
4. In the app, **Definições → Apple Health** asks for read access to every type. Apple never tells the app which types were allowed, so a refused type just exports empty.
5. Configure the NAS as on Android. The password is kept in the iPhone Keychain. The self-signed certificate is trusted only for the NAS host.

Differences from Android, because of what iOS allows:

- **Background:** iOS decides when a background refresh runs. It does not guarantee the 6-hour or 06:00 runs, does not run after the app is force-quit, and never runs in the Simulator. A sync started from the app finishes even if you leave the app.
- **All history** advances while the app is open. If iOS stops it, it continues from its cursor the next time.
- **Locked iPhone:** Apple Health can't be read while the phone is locked, so a background run then waits and keeps the last good file on the NAS.
- **Reminders** are scheduled one at a time. The next one is set whenever the app opens, returns to the foreground, gets a background refresh, or shows a reminder while open.
- **Data:** HealthKit stores HRV as SDNN, not RMSSD, so `heartRateVariabilityRmssd` stays empty. There are no raw total-calorie records; the day total is active + basal. Workouts have no route, laps or segments. Blood pressure has no position or location. Nutrition has no meal type. The summary marks HealthKit totals as `healthkit_statistics`.

## Schedule

WorkManager runs two jobs, both requiring a network connection and using exponential backoff (starting at 15 minutes) when the NAS cannot be reached:

- every 6 hours
- every 24 hours, first aligned to the next 06:00 Europe/Lisbon

Each run re-exports today and yesterday, so a late Samsung Health sync is picked up, and retries any older day whose upload has not succeeded. Nothing else is sent, so a regular run never re-sends the whole history; after a reinstall it sends just today and yesterday. Background runs send the saved device id. A revoked token or a missing one-time code is not retried in a loop; the error stays on screen and the files remain queued until you enter a new code.

Backfills (**Backfill** and **All history**) sign in once and list the destination folder before reading anything. File Station returns the list in pages, so the app asks for 1,000 names at a time until it has them all. A day whose file is already there is not read or uploaded again, except today and yesterday (Europe/Lisbon) and days still queued on the phone. Those days are marked uploaded in the phone's ledger, do not count as errors, and are counted in the run's log line ("28 days were already on the NAS") and in the history summary. If the listing fails, every day is read and uploaded as before, and the log line says so.

**All history** is a separate expedited job that promotes itself to a foreground data sync, with a progress notification (current day, days done out of the total, files uploaded). It reads in the foreground, follows Health Connect page tokens, and backs off when Health Connect returns a rate limit. One File Station session is reused for the whole run and is refreshed with the saved device token if it expires. Each day is uploaded as soon as it is built and removed from the phone after the NAS accepts it. Days with no records are skipped and counted. A cursor on the phone (`backfill-cursor.json`) lets the job continue after it is killed or the phone reboots. When it finishes it uploads `backfill_summary.json` next to the day files, with the earliest date, the earliest date per data type, how many days were uploaded, how many were already on the NAS (`daysAlreadyOnNas`), how many were empty, and any errors. The same screen shows that summary.

## Build

Requirements: JDK 17 or newer, Android SDK platform **37.2** (or newer 37.x), build-tools 37. For iOS: a Mac with a recent Xcode (this branch was built with Xcode 27.2; the deployment target is iOS 17.0).

| Path | Contents |
| --- | --- |
| `shared/` | All shared code and screens (`commonMain`), Android pieces (`androidMain`: Health Connect, WorkManager, AlarmManager), iOS pieces (`iosMain`: HealthKit, BGTaskScheduler, UserNotifications, Keychain). |
| `app/` | The Android application (`MainActivity`, manifest, launcher icon). |
| `iosApp/` | The Xcode project that embeds the `Shared` framework. |
| `wear/` | The Wear OS app (Compose for Wear OS): the workout on the watch, its foreground service, the Data Layer link. |
| `wearlink/` | What the phone and the watch exchange (`WearPlan`, `WearSession`, the paths), shared by `shared/` and `wear/`. |

```bash
echo "sdk.dir=$HOME/Library/Android/sdk" > local.properties
./gradlew :shared:testAndroidHostTest      # unit + Robolectric UI tests on the JVM
./gradlew :shared:iosSimulatorArm64Test    # the same unit tests in the iOS simulator
./gradlew :app:assembleRelease             # Android APK
./gradlew :wear:testDebugUnitTest          # watch logic + screenshots (wear/build/outputs/roborazzi)
./gradlew :wear:assembleRelease            # Wear OS APK (same keystore as the phone)
```

The iPhone app is built from Xcode (see [iPhone](#iphone)). To build it from the command line for the simulator:

```bash
xcodebuild -project iosApp/iosApp.xcodeproj -scheme iosApp -sdk iphonesimulator \
  -destination 'platform=iOS Simulator,name=iPhone 16' CODE_SIGN_IDENTITY=- build
```

JVM screenshots of Hoje, Planos, the plan detail, the workout, Progresso, and Definições are recorded by `UiShots` into `shared/build/outputs/roborazzi`; `CustomPlanShots` adds "Os meus planos", the plan editor (and its day menu, captured with the whole window since the menu is a popup), the catalogue (filters and search), an exercise's detail (with its animation and offline), a plan of yours and its workout. They use Robolectric native graphics, so they do not need an emulator. `CustomPlanFlowTest` goes through a whole plan of yours on Robolectric: create it, pick exercises with the chips, the search and the detail, set sets, reps, rest and time, save, start it, train and finish. `NoPlanFlowTest` draws the real app shell on a fresh install: the suggestion on Hoje and on Treino, **Criar plano** opening the editor and **Ver planos prontos** the library, no workout reminders or gym days, and deleting the active plan of yours.

`local.properties` is gitignored.

Uploads use the File Station version `SYNO.API.Info` reports (2 or 3). `api`, `version`, `method`, and `_sid` stay on the query string only. The multipart body is exactly `path`, `create_parents=true`, `overwrite`, then the file. Version 3 sends `overwrite=overwrite`; version 2 sends `overwrite=true`. The path is the raw folder string, including the space in `Samsung Health`, and it is not placed on the query string. A bare 400 or 401, including `{"error":{"code":401},"success":false}`, is retried once with the other version and its matching overwrite value. Both DSM bodies stay in the sync log. The app creates the destination folder (`force_parent=true`) and ignores "already exists".

Unit tests cover Lisbon-day JSON (grouping, units, source package, summary, sleep clipped at midnight, DST day length), the history cursor (resume after a killed run, empty days skipped, failed uploads kept, days already on the NAS skipped and counted), backfills that skip days already on the NAS (today, yesterday and queued days still sent; every day sent when the listing fails), a successful sign-in clearing the last error, and the Synology File Station calls (paged folder listing, API info, login, folder create, multipart upload field order with the overwrite value for the version actually used, the raw path with a space, logout, one-time-code login that stores a device id, later login with `device_id` and no code, revoked device token, rejected code, bad password, host lock for the self-signed trust client). For your own plans they cover the catalogue (the bundled file, Portuguese labels, search in both languages, the chips), the plan file round trip, the plan as a training plan (weekdays, doses, light days, durations, nutrition days, schedule and reminders), the registry behind `programById`, copying the library plans, the backup with and without `customPlans`, starting with no plan (a fresh install, a phone updated with workouts and no plan file, a plan file kept, backups with and without a plan, a deleted active plan, no reminder without a plan), sessions of an edited or deleted plan, and the GIF cache (bundled first, one download reused, shared downloads, offline, refused files, plan prefetch). They use Ktor's `MockEngine`, not a phone, and run both on the JVM and in the iOS simulator.

The NAS client is Ktor: OkHttp underneath on Android, URLSession on iOS. Both only talk to the configured NAS host and, when **Trust self-signed certificate** is on, accept that host's certificate and no other.

Release builds run R8 and resource shrinking. The APK includes only the `arm64-v8a` native library. The exercise catalogue and its 1,324 thumbnails add about 9.5 MB to it (release APK about 36 MB); the GIFs of the catalogue are not bundled. Keep rules cover the Health Connect rationale activity, `SyncWorker`, kotlinx.serialization, Health Connect protobuf, OkHttp, and EncryptedSharedPreferences / Tink; Ktor only needs `-dontwarn` lines. Gson is not a dependency; JSON uses kotlinx.serialization.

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

The unit tests, the Gradle build, an Android emulator and the iOS Simulator are what get checked. On real phones you still need to confirm the permission screens, a live File Station upload, that Samsung Health is writing the types you care about into Health Connect, and on the iPhone that Apple Health returns data and that background refreshes run. The tests never reach GitHub: the first real download of a catalogue GIF is also worth a look on each phone.
