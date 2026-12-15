# Multiplatform code guide

Myself is one Kotlin Multiplatform project with a Compose Multiplatform UI for Android and iOS, and a Wear OS app for the watch. This page covers where code goes, how modules plug in, and what replaces Android-only APIs in common code.

## Layout and dependencies

| Path | What lives there |
| --- | --- |
| `libs/core/` | The skeleton: the app shell (Today, Settings, onboarding), the theme, the NAS client and its syncs, settings and the backup, reminders, the module interface and old names (`migration/`). Android parts are in `androidMain` (Health Connect, WorkManager, AlarmManager), iOS parts in `iosMain` (HealthKit, BGTaskScheduler, Keychain). Its `Res` (`com.myself.app.resources`) holds the font and the icons shared by several modules. |
| `modules/<name>/` | One Gradle module per module: `vitals` (Health), `workout`, `meals` (Meal Planner), `mind`, `tasks`, `lists`, `network`. Code is in `com.myself.app.<name>`, old names in `migration/`, and its own icons and files in `composeResources/` with its own `Res`. `workout/wear/` is Workout's side on the watch. |
| `apps/shared/` | `appModules` (`AppModules.kt`), the one place that names the modules. Also the iOS entry point (`MainViewController`, `IosApp`) and the tests of the whole app. |
| `apps/wear/` | The watch app (`MainActivity` installs the watch modules). `apps/wear/core/` is its skeleton. |
| `libs/wearlink/` | What the phone and the watch exchange, used by both. |
| `libs/sharelink/` | What the app and the server exchange, used by both. |
| `apps/android/`, `apps/ios/` | The Android app and the Xcode project. |
| `apps/server/`, `apps/site/` | The Myself Server and the landing page. |
| `build-logic/` | The `myself.module` plugin: how each module is built and tested. |
| `libs/testing/` | Test helpers: an in-memory file system, a health store, `FakeModule`. |

The compiler enforces the dependency rules:

- `:core` depends on no module.
- A module depends on `:core` (with `api`) and only on the modules its build file names:
  - `vitals` → `workout`
  - `mind` → `network`
  - `workout` → `:wearlink`
- `:shared` depends on all of them.

Shared UI pieces live in `:core`, so a module never has to import another: `ui/theme/ListParts.kt`, `ui/theme/HomeItem.kt` and `ui/SettingsParts.kt`.

**A new module** needs four things:

- a folder under `modules/` whose build file applies `myself.module`
- an `include` in `settings.gradle.kts`
- a dependency in `:shared`
- its object in `appModules`

The onboarding and Settings → Modules pick it up by themselves.

After moving or deleting a resource, run `./gradlew clean` once. The copy tasks leave the old file in `build/`, where it still ships.

Package names stay `com.myself.app.*`, so WorkManager jobs, receivers, preference files and files on disk carry over.

## Modules

