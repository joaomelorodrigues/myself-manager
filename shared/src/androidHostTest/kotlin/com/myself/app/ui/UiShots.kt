package com.myself.app.ui

import com.myself.app.workout.WeekMarks
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.dp
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import com.github.takahirom.roborazzi.captureRoboImage
import com.myself.app.nutri.FREE_MODE
import org.junit.BeforeClass
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import com.myself.app.mind.MindHomeCard
import com.myself.app.nutri.NextMeal
import com.myself.app.nutri.NutriHomeCard
import com.myself.app.network.NetworkHomeCard
import com.myself.app.vitals.TodayVitals
import com.myself.app.vitals.VitalsHomeCard
import com.myself.app.nutri.NutriScreen
import com.myself.app.nutri.NutriUi
import com.myself.app.nutri.decodeNutriPlan
import com.myself.app.vitals.VitalsDetail
import com.myself.app.vitals.VitalsScreen
import com.myself.app.vitals.VitalsTopic
import com.myself.app.vitals.sampleVitals
import com.myself.app.workout.LoggedExercise
import com.myself.app.workout.LoggedSet
import com.myself.app.workout.ExercisePreview
import com.myself.app.workout.ProgressScreen
import com.myself.app.workout.WorkoutScreen
import com.myself.app.workout.WorkoutSession
import com.myself.app.workout.WorkoutUi
import com.myself.app.workout.blankSession
import com.myself.app.workout.prescriptionFor
import com.myself.app.workout.programById
import com.myself.app.workout.weekStrip
import com.myself.app.modules.nasProblems
import com.myself.app.ui.theme.HealthSyncTheme
import com.myself.app.ui.theme.TextPrimary
import java.io.File
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import com.myself.app.resources.Res
import com.myself.app.resources.ic_fitness
import com.myself.app.resources.ic_health
import com.myself.app.resources.ic_nav_chart
import com.myself.app.resources.ic_nav_home

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [33], qualifiers = "w390dp-h844dp-xhdpi", application = com.myself.app.TestApp::class)
class UiShots {
    @get:Rule
    val rule = createComposeRule()

    @Test
    fun home() = shot("home") {
        val today = LocalDate.parse("2026-11-11")
        val monday = WorkoutSession(date = "2026-11-09", week = 1, day = "UA", finishedAt = "2026-11-09T19:00:00Z")
        HomeScreen(
            greeting = "Good morning",
            dateLabel = "Monday, 9 November",
            onSettings = {},
            dayRows = listOf(
                DayRow("Workout", false),
                DayRow("Lunch", true),
                DayRow("Dinner", false),
            ),
        ) {
            WeekMarks(weekStrip(today, listOf(monday), hasPlan = true))
            NutriHomeCard(
                NextMeal(
                    "Overnight oats de skyr e frutos vermelhos",
                    "527 kcal · 29 g",
                    "img/overnight-oats-skyr.jpg",
                    fasting = "16:8 · Fasting",
                ),
            ) {}
            NetworkHomeCard(
                listOf(
                    com.myself.app.network.FollowUp("1", "Marta Silva", 74),
                    com.myself.app.network.FollowUp("2", "Pedro Alves", 41),
                ),
                onNetwork = {},
                onPerson = {},
                onContacted = {},
            )
            MindHomeCard {}
            VitalsHomeCard(TodayVitals(sleep = "7h12", steps = "8,420", protein = "142 g")) {}
        }
    }

    /** A fresh install: nothing trained, so no week. The workout lives in the Workout tab. */
    @Test
    fun todayNoPlan() = shot("home-no-plan") {
        HomeScreen(
            greeting = "Good afternoon, Ana",
            dateLabel = "Thursday, 12 November",
            onSettings = {},
            dayRows = listOf(DayRow("Lunch", true), DayRow("Snack", false), DayRow("Dinner", false)),
        ) {
            NutriHomeCard(NextMeal("Chicken with rice and broccoli", "612 kcal · 48 g", "img/overnight-oats-skyr.jpg")) {}
        }
    }

    @Test
    fun vitals() = shot("vitals") {
        val days = sampleVitals()
        VitalsScreen(days, days.last().date, loading = false, onSelect = {}, onOpen = {})
    }

