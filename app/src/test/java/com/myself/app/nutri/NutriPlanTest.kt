package com.myself.app.nutri

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime

class NutriPlanTest {
    @Test
    fun bundledPlanHasTheWeekAndSeventeenRecipes() {
        val file = listOf(
            java.io.File("app/src/main/assets/nutri/plano_nutricao.json"),
            java.io.File("src/main/assets/nutri/plano_nutricao.json"),
        ).first { it.isFile }
        val plan = decodeNutriPlan(file.readText())
        assertEquals(7, plan.weekPlan.size)
        assertEquals(17, plan.recipes.size)
        assertTrue(plan.day("Seg")!!.training)
        assertEquals("overnight-oats-skyr", plan.day("Seg")!!.meals.first().recipeId)
        val next = nextMeal(plan, LocalDate.parse("2026-11-09"), LocalTime.of(9, 0))
        assertEquals("lanche", next!!.meal.slot)
        assertEquals("fruta-frutos-secos", next.meal.recipeId)
        val monday = LocalDate.parse("2026-11-09")
        val sixteen = DayChoice("16:8")
        val first = agenda(plan, monday, sixteen).first()
        assertEquals(LocalTime.of(12, 0), first.time)
        assertEquals("overnight-oats-skyr", first.recipeId)
        val mode = plan.fasting.mode("16:8")!!
        val shifted = shiftWindow(mode, sixteen, 15)
        val window = windowOf(mode, shifted)
        assertEquals(LocalTime.of(12, 15), window.first)
        assertEquals(LocalTime.of(20, 15), window.second)
        assertTrue(!supperInsideWindow(sixteen, LocalTime.of(20, 0)))
        assertTrue(supperInsideWindow(DayChoice("livre"), null))
        assertTrue(plan.fasting.guidance.isNotEmpty())
        assertTrue(plan.disclaimer.contains("nutricionista"))
    }

    @Test
    fun afterTheLastMealTheNextOneUsesTomorrowsChoice() {
        val file = listOf(
            java.io.File("app/src/main/assets/nutri/plano_nutricao.json"),
            java.io.File("src/main/assets/nutri/plano_nutricao.json"),
        ).first { it.isFile }
        val plan = decodeNutriPlan(file.readText())
        val monday = LocalDate.parse("2026-11-09")
        val tomorrow = DayChoice("16:8")
        val next = nextAgenda(plan, monday, LocalTime.of(23, 59), DayChoice(), tomorrow)!!
        assertEquals(agenda(plan, monday.plusDays(1), tomorrow).first().time, next.time)
    }
}
