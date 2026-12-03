package com.myself.app.nutri

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import com.github.takahirom.roborazzi.captureRoboImage
import com.myself.app.ui.ModuleSettingsPage
import com.myself.app.ui.theme.HealthSyncTheme
import java.io.File
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import org.junit.BeforeClass
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Screenshots of Nutrition: the plan with each fasting mode, recipes, shopping, tips and its settings. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [33], qualifiers = "w390dp-h844dp-xhdpi", application = com.myself.app.TestApp::class)
class NutriShots {
    @get:Rule
    val rule = createComposeRule()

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
            java.io.File("../../core/src/commonMain/composeResources/files/nutri/nutrition_plan.json"),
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
    @Config(sdk = [33], qualifiers = "w390dp-h1200dp-xhdpi", application = com.myself.app.TestApp::class)
    fun settingsNutrition() = shot("settings-nutrition") { ModuleSettingsPage(NutriModule, onClose = {}) }

    /** Sample data only (Alex, Sam, example.com). Images land in modules/nutri/build/outputs/roborazzi. */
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

        @JvmStatic
        @BeforeClass
        fun prepare() {
            dir.mkdirs()
        }
    }
}
