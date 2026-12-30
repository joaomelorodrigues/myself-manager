package com.myselfmanager.app.health

import platform.HealthKit.HKCategoryType
import platform.HealthKit.HKCategoryTypeIdentifierSleepAnalysis
import platform.HealthKit.HKCorrelationType
import platform.HealthKit.HKCorrelationTypeIdentifierBloodPressure
import platform.HealthKit.HKCorrelationTypeIdentifierFood
import platform.HealthKit.HKObjectType
import platform.HealthKit.HKQuantityType
import platform.HealthKit.HKQuantityTypeIdentifierActiveEnergyBurned
import platform.HealthKit.HKQuantityTypeIdentifierBasalEnergyBurned
import platform.HealthKit.HKQuantityTypeIdentifierBloodPressureDiastolic
import platform.HealthKit.HKQuantityTypeIdentifierBloodPressureSystolic
import platform.HealthKit.HKQuantityTypeIdentifierBodyFatPercentage
import platform.HealthKit.HKQuantityTypeIdentifierBodyMass
import platform.HealthKit.HKQuantityTypeIdentifierDietaryBiotin
import platform.HealthKit.HKQuantityTypeIdentifierDietaryCaffeine
import platform.HealthKit.HKQuantityTypeIdentifierDietaryCalcium
import platform.HealthKit.HKQuantityTypeIdentifierDietaryCarbohydrates
import platform.HealthKit.HKQuantityTypeIdentifierDietaryChloride
import platform.HealthKit.HKQuantityTypeIdentifierDietaryCholesterol
import platform.HealthKit.HKQuantityTypeIdentifierDietaryChromium
import platform.HealthKit.HKQuantityTypeIdentifierDietaryCopper
import platform.HealthKit.HKQuantityTypeIdentifierDietaryEnergyConsumed
import platform.HealthKit.HKQuantityTypeIdentifierDietaryFatMonounsaturated
import platform.HealthKit.HKQuantityTypeIdentifierDietaryFatPolyunsaturated
import platform.HealthKit.HKQuantityTypeIdentifierDietaryFatSaturated
import platform.HealthKit.HKQuantityTypeIdentifierDietaryFatTotal
import platform.HealthKit.HKQuantityTypeIdentifierDietaryFiber
import platform.HealthKit.HKQuantityTypeIdentifierDietaryFolate
import platform.HealthKit.HKQuantityTypeIdentifierDietaryIodine
import platform.HealthKit.HKQuantityTypeIdentifierDietaryIron
import platform.HealthKit.HKQuantityTypeIdentifierDietaryMagnesium
import platform.HealthKit.HKQuantityTypeIdentifierDietaryManganese
import platform.HealthKit.HKQuantityTypeIdentifierDietaryMolybdenum
import platform.HealthKit.HKQuantityTypeIdentifierDietaryNiacin
import platform.HealthKit.HKQuantityTypeIdentifierDietaryPantothenicAcid
import platform.HealthKit.HKQuantityTypeIdentifierDietaryPhosphorus
import platform.HealthKit.HKQuantityTypeIdentifierDietaryPotassium
import platform.HealthKit.HKQuantityTypeIdentifierDietaryProtein
import platform.HealthKit.HKQuantityTypeIdentifierDietaryRiboflavin
import platform.HealthKit.HKQuantityTypeIdentifierDietarySelenium
import platform.HealthKit.HKQuantityTypeIdentifierDietarySodium
import platform.HealthKit.HKQuantityTypeIdentifierDietarySugar
import platform.HealthKit.HKQuantityTypeIdentifierDietaryThiamin
import platform.HealthKit.HKQuantityTypeIdentifierDietaryVitaminA
import platform.HealthKit.HKQuantityTypeIdentifierDietaryVitaminB12
import platform.HealthKit.HKQuantityTypeIdentifierDietaryVitaminB6
import platform.HealthKit.HKQuantityTypeIdentifierDietaryVitaminC
import platform.HealthKit.HKQuantityTypeIdentifierDietaryVitaminD
import platform.HealthKit.HKQuantityTypeIdentifierDietaryVitaminE
import platform.HealthKit.HKQuantityTypeIdentifierDietaryVitaminK
import platform.HealthKit.HKQuantityTypeIdentifierDietaryWater
import platform.HealthKit.HKQuantityTypeIdentifierDietaryZinc
import platform.HealthKit.HKQuantityTypeIdentifierDistanceCycling
import platform.HealthKit.HKQuantityTypeIdentifierDistanceSwimming
import platform.HealthKit.HKQuantityTypeIdentifierDistanceWalkingRunning
import platform.HealthKit.HKQuantityTypeIdentifierHeartRate
import platform.HealthKit.HKQuantityTypeIdentifierHeight
import platform.HealthKit.HKQuantityTypeIdentifierLeanBodyMass
import platform.HealthKit.HKQuantityTypeIdentifierOxygenSaturation
import platform.HealthKit.HKQuantityTypeIdentifierRespiratoryRate
import platform.HealthKit.HKQuantityTypeIdentifierRestingHeartRate
import platform.HealthKit.HKQuantityTypeIdentifierStepCount
import platform.HealthKit.HKSampleType
import platform.HealthKit.HKUnit
import platform.HealthKit.HKWorkoutType

