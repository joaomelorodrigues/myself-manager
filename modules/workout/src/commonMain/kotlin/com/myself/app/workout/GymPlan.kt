package com.myself.app.workout

import com.myself.app.workout.Role.A
import com.myself.app.workout.Role.P
import com.myself.app.workout.Role.S

/*
 * The library's gym plan: twelve weeks, three full-body sessions of about an hour (Monday,
 * Wednesday, Friday) and an easy Saturday of zone-2 cardio.
 *
 * Each session opens with 5 min of easy cardio and a mobility drill, then two main lifts, two
 * secondary ones, two accessories and core, and closes with a stretch. Every week has a squat, a
 * hinge, single-leg work, a horizontal and a vertical push and pull, so each muscle group gets
 * about 10–15 hard sets. The main lifts stay all the way through, so loads can be compared week on
 * week; the accessories and some secondary lifts change with the phase.
 *
 * Exercise ids and GIFs are the exercises-dataset's. Lifts the first plans already used keep their
 * text (PLAN_DAYS); none of them points at another exercise as a swap any more.
 */

/** No more "Swap exercise": the substitute is the exercise itself, so an id means one exercise. */
private fun PlanExercise.alone() = copy(substitute = sub(id, title, name, equip, gif))

private fun PlanExercise.role(role: Role) = copy(role = role)

private fun firstPlan(id: String): PlanExercise =
    PLAN_DAYS.values.flatMap { it.exercises }.first { it.id == id }.alone()

private fun borrowed(id: String): PlanExercise = SHARED_MOVES.first { it.id == id }

private fun gym(
    id: String,
    title: String,
    name: String,
    target: String,
    secondary: String,
    equip: String,
    role: Role,
    steps: List<String>,
    gif: String,
    repNote: String? = null,
    legs: Boolean = false,
    timed: Boolean = false,
) = ex(id, title, name, target, secondary, equip, role, steps, gif, sub(id, title, name, equip, gif), repNote, legs, timed)

// ---------------------------------------------------------------- Warm-up and stretches

private val bikeWarmUp = gym("0798", "Stationary bike", "stationary bike walk", "Cardio", "quads, hamstrings, calves", "Exercise bike", A,
    listOf("Set the saddle so your leg is almost straight with the pedal at the bottom.", "Pedal at an easy pace, back straight.", "Raise the resistance a little in the last few minutes.", "You should be able to speak in full sentences."),
    "0798-a8VDgLw.gif").always("5 min", "3–4")

private val treadmill = firstPlan("3666")
private val walkWarmUp = treadmill.always("5 min", "3–4")
private val openHips = borrowed("1604").always("30 s per side", "3")
private val walkOut = borrowed("1471").always("45 s", "3")
private val frogCoolDown = borrowed("2571").always("45 s", "2–3")
private val hamstringCoolDown = borrowed("1585").always("30 s per side", "2–3")
private val latCoolDown = borrowed("1346").always("45 s", "2–3")

// ---------------------------------------------------------------- Legs and hips

private val squat = firstPlan("0043").role(P)
private val legPress = firstPlan("0739").role(P)
private val hackSquat = gym("0743", "Hack squat", "sled hack squat", "Quads", "glutes, hamstrings, calves", "Machine", P,
    listOf("Back and shoulders against the pad, feet shoulder-width apart on the platform.", "Bend your knees and hips to lower until your thighs are parallel.", "Knees in line with your toes, heels down the whole time.", "Push the platform through your heels without locking your knees."),
    "0743-Qa55kX1.gif", legs = true)
private val rdl = firstPlan("0085").role(P)
private val deadlift = gym("0032", "Barbell deadlift", "barbell deadlift", "Glutes", "hamstrings, lower back, forearms", "Barbell", P,
    listOf("Feet hip-width apart, bar over the middle of your feet.", "Chest up, back straight; pull the bar up close to your legs.", "Squeeze your glutes at the top and lower along the same path."),
    "0032-ila4NZS.gif", legs = true)
