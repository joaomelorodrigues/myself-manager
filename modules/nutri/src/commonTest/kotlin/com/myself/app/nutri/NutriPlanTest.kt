package com.myself.app.nutri

import com.myself.app.platform.plusDays
import com.myself.app.platform.readBundledTextBlocking
import com.myself.app.platform.systemFileSystem
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import okio.Path.Companion.toPath
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class NutriPlanTest {
    @Test
    fun bundledPlanHasTheWeekAndSeventeenRecipes() {
        val plan = bundledPlan()
        assertEquals(7, plan.weekPlan.size)
        assertEquals(17, plan.recipes.size)
        assertTrue(plan.day("Seg")!!.training)
        assertEquals("overnight-oats-skyr", plan.day("Seg")!!.meals.first().recipeId)
        // The document's day codes stay as they are; the screen shows English weekdays.
        assertEquals("Seg", dayCode(LocalDate.parse("2026-11-09")))
        assertEquals("Mon", dayCodeLabel("Seg"))
        assertEquals("Sun", dayCodeLabel("Dom"))
        val next = nextMeal(plan, LocalDate.parse("2026-11-09"), LocalTime(9, 0))
        assertEquals("lanche", next!!.meal.slot)
        assertEquals("fruta-frutos-secos", next.meal.recipeId)
        val monday = LocalDate.parse("2026-11-09")
        val sixteen = DayChoice("16:8")
        val first = agenda(plan, monday, sixteen).first()
        assertEquals(LocalTime(12, 0), first.time)
        assertEquals("overnight-oats-skyr", first.recipeId)
        val mode = plan.fasting.mode("16:8")!!
        val shifted = shiftWindow(mode, sixteen, 15)
        val window = windowOf(mode, shifted)
        assertEquals(LocalTime(12, 15), window.first)
        assertEquals(LocalTime(20, 15), window.second)
        assertTrue(!supperInsideWindow(sixteen, LocalTime(20, 0)))
        assertTrue(supperInsideWindow(DayChoice(FREE_MODE), null))
        assertTrue(plan.fasting.guidance.isNotEmpty())
        assertTrue(plan.disclaimer.contains("nutricionista"))
    }

    @Test
    fun withoutFastingLunchDinnerAndSupperAreAtOneHalfPastSevenAndTen() {
        val monday = LocalDate.parse("2026-11-09")
        val times = agenda(bundledPlan(), monday, DayChoice(FREE_MODE)).associate { it.slot to it.time }
        assertEquals(LocalTime(13, 0), times["almoço"])
        assertEquals(LocalTime(19, 30), times["jantar"])
        assertEquals(LocalTime(22, 0), times["ceia"])
        // The 22:00 supper still fits a window that closes at 22:00, not one that closes at 21:30.
        assertTrue(supperInsideWindow(DayChoice("16:8"), LocalTime(22, 0)))
        assertTrue(!supperInsideWindow(DayChoice("16:8"), LocalTime(21, 30)))
    }

    @Test
    fun afterTheLastMealTheNextOneUsesTomorrowsChoice() {
        val plan = bundledPlan()
        val monday = LocalDate.parse("2026-11-09")
        val tomorrow = DayChoice("16:8")
        val next = nextAgenda(plan, monday, LocalTime(23, 59), DayChoice(), tomorrow)!!
        assertEquals(agenda(plan, monday.plusDays(1), tomorrow).first().time, next.time)
    }

    /**
     * The plan shipped in `composeResources/files/nutri/`. JVM tests run in the module
     * folder (or the repo root), so the file is read from disk there; elsewhere (the iOS
     * simulator) it comes from the bundled resources.
     */
    private fun bundledPlan(): NutriPlan {
        val onDisk = listOf(
            "../../core/src/commonMain/composeResources/files/nutri/nutrition_plan.json",
            "core/src/commonMain/composeResources/files/nutri/nutrition_plan.json",
        ).map { it.toPath() }.firstOrNull { systemFileSystem.exists(it) }
        val text = onDisk?.let { path -> systemFileSystem.read(path) { readUtf8() } }
            ?: readBundledTextBlocking("files/nutri/nutrition_plan.json")
        return decodeNutriPlan(text)
    }
}
