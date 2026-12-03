# Myself

Personal app for Android and iPhone. It reads health data from the phone's health store and uploads one JSON file per Europe/Lisbon calendar day to a Synology NAS. On Android the store is Health Connect, where Samsung Health syncs. On iPhone it is Apple Health (HealthKit). It also has the Workout, Nutrition, Mind, Network, Tasks and Lists modules.

It is one Kotlin Multiplatform project with a Compose Multiplatform UI: the same code and screens build for both platforms. [docs/MULTIPLATFORM.md](docs/MULTIPLATFORM.md) explains where code goes.

It is meant for one person's phones. Android installs by sideloading the APK; the iPhone installs from Xcode (see [iPhone](#iphone)). It is not published to either store.

## What it uploads

Each file is named `health_YYYY-MM-DD.json` and is written to Health's folder, `Samsung Health` below the base folder (default `/MyHealth/Samsung Health`). This is the Health module's part of the NAS: with Health off, no day is sent (see [Modules](#modules)). Timestamps are ISO-8601 with the Europe/Lisbon offset. Every record includes its unit and the source app package (`origin.sourcePackage`), which for Samsung Health is usually `com.sec.android.app.shealth`.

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
4. Open **Myself**. If Health Connect is missing or needs an update, use the button in **Settings**.
5. Tap **Review permissions** (Health's settings: the ⚙ on Health's page, or beside Health in Settings → Modules) and allow every requested type, including **history** and **background read**. The system can also open the in-app rationale screen (`PermissionsRationaleActivity`) from Health Connect's permission UI.
6. The first time the app opens, its NAS screen sets up the NAS for every module that keeps a copy there. Each module then has its own, in the **NAS** group of its settings (the ⚙ on its page, or beside it in Settings → Modules): the NAS URL, the DSM username and password, the base folder (default `/MyHealth`; the module's folder goes below it) and the device name. Change one module's and the others keep theirs; **Same as …** fills it from another module's. There is no built-in address. Leave **Trust this NAS's certificate** on if the NAS uses its own certificate. That trust applies only to the host in the URL, not to other sites. Save. A local `nas.properties` file is only a private note; see `nas.properties.example`.
7. Connect the phone to a network that can reach the NAS. Tap **Test connection** in a module's NAS group. If the DSM account has 2-step verification, the box for the current authenticator code shows there. The app signs in with that code, `enable_device_token=yes`, and the module's device name (`Myself` until changed), then stores the returned device id in the Android Keystore for that account: every module on the same address and user is trusted with it, and later syncs send `device_id` and do not ask again. A success line means login and logout worked, and it clears the connection problem of every module on that account (a later failed sync shows again).
8. If DSM says the saved device token was revoked, the modules on that account say so on their cards, and their NAS group shows the code box again. Until then, scheduled syncs keep the JSON on the phone and do not retry the login in a loop.
9. Tap **Send now** in the **NAS** group of Health's settings (or wait for the next sync). The first run exports today and yesterday. **Backfill** (the day chips in the **NAS** group of Health's settings) re-reads the last 7, 30, 90, or 365 Lisbon days and skips days with no records. **All history** (the **All** chip there) finds the earliest record (from 2015-01-01) and uploads every Lisbon day through yesterday. Both look at the NAS folder first and skip every day whose `health_YYYY-MM-DD.json` is already there, so a reinstall or a new phone does not send the history again. Today and yesterday are always sent, because they can still change, and so is a day still queued on the phone. History permission is required past 30 days. If it is missing, Health Connect only returns about 30 days before the first grant. Tap **Allow past data** and turn that on in Health Connect.
10. **Health** shows sleep, steps, heart, body and the food log. It reads Health Connect first and, if that day is not on the phone, the NAS files `health_YYYY-MM-DD.json` and `/MyHealth/Food Log/food_YYYY-MM-DD.json`. **Workout** has one plan, yours, always the current one: no plans to pick from, no name, length or start date. A fresh install has none, and Workout shows **Create your workout plan** with **Create plan** (the editor, see [Your plan](#your-plan)); until then there are no workout reminders and Nutrition marks no gym days. With a plan, Workout shows **Edit plan** (the pencil) at the top, a chip per workout (the one after the last you did is suggested, any can be picked), the workout's card with **Start**, today's effort (Normal or Light) and its exercises (tap one for its animation, muscles and steps). Timed sets ("30 s", "30 s per side", "5 min") have a countdown in the player and save `seconds` per set. Sessions upload to `/MyHealth/Workouts/` as `workout_YYYY-MM-DD_<day>.json`, with `planId` and `planName`. The ready-made gym and home plans left the app; sessions saved with them keep their exercises, animations and history. The bundled meal plan is a sample, not a personal profile. Animations are © Gym visual — https://gymvisual.com/ ; exercise text is from the MIT exercises-dataset.
11. Tap **Allow in the background** (in a module's NAS group) and accept the system battery dialog so the 6-hour sync and the run around 06:00 Europe/Lisbon are not deferred.

If the NAS is unreachable, the JSON stays on the phone and the next run retries it. A successful upload removes the local copy. Each module's **NAS** group (in its settings) shows when it last synced or what is wrong, and its **History**: its last 50 runs, with a Lisbon time, Done / Failed / Partial, and the trigger. A backfill is one row with its summary. Repeated identical failures collapse into one row with a count. **Clear** empties that module's history after a confirmation and leaves the other modules' and its last sync in place.

## Your plan

**Edit plan** on Workout (or **Create plan** before there is one) opens your plan, built from the whole exercise catalogue: the 1,324 exercises of the public [exercises-dataset](https://github.com/hasaneyldrm/exercises-dataset).

- **Editor.** Your workouts, each with its name typed on its card (such as "Workout A"), and per workout an ordered list of exercises. Tap an exercise for its sets, reps or time ("8–10", "12", "8/side", "30 s", "30 s per side", "5 min"), rest and an optional note; the arrows move it up or down. A workout's **⋯** menu duplicates it, moves it up or down, marks it as easy cardio (like zone 2: not a gym day for nutrition, left out of the average session length) or takes it out (asking first when it has exercises). Session lengths follow every change. There is nothing else to set: the plan never ends and is always the one trained. **Save** says what is still missing (a workout, a workout with no exercises, reps or time without a number); saved, Workout trains it at once and the editor closes. The ✕ leaves, asking first when there are unsaved changes.
- **Catalogue.** Search by the English name, body part, equipment or muscle. Chips filter by zone (Chest, Back, Shoulders, Arms, Legs, Abs, Cardio, Neck), equipment (Body weight, Dumbbells, Barbell, Cable, Machine, Band, Kettlebell…) and target muscle, and each row only offers chips that still have exercises. Tick several exercises and add them together, or open one for its animation, muscles and steps and **Add to Workout A**. Exercise names and steps are the dataset's own.
- **Animations.** The ~180 GIFs the library plans use ship with the app. Every other exercise ships with its 180×180 thumbnail, and its GIF is downloaded from the dataset on GitHub (`raw.githubusercontent.com/hasaneyldrm/exercises-dataset/main/videos/<file>.gif`) the first time it is shown, then kept in `exercise-gifs/` in the app's files folder. A bundled GIF is never downloaded. While a GIF downloads, the thumbnail shows with "Loading the animation"; without internet it says "No connection: the animation appears once you're online." Saving the plan downloads all its GIFs in the background; when some are still missing for a workout without internet, Workout says how many, with **Download** (or **Try again** when offline). These downloads use a plain HTTPS client, not the NAS client.
- **Storage.** `workout-plans.json` in the app's files folder, and `customPlans` in the backup (older backups import as before and leave the phone's plans alone). `workout-active.json` names the plan and the day it started; when it names none, a plan that is gone or a ready-made one, your plan takes its place. At runtime the plan is an ordinary training plan (`planId` `my-…`, day ids `U…`), found by `programById` through a registry that loads at app start and after every save and import, so Today, Workout, the player (reps and timed sets), durations, reminders, nutrition gym days, history, Progress and the NAS upload (`Workouts/workout_YYYY-MM-DD_<day>.json`) read it like any plan. Files from when there were several plans may hold more than one, and deleted ones kept so their sessions keep their day names; only the current one is shown. An exercise that left the plan, or a plan that is gone altogether (a phone restored from the NAS), is found again by its catalogue id.
- **Catalogue file.** `tools/catalog/build_catalog.py` writes, in Workout's resources (`modules/workout/src/commonMain/composeResources/`), `files/catalog/exercises.json` (id, English name, body part, equipment, target, other muscles, English steps, media name; 851 KB) and copies the 1,324 thumbnails into `files/catalog/thumbs/` (8.5 MB, JPEG as published). The instructions to re-run it are at the top of the script.

Animations and thumbnails are © Gym visual — https://gymvisual.com/, used at 180×180 with that credit: "Animations © Gym visual — gymvisual.com" under the catalogue and the editor, and "© Gym visual" on each animation. The exercise data is MIT.

## Lists

**Lists** keeps simple lists to tick off and collections whose items carry a record from a public site: the cover, the year, who made it and a synopsis.

- **Kinds.** **New list** asks for a name, what it holds and a colour. A simple list (shopping, ideas) is lines to tick off: type and press Enter, and the keyboard stays up for the next line; ticked lines go to **Done**. A collection is Films, Series, Anime, Books, Games, Albums or Other. The kind decides where a search looks and the words of its states (Want to watch / Watching / Watched / Dropped, Want to read / Reading / Read…).
- **Adding.** Every list has one field. In a collection, typing searches the kind's sites after a short pause, and each result shows its cover, year and maker. A tap adds it in the state picked under **Add as**, which the list remembers. A result already in a list of the same kind says where ("Already in Anime · Watching") and opens it instead. **Add “…” without details** keeps the words as typed; **Find details** on that item finds the record later. A pasted link is looked up instead of searched.
- **Sources.** None needs an account: AniList (anime), TVmaze (series), the English Wikipedia (films, games and Other), the Steam store (games), Open Library (books) and Deezer (albums). Records saved earlier from the Portuguese Wikipedia (ids `pt:…`) still refresh from it. With a TMDB key (Lists → ⋯ → **Search sources**), films and series come from TMDB in British English (`en-GB`). The key stays on the phone and out of the backup. Once an item is in its list, its record is completed in the background (synopsis, episodes, release year).
- **Links.** Known addresses go to their API: AniList, MyAnimeList (by its id, through AniList), TVmaze, TMDB (with a key), IMDb (TMDB with a key, otherwise Wikidata → Wikipedia, because IMDb refuses apps), Wikipedia, Steam, Deezer and Open Library. Any other page is read like a link preview: its schema.org JSON-LD first (director or author, the tall poster, the year), then its Open Graph and Twitter tags, then its `<title>`.
- **Sharing (Android).** Myself is a share target for text (**Share → Myself**, "Save to a list"). Lists asks which list it goes into (**Save to…**). Lists of the kind the link looks like come first (Letterboxd → Films, MyAnimeList → Anime…), and a new list of that kind is offered. The iPhone has no share extension yet.
- **An item.** Cover, title (editable), original title, year and maker, episodes, pages or tracks, genres and **Open on …**. Below them: the state, 1–5 stars, an episode or page counter (the first step moves "Want to watch" to "Watching"; reaching the total finishes it), the day it was finished, notes and the synopsis. Its ⋯ menu has **Refresh details**, **Change details**, **Move to another list** and **Delete**.
- **Covers.** Each one is downloaded the first time it shows and kept in `list-covers/` in the app's files folder (named by the SHA-1 of its address), so a collection looks the same offline. In memory they are at most 600 px on the long side. These downloads use the plain HTTPS client, not the NAS client.
- **Storage.** `lists/lists.json` in the app's files folder, and `lists` in the backup (older backups leave the phone's lists alone). Nothing is uploaded to the NAS.

## Modules

The app is a skeleton that modules are installed in. **Today** (Home) is the greeting, **Your day** and a card for each module that is on: Workout (the next workout, with Progress beside Workout's title), Nutrition (the next meal), Tasks (the task due), Lists, Network (who to get back in touch with), Mind (the session) and Health (last night's sleep and today's steps). There is no bottom bar and no More: a card opens its module, and the module's X (or back) goes back to Today. Workout and Nutrition put the workout and the meals in **Your day**. **Settings** is the gear at the top of Today. **Settings → Modules** turns modules on or off, and its **Change order** moves each one up or down on Today (the arrows; **Done** goes back to the switches). While some modules are off, Today ends with **Add module**: it lists them with what they do, and **Add** turns one on and puts its card on Today; once there is nothing left to add it goes back to Today by itself. The first time the app opens, after the profile questions, it asks which modules to use (all of them until turned off; at least one; **Skip** keeps them all). The NAS screen that follows names the modules that keep a copy there, and with none of those chosen (only Tasks, Lists or Network) the app opens without it. A module that is off leaves the app: no card, no page, no reminders of its own (training day, next workout and end of rest for Workout; meals, supper, Sunday prep and fasting for Nutrition; the session and evening wellbeing for Mind), and a **Share → Myself** says where to turn Lists on instead of opening it. With Workout off it leaves the watch's main list too; a workout already under way on the watch can still be finished, and it is saved on the phone. Nothing is deleted: what it keeps stays on the phone and in the backup, and is there again when it is turned back on. A backup restores each module's data only when the file has it, so an older backup without Mind or Network leaves those alone. The workouts, the active plan and your plans stay in the backup's own fields. Every module is on until it is turned off, so a phone from before modules keeps everything. The switches are in the `modules` preferences (`off`, the ids of the modules that are off; `order`, the ids in the order chosen, until one is).

Each module with something to set has its own settings page: the ⚙ beside the X on its page, or beside its switch in **Settings → Modules**. Its X (or back) goes back to the page it was opened from. **Workout settings** holds the training day reminder, the next workout and the end of rest; **Nutrition settings** the meal reminders (the next meal and how early, supper, Sunday prep) and the fasting window's (opening, closing, tomorrow's summary); **Mind settings** the session and the evening wellbeing, each with its time; **Health settings** Health Connect or Apple Health (status, **Review permissions**, install, open, **Allow past data**), and the bedtime reminder, which is Health's and stops while Health is off. Tasks, Lists and Network have nothing to set. Workout, Nutrition, Mind and Health also have a **NAS** group: the module's own NAS (what it is on, **Change**, **Test connection**, the code box when DSM asks for one, whether the phone is trusted), **Keep a copy on the NAS** (with the module's folder), when it last synced or what went wrong, **Send now** for that module alone, **Allow in the background** while Android may hold its syncs back, **NAS alerts** (its notification when sending needs you; Workout's also says the workout was sent) and its **History**; Health's past days (7, 30, 90, 365 days or **All**, with the history's progress) are there too. Without a NAS it says the module stays only on the phone and shows the form to set one up. **Settings** keeps what is the app's: the profile, the modules, **Notifications** (the notice when the system has notifications or exact timing off) and the backup.

The NAS works the same way. Each module has its own NAS (address, user, password, base folder, device name, certificate), so two modules can use other folders, other accounts or other NASes. The phone's trust (DSM's device id, and whether DSM asks for a code) is kept per account, so one code serves every module on that address and user. A phone from before modules had their own NAS gives the one it had to every module, once. The app only runs the syncs (every 6 hours and around 06:00) and keeps their log; each module shows its own lines in its settings and has its own **Send now** and **NAS alerts** there. Each module keeps its own folder below its base folder and decides what goes there:

| Module | Folder | What |
| --- | --- | --- |
| Health | `Samsung Health` (and reads `Food Log`) | Every sync sends today, yesterday and any day still waiting; the past days in Health's NAS group send past days or all history. Health's page reads the days the phone no longer has. |
| Workout | `Workouts` | Each session when it finishes and with every sync; a phone without sessions takes them back from there. A sync also refreshes the watch's plan. |
| Nutrition | `Nutrition` | Takes a newer meal plan put there; sends the day choices (fasting) when they change. |
| Mind | `Mind` | Sends the day's exercises as they are done. |

Tasks, Lists and Network keep nothing on the NAS (they are in the backup). A module whose **Keep a copy on the NAS** is off is left out of every sync and does not touch the NAS; it stays on the phone (and in the backup). A module that is off does not touch the NAS either: its sync is skipped, and what it has waits on the phone (or, for Health, in Health Connect or Apple Health) until it is back on. With Health off, its settings (and with them past days) are gone. A sync does not need Health Connect: Health checks it as its part of the sync.

Problems are shown on the module they happened to, on its card on Home and in its settings' **NAS** group. A problem with the connection itself (password, one-time code, address, the NAS out of reach) shows on each module that tried to send and met it, with where to fix it ("… Fix it in its settings, under NAS."), and goes from every module on that account once a sign-in works (a sync, **Send now** or **Test connection**). **Settings** has no NAS at all. After a sync, a module whose NAS alerts are on gets its own notification for a new problem that needs you ("Workout: the NAS needs you"); the NAS only out of reach is not one. A problem of one module is on that module's card on Home, in red, in plain words: Health Connect missing or without permission, days the NAS refused ("2 days are on the phone, not on the NAS yet. The NAS account can't write to this folder."), workouts not uploaded, a Mind day or the Nutrition choices that did not go up. The module's next NAS action that works clears it. Each module's **History** has only its own lines ("Done · Manual").

## Galaxy Watch (Wear OS)

The watch app (Wear OS, built for the Galaxy Watch6 Classic) is a skeleton with modules too. Its main list shows the modules that have a side on the watch and are on on the phone, in Today's order: for now that is Workout. Each row has the module's line (Workout: the workout under way, in lime; else the next one, or what was done today) and opens the module's screens; swiping right goes back to the list. The phone says which modules are on at `/myself/modules` whenever that changes and as the app opens, and the watch asks again as it opens. With none of them on, the list says which to turn on; until the phone first says (an older phone app never does), every module shows.

Workout on the watch trains from a copy of the plan. The phone stays the source of truth: it keeps the plan, the history and the NAS upload (with Workout's NAS).

- **From the phone.** Whenever the plan or the history changes (save the plan, finish a workout, a sync), the phone puts the active plan at `/myself/workout/plan` in the Wearable Data Layer: every workout of the plan in this week's phase, each exercise with its dose, its sets filled from last time and the progression hint, as Workout would open it. The exercise animations follow as assets of `/myself/workout/gifs` (bundled ones from the app, the others from the GIF cache, downloaded first if needed). The watch keeps them in `gifs/`, so a workout at the gym needs neither the phone nor the internet.
- **On the watch.** Workout's first screen lists the plan's workouts with the suggested one first. A workout shows **Start** first, then its exercises with their animations. The set screen is built around the exercise's animation, large, with kg and reps from last time beside it (moved with the bezel or a swipe) and **Done**. The rest counts down around the edge beside the next exercise's animation; timed sets count down beside theirs and say which side on two-sided ones. Tapping the name or the animation shows the exercise's muscles and steps. The ✕ beside the animation cancels the exercise. Swiping right shows the whole workout as on the phone: **Finish workout** on top, then every exercise (done ✓, cancelled ✕, the current one in lime), then one more set, undo and **Discard workout**. Tapping any exercise opens it, done or not, without finishing the one before; a done one offers one more set or **Next**. The app never vibrates (the bezel's scroll ticks are off too) and has no ambient screen: when the watch dims it shows the watch face, the workout keeps going in a foreground service, and its icon on the watch face brings it back.
- **Back to the phone.** A finished workout goes to `/myself/workout/session/<date>_<day>`. The phone saves it as `workout_<date>_<day>.json` (unless it already has that workout finished later), deletes the item so the watch knows it arrived, sends a fresh plan and uploads to the NAS. With the phone away the workout waits on the watch ("1 workout waiting for the phone").
- **Install.** The watch app has the phone app's `applicationId` and must be signed with the same key, or the Data Layer keeps them apart. On the watch: **Settings → About watch → Software information**, tap **Software version** five times; then **Developer options → ADB debugging** and **Debug over Wi-Fi** (watch and Mac on the same Wi-Fi), **Pair new device**, and:

```bash
adb pair <ip>:<pairing port>        # the code the watch shows
adb connect <ip>:<port>
adb -s <ip>:<port> install -r wear/build/outputs/apk/debug/wear-debug.apk
```

The watch turns **Debug over Wi-Fi** off when its screen sleeps, and back on with a new port. Once paired, `dns-sd -L <name> _adb-tls-connect._tcp local.` (the name from `adb mdns services`) gives the current port. On a slow link, `adb push` the APK to `/data/local/tmp/` and `adb shell pm install -r` it rather than a streamed install.

## iPhone

The iPhone app has the same screens and modules and writes the same `health_YYYY-MM-DD.json` files. Its data comes from Apple Health, so on an iPhone the source is the Watch, the iPhone itself, or any app writing to Health, not Samsung Health.

1. Open `iosApp/iosApp.xcodeproj` in Xcode. The project is generated from `iosApp/project.yml` (`cd iosApp && xcodegen generate` after editing it).
2. Under **Signing & Capabilities**, pick your team. A free Apple ID works for a 7-day install; a paid Apple Developer Program membership (99 €/year) gives a 1-year install, TestFlight, and is the safe choice for the HealthKit capability.
3. Choose the iPhone and **Run**. The first build compiles the Kotlin framework through Gradle (`:shared:embedAndSignAppleFrameworkForXcode`), which takes a few minutes.
4. In the app, **Health's settings (the ⚙ on Health's page) → Apple Health → Review permissions** asks for read access to every type. Apple never tells the app which types were allowed, so a refused type just exports empty.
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

## Names from older versions

Until December 2026 the app saved its files, folders, settings and ids under Portuguese names. Now they are in English, and data saved the old way still loads. The old names the whole app shares, and the code that moves them, are in `core/.../migration/LegacyNames.kt` and `NasMigration.kt`; each module's own (its ids, preferences and folder on the NAS) are in its `modules/<name>/.../migration/Legacy<Module>Names.kt`; the watch's are in `modules/workout/wear/.../LegacyNames.kt` and `WearPaths.Legacy`.

- **On the phone.** The first time a store opens, its files move: `treinos/` → `workouts/` (`treino_…` → `workout_…`), `treino-active.json` → `workout-active.json`, `treino-planos.json` → `workout-plans.json`, `tarefas/` → `tasks/`, `listas/` → `lists/`, `listas-capas/` → `list-covers/`, `saude-cache/` → `vitals-cache/`, `rede/` → `network/`, `mente/` → `mind/`, `nutri/plano_nutricao.json` → `nutri/nutrition_plan.json`. A file already under its new name is never overwritten. Settings keys move too (Mind and Wellbeing reminders, the TMDB key, the games' sound).
- **Ids inside the data** read in English: list kinds, states, sorts and sources, task repeats and priorities, Mind exercise and game ids, the fasting "free" mode, your plan (`meu-…` → `my-…`) and the retired plans (`ginasio-12` → `gym-12`, `casa-forca` → `home-strength`…).
- **Text saved in Portuguese** by older versions is read and shown in English: labels, doses and day names copied into your plan ("Treino A", "Peso corporal", "30 s por lado"), exercise names in saved workouts, the profile goal, Mind result lines and sync-log messages. The old forms are in `core/.../migration/` (`LegacyUiTexts.kt`, `LegacySyncTexts.kt`) and the modules' `migration/` (`LegacyPlanTexts.kt` and `LegacyWorkoutTexts.kt` in `modules/workout/`, `LegacyMindTexts.kt` in `modules/mind/`, `LegacyListsTexts.kt` in `modules/lists/`). The nutrition plan, bundled or from the NAS, is the owner's own document in Portuguese and is read as it is: its day codes and meal keys are its format.
- **Backups** are written with English field names (`workouts`, `mind`, `network`, `tasks`, `lists`); older ones (`treinos`, `mente`, `rede`, `tarefas`, `listas`) still import.
- **On the NAS**, once per phone, before the first upload or download there: `Treinos` → `Workouts` (`treino_…` → `workout_…`), `Mente` → `Mind` (`mente_…` → `mind_…`), `Nutricao` → `Nutrition` (`plano_nutricao.json` → `nutrition_plan.json`). Where the new folder already exists, the old one stays and is still read (workouts to restore, the nutrition plan; the newest plan wins). Anything outside the app that writes to the old folders, such as whatever puts the nutrition plan there, should write to the new ones.
- **The watch.** The phone listens on both the new paths (`/myself/workout/…`) and the old ones (`/myself/treino/…`), and the watch reads the plan from either, so the two can be updated one after the other. Its files (`treino-atual.json`, `treinos-feitos.json`) move to `workout-current.json` and `workouts-finished.json`.
- **Notifications.** The channels have new ids, so any sound or importance changed in Android Settings goes back to the default once.

## Build

Requirements: JDK 17 or newer, Android SDK platform **37.2** (or newer 37.x), build-tools 37. For iOS: a Mac with a recent Xcode (this branch was built with Xcode 27.2; the deployment target is iOS 17.0).

| Path | Contents |
| --- | --- |
| `core/` | The skeleton every module builds on (`commonMain`: Home, Settings, the NAS, the backup, reminders, the module interface, the theme and the resources), Android pieces (`androidMain`: Health Connect, WorkManager, AlarmManager), iOS pieces (`iosMain`: HealthKit, BGTaskScheduler, UserNotifications, Keychain). It imports no module. |
| `modules/` | The modules, one Gradle module each, on top of `core/`: `workout` (with the watch link, and its side on the watch in `workout/wear/`), `nutri` (Nutrition), `vitals` (Health), `mind`, `tasks`, `lists`, `network`. |
| `build-logic/` | The Gradle plugin every module is built and tested with (`myself.module`). |
| `shared/` | The list of modules this build has (`AppModules.kt`), the iOS entry point and the tests of the whole app. Builds the `Shared` framework for iOS. |
| `testing/` | What the tests share: a fake NAS, an in-memory file system, stand-in modules. Each Gradle module has its own tests (`src/commonTest`, `src/androidHostTest`). |
| `app/` | The Android application (`MainActivity`, manifest, launcher icon). |
| `iosApp/` | The Xcode project that embeds the `Shared` framework. |
| `wear/` | The Wear OS app (Compose for Wear OS): `MainActivity`, which installs the modules with a side on the watch in the watch's skeleton, `wear/core/` (the main list, the theme, `WatchModule`, the link that says which modules are on). |
| `wearlink/` | What the phone and the watch exchange (`WearModules`, `WearPlan`, `WearSession`, the paths), shared by both sides. |

```bash
echo "sdk.dir=$HOME/Library/Android/sdk" > local.properties
./gradlew testAndroidHostTest              # unit + Robolectric UI tests on the JVM, every module's
./gradlew iosSimulatorArm64Test            # the same unit tests in the iOS simulator
./gradlew :app:assembleRelease             # Android APK
./gradlew :wear:core:testDebugUnitTest :modules:workout:wear:testDebugUnitTest   # the watch: its main list, Workout + screenshots (modules/workout/wear/build/outputs/roborazzi)
./gradlew :wear:assembleRelease            # Wear OS APK (same keystore as the phone)
```

The iPhone app is built from Xcode (see [iPhone](#iphone)). To build it from the command line for the simulator:

```bash
xcodebuild -project iosApp/iosApp.xcodeproj -scheme iosApp -sdk iphonesimulator \
  -destination 'generic/platform=iOS Simulator' ARCHS=arm64 CODE_SIGN_IDENTITY=- build
```

JVM screenshots go into each Gradle module's `build/outputs/roborazzi`: Today, Settings and onboarding by `UiShots` (in `shared/`); the workout (and its title with every button on a 360 dp phone), Progress and Workout's settings by `WorkoutShots`, and Nutrition, Health, Mind and Network by their own `NutriShots`, `VitalsShots`, `MindShots` and `NetworkShots`, each with its module's settings page; `CustomPlanShots` adds the plan editor (and its workout menu, captured with the whole window since the menu is a popup), the catalogue (filters and search), an exercise's detail (with its animation and offline), the Workout list and the player. They use Robolectric native graphics, so they do not need an emulator. `CustomPlanFlowTest` goes through the plan on Robolectric from a fresh install: create it, pick exercises with the chips, the search and the detail, set sets, reps, rest and time, save (it is the plan at once), train and finish. `NoPlanFlowTest` draws the real app shell: the suggestion on Workout before there is a plan, **Create plan** opening the editor, **Edit plan** opening your plan and saving back to Workout, a ready-made plan in the file giving way to yours, and no workout reminders without a plan (no gym days either: Nutrition's `GymDaysTest`). `ListsShots` draws Lists with drawn covers in place of downloads: the start page (empty and full), a collection (all, filtered, empty), a search and a search without network, a simple list, an item with and without a record, and **Save to…** after a share. `ListsFlowTest` adds through the model: a link in a collection becomes its record with no "without details" note, and typed words say they have none. `ModulesFlowTest` draws the real app shell as a skeleton: a card on Today for every module and no bottom bar or More, a card opening its module and its X going back to Today, Progress opened beside Workout's title, a workout reminder opening Workout only while it is on, Lists turned off in **Settings → Modules** (gone from Today, a share saying where to turn it on) and back on (taking shares again), Lists and Mind added back from **Add module** on Today (it lists them, each **Add** turns one on, and it closes once nothing is left; its X goes back to Today), **Change order** moving Lists above Tasks on Today (the first can't go up, the last can't go down), a connection problem shown on the card of the module that met it and not in Settings, Mind turned off (no card, its reminders off), Workout and Nutrition turned off (gone from Today, from **Your day** and their ⚙ from Settings → Modules, with the NAS alerts left in **Settings → Notifications**), Health turned off taking the bedtime reminder, a module's ⚙ opening its settings page (only its own reminders, and its NAS group saying there is no NAS) with its X going back to its page, the ⚙ on Nutrition, Mind and Health and none on Tasks, Lists and Network, Settings → Modules opening a module's settings and coming back with Modules still open, and the next meal opening its recipe in Nutrition.

`local.properties` is gitignored.

Uploads use the File Station version `SYNO.API.Info` reports (2 or 3). `api`, `version`, `method`, and `_sid` stay on the query string only. The multipart body is exactly `path`, `create_parents=true`, `overwrite`, then the file. Version 3 sends `overwrite=overwrite`; version 2 sends `overwrite=true`. The path is the raw folder string, including the space in `Samsung Health`, and it is not placed on the query string. A bare 400 or 401, including `{"error":{"code":401},"success":false}`, is retried once with the other version and its matching overwrite value. Both DSM bodies stay in the sync log. The app creates the destination folder (`force_parent=true`) and ignores "already exists".

Unit tests cover Lisbon-day JSON (grouping, units, source package, summary, sleep clipped at midnight, DST day length), the history cursor (resume after a killed run, empty days skipped, failed uploads kept, days already on the NAS skipped and counted), backfills that skip days already on the NAS (today, yesterday and queued days still sent; every day sent when the listing fails), a successful sign-in clearing the last error, and the Synology File Station calls (paged folder listing, API info, login, folder create, multipart upload field order with the overwrite value for the version actually used, the raw path with a space, logout, one-time-code login that stores a device id, later login with `device_id` and no code, revoked device token, rejected code, bad password, host lock for the self-signed trust client). For your own plans they cover the catalogue (the bundled file, English labels, English search, the chips), the plan file round trip, the plan as a training plan (weekdays, doses, light days, durations, nutrition days, schedule and reminders), the registry behind `programById`, the backup with and without `customPlans`, the one plan (a fresh install with none, your plan taking the place of no file, a damaged file, a cleared one or a ready-made one, backups with and without a plan, no reminder without a plan), sessions of an edited or deleted plan, and the GIF cache (bundled first, one download reused, shared downloads, offline, refused files, plan prefetch). `ListsTest` covers Lists: the item operations (states, progress, ratings, moving, sort orders, the summary line), duplicates across lists, each site's parser on answers trimmed from the real ones (AniList, TVmaze, TMDB, Wikipedia, Open Library, Deezer, Steam), link previews from JSON-LD and Open Graph, links by address (MyAnimeList through AniList, IMDb through Wikidata), films from the English Wikipedia, a record saved from the Portuguese one still refreshed from there, no network, the TMDB key in British English, the cover cache waiting two minutes after a failure, the lists file and the backup. They use Ktor's `MockEngine`, not a phone, and run both on the JVM and in the iOS simulator.

The NAS client is Ktor: OkHttp underneath on Android, URLSession on iOS. Both only talk to the configured NAS host and, when **Trust this NAS's certificate** is on, accept that host's certificate and no other.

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

The unit tests, the Gradle build, an Android emulator and the iOS Simulator are what get checked. On real phones you still need to confirm the permission screens, a live File Station upload, that Samsung Health is writing the types you care about into Health Connect, and on the iPhone that Apple Health returns data and that background refreshes run. The tests never reach GitHub: the first real download of a catalogue GIF is also worth a look on each phone. Nor do they reach the Lists sites: those were tried once by hand from this computer (searches of every kind, links from MyAnimeList, IMDb, Letterboxd, Goodreads, Steam, YouTube and Wikipedia), and an answer that changes shape later shows up as fewer results or a record with less in it, not as a failing test. **Share → Myself** is worth trying once on the phone.
