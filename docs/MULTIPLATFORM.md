# Multiplatform code guide

Myself is one Kotlin Multiplatform project with a Compose Multiplatform UI. The same
code runs on Android and iOS. This page lists where code goes and how Android-only APIs
are replaced, so new code stays portable.

## Layout

| Path | What lives there |
| --- | --- |
| `core/src/commonMain/kotlin` | The skeleton every module builds on: platform helpers, the NAS client and connection, settings and the backup, the module interface (`AppModule`, `Modules`), the reminders' scheduler, the stores and syncs, the app shell (Home, Settings, onboarding) and its theme, and the old names it moves (`migration/`). It imports no module. |
| `core/src/commonMain/composeResources` | The font (`font/`) and the icons the skeleton or more than one module uses (`drawable/`). Their `Res` class (`com.myself.app.resources`) is public, so every module uses it. |
| `core/src/androidMain/kotlin` | Health Connect, WorkManager, AlarmManager, notifications, `actual` declarations for Android. |
| `core/src/iosMain/kotlin` | HealthKit, BGTaskScheduler, UserNotifications, Keychain, `actual` declarations for iOS. |
| `modules/<name>/` | One Gradle module per module: `lists`, `tasks`, `network`, `mind`, `workout`, `vitals` (Health) and `nutri` (Nutrition). Its code is in `src/commonMain/kotlin/com/myself/app/<name>/`, its old names in `…/migration/` (`Legacy<Module>Names.kt` and the `Legacy…Texts.kt` of its saved text), and the icons and files only it uses in `src/commonMain/composeResources/`, with their own `Res` (`com.myself.app.<name>.resources`): Workout's exercise catalogue with its thumbnails (`files/catalog/`, made by `tools/catalog/build_catalog.py`) and GIFs (`files/gifs/`), read through `WorkoutFiles`; Nutrition's meal plan and recipe photos (`files/nutri/`), through `NutriFiles`. Workout also has the watch link (`watch`, with its Android and iOS pieces) and its side on the watch in `wear/` (`:modules:workout:wear`); Network has the phone's contacts on Android and iOS. |
| `build-logic/` | The `myself.module` Gradle plugin (`ModulePlugin`): how every module is built (Android and iOS, on `:core`, with Compose and the libraries they share) and tested. |
| `shared/src/commonMain/kotlin` | `appModules` (`AppModules.kt`), the list of the modules this build has. |
| `shared/src/iosMain/kotlin` | `MainViewController` and `IosApp`. |
| `core/src/commonTest/kotlin`, `modules/<name>/src/commonTest/kotlin` | Unit tests, in the Gradle module of what they check: the skeleton's in `core/`, each module's in its folder. They run on the JVM and in the iOS simulator. |
| `modules/<name>/src/androidHostTest/kotlin` | A module's Robolectric + Compose UI tests and its Roborazzi screenshots (Android only), into `modules/<name>/build/outputs/roborazzi`. Its `TestApp` installs only that module. |
| `shared/src/commonTest/kotlin`, `shared/src/androidHostTest/kotlin` | The tests of the whole app, with every module installed: the module list, onboarding, Home and Settings with every module, the backup and the old data of every module (`LegacyNamesTest`), a sync of two modules. |
| `testing/` | What the tests share (`:testing`): a fake NAS (`FakeNas`), an in-memory file system, a health store, and stand-ins for modules a test does not have (`FakeModule`, `standInBackup`). |
| `app/` | The Android application: `MainActivity`, `HealthSyncApp`, the manifest, the launcher icon. |
| `iosApp/` | The Xcode project that embeds the `Shared` framework. |

`:core`, each module (`:modules:<name>`) and `:shared` are Gradle modules. A module depends on
`:core` (with `api`) and on the modules its build file names (see below); `:shared` depends on
all of them, so `app/` and the `Shared` framework see every one, and the framework carries
`:core`'s resources. `:core` depends on no module, and a module only on those it names, so the
compiler itself refuses any other import. A test is in the Gradle module of what it checks, so it
reaches that module's `internal` code; what another Gradle module uses (a module's tests,
`:shared`'s tests of the whole app) is public. A module's tests install only that module
(`Modules.install`), with a `FakeModule` in place of one it does not depend on when a backup or a
list of modules needs it. A new module is a folder under `modules/` with a build file that
applies `myself.module`, an `include` in `settings.gradle.kts`, a dependency in `:shared` and its
object in `appModules`.