    @Test
    fun vitalsSleep() = detail(VitalsTopic.SLEEP, "vitals-sleep")

    @Test
    fun vitalsActivity() = detail(VitalsTopic.ACTIVITY, "vitals-activity")

    @Test
    fun vitalsHeart() = detail(VitalsTopic.HEART, "vitals-heart")

    @Test
    fun vitalsBody() = detail(VitalsTopic.BODY, "vitals-body")

    @Test
    fun vitalsFood() = detail(VitalsTopic.FOOD, "vitals-food")

    @Test
    fun vitalsFoodEmpty() = shot("vitals-food-empty") {
        val days = sampleVitals()
        val empty = days.first { !it.food.logged }
        VitalsDetail(VitalsTopic.FOOD, days, empty.date, range = 7, onRange = {}, onBack = {})
    }

    private fun detail(topic: VitalsTopic, name: String) = shot(name) {
        val days = sampleVitals()
        VitalsDetail(topic, days, days.last().date, range = 7, onRange = {}, onBack = {})
    }

    @Test
    fun workoutExercise() = shot("workout-exercise") {
        val program = programById(com.myself.app.workout.GYM_PLAN_ID)
        val day = program.days.first()
        ExercisePreview(
            title = "${day.label} · Week 1",
            exercises = day.exercises,
            doses = day.exercises.map { prescriptionFor(program, 1, it, light = false) },
            index = 3,
            onIndex = {},
            onClose = {},
        )
    }

    @Test
    @Config(sdk = [33], qualifiers = "w390dp-h1280dp-xhdpi", application = com.myself.app.TestApp::class)
    fun workoutEffort() = shot("workout-effort") {
        val program = programById(com.myself.app.workout.GYM_PLAN_ID)
        val start = LocalDate.parse("2026-11-09")
        WorkoutScreen(
            state = WorkoutUi(
                week = 1,
                day = "GA",
                planId = program.id,
                planName = program.name,
                startDate = start,
                date = start,
                phaseName = "Phase 1 · Base and technique",
                light = false,
                page = "list",
            ),
            onStart = {},
            onFocus = {},
            onToggle = { _, _ -> },
            onBumpKg = { _, _, _ -> },
            onBumpReps = { _, _, _ -> },
            onLight = {},
            onStopRest = {},
            onFinish = {},
            onBackToList = {},
        )
    }

    @Test
    @Config(sdk = [33], qualifiers = "w390dp-h1280dp-xhdpi", application = com.myself.app.TestApp::class)
    fun workoutPlayer() = shot("workout-player") { playerShot(done = false) }

    @Test
    @Config(sdk = [33], qualifiers = "w390dp-h1280dp-xhdpi", application = com.myself.app.TestApp::class)
    fun workoutPlayerDone() = shot("workout-player-done") { playerShot(done = true) }

    @androidx.compose.runtime.Composable
    private fun playerShot(done: Boolean) {
        val program = programById(com.myself.app.workout.GYM_PLAN_ID)
        val start = LocalDate.parse("2026-11-09")
        WorkoutScreen(
            state = WorkoutUi(
                week = 1,
                day = "GA",
                planId = program.id,
                planName = program.name,
                startDate = start,
                date = start,
                phaseName = "Phase 1 · Base and technique",
                exerciseIndex = 2,
                session = blankSession(start, 1, "GA", false, program).let { session ->
                    session.copy(
                        exercises = session.exercises.mapIndexed { index, exercise ->
                            if (index < 2) {
                                exercise.copy(sets = exercise.sets.map { it.copy(done = true) })
                            } else if (index == 2) {
                                exercise.copy(
                                    sets = exercise.sets.map { set ->
                                        set.copy(done = done, kg = 40.0, reps = 8)
                                    },
                                )
                            } else {
                                exercise
                            }
                        },
                    )
                },
                page = "session",
            ),
            onStart = {},
            onFocus = {},
            onToggle = { _, _ -> },
            onBumpKg = { _, _, _ -> },
            onBumpReps = { _, _, _ -> },
            onLight = {},
            onStopRest = {},
            onFinish = {},
            onBackToList = {},
        )
    }