/** One nutrient of a `NutritionInput`, named like `HealthConnectGateway`'s `NutritionRecord.toInput()`. */
internal class Nutrient(val name: String, val type: HKQuantityType, val unit: HKUnit, val unitLabel: String)

/** The HealthKit types this app reads, and which JSON record group each one fills. */
internal object HealthKitTypes {
    val steps = quantity(HKQuantityTypeIdentifierStepCount)
    val distances = listOf(
        quantity(HKQuantityTypeIdentifierDistanceWalkingRunning),
        quantity(HKQuantityTypeIdentifierDistanceCycling),
        quantity(HKQuantityTypeIdentifierDistanceSwimming),
    )
    val activeEnergy = quantity(HKQuantityTypeIdentifierActiveEnergyBurned)

    /** Only read for the day's total calories (active + basal); there are no raw total records. */
    val basalEnergy = quantity(HKQuantityTypeIdentifierBasalEnergyBurned)
    val workout: HKWorkoutType = HKObjectType.workoutType()
    val heartRate = quantity(HKQuantityTypeIdentifierHeartRate)
    val restingHeartRate = quantity(HKQuantityTypeIdentifierRestingHeartRate)
    val sleep: HKCategoryType = requireNotNull(HKObjectType.categoryTypeForIdentifier(HKCategoryTypeIdentifierSleepAnalysis))
    val bodyMass = quantity(HKQuantityTypeIdentifierBodyMass)
    val bodyFat = quantity(HKQuantityTypeIdentifierBodyFatPercentage)
    val leanBodyMass = quantity(HKQuantityTypeIdentifierLeanBodyMass)
    val height = quantity(HKQuantityTypeIdentifierHeight)
    val oxygenSaturation = quantity(HKQuantityTypeIdentifierOxygenSaturation)
    val systolic = quantity(HKQuantityTypeIdentifierBloodPressureSystolic)
    val diastolic = quantity(HKQuantityTypeIdentifierBloodPressureDiastolic)
    val respiratoryRate = quantity(HKQuantityTypeIdentifierRespiratoryRate)
    val water = quantity(HKQuantityTypeIdentifierDietaryWater)

    /** Read-only containers: HealthKit grants their parts (systolic/diastolic, nutrients), never the correlation itself. */
    val bloodPressure: HKCorrelationType = requireNotNull(HKObjectType.correlationTypeForIdentifier(HKCorrelationTypeIdentifierBloodPressure))
    val food: HKCorrelationType = requireNotNull(HKObjectType.correlationTypeForIdentifier(HKCorrelationTypeIdentifierFood))

