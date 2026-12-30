package com.myselfmanager.app.vitals

import com.myselfmanager.app.settings.UserProfile
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class HealthTargetsTest {
    private val today = LocalDate(2026, 12, 30)
    private val man = UserProfile(sex = "M", birthDate = "1990-01-01", heightCm = "180", weightKg = "80", goal = "Stay fit")

    @Test
    fun byTheFormulaAndTheGoal() {
        // Resting: 800 + 1125 - 180 + 5 = 1750 kcal.
        assertEquals(HealthTargets(110, 2650), healthTargets(man, null, today))
        assertEquals(HealthTargets(130, 2900), healthTargets(man.copy(goal = "Build muscle"), null, today))
        assertEquals(HealthTargets(160, 2250), healthTargets(man.copy(goal = "Lose fat"), null, today))
        assertEquals(2400, healthTargets(man.copy(sex = "F"), null, today)?.kcal)
        assertEquals(2500, healthTargets(man.copy(sex = ""), null, today)?.kcal)
    }

    @Test
    fun theWeightMeasuredCountsOverTheOneGiven() {
        assertEquals(125, healthTargets(man, 90.0, today)?.proteinG)
    }

    @Test
    fun aHighWeightDoesntAskForMoreAndMoreProtein() {
        assertEquals(135, healthTargets(man, 150.0, today)?.proteinG) // as for 97 kg
    }

    @Test
    fun whatIsMissingLeavesOutWhatNeedsIt() {
        assertNull(healthTargets(UserProfile(), null, today))
        assertEquals(HealthTargets(110, null), healthTargets(man.copy(heightCm = ""), null, today))
        assertNull(healthTargets(man.copy(birthDate = "2010-06-01"), null, today)?.kcal) // a minor
    }
}