    @Test
    fun workout() = shot("workout") {
        val program = programById(com.myself.app.workout.GYM_PLAN_ID)
        val start = LocalDate.parse("2026-11-09")
        WorkoutScreen(
            state = WorkoutUi(
                week = 1,
                day = "GA",
                planId = program.id,
                planName = program.name,
                startDate = start,
                date = start,
                phaseName = "Phase 1 · Base and technique",
                exerciseIndex = 2,
                session = blankSession(start, 1, "GA", false, program).let { session ->
                    session.copy(
                        exercises = session.exercises.mapIndexed { index, exercise ->
                            if (index < 2) {
                                exercise.copy(sets = exercise.sets.map { it.copy(done = true) })
                            } else if (index == 2) {
                                exercise.copy(
                                    sets = exercise.sets.mapIndexed { setIndex, set ->
                                        set.copy(done = setIndex == 0, kg = 40.0, reps = 8)
                                    },
                                )
                            } else {
                                exercise
                            }
                        },
                    )
                },
                page = "session",
            ),
            onStart = {},
            onFocus = {},
            onToggle = { _, _ -> },
            onBumpKg = { _, _, _ -> },
            onBumpReps = { _, _, _ -> },
            onLight = {},
            onStopRest = {},
            onFinish = {},
            onBackToList = {},
        )
    }

    /** The plan's page on a narrow phone, with everything beside its title: Edit plan, Progress, settings and the X. */
    @Test
    @Config(sdk = [33], qualifiers = "w360dp-h800dp-xhdpi", application = com.myself.app.TestApp::class)
    fun workoutHeader() = shot("workout-header") {
        val program = programById(com.myself.app.workout.GYM_PLAN_ID)
        val start = LocalDate.parse("2026-11-09")
        WorkoutScreen(
            state = WorkoutUi(
                week = 1,
                day = "GA",
                planId = program.id,
                planName = program.name,
                startDate = start,
                date = start,
                session = blankSession(start, 1, "GA", false, program),
                page = "list",
            ),
            onStart = {},
            onFocus = {},
            onToggle = { _, _ -> },
            onBumpKg = { _, _, _ -> },
            onBumpReps = { _, _, _ -> },
            onLight = {},
            onStopRest = {},
            onFinish = {},
            onBackToList = {},
            onProgress = {},
            onSettings = {},
            onClose = {},
        )
    }

    /** The Workout tab with no plan: the same card as on Today under the tab's title. */
    @Test
    fun workoutNoPlan() = shot("workout-no-plan") {
        WorkoutScreen(
            state = WorkoutUi(page = "list"),
            onStart = {},
            onFocus = {},
            onToggle = { _, _ -> },
            onBumpKg = { _, _, _ -> },
            onBumpReps = { _, _, _ -> },
            onLight = {},
            onStopRest = {},
            onFinish = {},
            onBackToList = {},
        )
    }

    @Test
    fun progressNoPlan() = shot("progress-no-plan") {
        ProgressScreen(history = emptyList(), program = null, start = LocalDate.parse("2026-11-09"))
    }

    @Test
    fun progressEmpty() = shot("progress-empty") {
        ProgressScreen(history = emptyList(), program = programById(com.myself.app.workout.GYM_PLAN_ID), start = LocalDate.parse("2026-11-09"))
    }

    @Test
    fun progressScreen() = shot("progress") {
        val sets = listOf(LoggedSet(60.0, 8, true), LoggedSet(60.0, 8, true), LoggedSet(60.0, 8, true))
        // The first two were saved with the first 12-week plan; they carry over to the gym plan.
        val history = listOf(
            WorkoutSession(
                date = "2026-11-09",
                week = 1,
                day = "A",
                finishedAt = "2026-11-09T19:00:00+00:00",
                exercises = listOf(LoggedExercise("0043", "Barbell squat", "squat", sets = sets)),
            ),
            WorkoutSession(
                date = "2026-11-11",
                week = 1,
                day = "B",
                finishedAt = "2026-11-11T19:00:00+00:00",
                exercises = listOf(LoggedExercise("0085", "Romanian deadlift", "rdl", sets = sets)),
            ),
            WorkoutSession(
                date = "2026-11-16",
                week = 2,
                day = "GA",
                planId = com.myself.app.workout.GYM_PLAN_ID,
                finishedAt = "2026-11-16T19:00:00+00:00",
                exercises = listOf(LoggedExercise("0043", "Barbell squat", "squat", sets = listOf(LoggedSet(70.0, 6, true), LoggedSet(70.0, 6, true)))),
            ),
        )
        ProgressScreen(history = history, program = programById(com.myself.app.workout.GYM_PLAN_ID), start = LocalDate.parse("2026-11-09"))
    }