A module implements `AppModule` (`com.myself.app.modules`). `installModules()` puts `appModules` into `Modules.all` as the app starts (`HealthSyncApp.onCreate`, `IosApp.onLaunch`, or a test's `TestApp`). Reading `Modules.all` before that is an error. The shell, Settings and the backup only go through the interface:

| Member | Used for |
| --- | --- |
| `id`, `title`, `summary`, `icon`, `tint` | Its switch in Settings → Modules. Never change `id`: it keys the switch, the order and the module's prefs. |
| `HomeCard(open)` | Its card on Today, the way into it. |
| `Screen(onClose, onSettings)` | Its page: an X back to Today, and a ⚙ if `hasSettings`. |
| `hasSettings`, `Settings()` | Its settings page: reminders, and the NAS group (`ModuleNasSettings`) if it has `nas`. |
| `todayRows()` | Its lines in **Your day**, or null. |
| `note()` | A short toast (Workout's "plan changed"). |
| `controller()` | Its live side (`ModuleController`): `receiveShared` when `takesShares`, `reload` after a backup import, and `dismissNote`. With several modules that take shares on, the shell asks which one gets a share. |
| `reminders` | Its `ModuleReminder`s. `ReminderScheduler.reschedule` plans them all, and cancels those of modules that are off. |
| `backup` | Its `BackupSection`: its own field in the backup, with old keys and upgrades. Kept whether the module is on or off. |
| `AppEffects(open)` | What it does while the app is open, such as `AppEvents` (a reminder tapped, a workout from the watch). |
| `nas` | Its `ModuleNas`: its part of a sync, **Send now**, its folder, Health's whole history, and older folder names. |

`ModuleSwitches` keeps which modules are off; every module is on until turned off. `ModuleOrder` keeps the order, and `modulesOn()` gives the modules that are on, in that order.

## NAS

**Each module has its own NAS settings.** They live in `SettingsRepository(context, moduleId)`, one encrypted file per module (`nas_settings_<id>`). The first read takes the single NAS of older phones.

**Trust is per account.** DSM's device id is kept in `NasTrust`, by address and user, so modules on the same account share it. `signInToNas(context, moduleId, code)` signs in with one module's NAS.

**The skeleton runs the syncs.** `SyncScheduler`, `SyncRunner` and the log are in the skeleton:

- `SyncRunner` runs `ModuleNas.sync` for each module that is on and keeps a copy (`keepsNasCopy`), and merges the outcomes.
- `SyncRunner(context, only = id)` is a module's **Send now**.

**A module reads and writes its folder** with `withModuleNas(context, module, folder) { session -> … }`. It handles:

- opening and closing the session;
- the folder renames;
- skipping when the NAS isn't set up, or the module is off or keeps no copy;
- recording failures in `NasProblems`.

A connection failure is shared by every module on that account. A sign-in that works clears it for all of them (`connectionWorks`). Any other failure belongs to the module alone.

**A module whose data is one JSON file can keep it in sync both ways** with `NasJsonFile`. No module does any more: Meal Planner, Tasks and Lists moved to the Myself Server, and `NasToServer` uses theirs to take the NAS's last copy. It has:

- its folder and file name;
- its store's read and write;
- when the phone's copy last changed;
- what counts as empty;
- a line to describe it.

`syncJsonFile` decides what a sync does: the side that changed wins; when both did, the newer `updatedAt`, with the other kept beside it as a `.conflict-` file. A copy taken from the NAS is written to the store and announced in `ModuleData.changes`. The module's view model reads it again, keeping the page where it is. `NasJsonFiles` syncs these files as the app comes to the front and goes to the back (`AppShell`). Their NAS group says **Sync now** instead of **Send now**.

**A module on the Myself Server** has a `server` in place of its `nas` (`libs/core/.../server/`). A document module (Lists, Tasks, Meal Planner) uses `DocumentServer`: an `EntrySource` per space says what the phone has as entries and takes what the server sends, and `EntrySync` keeps the two the same, entry by entry. A module that shares gives it a `ModuleSharing` (the kind of space, what the phone keeps, what goes when a space does); `SharePage` and `JoinDialog` are the same for every module. A save calls `ServerSyncs.saved`, and the page puts only its own changes onto the file as a sync left it (`mergeById`). What a finger orders keeps a place of its own (`ranked`, in `Ranks.kt`), so a drag sends one change. `NasToServer` takes the NAS's last copy once, before the first sync. A module that keeps records (Mind, Workout, Health) uses `RecordServer`: `record` puts a record in its `RecordQueue` (a file each, in `server/<module>/queue/`), a sync sends what waits, and a phone with none gets them back (`restoreRecords`); `NasToServer.moveRecords` queues its files on the NAS once. Health reads its days into the queue itself (`HealthDays`), brings the food down after each send (`RecordServer`'s `after`, with the entries feed asked for one collection), and its page reads a missing day with `ServerClient.entry`. Meal Planner keeps a household's file beside the person's own and shows whichever is in use (`MealsStore.active`); its `ModuleSharing` takes one household at a time (`cantJoin`).

**What an assistant may write** through the server's MCP is in `EntrySchemas` (`:sharelink`): a JSON Schema per module and collection. Each module's `*SchemaTest` checks that its own entries fit it with every field, so a field added to a module goes into its schema too.

**Problems show on the module.** Its card shows the problem with `HomeItem(problem = nasProblem(this))`, and so does its NAS group (`ModuleNasSettings`).

**Where the NAS code is.** No module keeps anything on the NAS now: what is left is the skeleton's, and `NasToServer`, which takes each module's files there once.

## The watch

The watch app has the same shape. `:wear:core` is its skeleton:

- `WatchModule`
- `WatchShell`, the main list
- `PhoneModules`
- the theme

A module's side on the watch is a Gradle module inside the module's folder (`:modules:workout:wear`) that implements `WatchModule`:

| Member | Used for |
| --- | --- |
| `id`, `title`, `icon` | Its row on the main list. |
| `status()` | The row's second line. |
| `route`, `screens(nav)` | Its screens. |
| `AppEffects(nav)` | What it does while the app is open. |
| `init(context)` | Its setup when the app starts. |

The phone's shell publishes the ids of the modules that are on (`WatchModulesLink`, the data item `/myself/modules`). `WatchModulesService` answers when the watch asks. The watch lists the modules it has, in the phone's order.

Use `watchViewModel()` for a module's view model: it is shared by the module's screens and its row on the main list.

## Checking that common code is really common

`compileAndroidMain` builds common code for the JVM, so `java.*` and `String.format` still compile there. Catch them with:

```bash
./gradlew :core:compileCommonMainKotlinMetadata          # the skeleton's common code
./gradlew :modules:lists:compileCommonMainKotlinMetadata # one module's
./gradlew :shared:compileKotlinIosSimulatorArm64         # full iOS compile
./gradlew iosSimulatorArm64Test                          # common tests in the iOS simulator
```

## Replacing Android and JVM APIs

The helpers are in `com.myself.app.platform`.

| Android / JVM | Common code |
| --- | --- |
| `Context`, `LocalContext.current`, `applicationContext` | `PlatformContext`, `LocalPlatformContext.current`, `appContext` |
| `filesDir`, `File(root, "x")` | `filesPath` (okio `Path`), `root / "x"`. `exists()`, `readText()`, `writeText()` and the rest are extensions in `platform/Files.kt` |
| `getSharedPreferences`, `EncryptedSharedPreferences` | `preferences(name)`, `securePreferences(name)` (the Keychain on iOS) |
| `AndroidViewModel(app)` | `ViewModel()` taking a `PlatformContext`; `viewModel { X(context.appContext) }` |
| `Dispatchers.IO` | the same, with `import kotlinx.coroutines.IO` |
| `@Synchronized` | `SynchronizedObject` + `synchronized(lock) { }` (atomicfu) |
| `R.drawable.x`, androidx `painterResource` | `Res.drawable.x`, `org.jetbrains.compose.resources.painterResource` |
| `assets.open(…)` | the module's files object (`WorkoutFiles`) |
| `BackHandler` | `PlatformBackHandler` |
| `CreateDocument` / `OpenDocument` | `rememberDocumentSaver` / `rememberDocumentOpener` |
| `RequestPermission(POST_NOTIFICATIONS)` | `rememberNotificationPermissionRequest` |
| Settings intents (notifications, exact alarms, battery) | `openNotificationSettings`, `openExactAlarmSettings`, `openBatteryOptimizationSettings` |
| `Intent(ACTION_DIAL / SENDTO)`, `Uri.encode` | `openUri(context, "tel:…")`, `uriEncode` |
| `Vibrator` | `context.vibrate(millis)` |
| `elapsedRealtime()`, `currentTimeMillis()` | `elapsedRealtimeMillis()`, `currentTimeMillis()` |
| `UUID.randomUUID()` | `randomUuid()` |
| `Normalizer`, `"%.1f"`, `"%02d"` | `stripAccents`, `formatFixed(x, 1)`, `pad2(n)` |
| `HealthConnectGateway` | `healthGateway(context)` |
| a GIF through Coil | `AnimatedGif("files/gifs/x.gif")`, `AnimatedGifFile(path)` |
| `HttpClient(OkHttp)` for a public URL | `plainHttpClient { }`. The NAS uses `NasHttp.client`, which trusts a self-signed certificate only for the NAS host; never use `plainHttpClient` for the NAS. |

`java.time` becomes `kotlinx-datetime` and `kotlin.time`:

| java.time | Common |
| --- | --- |
| `Instant`, `Duration` | `kotlin.time.Instant`, `kotlin.time.Duration` |
| `LocalDate`, `LocalTime`, `LocalDateTime`, `DayOfWeek` | `kotlinx.datetime.*` |
| `LocalDate.now()`, `LocalTime.now()` | `localDateNow()`, `localTimeNow()`, or `LisbonTime.today()` |
| `ZoneId.of("Europe/Lisbon")` | `LisbonTime.zone` |
| `ZonedDateTime` | `LocalDateTime` + the `TimeZone` |
| `atStartOfDay(zone).toInstant()` | `atStartOfDayIn(zone)` |
| `plusDays`, `minusDays`, `isBefore`, `lengthOfMonth()`… | the same names (`platform/Time.kt`) |
| `dayOfMonth` | `day` |
| `ChronoUnit.DAYS.between(a, b)` | `a.daysUntil(b)` |
| `ofPattern("HH:mm")` | `time.hhmm()` |

`toString()` gives the same ISO text as java.time, so stored strings and JSON don't change.

## Tests

Each test lives in the Gradle module of the code it checks:

- **Unit tests** go in `src/commonTest`. They run on the JVM and in the iOS simulator.
- **Robolectric UI tests and Roborazzi screenshots** go in `src/androidHostTest`. Screenshots are written to `build/outputs/roborazzi`.
- **A module's tests** install only that module, with a `FakeModule` for any it doesn't depend on.
- **The whole app** is tested in `:shared`.

The tests use `kotlin.test`. Use `useFakeFileSystem()` and `restoreFileSystem()` instead of `TemporaryFolder`, and Ktor's `MockEngine` for the NAS.