private val lunge = gym("0336", "Dumbbell lunge", "dumbbell lunge", "Glutes", "quads, hamstrings, calves", "Dumbbells", S,
    listOf("Stand with a dumbbell in each hand, feet hip-width apart.", "Step forward and lower until your back knee almost touches the floor.", "Torso upright, front knee in line with your foot.", "Push through your front heel to step back; do all the reps, then switch legs."),
    "0336-RRWFUcw.gif", repNote = "per leg", legs = true)
private val bulgarian = firstPlan("0410").role(S)
private val lyingLegCurl = firstPlan("0586").role(S)
private val seatedLegCurl = gym("0599", "Seated leg curl", "lever seated leg curl", "Hamstrings", "calves", "Machine", S,
    listOf("Sit with your back against the pad, the roller just above your ankles.", "Lock your thighs in with the top pad.", "Bend your legs as far as you can and squeeze for 1 s.", "Return slowly until your legs are almost straight."),
    "0599-Zg3XY7P.gif", legs = true)
private val standingCalf = firstPlan("0605").role(A)
private val legPressCalf = gym("1385", "Leg press calf raise", "lever seated squat calf raise on leg press machine", "Calves", "soleus, ankle stabilisers", "Machine", A,
    listOf("On the leg press, only the balls of your feet on the platform, knees almost straight.", "Push the platform away with your toes as far as you can.", "Pause for 1 s and let your heels come down slowly into a stretch."),
    "1385-IeDEXTe.gif", legs = true)

// ---------------------------------------------------------------- Push

private val bench = firstPlan("0025").role(P)
private val inclineDb = firstPlan("0314").role(P)
private val inclineMachine = gym("1299", "Incline machine press", "lever incline chest press", "Chest", "shoulders, triceps", "Machine", P,
    listOf("Set the seat so the handles are level with your upper chest.", "Back against the pad, feet on the floor.", "Press the handles until your arms are straight, without locking your elbows.", "Return slowly until you feel your chest stretch."),
    "1299-jHAnWmT.gif")
private val seatedDbPress = firstPlan("0405").role(S)
private val machinePress = gym("0603", "Machine shoulder press", "lever shoulder press", "Shoulders", "triceps, chest", "Machine", S,
    listOf("Set the seat so the handles are at shoulder height.", "Back against the pad, core tight.", "Press up until your arms are almost straight.", "Lower slowly to your shoulders."),
    "0603-67n3r98.gif")
private val military = gym("1456", "Barbell military press", "barbell standing close grip military press", "Shoulders", "triceps, core", "Barbell", S,
    listOf("Stand with the bar on the front of your shoulders, hands shoulder-width apart.", "Press the bar overhead without arching your lower back.", "Lower to your chin and repeat."),
    "1456-wdRZISl.gif")
private val cableFly = gym("0188", "Cable fly", "cable middle fly", "Chest", "shoulders", "Cable", A,
    listOf("Pulleys at chest height, a handle in each hand, one foot in front of the other.", "Arms open with your elbows slightly bent, torso leaning forward a little.", "Bring your hands together in front of your chest in a wide arc and squeeze for 1 s.", "Open slowly until you feel your chest stretch."),
    "0188-xLYSdtg.gif")
private val lateral = firstPlan("0334").role(A)
private val cableLateral = gym("0178", "Cable lateral raise", "cable lateral raise", "Shoulders", "traps", "Cable", A,
    listOf("Pulley low, side-on to the machine, handle in your outside hand.", "Raise your arm out to the side to shoulder height, elbow slightly bent.", "Pause and lower slowly, without swinging your torso.", "Do all the reps, then switch arms."),
    "0178-goJ6ezq.gif")
