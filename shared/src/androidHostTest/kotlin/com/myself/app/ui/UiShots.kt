package com.myself.app.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.unit.dp
import com.github.takahirom.roborazzi.captureRoboImage
import com.myself.app.mind.MindHomeCard
import com.myself.app.network.NetworkHomeCard
import com.myself.app.nutri.NextMeal
import com.myself.app.nutri.NutriHomeCard
import com.myself.app.ui.theme.HealthSyncTheme
import com.myself.app.vitals.TodayVitals
import com.myself.app.vitals.VitalsHomeCard
import com.myself.app.workout.WeekMarks
import com.myself.app.workout.WorkoutSession
import com.myself.app.workout.weekStrip
import java.io.File
import kotlinx.datetime.LocalDate
import org.junit.BeforeClass
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Screenshots of the whole app: Today with every module's card, Settings and onboarding. Each module has its own. */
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
    @Config(sdk = [33], qualifiers = "w390dp-h1500dp-xhdpi", application = com.myself.app.TestApp::class)
    fun settingsNotifications() = shot("settings-notifications") {
        Column(Modifier.padding(start = 16.dp, top = 16.dp, end = 16.dp, bottom = 48.dp)) {
            NotificationSettings()
        }
    }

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