    @Test
    @Config(sdk = [33], qualifiers = "w390dp-h1500dp-xhdpi", application = com.myself.app.TestApp::class)
    fun settingsNotifications() = shot("settings-notifications") {
        Column(Modifier.padding(start = 16.dp, top = 16.dp, end = 16.dp, bottom = 48.dp)) {
            NotificationSettings()
        }
    }

    @Test
    @Config(sdk = [33], qualifiers = "w390dp-h1200dp-xhdpi", application = com.myself.app.TestApp::class)
    fun settingsWorkout() = shot("settings-workout") { ModuleSettingsPage(com.myself.app.workout.WorkoutModule, onClose = {}) }

    @Test
    @Config(sdk = [33], qualifiers = "w390dp-h1200dp-xhdpi", application = com.myself.app.TestApp::class)
    fun settingsNutrition() = shot("settings-nutrition") { ModuleSettingsPage(com.myself.app.nutri.NutriModule, onClose = {}) }

    @Test
    @Config(sdk = [33], qualifiers = "w390dp-h1200dp-xhdpi", application = com.myself.app.TestApp::class)
    fun settingsMind() = shot("settings-mind") { ModuleSettingsPage(com.myself.app.mind.MindModule, onClose = {}) }

    /** Health's settings with the NAS set up and "All" under way (the model itself needs WorkManager). */
    @Test
    @Config(sdk = [33], qualifiers = "w390dp-h1200dp-xhdpi", application = com.myself.app.TestApp::class)
    fun settingsHealth() = shot("settings-health") {
        Column(Modifier.padding(16.dp), verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(16.dp)) {
            com.myself.app.vitals.HealthSettingsContent(
                state = UiState(
                    healthAvailable = true,
                    healthStatus = "Health Connect is ready.",
                    grantedCount = 17,
                    requiredCount = 18,
                    historyGranted = false,
                    historyFeatureAvailable = true,
                    settingsComplete = true,
                    history = HistoryUi(running = true, done = 120, total = 400, uploaded = 96, alreadyOnNas = 24),
                ),
                onRequestAccess = {},
                onPastDays = {},
                onAllHistory = {},
                nas = shotNas,
            )
        }
    }

    /** Workout's NAS group with the NAS set up, after it met the NAS out of reach. */
    @Test
    @Config(sdk = [33], qualifiers = "w390dp-h700dp-xhdpi", application = com.myself.app.TestApp::class)
    fun settingsWorkoutNas() {
        val app = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.app.Application>()
        app.nasProblems().worked(com.myself.app.workout.WorkoutModule.id, "2026-12-01T15:26:55+00:00")
        app.nasProblems().setConnection(com.myself.app.workout.WorkoutModule.id, "The NAS can't be reached. Your data stays on the phone.")
        shot("settings-workout-nas") {
            Column(Modifier.padding(16.dp)) {
                com.myself.app.modules.ModuleNasSettings(com.myself.app.workout.WorkoutModule, settings = shotNas)
            }
        }
        app.nasProblems().clear(com.myself.app.workout.WorkoutModule.id)
    }

    private val shotNas = com.myself.app.settings.NasSettings(
        baseUrl = "https://nas.example:5001",
        username = "alex",
        password = "secret",
        destinationFolder = "/MyHealth/Samsung Health",
        trustSelfSigned = true,
    )