private val ropePushdown = firstPlan("0200").role(A)
private val barPushdown = gym("0201", "Bar triceps pushdown", "cable pushdown", "Triceps", "forearms", "Cable", A,
    listOf("Straight bar on the high pulley, overhand grip at shoulder width.", "Elbows tucked in, knees slightly bent.", "Push the bar down until your arms are straight.", "Return slowly without moving your upper arms."),
    "0201-3ZflifB.gif")
private val overheadExtension = gym("0194", "Overhead triceps extension", "cable overhead triceps extension (rope attachment)", "Triceps", "shoulders", "Cable", A,
    listOf("Rope on the high pulley; face away from the machine, one foot forward.", "Hands above your head, elbows pointing forward and close to your head.", "Straighten your arms forward and up.", "Return slowly until you feel your triceps stretch."),
    "0194-2IxROQ1.gif")

// ---------------------------------------------------------------- Pull

private val pulldown = firstPlan("0198").role(P)
private val assistedPullUp = gym("0017", "Assisted pull-up", "assisted pull-up", "Lats", "biceps, forearms", "Machine", P,
    listOf("Set the assistance on the machine: less assistance is harder.", "Overhand grip slightly wider than your shoulders, arms straight.", "Pull until your chin clears the handles, chest up.", "Lower slowly until your arms are straight."),
    "0017-kiJ4Z2K.gif")
private val cableRow = firstPlan("0861").role(S)
private val machineRow = gym("1350", "Seated machine row", "lever seated row", "Upper back", "biceps, forearms", "Machine", S,
    listOf("Chest against the pad, feet planted.", "Take the handles with your arms straight.", "Pull to your ribs and squeeze your shoulder blades.", "Pause and return slowly."),
    "1350-7I6LNUG.gif")
private val barbellRow = gym("0027", "Bent-over barbell row", "barbell bent over row", "Upper back", "biceps, forearms", "Barbell", S,
    listOf("Hinge at the hips, back straight, bar close to your legs.", "Pull the bar to your chest, squeezing your shoulder blades.", "Lower slowly without rounding your lower back."),
    "0027-eZyBC3j.gif")
private val dbRow = firstPlan("0293").role(S)
private val inclineRow = gym("0327", "Incline dumbbell row", "dumbbell incline row", "Upper back", "biceps, shoulders", "Dumbbells", S,
    listOf("Bench at 30–45°, chest on the pad, a dumbbell in each hand.", "Arms hanging straight down, feet firm on the floor.", "Pull the dumbbells to your ribs and squeeze your shoulder blades.", "Pause and lower slowly."),
    "0327-7vG5o25.gif")
private val ropeRearDelt = firstPlan("0203").role(A)
private val rearRaise = gym("2292", "Dumbbell rear delt raise", "dumbbell rear delt raise", "Shoulders", "traps, rhomboids", "Dumbbells", A,
    listOf("Hinge forward at the hips, back straight, knees slightly bent.", "Dumbbells below your shoulders, palms facing each other.", "Raise your arms out to the sides to shoulder height.", "Lower slowly, without swinging."),
    "2292-mu5Guxt.gif")
private val curl = firstPlan("0294").role(A)
private val inclineCurl = gym("0315", "Incline curl", "dumbbell incline biceps curl", "Biceps", "forearms", "Dumbbells", A,
    listOf("Sit on a bench inclined to 45–60°, arms hanging, palms forward.", "Curl the dumbbells up without moving your elbows.", "Squeeze at the top.", "Lower slowly until your arms are straight."),
    "0315-F3xgbjF.gif")
private val hammerCurl = gym("0313", "Hammer curl", "dumbbell hammer curl", "Biceps", "forearms", "Dumbbells", A,
    listOf("Stand with a dumbbell in each hand, palms facing your body.", "Elbows by your sides.", "Curl the dumbbells up without turning your wrists.", "Lower slowly."),
    "0313-slDvUAU.gif")

// ---------------------------------------------------------------- Core and carries

