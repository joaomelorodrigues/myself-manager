package com.myself.app.workout

/*
 * Plans that left the library. Sessions saved with them still name these ids (planId, day), so
 * they stay here, hidden, to find each logged exercise's animation, steps and dose. An active plan
 * with one of these ids moves to the library plan of the same kind (migrateActive).
 *
 * The at-home ones live with their exercises in HomePrograms.kt (LEGACY_HOME_PROGRAMS).
 */

/** Every retired plan: the five gym plans, then the four at-home ones. */
val LEGACY_PROGRAMS: List<TrainingProgram> by lazy { LEGACY_GYM_PROGRAMS + LEGACY_HOME_PROGRAMS }

private val squat = PLAN_DAYS.getValue(DayKey.A).exercises[0]
private val bench = PLAN_DAYS.getValue(DayKey.A).exercises[1]
private val cableRow = PLAN_DAYS.getValue(DayKey.A).exercises[2]
private val lateral = PLAN_DAYS.getValue(DayKey.A).exercises[3]
private val pushdown = PLAN_DAYS.getValue(DayKey.A).exercises[4]
private val deadBug = PLAN_DAYS.getValue(DayKey.A).exercises[5]
private val rdl = PLAN_DAYS.getValue(DayKey.B).exercises[0]
private val pulldown = PLAN_DAYS.getValue(DayKey.B).exercises[1]
private val dbPress = PLAN_DAYS.getValue(DayKey.B).exercises[2]
private val bulgarian = PLAN_DAYS.getValue(DayKey.B).exercises[3]
private val curl = PLAN_DAYS.getValue(DayKey.B).exercises[4]
private val legRaise = PLAN_DAYS.getValue(DayKey.B).exercises[5]
private val legPress = PLAN_DAYS.getValue(DayKey.C).exercises[0]
private val incline = PLAN_DAYS.getValue(DayKey.C).exercises[1]
private val dbRow = PLAN_DAYS.getValue(DayKey.C).exercises[2]
private val legCurl = PLAN_DAYS.getValue(DayKey.C).exercises[3]
private val rearDelt = PLAN_DAYS.getValue(DayKey.C).exercises[4]
private val calf = PLAN_DAYS.getValue(DayKey.C).exercises[5]
private val zone2 = PLAN_DAYS.getValue(DayKey.Z).exercises[0]

private val barRow = dbRow.substitute.let {
    ex("0027", it.title, it.name, "Upper back", "biceps, forearms", it.equip, Role.P,
        listOf("Hinge at the hips, back straight, bar close to your legs.", "Pull the bar to your chest, squeezing your shoulder blades.", "Lower slowly without rounding your lower back."),
        it.gif, sub("0293", "Bent-over dumbbell row", "dumbbell bent over row", "Dumbbells", "0293-BJ0Hz5L.gif"))
}

private val deadlift = ex(
    "0032", "Barbell deadlift", "barbell deadlift", "Glutes", "hamstrings, lower back, forearms", "Barbell", Role.P,
    listOf("Feet hip-width apart, bar over the middle of your feet.", "Chest up, back straight; pull the bar up close to your legs.", "Squeeze your glutes at the top and lower along the same path."),
    "0032-ila4NZS.gif",
    sub("0085", "Romanian deadlift", "barbell romanian deadlift", "Barbell", "0085-wQ2c4XD.gif"),
    legs = true,
)

private val ohp = ex(
    "1456", "Barbell military press", "barbell standing close grip military press", "Shoulders", "triceps, core", "Barbell", Role.P,
    listOf("Stand with the bar on the front of your shoulders, hands shoulder-width apart.", "Press the bar overhead without arching your lower back.", "Lower to your chin and repeat."),
    "1456-wdRZISl.gif",
    sub("0426", "Dumbbell shoulder press", "dumbbell standing overhead press", "Dumbbells", "0426-A6wtbuL.gif"),
)

private val legExtension = ex(
    "0585", "Leg extension", "lever leg extension", "Quads", "calves", "Machine", Role.A,
    listOf("Sit with your knees in line with the machine's pivot.", "Straighten your legs without lifting your hips.", "Lower slowly into a stretch."),
    "0585-my33uHU.gif",
    sub("0410", "Bulgarian split squat", "dumbbell single leg split squat", "Dumbbells", "0410-qx4fgX7.gif"),
    legs = true,
)

private fun day(id: String, label: String, weekday: String, exercises: List<PlanExercise>) =
    ProgramDay(id, label, weekday, exercises)

private val hypertrophyPhases = listOf(
    PhaseBand(3, "F1", "Base"),
    PhaseBand(6, "F2", "Hypertrophy"),
    PhaseBand(7, "DL", "Deload"),
    PhaseBand(8, "W12", "Consolidate"),
)