    /** Same names and order as the Android export. HealthKit has no energy from fat, folic acid, trans or unsaturated fat. */
    val nutrients: List<Nutrient> = listOf(
        grams("biotin", HKQuantityTypeIdentifierDietaryBiotin),
        grams("caffeine", HKQuantityTypeIdentifierDietaryCaffeine),
        grams("calcium", HKQuantityTypeIdentifierDietaryCalcium),
        Nutrient("energy", quantity(HKQuantityTypeIdentifierDietaryEnergyConsumed), Units.kcal, "kcal"),
        grams("chloride", HKQuantityTypeIdentifierDietaryChloride),
        grams("cholesterol", HKQuantityTypeIdentifierDietaryCholesterol),
        grams("chromium", HKQuantityTypeIdentifierDietaryChromium),
        grams("copper", HKQuantityTypeIdentifierDietaryCopper),
        grams("dietaryFiber", HKQuantityTypeIdentifierDietaryFiber),
        grams("folate", HKQuantityTypeIdentifierDietaryFolate),
        grams("iodine", HKQuantityTypeIdentifierDietaryIodine),
        grams("iron", HKQuantityTypeIdentifierDietaryIron),
        grams("magnesium", HKQuantityTypeIdentifierDietaryMagnesium),
        grams("manganese", HKQuantityTypeIdentifierDietaryManganese),
        grams("molybdenum", HKQuantityTypeIdentifierDietaryMolybdenum),
        grams("monounsaturatedFat", HKQuantityTypeIdentifierDietaryFatMonounsaturated),
        grams("niacin", HKQuantityTypeIdentifierDietaryNiacin),
        grams("pantothenicAcid", HKQuantityTypeIdentifierDietaryPantothenicAcid),
        grams("phosphorus", HKQuantityTypeIdentifierDietaryPhosphorus),
        grams("polyunsaturatedFat", HKQuantityTypeIdentifierDietaryFatPolyunsaturated),
        grams("potassium", HKQuantityTypeIdentifierDietaryPotassium),
        grams("protein", HKQuantityTypeIdentifierDietaryProtein),
        grams("riboflavin", HKQuantityTypeIdentifierDietaryRiboflavin),
        grams("saturatedFat", HKQuantityTypeIdentifierDietaryFatSaturated),
        grams("selenium", HKQuantityTypeIdentifierDietarySelenium),
        grams("sodium", HKQuantityTypeIdentifierDietarySodium),
        grams("sugar", HKQuantityTypeIdentifierDietarySugar),
        grams("thiamin", HKQuantityTypeIdentifierDietaryThiamin),
        grams("totalCarbohydrate", HKQuantityTypeIdentifierDietaryCarbohydrates),
        grams("totalFat", HKQuantityTypeIdentifierDietaryFatTotal),
        grams("vitaminA", HKQuantityTypeIdentifierDietaryVitaminA),
        grams("vitaminB12", HKQuantityTypeIdentifierDietaryVitaminB12),
        grams("vitaminB6", HKQuantityTypeIdentifierDietaryVitaminB6),
        grams("vitaminC", HKQuantityTypeIdentifierDietaryVitaminC),
        grams("vitaminD", HKQuantityTypeIdentifierDietaryVitaminD),
        grams("vitaminE", HKQuantityTypeIdentifierDietaryVitaminE),
        grams("vitaminK", HKQuantityTypeIdentifierDietaryVitaminK),
        grams("zinc", HKQuantityTypeIdentifierDietaryZinc),
    )

    /**
     * JSON record groups filled on iOS, in export order, with the types whose oldest
     * sample dates the group in the history scan.
     *
     * Not filled: `totalCalories` (HealthKit has no total-energy records; the day total
     * is active + basal) and `heartRateVariabilityRmssd` (HealthKit only stores SDNN,
     * a different measure).
     */
    val groups: List<Pair<String, List<HKSampleType>>> = listOf(
        "steps" to listOf(steps),
        "distance" to distances,
        "activeCalories" to listOf(activeEnergy),
        "exerciseSessions" to listOf(workout),
        "heartRate" to listOf(heartRate),
        "restingHeartRate" to listOf(restingHeartRate),
        "sleepSessions" to listOf(sleep),
        "weight" to listOf(bodyMass),
        "bodyFat" to listOf(bodyFat),
        "leanBodyMass" to listOf(leanBodyMass),
        "height" to listOf(height),
        "oxygenSaturation" to listOf(oxygenSaturation),
        "bloodPressure" to listOf(systolic),
        "respiratoryRate" to listOf(respiratoryRate),
        "nutrition" to nutrients.map { it.type },
        "hydration" to listOf(water),
    )

    /** Everything the authorization sheet asks to read. */
    val readTypes: Set<HKObjectType> = buildSet {
        groups.forEach { (_, types) -> addAll(types) }
        add(basalEnergy)
        add(diastolic)
    }

    private fun quantity(identifier: String?): HKQuantityType =
        requireNotNull(HKObjectType.quantityTypeForIdentifier(identifier)) { "Unknown HealthKit type $identifier" }

    private fun grams(name: String, identifier: String?) = Nutrient(name, quantity(identifier), Units.gram, "g")
}

/** HealthKit units used for the export. Unit strings follow `HKUnit.unitFromString`. */
internal object Units {
    val count: HKUnit = HKUnit.unitFromString("count")
    val perMinute: HKUnit = HKUnit.unitFromString("count/min")
    val kcal: HKUnit = HKUnit.unitFromString("kcal")
    val meter: HKUnit = HKUnit.unitFromString("m")
    val centimeter: HKUnit = HKUnit.unitFromString("cm")
    val kilogram: HKUnit = HKUnit.unitFromString("kg")
    val gram: HKUnit = HKUnit.unitFromString("g")
    val milliliter: HKUnit = HKUnit.unitFromString("mL")
    val mmHg: HKUnit = HKUnit.unitFromString("mmHg")

    /** HealthKit percentages are fractions (0.21 = 21 %). */
    val fraction: HKUnit = HKUnit.unitFromString("%")
}