private val deadBug = firstPlan("0276").role(A)
private val hangingLegRaise = firstPlan("0472").role(A)
private val cableCrunch = gym("0175", "Kneeling cable crunch", "cable kneeling crunch", "Abs", "obliques", "Cable", A,
    listOf("Rope on the high pulley; kneel facing the machine.", "Hold the rope by your head, hips still.", "Curl your torso down, bringing your elbows to your thighs.", "Return slowly."),
    "0175-WW95auq.gif")
private val weightedPlank = gym("2135", "Weighted plank", "weighted front plank", "Abs", "shoulders, lower back", "Weight", A,
    listOf("Forearms on the floor, elbows under your shoulders.", "Ask someone to put a plate on your back, or do it without weight.", "Body in a straight line from head to heels, glutes tight.", "Breathe and hold for the set time."),
    "2135-VBAWRPG.gif", timed = true)
private val farmerWalk = gym("2133", "Farmer's walk", "farmers walk", "Forearms", "traps, core, quads, calves", "Dumbbells", A,
    listOf("A heavy dumbbell in each hand, arms at your sides.", "Shoulders back and down, chest up, abs tight.", "Walk with short, controlled steps for the set time.", "At the end, stop and bend your legs to put the dumbbells down."),
    "2133-qPEzJjA.gif", legs = true, timed = true)

// ---------------------------------------------------------------- Zone 2

private val walkZone2Short = treadmill.always("30 min", "3–4")
private val bikeZone2 = bikeWarmUp.always("35 min", "3–4")
private val walkZone2Long = treadmill.always("40 min", "3–4")

// ---------------------------------------------------------------- Doses

private fun rx(sets: Int, reps: String, rpe: String, rest: String) = Prescription(sets, reps, rpe, rest)

/** Doses by phase and role. Timed work (plank, carry) uses the same sets in seconds. */
private val GYM_DOSING = Dosing(
    reps = mapOf(
        "B" to mapOf(P to rx(3, "8–10", "6–7", "2 min"), S to rx(3, "10–12", "7", "90 s"), A to rx(3, "12–15", "7", "60 s")),
        "H" to mapOf(P to rx(4, "8–10", "7–8", "2 min"), S to rx(3, "10–12", "8", "90 s"), A to rx(3, "12–15", "8–9", "45 s")),
        "D" to mapOf(P to rx(2, "8", "6", "2 min"), S to rx(2, "10", "6", "90 s"), A to rx(2, "12", "6", "60 s")),
        "F" to mapOf(P to rx(4, "4–6", "8", "2–3 min"), S to rx(3, "6–8", "8", "2 min"), A to rx(2, "8–12", "8–9", "60 s")),
        "T" to mapOf(P to rx(3, "3–5", "8–9", "3 min"), S to rx(2, "6–8", "7–8", "2 min"), A to rx(2, "10–12", "7", "60 s")),
    ),
    timed = mapOf(
        "B" to mapOf(P to rx(3, "30 s", "7", "60 s"), S to rx(3, "30 s", "7", "60 s"), A to rx(3, "30 s", "7", "45 s")),
        "H" to mapOf(P to rx(3, "40 s", "8", "60 s"), S to rx(3, "40 s", "8", "60 s"), A to rx(3, "40 s", "8", "45 s")),
        "D" to mapOf(P to rx(2, "30 s", "6", "60 s"), S to rx(2, "30 s", "6", "60 s"), A to rx(2, "30 s", "6", "45 s")),
        "F" to mapOf(P to rx(2, "45 s", "8", "60 s"), S to rx(2, "45 s", "8", "60 s"), A to rx(2, "45 s", "8", "60 s")),
        "T" to mapOf(P to rx(2, "45 s", "8", "60 s"), S to rx(2, "45 s", "8", "60 s"), A to rx(2, "45 s", "8", "60 s")),
    ),
)