    @Test
    fun settings() = shot("settings") {
        SettingsScreen(
            state = UiState(
                healthAvailable = true,
                healthStatus = "Health Connect is ready.",
                grantedCount = 18,
                requiredCount = 18,
                historyGranted = true,
                historyFeatureAvailable = true,
                dataGranted = true,
                settingsComplete = true,
                baseUrl = "https://nas.example:5001",
                username = "alex",
                hasPassword = true,
                deviceTrusted = true,
                batteryUnrestricted = true,
            ),
            onSave = { _, _, _, _, _, _ -> null },
            onSync = {},
            onTest = {},
            onBattery = {},
            onOtp = {},
            onClearLog = {},
        )
    }

    @Test
    fun nutritionFree() = shot("nutrition-free") {
        NutriScreen(nutri("plan"), {}, {}, { _, _ -> }, {}, {}, {}, {}, {}, {}, {})
    }

    @Test
    fun nutrition168() = shot("nutrition-168") {
        NutriScreen(nutri("plan", mode = "16:8", now = LocalTime(9, 0)), {}, {}, { _, _ -> }, {}, {}, {}, {}, {}, {}, {})
    }

    @Test
    fun nutrition1410() = shot("nutrition-1410") {
        NutriScreen(nutri("plan", mode = "14:10", now = LocalTime(11, 0)), {}, {}, { _, _ -> }, {}, {}, {}, {}, {}, {}, {})
    }

    @Test
    fun fastingWindow() = shot("fasting-window-edit") {
        NutriScreen(
            nutri("plan", mode = "16:8", now = LocalTime(9, 0), editing = true),
            {}, {}, { _, _ -> }, {}, {}, {}, {}, {}, {}, {},
        )
    }

    @Test
    fun tipsFasting() = shot("tips-fasting") {
        NutriScreen(nutri("tips"), {}, {}, { _, _ -> }, {}, {}, {}, {}, {}, {}, {})
    }

    @Test
    fun recipe() = shot("recipe") {
        NutriScreen(nutri("plan", recipe = "overnight-oats-skyr", servings = 1.0), {}, {}, { _, _ -> }, {}, {}, {}, {}, {}, {}, {})
    }

    @Test
    fun recipes() = shot("recipes") {
        NutriScreen(nutri("recipes"), {}, {}, { _, _ -> }, {}, {}, {}, {}, {}, {}, {})
    }

    @Test
    fun shopping() = shot("shopping") {
        NutriScreen(nutri("shopping"), {}, {}, { _, _ -> }, {}, {}, {}, {}, {}, {}, {})
    }

    @Test
    fun tips() = shot("tips") {
        NutriScreen(nutri("tips"), {}, {}, { _, _ -> }, {}, {}, {}, {}, {}, {}, {})
    }

    private fun nutri(
        section: String,
        recipe: String? = null,
        servings: Double = 1.0,
        mode: String = FREE_MODE,
        now: LocalTime = LocalTime(8, 0),
        editing: Boolean = false,
    ): NutriUi {
        val file = listOf(
            java.io.File("../core/src/commonMain/composeResources/files/nutri/nutrition_plan.json"),
            java.io.File("core/src/commonMain/composeResources/files/nutri/nutrition_plan.json"),
        ).first { it.isFile }
        return NutriUi(
            plan = decodeNutriPlan(file.readText()),
            section = section,
            day = "Seg",
            selectedDate = LocalDate.parse("2026-11-09"),
            recipeId = recipe,
            servings = servings,
            gymDays = setOf("Seg", "Qua", "Sex"),
            loading = false,
            mode = mode,
            now = now,
            editingWindow = editing,
        )
    }

    @Test
    fun mindList() = shot("mind-list") {
        com.myself.app.mind.MindHub(emptyList(), {}, {}, {}, {}, initialFilter = "essentials")
    }

    @Test
    fun mindMot() = shot("mind-mot") { com.myself.app.mind.MotPreview() }

    @Test
    fun mindReasoning() = shot("mind-reasoning") { com.myself.app.mind.ReasoningPreview() }

    @Test
    fun mindFaces() = shot("mind-faces") { com.myself.app.mind.FacesPreview() }