After moving or deleting a resource, run `./gradlew clean` once: Compose Multiplatform's copy
tasks leave the old file in `build/`, where it still ships and a test that reads it still passes.

Package names are the same as before the move (`com.myself.app.*`), so WorkManager
job names, receivers, preference files and files on disk carry over on Android.

## Modules

The app is a skeleton (Home, Settings, the NAS connection and its syncs) that modules are installed in. A part of
the app that can be turned off in **Settings → Modules** is a module: it implements `AppModule`
(`com.myself.app.modules`). The skeleton never names one: `appModules` (`AppModules.kt`, in the
root package) is the one place that does, and `installModules()` puts them in `Modules.all` first
thing as the app starts (`HealthSyncApp.onCreate` on Android, `IosApp.onLaunch` on iOS; a test
does it through `TestApp` or an `init` block). `Modules.all` before that is an error, not an empty
list. The skeleton's packages (`platform`, `nas`, `settings`, `modules`, `ui`, `export`,
`health`, `backfill`, `store`, `sync`, `notify`, `migration`) are in `:core`, which cannot import a
module; a module imports the skeleton and the modules its build file names (see below).
Home shows a card for each module that is on, in that order until another is chosen in
Settings → Modules (`ModuleOrder`, `inOrder`: a module the saved order does not name goes after
the placed ones), and ends with "Add module" (`AddModuleItem`, `AddModulePage`) while some are
off; a card opens the module's page, and the page's X (or back) returns Home. There is no bottom bar and no More. The app shell, Settings
and the backup only go through the interface:

| `AppModule` | What the app does with it |
| --- | --- |
| `id`, `title`, `summary`, `icon`, `tint` | Its switch in Settings → Modules, and its card when it has nothing else to say. Never change `id`: it keys the switch. |
| `HomeCard(open)` | Its card on Home, always there while the module is on: the way into it. `open` shows its page; a card that opens somewhere inside (a task, a person, a recipe) tells its own model first. |
| `Screen(onClose, onSettings)` | Its page, with its own X calling `onClose` to go back Home and, for a module with settings, a ⚙ beside the X calling `onSettings`. |
| `hasSettings`, `Settings()` | Its own settings page: the shell draws the title and X and puts `Settings()` below them (its reminders, Health's store access, and the NAS group of a module with `nas`). Opened from the ⚙ on its page or beside its switch in Settings → Modules; the X and back return to the page underneath, which keeps its state. Tasks, Lists and Network have none. |
| `todayRows()` | Its lines in **Your day** (the workout, the meals): null for a module with no part in the day. Home leaves **Your day** out when no module that is on has a part in it. |
| `note()` | A short note for the toast (the workout's "plan changed"), shown on Home and on its own page; `ModuleController.dismissNote` when dismissed. |
| `controller()` | Its live side (usually its view model, implementing `ModuleController`): `receiveShared` for **Share → Myself** when `takesShares`, `reload` after a backup import, `dismissNote`. Asked for whether the module is on or off, so an import reaches it either way. |
| `reminders` | Its `ModuleReminder`s (`WorkoutReminders`, `NutriReminders`, `MindReminders`, `VitalsReminders` for bedtime): each with its `ReminderKind` (action, notification id, channel), its switch (`enabled`), when it fires next (`next`) and whether it is still wanted when it does (`stillWanted`). `ReminderScheduler.reschedule` plans them all and cancels those of a module that is off; one its module sets itself at the moment (the end of rest: `planned = false`, `quietWhileOpen`) is left to it (`ReminderScheduler.fire`/`cancel`). Shown only on its settings page. Settings → Notifications keeps what is the skeleton's: the NAS alerts and the system's notices. |
| `backup` | A `BackupSection`: its own top-level field of the backup, read, written and renamed (`oldKeys`, `upgrade`) by the module. Kept whether the module is on or off; a file without the field leaves the module's data alone. Workout's (`WorkoutBackupSection`) is spread over the file's own `workouts`, `activePlan` and `customPlans` (`alsoKeys`), as in the first backups, and reads the file's `version` (a version 1 file never had a plan). Null for a module that keeps nothing (Health). |
| `AppEffects(open)` | What it does while the app is open, on or off: the app's events it listens to (Workout: a workout reminder tapped, `AppEvents.openWorkout`, and a workout done on the watch, `AppEvents.workoutFromWatch`). `open` shows its page. |
| `nas` | A `ModuleNas`: its part of every sync (`sync`, skipped while it is off or keeps no copy), its "Send now" (`sendNow`, by default a manual `sync`), its folder (`folder`, shown in its NAS group), its whole history (`sendHistory`, Health's: the long job `SyncScheduler.enqueueHistory` runs, Android's `HistoryBackfillWorker` and iOS's background task, through `sendHistory(context)`) and its folders' older names (`renames`, done once per phone). Null for a module that keeps nothing on the NAS (Tasks, Lists, Network). |

`ModuleSwitches` keeps which modules are off; every module is on until turned off. `ModuleOrder`
keeps their order in the same preferences; `modulesOn()` gives the ones that are on in it. The onboarding lists `Modules.all` on its Modules step (`ModulesPage`), so a new module shows up there by itself; it skips the NAS step when no chosen module has a `nas`. Pieces two
modules share (grouped rows, the round tick, chips, the name-and-colour dialog) live in
`ui/theme/ListParts.kt`, the pieces of a card on Home (`HomeItem`, `HomeIcon`, `HomeTick`) in
`ui/theme/HomeItem.kt`, and those of a settings page (`NoticeGroup`, `NoticeRow`, `TimeDialog`,
`rememberReminderAccess`, `ReminderNotices`) in `ui/SettingsParts.kt`, so a module does not import another. The modules are Workout (with
Progress, opened beside Workout's title), Nutrition, Tasks, Lists, Network, Mind and Health, each
in its package's `*Module.kt`. Something outside the app that wants a module's page (a workout
reminder tapped) sets `AppEvents.openModule`; the shell opens it if the module is on.

A few modules use another's code: Nutrition reads Workout's sessions (gym days) and Health's
food log, Health reads Workout's sessions, Mind reads Network's names, and the watch is Workout's.
Their build files say so: `:modules:nutri` depends on `:modules:workout` and `:modules:vitals`,
`:modules:vitals` on `:modules:workout`, `:modules:mind` on `:modules:network`, and
`:modules:workout`, which has the watch link, on `:wearlink`.

The watch app is built the same way. `:wear:core` (`wear/core/`) is its skeleton: the main list,
the theme, `WatchModule` and `PhoneModules`. A module's side on the watch is a Gradle module in the
module's folder (`:modules:workout:wear`, in `modules/workout/wear/`) that implements
`WatchModule`, and `:wear` is the app that installs them (`MainActivity`). The phone's shell tells
the watch which modules are on (`WatchModulesLink`, at `/myself/modules`, and
`WatchModulesService` when the watch asks); the watch lists those it has a side for, in that order.
The plain NAS message every part shows (`simpleMessage`) is the skeleton's, in `nas/NasMessages.kt`.

The NAS is split the same way. Each module has its own NAS: `SettingsRepository(context, moduleId)`,
one encrypted file per module (`nas_settings_<id>`), which takes the one NAS of older phones
(`nas_settings`) the first time it is read. The phone's trust (DSM's device id, whether a code is
needed) is kept per account (`NasTrust`, address and user), so modules on the same account share
it; `signInToNas(context, moduleId, code)` signs in with a module's NAS. The skeleton keeps the
client (`nas/`), `SyncScheduler` and `SyncRunner`, the log and status (`LocalHealthStore`) and the
background notifications (`withNasAlerts`: one per module whose alerts are on, `ReminderPrefs.nasEnabled(context, id)`). `SyncRunner` runs `ModuleNas.sync` of each module that is
on and keeps a copy (`keepsNasCopy`: its switch in `nasCopies()`, the same `ModuleSwitches` as the
modules' own, in the prefs file `module_nas`) and tells the parts as one (`mergeSyncOutcomes`); Health writes its own line in the log with the
days it sent, and a run nobody logged gets one from the runner. A module names its folder below the
base folder in its own package (`HEALTH_FOLDER`, `WORKOUT_FOLDER`, `NUTRI_FOLDER`, `MIND_FOLDER`) and
reads and writes it with `withModuleNas(context, module, folder) { session -> … }`, which opens and
closes the session, keeps the trusted phone, runs the folder renames first, and does nothing when
the NAS is not set up or the module is off or keeps no copy. It also records each failure on the
module (`NasProblems`, in plain words): a failed connection (`isConnectionProblem`: sign-in,
one-time code, out of reach) as its connection problem (`setConnection`, via
`connectionProblemLine`, which says to fix it in its settings, under NAS); anything else as its
own (`set`, via `nasProblemLine`). Its own comes first (`of`). A block that returns clears both and
keeps when it synced (`worked`, `syncedAt`); a sign-in that works clears the connection problem of
every module on that account (`context.connectionWorks(moduleId)`). Each module shows its problem on its card on Home
(`HomeItem(problem = nasProblem(this))`) and in its settings' NAS group, `ModuleNasSettings(module)`:
its own NAS (`NasConnection`: the form, "Same as …", "Test connection" and the code box, run in
`ModuleSignIns`), its copy's switch and folder, when it last synced or the problem, its alerts, its
history (`NasHistory`), and "Send now", which runs
`SyncRunner(context, only = module.id)` in `ModuleSends` (so leaving the page does not stop it);
with nothing new it says so (`NOTHING_NEW`). The group reads its NAS with `rememberNasSettings(module)`,
which a test or a preview, without a password store, replaces with `LocalNasSettings`. Health, which has
its own session, does the same split in `HealthSync` and `HistoryBackfillRunner`. Every line of the
sync log names its module (`SyncLogEntry.module`). Each module's NAS code is in its `*Nas.kt` (Workout's in
`WorkoutSync.kt`); Health's is `HealthNas.kt` (the sync), `HistoryBackfillRunner.kt` (all history)
and `VitalsLoader.kt` (days the phone no longer has).

## Checking that common code is really common

`compileAndroidMain` builds common code for the JVM, so `String.format` and `java.*`
still compile there. Use one of these to catch them:

```bash
./gradlew :core:compileCommonMainKotlinMetadata     # fast, the skeleton's common code only
./gradlew :modules:lists:compileCommonMainKotlinMetadata  # the same, for one module
./gradlew :shared:compileCommonMainKotlinMetadata   # fast, common code only
./gradlew :shared:compileKotlinIosSimulatorArm64    # full iOS compile
./gradlew testAndroidHostTest                       # every Gradle module's tests on the JVM (+ Robolectric UI tests)
./gradlew iosSimulatorArm64Test                     # the same common tests in the iOS simulator
./gradlew :modules:lists:testAndroidHostTest        # one module's tests
```

## Replacing Android and JVM APIs in common code

The helpers are in `com.myself.app.platform`.

| Android / JVM | Common code |
| --- | --- |
| `android.content.Context` | `PlatformContext` (it *is* `Context` on Android) |
| `LocalContext.current` | `LocalPlatformContext.current` |
| `context.applicationContext` | `context.appContext` |
| `context.filesDir` (`File`) | `context.filesPath` (okio `Path`) |
| `File(root, "x")` | `root / "x"` |
| `file.exists()`, `isFile`, `readText()`, `writeText()`, `delete()`, `mkdirs()`, `listFiles()`, `length()`, `renameTo()` | Same names, as extensions on okio `Path` (`platform/Files.kt`) |
| `context.getSharedPreferences(name, MODE_PRIVATE)` | `context.preferences(name)` (same file on Android) |
| `EncryptedSharedPreferences` | `context.securePreferences(name)` (Keychain on iOS) |
| `AndroidViewModel(app)` | `ViewModel()` with a `PlatformContext` constructor parameter; create with `viewModel { X(context.appContext) }` |
| `Dispatchers.IO` | `Dispatchers.IO` with `import kotlinx.coroutines.IO` |
| `@Synchronized` | `kotlinx.atomicfu.locks.SynchronizedObject` + `synchronized(lock) { }` |
| `R.drawable.ic_x`, `Int` icon params | `Res.drawable.ic_x`, `DrawableResource` (`import com.myself.app.resources.*`, or the module's own `com.myself.app.<name>.resources.*`) |
| `painterResource` (androidx) | `org.jetbrains.compose.resources.painterResource` |
| `context.assets.open("nutri/x.json")` | the module's `BundledFiles` (`NutriFiles.readBytes("files/nutri/x.json")`, suspend, or `readTextBlocking(...)`) |
| `BackHandler` | `PlatformBackHandler` |
| `ActivityResultContracts.CreateDocument` / `OpenDocument` | `rememberDocumentSaver` / `rememberDocumentOpener` |
| `RequestPermission(POST_NOTIFICATIONS)` | `rememberNotificationPermissionRequest` |
| Notification / exact-alarm / battery settings intents | `openNotificationSettings`, `openExactAlarmSettings`, `openBatteryOptimizationSettings` |
| `Intent(ACTION_DIAL / SENDTO, …)` | `openUri(context, "tel:…")`, `uriEncode(...)` for `Uri.encode` |
| `Vibrator` | `context.vibrate(millis)` |
| `SystemClock.elapsedRealtime()` / `uptimeMillis()` | `elapsedRealtimeMillis()` / `uptimeMillis()` |
| `System.currentTimeMillis()` | `currentTimeMillis()` |
| `UUID.randomUUID().toString()` | `randomUuid()` |
| `Normalizer` + strip marks | `stripAccents(text)` |
| `"%.1f".format(x)` | `formatFixed(x, 1)` |
| `"%02d".format(n)` | `pad2(n)` |
| `HealthConnectGateway(context)` | `healthGateway(context)` (`HealthGateway` interface) |
| GIF via Coil | `AnimatedGif("files/gifs/<name>.gif", …)`; a downloaded one: `AnimatedGifFile(path.toString(), …)` |
| `HttpClient(OkHttp)` for a public URL | `plainHttpClient { … }` (OkHttp / URLSession, normal certificate checks) |

### Dates and times

`java.time` becomes `kotlinx-datetime` and `kotlin.time`:

| java.time | Common |
| --- | --- |
| `Instant` | `kotlin.time.Instant` |
| `Instant.now()` | `Clock.System.now()` / `nowInstant()` |
| `Duration` | `kotlin.time.Duration` (`5.minutes`, `b - a`) |
| `LocalDate`, `LocalTime`, `LocalDateTime`, `DayOfWeek`, `Month` | `kotlinx.datetime.*` |
| `LocalDate.of(y, m, d)` | `LocalDate(y, m, d)` |
| `LocalDate.now()` / `LocalTime.now()` | `localDateNow()` / `localTimeNow()`, or `LisbonTime.today()` |
| `ZoneId.of("Europe/Lisbon")` | `TimeZone.of("Europe/Lisbon")` (`LisbonTime.zone`) |
| `ZonedDateTime` | `LocalDateTime` + the `TimeZone` (`instant.toLocalDateTime(zone)`, `ldt.toInstant(zone)`) |
| `date.atStartOfDay(zone).toInstant()` | `date.atStartOfDayIn(zone)` |
| `date.plusDays(n)`, `minusDays`, `plusWeeks`, `plusMonths`, `isBefore`, `isAfter`, `monthValue`, `lengthOfMonth()`, `withDayOfMonth()` | Same names (`platform/Time.kt`) |
| `date.dayOfMonth` | `date.day` |
| `dayOfWeek.value` | `dayOfWeek.value` (`platform/Time.kt`) or `isoDayNumber` |
| `ChronoUnit.DAYS.between(a, b)` | `a.daysUntil(b)` |
| `DateTimeFormatter.ofPattern("HH:mm")` | `time.hhmm()` |

`toString()` of `LocalDate`, `LocalTime`, `LocalDateTime` and `Instant` gives the same
ISO text as java.time, so stored strings and JSON stay identical.

### Platform services

These are `expect` declarations with an Android and an iOS `actual`:

- `healthGateway(context)`: Health Connect / HealthKit (`health/HealthGateway.kt`).
- `SyncScheduler`: WorkManager / BGTaskScheduler (`sync/SyncScheduler.kt`).
- `Notifier` and `ReminderAlarms`: notifications now and at a time (`notify/Notices.kt`).
- `NasHttp.client(...)`: Ktor with OkHttp on Android and URLSession on iOS. Both trust a
  self-signed certificate only for the configured NAS host.
- `plainHttpClient(...)`: the same engines with no host lock, for public files (the exercise
  GIFs on GitHub). Never use it for the NAS.
- `AnimatedGifFile(...)`: plays a GIF from a file on the phone (Coil on Android, Skia on iOS).

## Tests

Tests use `kotlin.test` (`@Test`, `@BeforeTest`, `@AfterTest`, `assertEquals(expected, actual)`).
Use `useFakeFileSystem()` / `restoreFileSystem()` from `com.myself.app.testing` in place of
JUnit's `TemporaryFolder`. The NAS client is tested with Ktor's `MockEngine`.