private fun day(id: String, label: String, weekday: String, vararg stages: List<PlanExercise>, zone2: Boolean = false) =
    ProgramDay(id, label, weekday, stages.first(), stages.drop(1), zone2 = zone2)

internal val GYM_PLAN = TrainingProgram(
    id = GYM_PLAN_ID,
    name = "Full body at the gym",
    goal = "Muscle, strength and fitness",
    level = "Beginner to intermediate",
    daysPerWeek = 4,
    weeks = 12,
    sessionMinutes = 60,
    summary = "Three full-body workouts of about 1 h and a zone 2 Saturday.",
    recommended = true,
    reason = "Keeps your days: Monday, Wednesday and Friday, plus cardio on Saturday.",
    rhythmLabel = "3 days + cardio",
    days = listOf(
        day(
            "GA", "Workout A", "Monday",
            listOf(bikeWarmUp, openHips, squat, bench, cableRow, lyingLegCurl, lateral, ropePushdown, deadBug, frogCoolDown),
            listOf(bikeWarmUp, openHips, squat, bench, machineRow, lyingLegCurl, cableLateral, barPushdown, cableCrunch, frogCoolDown),
            listOf(bikeWarmUp, openHips, squat, bench, barbellRow, lyingLegCurl, lateral, overheadExtension, weightedPlank, frogCoolDown),
        ),
        day(
            "GB", "Workout B", "Wednesday",
            listOf(walkWarmUp, walkOut, rdl, pulldown, seatedDbPress, lunge, ropeRearDelt, curl, hangingLegRaise, hamstringCoolDown),
            listOf(walkWarmUp, walkOut, rdl, pulldown, machinePress, bulgarian, rearRaise, inclineCurl, weightedPlank, hamstringCoolDown),
            listOf(walkWarmUp, walkOut, deadlift, assistedPullUp, military, bulgarian, ropeRearDelt, hammerCurl, hangingLegRaise, hamstringCoolDown),
        ),
        day(
            "GC", "Workout C", "Friday",
            listOf(bikeWarmUp, openHips, legPress, inclineDb, dbRow, seatedLegCurl, standingCalf, cableFly, farmerWalk, latCoolDown),
            listOf(bikeWarmUp, openHips, hackSquat, inclineMachine, inclineRow, seatedLegCurl, legPressCalf, cableFly, farmerWalk, latCoolDown),
            listOf(bikeWarmUp, openHips, legPress, inclineDb, dbRow, seatedLegCurl, standingCalf, cableFly, farmerWalk, latCoolDown),
        ),
        day(
            "GZ", "Zone 2", "Saturday",
            listOf(walkZone2Short),
            listOf(bikeZone2),
            listOf(walkZone2Long),
            zone2 = true,
        ),
    ),
    pattern = listOf(0, -1, 1, -1, 2, 3, -1),
    phases = listOf(
        PhaseBand(
            3, "B", "Phase 1 · Base and technique", stage = 0,
            about = "3 sets, effort 6–7: stop 3–4 reps short of failure. Learn the moves and note your loads.",
        ),
        PhaseBand(
            7, "H", "Phase 2 · Hypertrophy", stage = 1,
            about = "4 sets on the main lifts, effort 7–8. When every set reaches the top of the range, add load.",
        ),
        PhaseBand(
            8, "D", "Deload", stage = 1,
            about = "Half the sets, effort 6. The same exercises, with less fatigue.",
        ),
        PhaseBand(
            11, "F", "Phase 3 · Strength", stage = 2,
            about = "Deadlift, barbell row and military press. 4 × 4–6 on the main lifts, effort 8, 2–3 min rests.",
        ),
        PhaseBand(
            12, "T", "Week 12 · Test", stage = 2,
            about = "3 × 3–5 on the main lifts: the last set is the heaviest you can do with good form. Log your loads.",
        ),
    ),
    dosing = GYM_DOSING,
)
