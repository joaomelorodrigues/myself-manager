# Myself Manager

A personal app for one person's Android phone, iPhone and Galaxy Watch. It is a skeleton with modules installed in it. Each module keeps its data on the phone and on the [Myself Manager Server](#myself-manager-server), the app's own server, where a part of it can be shared with other people. The app is in no store: Android sideloads the APK, and the iPhone installs from Xcode.

It is one Kotlin Multiplatform project. Android and iOS share a Compose Multiplatform UI, and the watch has a Wear OS app. Where code goes: [docs/MULTIPLATFORM.md](docs/MULTIPLATFORM.md).

## Modules

**Today** shows a card for each module that is on, and a card opens its module. The ones with nothing for today are small tiles under the others. **+**, bottom right, keeps something without opening its module first: a task ("Call Rita tomorrow" sets the date), a grocery, a recipe page, a list item. **Settings → Modules** turns modules on or off and orders them. A module's ⚙ (on its page, or beside its switch) opens its own settings: its reminders and, if it keeps its data on the Myself Manager Server, its **Sync** group. **Settings** holds only what belongs to the whole app: the account, the profile, the modules, the colour (five accents; the watch follows) and the backup.

| Module | What it does | On the [Myself Manager Server](#myself-manager-server) |
| --- | --- | --- |
| Health | Sleep, activity, heart and body, from Health Connect (Android, where Samsung Health syncs) or Apple Health, and the food an assistant logged | A Europe/Lisbon day each, and a day's food each |
| Workout | Your plan, built from a catalogue of 1,324 exercises; the workout player, history, Progress and the watch | A finished session each, and each workout of the plan |
| Meal Planner | Your own recipe box, filled from any recipe page's address; the week's meals; groceries by aisle; the pantry; cooking with the screen on and timers from the steps. Android shares into it (**Share → Myself Manager**). It can be a household's, shared with the people you cook and shop with | Each recipe, meal, grocery and pantry item |
| Mind | Today's session and exercises | A day's scores each |
| Tasks | Projects, deadlines and what's to do | Each project and task |
| Lists | Checklists, and collections (films, series, anime, books, games, albums) with records from public sites. Android shares into it (**Share → Myself Manager**). A list can be shared with other people | Each list and item |
| Network | People and contacts | — (only on the phone) |

A module that is off loses its card, page, reminders and syncs, but nothing is deleted. What a module keeps stays in the backup, on or off. When more than one module that takes shares is on (Tasks, Lists, Meal Planner), **Share → Myself Manager** asks which one keeps it.

Meal Planner reads a recipe page the way search engines do: its schema.org JSON-LD (what WordPress's recipe plugins, the BBC, NYT Cooking and most Portuguese sites publish), else its microdata. A page with neither opens the editor with its title and photo. Ingredient lines are read in English and Portuguese ("1½ cups flour", "200 g de farinha") so a recipe scales and the same thing from two recipes adds up on the grocery list.

Each Health day has every record of that Lisbon day, with its unit and source app. That covers steps, distance, calories, exercise sessions, heart rate, resting heart rate, HRV, sleep, weight, body fat, lean mass, height, SpO₂, blood pressure, respiratory rate, nutrition and hydration. A `summary` of the day comes with them.

## Myself Manager Server

The Myself Manager Server is the app's own server: Ktor, PostgreSQL, Keycloak and MinIO (the files, over S3) in Docker ([apps/server/README.md](apps/server/README.md)). Every module that keeps data is on it: Lists, Tasks, Meal Planner, Mind, Workout and Health. It runs in the Myself Manager platform, one Docker Compose stack with the website, which anyone can run on their own server ([platform/README.md](platform/README.md)).

- **One account for the app** in **Settings → Account**: **Create account** or **Sign in** opens Keycloak in the system browser, on Myself Manager Cloud or on another server, and puts every module there. A module can still have a server of its own: its settings → **Sync** → **More**.
- **HTTPS only:** the app signs in and syncs only on HTTPS, with the certificates the phone already trusts. Plain HTTP is allowed only for `localhost` and an emulator's `10.0.2.2`, for development.
- **What it keeps:** each list and each item, each project and each task, each recipe, planned meal, grocery and pantry item, is an entry of its own. Two phones (or two people) that change different ones never undo each other; for the same one, the later change stays. A drag sends only the thing dragged: its place is its own.
- **When it syncs:** as the app comes to the front, 2 seconds after a change, live while the app is open, as it goes to the back, with the 6-hourly runs, and with **Sync now**. Offline, what changed waits on the phone, without an alert.
- **Records:** a module that keeps records (Mind's days, Workout's sessions, from the phone or the watch) sends each once, to the person's own space; offline it waits on the phone. The first time, everything the phone has goes up, and it gets back what it lacks; so does a phone with none (reset). After that, each time it sends, it first takes what another phone sent, so a day of Mind done on two phones keeps both.
- **The workout plan:** each workout of it is an entry of its own, the same on every phone. A phone with a plan of its own that signs in to an account that has one keeps the account's, with its own workouts added at the end.
- **Health:** every sync sends today and yesterday from Health Connect or Apple Health, and brings the food an assistant logged since the last time. Its Sync group can also send past days (7, 30, 90, 365 or all of them), leaving out the days sent already. On Android, **All** runs as a foreground job that picks up again after it is killed, and sends as it goes. Health's page asks the server for the days the phone no longer has.
- **Health asks first:** nothing of Health goes to the server until **Send my health data** is on in its Sync group, for that server and that account.
- **Deleting the account:** **Delete account** in **Settings → Account** deletes the sign-in and everything only that person had on the server. What they shared stays with the others, and what is on the phone stays on it.
- **An assistant:** Claude, ChatGPT, Cursor or any other MCP client reaches Myself Manager through the server's MCP, `/mcp`. It reads and searches every module, and adds tasks, list items and recipes. It logs the day's food in Health and a finished workout, puts workouts in the plan from the exercise catalogue, and changes entries in the shape each module writes them. It signs in as you in the browser and has your roles. To add it, see [apps/server/README.md](apps/server/README.md#the-mcp).
- **Sharing a list:** **Share…** in the list's menu puts it in a space of its own on the server. An invite is a link, with its QR code, for an **Editor** (changes it) or a **Viewer** (only sees it). The link opens Myself Manager; **Join a shared list** in Lists' menu takes it pasted. An owner changes roles and removes people, and **Stop sharing** leaves the list theirs alone. Anyone else can **Leave**, with a copy of their own or without.
- **Sharing Meal Planner:** as with a family in Paprika, all of Meal Planner can be a household's. **Share Meal Planner…** in its **…** menu puts what you have into a household on the server, and the people you invite plan, shop and cook from it with you. You are in one household at a time. Someone who joins sets their own Meal Planner aside, and **Bring my recipes** copies theirs in. Leaving brings their own back, with a copy of the household's recipes if they like; **Stop sharing** leaves the owner with what the household had. What you tick while cooking stays on your phone.

## Galaxy Watch

The watch app runs on Wear OS (built for the Galaxy Watch6 Classic). Its main list shows the modules that have a side on the watch and are on on the phone, in the phone's order. For now that is Workout. While a workout is under way and the app is in front, the screen stays on.

The phone and the watch talk through the Wearable Data Layer:

- **Modules:** the phone publishes the modules that are on at `/myself-manager/modules`.
- **Plan:** it sends the plan at `/myself-manager/workout/plan`, with the exercise animations as assets of `/myself-manager/workout/gifs`. A workout at the gym needs neither the phone nor the internet.
- **Finished workouts:** each comes back at `/myself-manager/workout/session/<date>_<day>`. The phone saves it and sends it to Workout's server.

## Install

**Android phone**

1. In Samsung Health, turn on sync to Health Connect.
2. Build and install the app:

   ```bash
   ./gradlew :app:assembleDebug
   adb install -r apps/android/build/outputs/apk/debug/app-debug.apk
   ```

3. Open Myself Manager. The first run offers an account, then asks for your name and your modules, and, with Health on, for what its protein and calorie targets need (they are asked for when Health is turned on later, too). The account is optional: on Myself Manager Cloud, or on another server (the platform's `API_URL`, such as `https://api.example.com`). Signed in there, every module goes on it, and an account already in use skips the questions. Skipped, a module's settings have it under **Server**.
4. In Health's settings, tap **Review permissions** and allow every type, including history and background read.
5. Tap **Let it sync in the background** in **Settings → Account**, so Android doesn't hold the syncs back.

Keep the same signing key for every update. A new key means uninstalling, which deletes whatever is still waiting on the phone.

**Watch**

The watch app must have the phone's `applicationId` (`com.myselfmanager.app`) and the phone's signing key, or the Data Layer keeps them apart.

- If the phone runs a debug build, build the watch with `./gradlew :wear:assembleOptimized` (release code, debug key).
- If the phone runs a release build, use `:wear:assembleRelease`.

To install:

1. On the watch, go to **About watch → Software information** and tap **Software version** five times.
2. In **Developer options**, turn on **ADB debugging** and **Debug over Wi-Fi**, then tap **Pair new device**.
3. Run:

   ```bash
   adb pair <ip>:<pairing port>          # with the code the watch shows
   adb connect <ip>:<port>
   adb push apps/wear/build/outputs/apk/optimized/wear-optimized.apk /data/local/tmp/myself-manager.apk
   adb shell pm install -r /data/local/tmp/myself-manager.apk
   adb shell am start -n com.myselfmanager.app/com.myselfmanager.wear.MainActivity
   ```

- **The port changes:** the watch turns Debug over Wi-Fi off when its screen sleeps, and turns it back on with a new port. `dns-sd -L <name> _adb-tls-connect._tcp local.` gives the current port; the name comes from `adb mdns services`.
- **Don't launch with `monkey`:** it leaves auto-rotate on, and Wear OS has no setting to turn it off.

**iPhone**

1. Open `apps/ios/iosApp.xcodeproj`. It is generated from `apps/ios/project.yml` (`cd apps/ios && xcodegen generate`).
2. Pick your team under **Signing & Capabilities**. A free Apple ID gives a 7-day install; the paid developer program gives a year.
3. Choose the iPhone and **Run**.
4. In the app, go to Health's settings → **Permissions and past data** → **Review permissions** and allow every type.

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
| `apps/server/` | The Myself Manager Server (`:server`) and its images: [apps/server/README.md](apps/server/README.md). |
| `apps/site/` | The landing page (`apps/site/public/`): [apps/site/README.md](apps/site/README.md). |
| `platform/` | The Docker Compose stack that runs the website and the Myself Manager Server, and how to host it: [platform/README.md](platform/README.md). |
| `libs/core/` | The skeleton: Today, Settings, the server, the backup, reminders and the module interface, with their Android and iOS parts (`:core`). It imports no module. |
| `libs/sharelink/` | What the app and the server exchange (`:sharelink`). |
| `libs/wearlink/` | What the phone and the watch exchange (`:wearlink`). |
| `libs/testing/` | What the tests share: a fake Myself Manager Server, an in-memory file system and a health store (`:testing`). |
| `modules/<name>/` | One Gradle module per module. `workout/wear/` is Workout's side on the watch. |
| `build-logic/` | The `myselfmanager.module` Gradle plugin every module, `:shared` and `:testing` are built with. |
| `tools/catalog/` | The script that builds Workout's exercise catalogue. |

The Gradle names stay short (`:app`, `:core`, `:server`): `settings.gradle.kts` says which folder each one is in.

**Release key.** Release builds run R8 and ship only `arm64-v8a`. To sign them, make a keystore once:

```bash
mkdir -p keystore
keytool -genkeypair -v -keystore keystore/myself-manager-release.jks -alias myselfmanager \
  -keyalg RSA -keysize 4096 -validity 10000
```

Then copy `keystore.properties.example` to `keystore.properties` and fill it in. Neither file goes into git, nor does `local.properties`. Without a keystore, release builds come out unsigned; use `assembleDebug` instead.

Keep a copy of the keystore and its password somewhere else: an update signed with another key doesn't install over the app.

**A release.** Raise `versionCode` and `versionName` in `apps/android/build.gradle.kts`, then:

```bash
./gradlew :app:assembleRelease :wear:assembleRelease
cp apps/android/build/outputs/apk/release/app-release.apk build/myself-manager.apk
cp apps/wear/build/outputs/apk/release/wear-release.apk build/myself-manager-wear.apk
gh release create v<versionName> build/myself-manager.apk build/myself-manager-wear.apk
```

Keep the name `myself-manager.apk`: `https://github.com/joaomelorodrigues/myself-manager/releases/latest/download/myself-manager.apk` is then always the latest, for the website to link to.

## Older versions

Until December 2026, the app's files, folders, settings and ids had Portuguese names. They are moved, or read as they are, the first time they are used. That covers the phone's files, old backups and the watch's paths. The code that does it is in:

- `libs/core/.../migration/`
- each module's `migration/`
- `modules/workout/wear/.../LegacyNames.kt`

The notification channels have new ids, so a custom sound goes back to the default once.

Nutrition (a fixed meal plan, its recipes and fasting) was removed in December 2026: Meal Planner took its place. The first time the app opens without it, it clears what Nutrition left on the phone: its files, preferences, NAS settings, reminders, alarms and notification channels (`libs/core/.../migration/RemovedModules.kt`). Its folders on the NAS (`Nutrition`, `Nutricao`) are left as they are, and an old backup's `nutri` field is ignored.

Until December 2026 too, the modules kept their files on a Synology NAS, through File Station, and took them to the Myself Manager Server once. The app no longer reads the NAS: the first time it opens without it, it clears what it kept for it (each module's address, account and password, the certificates trusted, the last sync's error). The folders on the NAS stay there as an archive, and an old backup's NAS fields are ignored.

## Licence and credits

The code is under the [MIT licence](LICENSE). It doesn't cover what others made:

- Exercise animations and thumbnails are © Gym visual (https://gymvisual.com/).
- Exercise names and steps come from the [exercises-dataset](https://github.com/hasaneyldrm/exercises-dataset) (MIT).
- Plus Jakarta Sans is under the SIL Open Font License 1.1.

## Not covered by the tests

Check these by hand on the real devices:

- the permission screens
- Samsung Health writing into Health Connect
- Apple Health data and background refresh
- the first exercise animation downloaded from GitHub
- the Lists sites (tried once by hand)
- Meal Planner on real recipe sites (the parser is tested with saved pages)
- **Share → Myself Manager**
