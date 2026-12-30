package com.myselfmanager.app.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.unit.dp
import com.github.takahirom.roborazzi.captureRoboImage
import com.myselfmanager.app.mind.MindHomeCard
import com.myselfmanager.app.network.NetworkHomeCard
import com.myselfmanager.app.meals.MealsHomeCard
import com.myselfmanager.app.ui.theme.AccentPalette
import com.myselfmanager.app.ui.theme.AppAccent
import com.myselfmanager.app.ui.theme.HealthSyncTheme
import com.myselfmanager.app.tasks.TasksCard
import com.myselfmanager.app.tasks.TasksHomeCard
import com.myselfmanager.app.ui.theme.HomeIcon
import com.myselfmanager.app.ui.theme.HomeItem
import com.myselfmanager.app.vitals.TodayVitals
import com.myselfmanager.app.vitals.VitalsHomeCard
import java.io.File
import kotlinx.datetime.LocalDate
import org.junit.After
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
@Config(sdk = [33], qualifiers = "w390dp-h844dp-xhdpi", application = com.myselfmanager.app.TestApp::class)
class UiShots {
    @get:Rule
    val rule = createComposeRule()

    /** The accent is the whole app's: a test that picks one puts orange back. */
    @After
    fun orangeAgain() {
        AppAccent.palette = AccentPalette.ORANGE
    }

    @Test
    fun home() = shot("home") {
        HomeScreen(
            greeting = "Good morning",
            dateLabel = "Monday, 9 November",
            onSettings = {},
            onAdd = {},
            dayRows = listOf(
                DayRow("Workout", false),
                DayRow("Lunch", true),
                DayRow("Dinner", false),
            ),
        ) {
            MealsHomeCard("Lunch today", "Chickpea, feta and herb salad", "Then dinner: Bacalhau à Brás · 6 to buy") {}
            NetworkHomeCard(
                listOf(
                    com.myselfmanager.app.network.FollowUp("1", "Marta Silva", 74),
                    com.myselfmanager.app.network.FollowUp("2", "Pedro Alves", 41),
                ),
                onNetwork = {},
                onPerson = {},
                onContacted = {},
            )
            MindHomeCard {}
            VitalsHomeCard(TodayVitals(sleep = "7h12", steps = "8,420", protein = "142 g")) {}
            HomeItem("Lists", "5 lists", null, onClick = {}, leading = { HomeIcon(com.myselfmanager.app.lists.ListsModule.icon, com.myselfmanager.app.lists.ListsModule.tint) }, quiet = true)
            TasksHomeCard(TasksCard(emptyList(), open = 4), onTasks = {}, onTask = {}, onDone = {})
        }
    }

    /** A fresh install: no plan. The workout lives in the Workout tab. */
    @Test
    fun todayNoPlan() = shot("home-no-plan") {
        HomeScreen(
            greeting = "Good afternoon, Ana",
            dateLabel = "Thursday, 12 November",
            onSettings = {},
            onAdd = {},
            dayRows = listOf(DayRow("Lunch", true), DayRow("Snack", false), DayRow("Dinner", false)),
        ) {
            MealsHomeCard("Meal Planner", "Nothing planned", "6 recipes", quiet = true) {}
        }
    }

    @Test
    fun settings() = shot("settings") {
        SettingsScreen()
    }

    @Test
    fun settingsAccount() {
        // As on a phone where nothing holds the reminders back.
        org.robolectric.shadows.ShadowAlarmManager.setCanScheduleExactAlarms(true)
        rule.setContent { HealthSyncTheme { SettingsScreen() } }
        rule.onNodeWithContentDescription("Account, closed").performClick()
        rule.waitForIdle()
        rule.onRoot().captureRoboImage(File(dir, "settings-account.png"))
    }

    /** Settings → Colour, teal picked: the card, the switches and the icons follow at once. */
    @Test
    @Config(sdk = [33], qualifiers = "w390dp-h1500dp-xhdpi", application = com.myselfmanager.app.TestApp::class)
    fun settingsColour() {
        rule.setContent { HealthSyncTheme { SettingsScreen() } }
        rule.onNodeWithContentDescription("Colour, closed").performClick()
        rule.onNodeWithTag("accent-teal").performClick()
        rule.waitForIdle()
        rule.onRoot().captureRoboImage(File(dir, "settings-colour.png"))
    }

    /** Today in blue, to see the cards with another accent. */
    @Test
    fun homeBlue() {
        rule.setContent {
            HealthSyncTheme {
                HomeScreen(
                    greeting = "Good morning",
                    dateLabel = "Monday, 9 November",
                    onSettings = {},
                    dayRows = listOf(DayRow("Workout", true), DayRow("Lunch", false)),
                ) {
                    MindHomeCard {}
                    VitalsHomeCard(TodayVitals(sleep = "7h12", steps = "8,420", protein = "142 g")) {}
                }
            }
        }
        rule.runOnIdle { AppAccent.palette = AccentPalette.BLUE }
        rule.waitForIdle()
        rule.onRoot().captureRoboImage(File(dir, "home-blue.png"))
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

    @Test
    fun onboardingAccount() = shot("onboarding-account") { OnboardingFlow({}, OnboardingStep.Account, SHOT_TODAY) }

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

    /** Sample data only (Alex, Sam, example.com). Images land in apps/shared/build/outputs/roborazzi. */
    private fun shot(name: String, content: @androidx.compose.runtime.Composable () -> Unit) {
        rule.setContent {
            HealthSyncTheme(content)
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