/** The five gym plans of the first library, as they were. */
internal val LEGACY_GYM_PROGRAMS: List<TrainingProgram> = listOf(
    TrainingProgram(
        id = FULL_BODY_PLAN_ID,
        name = "Full body 12 weeks",
        goal = "Muscle",
        level = "Beginner",
        daysPerWeek = 4,
        weeks = 12,
        sessionMinutes = 55,
        summary = "Three full-body days and a zone 2 Saturday. Technique first, then more load.",
        rhythmLabel = "3 days + cardio",
        days = listOf(
            day("A", "Workout A", "Monday", PLAN_DAYS.getValue(DayKey.A).exercises),
            day("B", "Workout B", "Wednesday", PLAN_DAYS.getValue(DayKey.B).exercises),
            day("C", "Workout C", "Friday", PLAN_DAYS.getValue(DayKey.C).exercises),
            ProgramDay("Z", "Zone 2", "Saturday", PLAN_DAYS.getValue(DayKey.Z).exercises, zone2 = true),
        ),
        pattern = listOf(0, -1, 1, -1, 2, 3, -1),
        phases = listOf(
            PhaseBand(4, "F1", "Phase 1 · Base and technique"),
            PhaseBand(7, "F2", "Phase 2 · Hypertrophy"),
            PhaseBand(8, "DL", "Deload"),
            PhaseBand(11, "F3", "Phase 3 · Strength-hypertrophy"),
            PhaseBand(12, "W12", "Week 12 · Consolidate and measure"),
        ),
    ),
    TrainingProgram(
        id = "upper-lower",
        name = "Upper / lower",
        goal = "Hypertrophy",
        level = "Intermediate",
        daysPerWeek = 4,
        weeks = 10,
        sessionMinutes = 60,
        summary = "Each muscle twice a week. Upper on Monday and Thursday, lower on Tuesday and Friday.",
        days = listOf(
            day("UA", "Upper A", "Monday", listOf(bench, barRow, ohp, lateral, pushdown, curl)),
            day("LA", "Lower A", "Tuesday", listOf(squat, rdl, legPress, legCurl, calf, legRaise)),
            day("UB", "Upper B", "Thursday", listOf(incline, pulldown, cableRow, dbPress, rearDelt, pushdown)),
            day("LB", "Lower B", "Friday", listOf(legPress, bulgarian, legExtension, rdl, calf, deadBug)),
        ),
        pattern = listOf(0, 1, -1, 2, 3, -1, -1),
        phases = listOf(
            PhaseBand(3, "F1", "Base"),
            PhaseBand(6, "F2", "Hypertrophy"),
            PhaseBand(7, "DL", "Deload"),
            PhaseBand(10, "F3", "Strength-hypertrophy"),
        ),
    ),
    TrainingProgram(
        id = "ppl-6",
        name = "Push / pull / legs",
        goal = "Hypertrophy",
        level = "Intermediate",
        daysPerWeek = 6,
        weeks = 8,
        sessionMinutes = 55,
        summary = "The classic six-day split. Rest on Sunday. Only worth it if your week is really free.",
        days = listOf(
            day("PU1", "Push A", "Monday", listOf(bench, ohp, incline, lateral, pushdown)),
            day("PL1", "Pull A", "Tuesday", listOf(pulldown, barRow, cableRow, curl, rearDelt)),
            day("PE1", "Legs A", "Wednesday", listOf(squat, rdl, legPress, legCurl, calf)),
            day("PU2", "Push B", "Thursday", listOf(incline, bench, dbPress, lateral, pushdown)),
            day("PL2", "Pull B", "Friday", listOf(cableRow, dbRow, pulldown, curl, rearDelt)),
            day("PE2", "Legs B", "Saturday", listOf(legPress, bulgarian, legExtension, legCurl, calf)),
        ),
        pattern = listOf(0, 1, 2, 3, 4, 5, -1),
        phases = hypertrophyPhases,
    ),
    TrainingProgram(
        id = "strength-5x5",
        name = "Strength 5×5",
        goal = "Strength",
        level = "Beginner",
        daysPerWeek = 3,
        weeks = 12,
        sessionMinutes = 50,
        summary = "Squat, bench press, row, military press and deadlift. Complete 5×5 and add weight next session.",
        days = listOf(
            day("A", "Workout A", "Monday and Friday", listOf(squat, bench, barRow)),
            day("B", "Workout B", "Wednesday", listOf(squat, ohp, deadlift)),
        ),
        pattern = listOf(0, -1, 1, -1, 0, -1, -1),
        altPattern = listOf(1, -1, 0, -1, 1, -1, -1),
        phases = listOf(
            PhaseBand(5, "F3", "Linear progression"),
            PhaseBand(6, "DL", "Deload"),
            PhaseBand(11, "F3", "Linear progression"),
            PhaseBand(12, "DL", "Deload"),
        ),
        linear = true,
    ),
    TrainingProgram(
        id = "busy-week",
        name = "Busy week",
        goal = "Muscle",
        level = "Beginner",
        daysPerWeek = 2,
        weeks = 8,
        sessionMinutes = 45,
        summary = "Two short full-body sessions. For when you only have Monday and Thursday.",
        days = listOf(
            day("A", "Full body A", "Monday", listOf(squat, bench, barRow, pushdown, deadBug)),
            day("B", "Full body B", "Thursday", listOf(rdl, ohp, pulldown, bulgarian, calf)),
        ),
        pattern = listOf(0, -1, -1, 1, -1, -1, -1),
        phases = hypertrophyPhases,
    ),
)
