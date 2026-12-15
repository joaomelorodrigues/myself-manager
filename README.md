# Myself

A personal app for one person's Android phone, iPhone and Galaxy Watch. It is a skeleton with modules installed in it. Each module keeps its data on the phone and can keep a copy on a Synology NAS, or on the [Myself Server](#myself-server), the app's own server, where a part of it can be shared with other people. The app is in no store: Android sideloads the APK, and the iPhone installs from Xcode.

It is one Kotlin Multiplatform project. Android and iOS share a Compose Multiplatform UI, and the watch has a Wear OS app. Where code goes: [docs/MULTIPLATFORM.md](docs/MULTIPLATFORM.md).

## Modules

**Today** shows a card for each module that is on, and a card opens its module. **Settings → Modules** turns modules on or off and orders them. A module's ⚙ (on its page, or beside its switch) opens its own settings: its reminders and, if it keeps a copy on the NAS, its **NAS** group. **Settings** holds only what belongs to the whole app: the profile, the modules, notifications and the backup.

| Module | What it does | On the NAS, below the base folder |
| --- | --- | --- |
| Health | Sleep, activity, heart and body, from Health Connect (Android, where Samsung Health syncs) or Apple Health, and the food an assistant logged | None now: on the [Myself Server](#myself-server), a Europe/Lisbon day each, and a day's food each. `Samsung Health/` and `Food Log/` stay there as an archive |
| Workout | Your plan, built from a catalogue of 1,324 exercises; the workout player, history, Progress and the watch | None now: on the [Myself Server](#myself-server), a finished session each. `Workouts/` stays there as an archive |
| Meal Planner | Your own recipe box, filled from any recipe page's address; the week's meals; groceries by aisle; the pantry; cooking with the screen on and timers from the steps. Android shares into it (**Share → Myself**). It can be a household's, shared with the people you cook and shop with | None now: on the [Myself Server](#myself-server). `Meal Planner/meal_planner.json` stays there as an archive |
| Mind | Today's session and exercises | None now: on the [Myself Server](#myself-server), a day's scores each. `Mind/` stays there as an archive |
| Tasks | Projects, deadlines and what's to do | None now: on the [Myself Server](#myself-server). `Tasks/tasks.json` stays there as an archive |
| Lists | Checklists, and collections (films, series, anime, books, games, albums) with records from public sites. Android shares into it (**Share → Myself**). A list can be shared with other people | None now: on the [Myself Server](#myself-server). `Lists/lists.json` stays there as an archive |
| Network | People and contacts | — |

A module that is off loses its card, page, reminders and syncs, but nothing is deleted. What a module keeps stays in the backup, on or off. When more than one module that takes shares is on (Lists, Meal Planner), **Share → Myself** asks which one keeps it.

Meal Planner reads a recipe page the way search engines do: its schema.org JSON-LD (what WordPress's recipe plugins, the BBC, NYT Cooking and most Portuguese sites publish), else its microdata. A page with neither opens the editor with its title and photo. Ingredient lines are read in English and Portuguese ("1½ cups flour", "200 g de farinha") so a recipe scales and the same thing from two recipes adds up on the grocery list.

Each Health day has every record of that Lisbon day, with its unit and source app. That covers steps, distance, calories, exercise sessions, heart rate, resting heart rate, HRV, sleep, weight, body fat, lean mass, height, SpO₂, blood pressure, respiratory rate, nutrition and hydration. A `summary` of the day comes with them.

## NAS

- **Each module has its own NAS:** address, DSM account, base folder (default `/Myself`), device name, and whether to trust the NAS's own certificate (for that host only). **Same as …** copies another module's.
- **Sign-in:** with DSM 2-step verification, the first sign-in asks for a code once per account. The phone then keeps DSM's device id, in the Android Keystore or the iOS Keychain.
- **Syncs:** they run every 6 hours and around 06:00 Europe/Lisbon. What can't be sent waits on the phone until an upload works.
- **Problems:** a problem shows on that module's card on Today.
- **The NAS group:** each module's has **Send now**, **Test connection**, alerts, and the module's history (its last 50 runs).

### File Station

Meal Planner, Tasks and Lists used to keep their whole file on the NAS, in sync both ways, and Workout, Mind and Health a file per session or day. They are on the [Myself Server](#myself-server) now: each took its files there one last time, and they stay as an archive.

What File Station needs, found by trial:

- Use the version `SYNO.API.Info` reports (2 or 3).
- Put `api`, `version`, `method` and `_sid` on the query string only.
- Send the multipart body as exactly `path`, `create_parents=true`, `overwrite`, then the file. The overwrite value is `overwrite` on version 3 and `true` on version 2.
- Send the path raw, spaces included.
- On a bare 400 or 401, try once more with the other version.

## Myself Server

The Myself Server is the app's own server: Ktor, PostgreSQL, Keycloak and MinIO (the files, over S3) in Docker, reached through the VPN ([apps/server/README.md](apps/server/README.md)). Every module that keeps data is on it: Lists, Tasks, Meal Planner, Mind, Workout and Health.

- **Each module has its server** in its **Server** group, in place of the NAS group: the address, and **Sign in**, which opens Keycloak in the system browser (where someone new can also register). One sign-in serves every module on that server.
- **HTTPS over the VPN:** Keycloak has a certificate from the server's own CA, with no domain. Each phone installs the CA once, from `http://<NAS>:4010/ca.crt`. The invite's page links to it too.
- **What it keeps:** each list and each item, each project and each task, each recipe, planned meal, grocery and pantry item, is an entry of its own. Two phones (or two people) that change different ones never undo each other; for the same one, the later change stays. A drag sends only the thing dragged: its place is its own.
- **When it syncs:** as the app comes to the front, 2 seconds after a change, live while the app is open, as it goes to the back, with the 6-hourly runs, and with **Sync now**. Without the VPN, what changed waits on the phone, without an alert.
- **Records:** a module that keeps records (Mind's days, Workout's sessions, from the phone or the watch) sends each once, to the person's own space; off the VPN it waits on the phone. The first time, everything the phone has goes up. A phone with none (new, or reset) gets them back.
- **Health:** every sync sends today and yesterday from Health Connect or Apple Health, and brings the food an assistant logged since the last time. Its Server group can also send past days (7, 30, 90, 365 or all of them), leaving out the days sent already. On Android, **All** runs as a foreground job that picks up again after it is killed, and sends as it goes. Health's page asks the server for the days the phone no longer has.
- **An assistant:** Claude Code (or another MCP client) reaches Myself through the server's MCP, `/mcp`. It reads and searches every module, and adds tasks, list items and recipes. It logs the day's food in Health and changes entries in the shape each module writes them. It signs in as you in the browser and has your roles. To add it, see [apps/server/README.md](apps/server/README.md#the-mcp).
- **Coming from the NAS:** the first time, a module takes the NAS's host at port 4010 as its server, and its file (or its records' files) on the NAS one last time. The files stay there as an archive. Signing in is all that's left to do.
- **Sharing a list:** **Share…** in the list's menu puts it in a space of its own on the server. An invite is a link, with its QR code, for an **Editor** (changes it) or a **Viewer** (only sees it). The link opens Myself; **Join a shared list** in Lists' menu takes it pasted. An owner changes roles and removes people, and **Stop sharing** leaves the list theirs alone. Anyone else can **Leave**, with a copy of their own or without.
- **Sharing Meal Planner:** as with a family in Paprika, all of Meal Planner can be a household's. **Share Meal Planner…** in its people menu puts what you have into a household on the server, and the people you invite plan, shop and cook from it with you. You are in one household at a time. Someone who joins sets their own Meal Planner aside, and **Bring my recipes** copies theirs in. Leaving brings their own back, with a copy of the household's recipes if they like; **Stop sharing** leaves the owner with what the household had. What you tick while cooking stays on your phone.

## Galaxy Watch

The watch app runs on Wear OS (built for the Galaxy Watch6 Classic). Its main list shows the modules that have a side on the watch and are on on the phone, in the phone's order. For now that is Workout. While a workout is under way and the app is in front, the screen stays on.

The phone and the watch talk through the Wearable Data Layer:

- **Modules:** the phone publishes the modules that are on at `/myself/modules`.
- **Plan:** it sends the plan at `/myself/workout/plan`, with the exercise animations as assets of `/myself/workout/gifs`. A workout at the gym needs neither the phone nor the internet.
- **Finished workouts:** each comes back at `/myself/workout/session/<date>_<day>`. The phone saves it and sends it to Workout's server.

## Install

**Android phone**

1. In Samsung Health, turn on sync to Health Connect.
2. Build and install the app:

   ```bash
   ./gradlew :app:assembleDebug
   adb install -r apps/android/build/outputs/apk/debug/app-debug.apk
   ```

3. With the VPN on, install the server's certificate: open `http://<NAS>:4010/ca.crt` in Chrome, then install it in Android's settings as a CA certificate ([how](apps/server/README.md#keycloak-on-https)). Signing in needs it.
4. Open Myself. The first run asks for your profile and your modules. Then, in a module's settings, set its server and **Sign in**.
5. In Health's settings, tap **Review permissions** and allow every type, including history and background read.
6. Tap **Allow in the background** in a module's Server group, so Android doesn't hold the syncs back.

Keep the same signing key for every update. A new key means uninstalling, which deletes whatever is still waiting on the phone.

**Watch**

The watch app must have the phone's `applicationId` (`com.myself.app`) and the phone's signing key, or the Data Layer keeps them apart.

- If the phone runs a debug build, build the watch with `./gradlew :wear:assembleOptimized` (release code, debug key).
- If the phone runs a release build, use `:wear:assembleRelease`.

To install:

1. On the watch, go to **About watch → Software information** and tap **Software version** five times.
2. In **Developer options**, turn on **ADB debugging** and **Debug over Wi-Fi**, then tap **Pair new device**.
3. Run:

   ```bash
   adb pair <ip>:<pairing port>          # with the code the watch shows
   adb connect <ip>:<port>
   adb push apps/wear/build/outputs/apk/optimized/wear-optimized.apk /data/local/tmp/myself.apk
   adb shell pm install -r /data/local/tmp/myself.apk
   adb shell am start -n com.myself.app/com.myself.wear.MainActivity
   ```

- **The port changes:** the watch turns Debug over Wi-Fi off when its screen sleeps, and turns it back on with a new port. `dns-sd -L <name> _adb-tls-connect._tcp local.` gives the current port; the name comes from `adb mdns services`.
- **Don't launch with `monkey`:** it leaves auto-rotate on, and Wear OS has no setting to turn it off.

**iPhone**

1. Open `apps/ios/iosApp.xcodeproj`. It is generated from `apps/ios/project.yml` (`cd apps/ios && xcodegen generate`).
2. Pick your team under **Signing & Capabilities**. A free Apple ID gives a 7-day install; the paid developer program gives a year.
3. Choose the iPhone and **Run**.
4. In the app, go to Health's settings → **Apple Health** → **Review permissions** and allow every type.

What differs from Android:

- iOS decides when background syncs run, and doesn't run them after a force-quit.
- Apple Health can't be read while the phone is locked.
- Apple Health stores HRV as SDNN, so `heartRateVariabilityRmssd` stays empty.
- There is no share extension.

## Build and test

You need JDK 17 or newer, Android SDK platform 37.2 and build-tools 37. For iOS you also need a recent Xcode; the app targets iOS 17.

```bash
echo "sdk.dir=$HOME/Library/Android/sdk" > local.properties
./gradlew testAndroidHostTest        # every module's tests on the JVM, with Robolectric UI tests and screenshots
./gradlew iosSimulatorArm64Test      # the common tests in the iOS simulator
./gradlew :wear:core:testDebugUnitTest :modules:workout:wear:testDebugUnitTest   # the watch
./gradlew :app:assembleRelease       # the release APK
```

Screenshots go to each module's `build/outputs/roborazzi`.

| Path | What |
| --- | --- |
| `apps/android/` | The Android app (`:app`). |
| `apps/ios/` | The Xcode project. |
| `apps/shared/` | The list of modules (`AppModules.kt`), the iOS entry point and the tests of the whole app (`:shared`). It builds the iOS framework. |
| `apps/wear/` | The watch app (`:wear`). `apps/wear/core/` is its skeleton: the main list and `WatchModule`. |
| `apps/server/` | The Myself Server (`:server`) and its Docker stack: [apps/server/README.md](apps/server/README.md). |
| `apps/site/` | The landing page (`apps/site/public/`) and how it is published: [apps/site/README.md](apps/site/README.md). |
| `libs/core/` | The skeleton: Today, Settings, the server and the NAS, the backup, reminders and the module interface, with their Android and iOS parts (`:core`). It imports no module. |
| `libs/sharelink/` | What the app and the server exchange (`:sharelink`). |
| `libs/wearlink/` | What the phone and the watch exchange (`:wearlink`). |
| `libs/testing/` | What the tests share: a fake NAS and server, and an in-memory file system (`:testing`). |
| `modules/<name>/` | One Gradle module per module. `workout/wear/` is Workout's side on the watch. |
| `build-logic/` | The `myself.module` Gradle plugin every module is built with. |
| `tools/catalog/` | The script that builds Workout's exercise catalogue. |

The Gradle names stay short (`:app`, `:core`, `:server`): `settings.gradle.kts` says which folder each one is in.

**Release key.** Release builds run R8 and ship only `arm64-v8a`. To sign them, make a keystore once:

```bash
mkdir -p keystore
keytool -genkeypair -v -keystore keystore/health-sync-release.jks -alias healthsync \
  -keyalg RSA -keysize 2048 -validity 10000
```

Then copy `keystore.properties.example` to `keystore.properties` and fill it in. Neither file goes into git, nor does `local.properties`. Without a keystore, release builds come out unsigned; use `assembleDebug` instead.

## Older versions

Until December 2026, the app's files, folders, settings and ids had Portuguese names. They are moved, or read as they are, the first time they are used. That covers the phone's files, old backups, the NAS folders (`Treinos`, `Mente`, read as they are when Workout and Mind take them to the server) and the watch's paths. The code that does it is in:

- `libs/core/.../migration/`
- each module's `migration/`
- `modules/workout/wear/.../LegacyNames.kt`

The notification channels have new ids, so a custom sound goes back to the default once.

Nutrition (a fixed meal plan, its recipes and fasting) was removed in December 2026: Meal Planner took its place. The first time the app opens without it, it clears what Nutrition left on the phone: its files, preferences, NAS settings, reminders, alarms and notification channels (`libs/core/.../migration/RemovedModules.kt`). Its folders on the NAS (`Nutrition`, `Nutricao`) are left as they are, and an old backup's `nutri` field is ignored.

## Licence and credits

The code is under the [MIT licence](LICENSE). It doesn't cover what others made:

- Exercise animations and thumbnails are © Gym visual (https://gymvisual.com/).
- Exercise names and steps come from the [exercises-dataset](https://github.com/hasaneyldrm/exercises-dataset) (MIT).
- Plus Jakarta Sans is under the SIL Open Font License 1.1.

## Not covered by the tests

Check these by hand on the real devices:

- the permission screens
- a live File Station upload
- Samsung Health writing into Health Connect
- Apple Health data and background refresh
- the first exercise animation downloaded from GitHub
- the Lists sites (tried once by hand)
- Meal Planner on real recipe sites (the parser is tested with saved pages)
- **Share → Myself**