    @Test
    fun mindWellbeing() = shot("mind-wellbeing") {
        com.myself.app.mind.MindHub(emptyList(), {}, {}, {}, {}, initialFilter = "wellbeing")
    }

    @Test
    fun mindStart() = shot("mind-start") {
        com.myself.app.mind.MindHub(
            attempts = com.myself.app.mind.sampleAttempts(),
            onClose = {},
            onSession = {},
            onPlay = {},
            onInfo = {},
        )
    }

    @Test
    fun mindSchulte() = shot("mind-schulte") { com.myself.app.mind.SchultePreview() }

    @Test
    fun mindStroop() = shot("mind-stroop") { com.myself.app.mind.StroopPreview() }

    @Test
    fun mindNback() = shot("mind-nback") { com.myself.app.mind.NBackPreview() }

    @Test
    fun mindInfo() = shot("mind-info") {
        com.myself.app.mind.MindInfo(
            com.myself.app.mind.mindExercise("nback"),
            com.myself.app.mind.sampleAttempts(),
            {},
        )
    }

    @Test
    fun networkEmpty() = shot("network-empty") { network(com.myself.app.network.NetworkUi()) }

    @Test
    fun networkList() = shot("network-list") {
        network(com.myself.app.network.NetworkUi(people = samplePeople()))
    }

    @Test
    fun networkNew() = shot("network-new") {
        network(com.myself.app.network.NetworkUi(page = "edit"))
    }

    @Test
    fun networkPersonPage() = shot("network-person") {
        val people = samplePeople()
        network(com.myself.app.network.NetworkUi(people = people, page = "person", personId = people.first().id))
    }

    @Test
    fun networkMapPage() = shot("network-map") {
        network(com.myself.app.network.NetworkUi(people = samplePeople(), mode = "map"))
    }

    @androidx.compose.runtime.Composable
    private fun network(state: com.myself.app.network.NetworkUi) {
        com.myself.app.network.NetworkScreen(
            state, {}, {}, {}, {}, { _ -> }, {}, {}, {}, {}, {}, {},
        )
    }

    private fun samplePeople() = listOf(
        com.myself.app.network.Person("1", "Alex Rivera", "Product at Northwind", "+1 555 010 1001", "alex@example.com", "Northwind", listOf("work"), "2026-11-02", "Talked about the training plan."),
        com.myself.app.network.Person("2", "Sam Ortiz", "Engineering at Northwind", "", "sam@example.com", "Northwind", listOf("work"), "2026-10-20", ""),
        com.myself.app.network.Person("3", "Riley Chen", "", "+1 555 010 1003", "", "Workshop", listOf("event"), "2026-09-14", ""),
        com.myself.app.network.Person("4", "Jordan Lee", "", "", "", "Friend", emptyList(), null, "Met at a class."),
    )

    @Test
    fun onboarding() = shot("onboarding") { OnboardingFlow({}, today = SHOT_TODAY) }

    @Test
    fun onboardingName() = shot("onboarding-name") { OnboardingFlow({}, OnboardingStep.Name, SHOT_TODAY) }

    @Test
    fun onboardingNameTyped() {
        rule.setContent { HealthSyncTheme { OnboardingFlow({}, OnboardingStep.Name, SHOT_TODAY) } }
        rule.onNodeWithContentDescription("Name").performTextInput("Alex Rivera")
        rule.waitForIdle()
        rule.onRoot().captureRoboImage(File(dir, "onboarding-name-typed.png"))
    }

    @Test
    fun onboardingSex() = shot("onboarding-sex") { OnboardingFlow({}, OnboardingStep.Sex, SHOT_TODAY) }

    @Test
    fun onboardingSexChosen() {
        rule.setContent { HealthSyncTheme { OnboardingFlow({}, OnboardingStep.Sex, SHOT_TODAY) } }
        rule.mainClock.autoAdvance = false
        rule.onNodeWithText("Female").performClick()
        rule.mainClock.advanceTimeBy(260)
        rule.onRoot().captureRoboImage(File(dir, "onboarding-sex-chosen.png"))
    }

    @Test
    fun onboardingBirth() = shot("onboarding-birth") { OnboardingFlow({}, OnboardingStep.Birth, SHOT_TODAY) }

    @Test
    fun onboardingWeight() = shot("onboarding-weight") { OnboardingFlow({}, OnboardingStep.Weight, SHOT_TODAY) }

    @Test
    fun onboardingHeight() = shot("onboarding-height") { OnboardingFlow({}, OnboardingStep.Height, SHOT_TODAY) }

    @Test
    fun onboardingGoal() = shot("onboarding-goal") { OnboardingFlow({}, OnboardingStep.Goal, SHOT_TODAY) }

    @Test
    fun onboardingGoalOther() {
        rule.setContent { HealthSyncTheme { OnboardingFlow({}, OnboardingStep.Goal, SHOT_TODAY) } }
        rule.onNodeWithText("Other").performClick()
        rule.waitForIdle()
        rule.onNodeWithContentDescription("Your goal").performTextInput("Run a half marathon")
        rule.waitForIdle()
        rule.onRoot().captureRoboImage(File(dir, "onboarding-goal-other.png"))
    }

    /** Which modules to use; Lists and Network turned off. */
    @Test
    fun onboardingModules() {
        rule.setContent { HealthSyncTheme { OnboardingFlow({}, OnboardingStep.Modules, SHOT_TODAY) } }
        rule.onNodeWithText("Lists").performClick()
        rule.onNodeWithText("Network").performClick()
        rule.waitForIdle()
        rule.onRoot().captureRoboImage(File(dir, "onboarding-modules.png"))
    }

    /** A small phone (iPhone SE size): the cards scroll and the last one fades under the button. */
    @Test
    @Config(qualifiers = "w360dp-h620dp-xhdpi")
    fun onboardingGoalSmall() = shot("onboarding-goal-small") { OnboardingFlow({}, OnboardingStep.Goal, SHOT_TODAY) }

    @Test
    fun onboardingNas() = shot("onboarding-nas") { OnboardingFlow({}, OnboardingStep.Nas, SHOT_TODAY) }

    /** Weight typed by hand: the big number is a field and the ruler has moved to it. */
    @Test
    fun onboardingWeightTyped() {
        rule.setContent { HealthSyncTheme { OnboardingFlow({}, OnboardingStep.Weight, SHOT_TODAY) } }
        rule.onNodeWithText("70").performClick()
        rule.waitForIdle()
        rule.onNodeWithContentDescription("Weight in kilograms").performTextReplacement("74.5")
        rule.waitForIdle()
        rule.onRoot().captureRoboImage(File(dir, "onboarding-weight-typed.png"))
    }

    @Test
    fun onboardingWeightOutOfRange() {
        rule.setContent { HealthSyncTheme { OnboardingFlow({}, OnboardingStep.Weight, SHOT_TODAY) } }
        rule.onNodeWithText("type your weight").performClick()
        rule.waitForIdle()
        rule.onNodeWithContentDescription("Weight in kilograms").performTextReplacement("250")
        rule.waitForIdle()
        rule.onRoot().captureRoboImage(File(dir, "onboarding-weight-out-of-range.png"))
    }

    /** Height typed by hand: the field sits on the wheel's centre row, the wheel turned to 183. */
    @Test
    fun onboardingHeightTyped() {
        rule.setContent { HealthSyncTheme { OnboardingFlow({}, OnboardingStep.Height, SHOT_TODAY) } }
        rule.onNodeWithText("type your height").performClick()
        rule.waitForIdle()
        rule.onNodeWithContentDescription("Height in centimetres").performTextReplacement("183")
        rule.waitForIdle()
        rule.onRoot().captureRoboImage(File(dir, "onboarding-height-typed.png"))
    }

    /** DSM asked for the one-time code; three digits typed so far. */
    @Test
    fun onboardingNasCode() {
        val nas = FakeNas { com.myself.app.sync.NasSignIn.OtpRequired("Synology needs a one-time code.", revoked = false) }
        rule.setContent { HealthSyncTheme { OnboardingFlow({}, OnboardingStep.Nas, SHOT_TODAY, nas) } }
        fillNas()
        rule.onNodeWithText("Connect and start").performClick()
        rule.waitForIdle()
        rule.onNodeWithContentDescription("6-digit code").performTextInput("482")
        rule.waitForIdle()
        rule.onRoot().captureRoboImage(File(dir, "onboarding-nas-code.png"))
    }

    /** Signing in: the fields are locked and the button turns. */
    @Test
    fun onboardingNasConnecting() {
        val never = kotlinx.coroutines.CompletableDeferred<com.myself.app.sync.NasSignIn>()
        val nas = FakeNas { never.await() }
        rule.setContent { HealthSyncTheme { OnboardingFlow({}, OnboardingStep.Nas, SHOT_TODAY, nas) } }
        fillNas()
        rule.onNodeWithText("Connect and start").performClick()
        rule.waitForIdle()
        rule.onRoot().captureRoboImage(File(dir, "onboarding-nas-connecting.png"))
    }

    @Test
    fun onboardingNasConnected() {
        val nas = FakeNas { com.myself.app.sync.NasSignIn.Success("Connected.") }
        rule.setContent { HealthSyncTheme { OnboardingFlow({}, OnboardingStep.Nas, SHOT_TODAY, nas) } }
        fillNas()
        rule.mainClock.autoAdvance = false
        rule.onNodeWithText("Connect and start").performClick()
        rule.mainClock.advanceTimeBy(700)
        rule.onRoot().captureRoboImage(File(dir, "onboarding-nas-connected.png"))
    }

    @Test
    fun onboardingNasError() {
        val nas = FakeNas {
            com.myself.app.sync.NasSignIn.Failed("Could not reach the NAS. It is only available on home Wi-Fi or while OpenVPN is connected.", unreachable = true)
        }
        rule.setContent { HealthSyncTheme { OnboardingFlow({}, OnboardingStep.Nas, SHOT_TODAY, nas) } }
        fillNas()
        rule.onNodeWithText("Connect and start").performClick()
        rule.waitForIdle()
        rule.onRoot().captureRoboImage(File(dir, "onboarding-nas-error.png"))
    }

    private fun fillNas() {
        rule.onNodeWithText("NAS address").performTextInput("https://nas.example.com:5001")
        rule.onNodeWithText("DSM username").performTextInput("alex")
        rule.onNodeWithText("DSM password").performTextInput("secret")
        rule.waitForIdle()
    }

    @Test
    fun workoutSummary() = shot("workout-summary") {
        val program = programById(com.myself.app.workout.GYM_PLAN_ID)
        val start = LocalDate.parse("2026-11-09")
        val session = blankSession(start, 1, "GA", false, program).let { s ->
            s.copy(
                finishedAt = "2026-11-09T19:00:00+00:00",
                durationMinutes = 48,
                exercises = s.exercises.map { e -> e.copy(sets = e.sets.map { set -> set.copy(done = true, kg = 40.0, reps = 8) }) },
            )
        }
        WorkoutScreen(
            state = WorkoutUi(planId = program.id, planName = program.name, startDate = start, date = start, page = "summary", showSummary = true, session = session),
            onStart = {}, onFocus = {}, onToggle = { _, _ -> }, onBumpKg = { _, _, _ -> }, onBumpReps = { _, _, _ -> },
            onLight = {}, onStopRest = {}, onFinish = {}, onBackToList = {},
        )
    }

    /** Sample data only (Alex, Sam, example.com). Images land in shared/build/outputs/roborazzi. */
    private fun shot(name: String, content: @androidx.compose.runtime.Composable () -> Unit) {
        rule.setContent {
            // No password store here: the modules' NAS groups show a NAS that is not set up.
            androidx.compose.runtime.CompositionLocalProvider(
                com.myself.app.modules.LocalNasSettings provides com.myself.app.settings.NasSettings.defaults(),
            ) { HealthSyncTheme(content) }
        }
        rule.waitForIdle()
        rule.onRoot().captureRoboImage(File(dir, "$name.png"))
    }

    companion object {
        private val dir = File("build/outputs/roborazzi")
        private val SHOT_TODAY = LocalDate.parse("2026-11-12")

        @JvmStatic
        @BeforeClass
        fun prepare() {
            dir.mkdirs()
        }
    }
}
