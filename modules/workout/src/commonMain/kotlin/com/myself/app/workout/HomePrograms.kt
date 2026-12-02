package com.myself.app.workout

import com.myself.app.workout.Role.A
import com.myself.app.workout.Role.P
import com.myself.app.workout.Role.S

/*
 * Training at home without machines: the body's weight and, at most, a chair, a wall, a step
 * or a towel. Exercises and animations come from the same exercises-dataset as the gym plan
 * (ids are the dataset ids, GIFs keep the dataset file names).
 *
 * HOME_PLAN is the library's home plan. Its later phases swap exercises for harder versions
 * (ProgramDay.stages), so the shape of each day stays and the moves get harder. Saved sessions
 * find their exercise in any phase of the day (allExercises).
 *
 * The four earlier at-home plans are kept at the end (LEGACY_HOME_PROGRAMS), hidden from the
 * library, for the sessions saved with them.
 */

private const val BODY = "Body weight"
private const val CHAIR = "Chair"
private const val WALL = "Wall"
private const val TOWEL = "Towel"
private const val STEP = "Step"

/** An at-home exercise. The old swap does not exist for these, so the substitute is the exercise itself. */
private fun home(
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

private fun PlanExercise.role(role: Role) = copy(role = role)
private fun PlanExercise.note(note: String?) = copy(repNote = note)

/** The same exercise against the clock, for interval blocks. [note] is "per side" for one side at a time. */
private fun PlanExercise.clock(note: String? = null) = copy(timed = true, repNote = note)

private fun day(id: String, label: String, weekday: String, vararg stages: List<PlanExercise>) =
    ProgramDay(id, label, weekday, stages.first(), stages.drop(1))

// ---------------------------------------------------------------- Push

private val pushUp = home("0662", "Push-up", "push-up", "Chest", "triceps, shoulders, core", BODY, P,
    listOf("Hands on the floor slightly wider than shoulders, legs straight.", "Body in a straight line from head to heels; brace your abs and glutes.", "Lower until your chest nearly touches the floor, elbows at 45° to your body.", "Push the floor away until your arms are straight."),
    "0662-I4hDWkc.gif")

private val kneePushUp = home("3211", "Knee push-up", "kneeling push-up (male)", "Chest", "triceps, shoulders", BODY, P,
    listOf("Knees on the floor, hands slightly wider than shoulders.", "Straight line from knees to head, without bending at the hips.", "Lower your chest close to the floor, elbows at 45°.", "Push up until your arms are straight."),
    "3211-ZOuKWir.gif")

private val inclinePushUp = home("0493", "Incline push-up", "incline push-up", "Chest", "triceps, shoulders", "Chair or bench", P,
    listOf("Hands on the edge of a bench or a sturdy chair against a wall.", "Walk your feet back until your body is in a straight line.", "Lower your chest to the edge, elbows at 45°.", "Push up until your arms are straight."),
    "0493-B1EVP9F.gif")

private val declinePushUp = home("0279", "Decline push-up", "decline push-up", "Chest", "shoulders, triceps", CHAIR, P,
    listOf("Feet on a chair or the sofa, hands on the floor shoulder-width apart.", "Body in a straight line, without letting your hips sag.", "Lower until your chest nearly touches the floor.", "Push up until your arms are straight."),
    "0279-i5cEhka.gif")

private val widePushUp = home("1311", "Wide push-up", "wide hand push up", "Chest", "shoulders, triceps", BODY, P,
    listOf("Hands well wider than shoulders, fingers pointing forward.", "Body in a straight line from head to feet.", "Slowly lower your chest close to the floor.", "Push up until your arms are straight."),
    "1311-JmMVpR3.gif")

private val closePushUp = home("0259", "Close-grip push-up", "close-grip push-up", "Triceps", "chest, shoulders", BODY, S,
    listOf("Hands under your shoulders, closer together than in a normal push-up.", "Body in a straight line, abs tight.", "Lower with your elbows tucked in to your body.", "Push up until your arms are straight."),
    "0259-x6KpKpq.gif")

private val closeKneePushUp = home("2398", "Close-grip knee push-up", "close-grip push-up (on knees)", "Triceps", "chest, shoulders", BODY, S,
    listOf("Knees on the floor, hands under your shoulders.", "Straight line from knees to head.", "Lower with your elbows tucked in to your body.", "Push up until your arms are straight."),
    "2398-v3vLFW0.gif")

private val diamondPushUp = home("0283", "Diamond push-up", "diamond push-up", "Triceps", "chest, shoulders", BODY, S,
    listOf("Hands together under your chest, thumbs and index fingers forming a diamond.", "Legs straight, body in a straight line.", "Lower your chest to your hands, elbows close to your body.", "Push up until your arms are straight."),
    "0283-soIB2rj.gif")

private val shoulderTapPushUp = home("0699", "Shoulder tap push-up", "shoulder tap push-up", "Chest", "triceps, shoulders, core", BODY, P,
    listOf("Do a full push-up.", "At the top, touch one hand to the opposite shoulder without rotating your hips.", "Put the hand back down and do the next push-up.", "Alternate hands each rep."),
    "0699-qEse6fe.gif")

private val archerPushUp = home("3294", "Archer push-up", "archer push up", "Chest", "triceps, shoulders, core", BODY, P,
    listOf("Hands very wide, fingers turned slightly out.", "Lower to one side, bending that arm; the other stays straight.", "Push back to the centre.", "Do all the reps on one side, then switch."),
    "3294-A9qxk2F.gif", repNote = "per side")

private val clockPushUp = home("0258", "Clock push-up", "clock push-up", "Chest", "shoulders, triceps, core", BODY, P,
    listOf("Start in a push-up position.", "Do a push-up and walk your hands one step to the side, feet in the same spot.", "Repeat, going round like the hands of a clock.", "Halfway, change direction."),
    "0258-CMAxnsG.gif")

private val hinduPushUp = home("3217", "Hindu push-up", "modified hindu push-up (male)", "Chest", "shoulders, triceps, lower back", BODY, S,
    listOf("Start in an inverted V: hands and feet on the floor, hips high.", "Bend your elbows and sweep your chest forward, close to the floor.", "Finish with your arms straight and your chest open.", "Push your hips back to the inverted V."),
    "3217-epOSYUZ.gif")

private val pikeCobra = home("3662", "Pike to cobra push-up", "pike-to-cobra push-up", "Shoulders", "chest, triceps, core", BODY, S,
    listOf("Start in an inverted V, hands shoulder-width apart.", "Bend your elbows and lower your head in front of your hands.", "Straighten your arms and open your chest, hips close to the floor.", "Push your hips up and back to the V."),
    "3662-XPUDTt7.gif")

private val pushUpPlus = home("3145", "Push-up plus", "push-up plus", "Serratus", "chest, shoulders", BODY, A,
    listOf("Do a normal push-up.", "At the top, push the floor a little further and spread your shoulder blades.", "Your upper back rounds slightly between your shoulders.", "Return to the start and repeat."),
    "3145-pvBMLHA.gif")

private val scapPushUp = home("3021", "Scapular push-up", "scapula push-up", "Serratus", "traps, shoulders", BODY, A,
    listOf("Push-up position, arms straight.", "Without bending your elbows, let your chest sink between your shoulders and squeeze your shoulder blades together.", "Push the floor away and spread your shoulder blades.", "Short, controlled movement."),
    "3021-jV65tKx.gif")

private val pushUpSidePlank = home("0664", "Push-up to side plank", "push-up to side plank", "Chest", "obliques, shoulders, triceps", BODY, S,
    listOf("Do a full push-up.", "At the top, turn your body to one side and reach your arm to the ceiling.", "Feet stacked, hips high.", "Come back to the push-up and repeat on the other side."),
    "0664-KhHJ338.gif")

private val sidePushUp = home("0717", "Side-lying push-up", "side push-up", "Triceps", "shoulders, chest", BODY, S,
    listOf("Lie on your side, knees slightly bent.", "Top hand on the floor in front of your chest; the other arm wraps round your waist.", "Push the floor with your top hand and lift your upper body.", "Lower slowly; do all the reps, then switch sides."),
    "0717-wpbD28t.gif", repNote = "per side")

private val isoWipers = home("0500", "Side-to-side push-up", "isometric wipers", "Chest", "triceps, shoulders, core", BODY, A,
    listOf("Push-up position with your hands wide apart.", "Lower and bring your chest close to one hand.", "Without coming up, slide your chest across to the other hand.", "Push up at the end; each pass counts once."),
    "0500-11wrviz.gif", repNote = "6/side")

private val plyoPushUp = home("1306", "Plyometric push-up", "plyo push up", "Chest", "triceps, shoulders", BODY, S,
    listOf("Push-up position, body in a straight line.", "Lower, then push hard so your hands leave the floor.", "Land with your elbows slightly bent.", "Go straight into the next one; it is easier with your knees on the floor."),
    "1306-Snj1wSv.gif")

private val spiderPushUp = home("0778", "Spider-Man push-up", "spider crawl push up", "Chest", "obliques, shoulders, triceps", BODY, S,
    listOf("Push-up position.", "As you lower, bring one knee to the elbow on the same side.", "Push up and put the foot back.", "Alternate legs each rep."),
    "0778-P9GFBME.gif")

private val floorDips = home("0815", "Floor dips", "triceps dips floor", "Triceps", "shoulders, chest", BODY, S,
    listOf("Sit on the floor, knees bent, hands behind your hips with fingers forward.", "Lift your hips off the floor.", "Bend your elbows back and lower until you nearly touch the floor.", "Straighten your arms to come up."),
    "0815-7aVz15j.gif")

private val chairDips = home("0129", "Chair dips", "bench dip (knees bent)", "Triceps", "chest, shoulders", CHAIR, S,
    listOf("Hands on the edge of a sturdy chair against a wall, fingers forward.", "Knees bent at 90°, feet on the floor, hips off the chair.", "Bend your elbows back and lower until your upper arms are parallel to the floor.", "Straighten your arms to come up."),
    "0129-RrLske5.gif")

private val chairDipsStraight = home("1399", "Straight-leg chair dips", "bench dip on floor", "Triceps", "chest, shoulders", CHAIR, S,
    listOf("Hands on the edge of a sturdy chair against a wall.", "Legs straight out in front, heels on the floor.", "Lower until your upper arms are parallel to the floor, back close to the chair.", "Straighten your arms to come up."),
    "1399-9RT8oQW.gif")

private val kneelingTriceps = home("1771", "Kneeling triceps extension", "bodyweight kneeling triceps extension", "Triceps", "shoulders, chest", BODY, S,
    listOf("On your knees, hands on the floor in front of your shoulders.", "Lower until your forearms touch the floor, elbows pointing back.", "Press through your palms until your arms are straight.", "Hips and torso steady throughout."),
    "1771-s0HKO2I.gif")

private val plankUpDown = home("1467", "Plank up-down", "push-up on lower arms", "Triceps", "shoulders, abs", BODY, A,
    listOf("Start in a high plank, hands under your shoulders.", "Lower one forearm at a time into a forearm plank.", "Push up one hand at a time back to the high plank.", "Hips steady; alternate the leading arm."),
    "1467-4Jt8QsQ.gif")

// ---------------------------------------------------------------- Pull and back

private val towelRow = home("3165", "Towel row", "bodyweight standing row (with towel)", "Upper back", "biceps, shoulders", TOWEL, S,
    listOf("Loop a towel round a fixed, sturdy support, like a banister or a post.", "Hold the ends, feet near the support, and lean back with your arms straight.", "Pull your chest to your hands and squeeze your shoulder blades.", "Lower slowly until your arms are straight."),
    "3165-uTv34oq.gif")

private val towelRowOneArm = home("3161", "One-arm towel row", "bodyweight standing one arm row (with towel)", "Upper back", "biceps, forearms, core", TOWEL, S,
    listOf("Towel round a fixed, sturdy support; hold both ends in one hand.", "Feet near the support, lean back with your arm straight.", "Pull your body to your hand, elbow close to your side.", "Lower slowly; do all the reps, then switch arms."),
    "3161-O4oIqQD.gif", repNote = "per side")

private val towelSquatRow = home("3167", "Squat towel row", "bodyweight squatting row (with towel)", "Upper back", "biceps, shoulders, quads", TOWEL, S,
    listOf("Towel round a fixed, sturdy support at hip height.", "Hold the ends and sit back into a squat, arms straight.", "Pull your chest to your hands and squeeze your shoulder blades.", "Lower slowly until your arms are straight."),
    "3167-BReCuOn.gif")

private val backExtension = home("1352", "Floor back extension", "lower back curl", "Lower back", "glutes, hamstrings", BODY, S,
    listOf("Lie face down, legs straight, arms by your sides.", "Squeeze your glutes and lift your chest off the floor, eyes down.", "Pause 1 s at the top.", "Lower slowly."),
    "1352-ANbbry2.gif")

private val swimmer = home("3433", "Swimmer", "swimmer kicks v. 2 (male)", "Lower back", "glutes, shoulders, hamstrings", BODY, S,
    listOf("Lie face down, arms stretched out in front.", "Lift your chest, arms and legs slightly off the floor.", "Flutter opposite arms and legs, short and fast, as if swimming.", "Long neck, eyes on the floor."),
    "3433-SP3hUez.gif", timed = true)

private val standingArcher = home("3669", "Standing archer", "standing archer", "Upper back", "shoulders, biceps", BODY, A,
    listOf("Stand with your arms straight out in front at shoulder height.", "Pull one elbow back as if drawing a bow, turning your torso to that side.", "Squeeze the shoulder blade for 1 s.", "Return to the centre and alternate sides."),
    "3669-JF8AkMX.gif", repNote = "10/side")

// ---------------------------------------------------------------- Legs

private val airSquat = home("3119", "Squat with arms forward", "potty squat", "Quads", "glutes, hamstrings, core", BODY, P,
    listOf("Feet shoulder-width apart, arms straight out in front.", "Hips back and down, as if sitting down.", "Lower until your thighs are parallel to the floor, chest up.", "Stand up, pushing through your whole foot."),
    "3119-75Bgtjy.gif", legs = true)

private val overheadSquat = home("1685", "Squat to overhead reach", "squat to overhead reach", "Quads", "glutes, shoulders, core", BODY, P,
    listOf("Feet shoulder-width apart.", "Squat until your thighs are parallel, hands in front of your chest.", "As you stand, reach your arms overhead.", "Lower again with your chest up."),
    "1685-QChZi3x.gif", legs = true)

private val overheadSquatTwist = home("1686", "Squat with twist", "squat to overhead reach with twist", "Quads", "glutes, obliques, shoulders", BODY, P,
    listOf("Feet shoulder-width apart.", "Squat until your thighs are parallel.", "As you stand, reach overhead and twist your torso to one side.", "Alternate the side you twist to."),
    "1686-5BZHW9s.gif", legs = true)

private val curtsySquat = home("3769", "Curtsy squat", "curtsey squat", "Glutes", "quads, adductors", BODY, S,
    listOf("Stand with your hands on your hips or in front of your chest.", "Step one leg back and across, behind the other.", "Lower until your front thigh is nearly parallel to the floor.", "Drive up through your front leg and return to the centre."),
    "3769-gUjqdei.gif", repNote = "per leg", legs = true)

private val splitSquat = home("2368", "Split squat", "split squats", "Quads", "glutes, hamstrings", BODY, P,
    listOf("One foot in front and one behind, a long stride apart.", "Bend both knees until the back one nearly touches the floor.", "Torso upright, front knee in line with your foot.", "Drive up through your front heel; do all the reps, then switch legs."),
    "2368-9E25EOx.gif", repNote = "per leg", legs = true)

private val bulgarianSquat = home("3533", "Bulgarian split squat on a chair", "quads", "Quads", "glutes, hamstrings", CHAIR, P,
    listOf("With your back to a chair, rest the top of one foot on the seat.", "Front foot a long stride from the chair.", "Bend your front knee until your thigh is parallel to the floor.", "Drive up through your front heel; switch legs."),
    "3533-6YUfHPL.gif", repNote = "per leg", legs = true)

private val pistolSquat = home("1759", "Pistol squat", "single leg squat (pistol) male", "Glutes", "quads, core", BODY, P,
    listOf("Stand on one leg, the other straight out in front; arms forward.", "Lower slowly as deep as you can, heel on the floor.", "Stand up on the standing leg without putting the other down.", "If you need to, hold the back of a chair; switch legs."),
    "1759-nqs5HGV.gif", repNote = "per leg", legs = true)

private val forwardLunge = home("3470", "Forward lunge", "forward lunge (male)", "Glutes", "quads, hamstrings", BODY, P,
    listOf("Stand with your feet hip-width apart.", "Take a long step forward and lower until both knees are at 90°.", "Back knee close to the floor, torso upright.", "Push off your front foot back to the start; alternate legs."),
    "3470-kMzUs9Y.gif", repNote = "per leg", legs = true)

private val walkingLunge = home("1460", "Walking lunge", "walking lunge", "Glutes", "quads, hamstrings", BODY, S,
    listOf("Take a long step forward and lower until your back knee nearly touches the floor.", "Push through your front leg and bring the back one through into the next step.", "Torso upright, knee in line with your foot.", "In a hallway, turn round at the end."),
    "1460-IZVHb27.gif", repNote = "per leg", legs = true)

private val lungeTwist = home("1688", "Lunge with twist", "lunge with twist", "Glutes", "quads, obliques", BODY, P,
    listOf("Take a long step forward and lower into the lunge.", "At the bottom, twist your torso towards your front leg.", "Turn back to the centre and stand up.", "Alternate legs."),
    "1688-K9VL0Jq.gif", repNote = "per leg", legs = true)

private val jumpLunge = home("3582", "Jumping lunge", "lunge with jump", "Glutes", "quads, calves", BODY, S,
    listOf("Lower into a lunge, back knee close to the floor.", "Jump up and drive your back knee forward to hip height.", "Land softly and go straight into the next lunge.", "Do all the reps on one side, then switch."),
    "3582-PM1PZjg.gif", repNote = "per leg", legs = true)

private val kneeDriveLunge = home("3655", "Lunge with knee drive", "walking high knees lunge", "Glutes", "quads, hip flexors, core", BODY, S,
    listOf("Step forward and lower into the lunge.", "As you rise, drive your back knee forward to hip height.", "Put that foot down in front and lower into the next lunge.", "Torso upright throughout."),
    "3655-J9zIWig.gif", repNote = "per leg", legs = true)

private val gluteBridge = home("0668", "Glute bridge", "rear decline bridge", "Glutes", "hamstrings, lower back", BODY, S,
    listOf("Lie on your back, knees bent, feet on the floor hip-width apart.", "Arms by your sides, palms down.", "Squeeze your glutes and lift your hips until knees, hips and shoulders line up.", "Pause 1 s at the top and lower slowly."),
    "0668-UpAlold.gif", legs = true)

private val bridgeMarch = home("3561", "Glute bridge march", "glute bridge march", "Glutes", "hamstrings, abs", BODY, S,
    listOf("Lift into a glute bridge and keep your hips high.", "Lift one foot and bring the knee towards your chest.", "Put it down and switch legs, without your hips dropping or rotating.", "Each leg lift counts as one rep."),
    "3561-GibBPPg.gif", repNote = "8/side", legs = true)

private val singleLegBridge = home("3645", "Single-leg bridge", "single leg bridge with outstretched leg", "Glutes", "hamstrings, core", BODY, S,
    listOf("Lie on your back, one foot on the floor and the other leg straight in the air.", "Push through the planted heel and lift your hips.", "Hips level, without rotating.", "Lower slowly; do all the reps, then switch legs."),
    "3645-rmEukuS.gif", repNote = "per leg", legs = true)

private val pelvicBridge = home("1422", "Pelvic tilt bridge", "pelvic tilt into bridge", "Glutes", "hamstrings, abs", BODY, S,
    listOf("Lie on your back, knees bent, feet on the floor.", "Press your lower back into the floor, tilting your pelvis back.", "Keep lifting your hips, one vertebra at a time, into the bridge.", "Lower in the same order."),
    "1422-D9qe7CM.gif", legs = true)

private val chairBridge = home("3523", "Glute bridge with feet on a chair", "glute bridge two legs on bench (male)", "Glutes", "hamstrings, core", CHAIR, P,
    listOf("Lie on your back, heels on a chair or the sofa.", "Arms by your sides.", "Push through your heels and lift your hips in line with your knees and shoulders.", "Pause at the top and lower slowly."),
    "3523-aWedzZX.gif", legs = true)

private val twistBridge = home("1466", "Bridge with twist", "twist hip lift", "Glutes", "obliques, hamstrings", BODY, P,
    listOf("Lie on your back, knees bent, arms out on the floor.", "Lift your hips into a bridge.", "At the top, rotate your hips to one side and back to the centre.", "Lower and alternate sides."),
    "1466-AX1kB0o.gif", repNote = "8/side", legs = true)

private val calfRaise = home("1373", "Calf raise", "bodyweight standing calf raise", "Calves", "soleus", BODY, A,
    listOf("Stand with your feet hip-width apart; one hand on the wall for balance.", "Rise onto your toes as high as you can.", "Pause 1 s at the top.", "Lower slowly."),
    "1373-bJYHBIN.gif", legs = true)

private val singleCalf = home("1387", "Single-leg calf raise", "one leg floor calf raise", "Calves", "soleus, ankles", BODY, A,
    listOf("Stand on one leg, the other bent behind; hand on the wall.", "Raise your heel as high as you can.", "Pause and lower slowly.", "Do all the reps, then switch legs."),
    "1387-0jp9Rlz.gif", repNote = "per leg", legs = true)

private val stepCalf = home("1490", "Calf raise on a step", "standing calf raise (on a staircase)", "Calves", "soleus", STEP, A,
    listOf("Balls of your feet on the edge of a step, heels hanging off.", "Hold the banister for balance.", "Drop your heels below the step, then rise as high as you can.", "Pause at the top and lower slowly."),
    "1490-6HmFgmx.gif", legs = true)

private val donkeyCalf = home("0284", "Donkey calf raise", "donkey calf raise", "Calves", "hamstrings", CHAIR, A,
    listOf("Lean forward and rest your hands on a chair or a table.", "Legs straight, feet hip-width apart.", "Raise your heels as high as you can.", "Pause and lower slowly."),
    "0284-u5ESqzH.gif", legs = true)

private val wallSitMarch = home("0624", "Wall sit march", "march sit (wall)", "Quads", "glutes, hamstrings", WALL, A,
    listOf("Back against the wall, slide down until your knees are at 90°.", "Feet hip-width apart, under your knees.", "Lift one foot, put it down and switch, without raising your hips.", "Hold until the time is up."),
    "0624-sVQCCeG.gif", legs = true, timed = true)

private val wallSitLeg = home("0555", "Wall sit with leg extension", "kick out sit", "Quads", "glutes, core", WALL, A,
    listOf("Back against the wall, knees at 90°, arms forward.", "Straighten one leg out in front at hip height.", "Put it down and straighten the other, without raising your hips.", "Hold until the time is up."),
    "0555-v7p5bYl.gif", legs = true, timed = true)

private val sideLegRaise = home("0710", "Side-lying hip abduction", "side hip abduction", "Glute medius", "abductors, obliques", BODY, A,
    listOf("Lie on your side, propped on your forearm, legs straight.", "Raise your top leg to about 45°, foot facing forward.", "Pause and lower slowly, without rolling your hips back.", "Do all the reps, then switch sides."),
    "0710-7WaDzyL.gif", repNote = "per side", legs = true)

private val sideAdduction = home("3667", "Side-lying hip adduction", "side lying hip adduction (male)", "Adductors", "core", BODY, A,
    listOf("Lie on your side, propped on your forearm.", "Cross your top leg over and put the foot down in front of the bottom leg.", "Raise the straight bottom leg as high as you can.", "Lower slowly; do all the reps, then switch sides."),
    "3667-c8f5cSY.gif", repNote = "per side", legs = true)

private val standingAbduction = home("1427", "Standing leg abduction", "straight leg outer hip abductor", "Glute medius", "abductors", BODY, A,
    listOf("Stand with one hand on the wall or a chair.", "Lift your outside leg straight out to the side, without leaning.", "Pause and lower slowly.", "Do all the reps, then switch legs."),
    "1427-mQ1tBXn.gif", repNote = "per side", legs = true)

private val copenhagen = home("1775", "Copenhagen plank", "side plank hip adduction", "Adductors", "obliques, glutes", CHAIR, A,
    listOf("On your side, forearm on the floor and top foot resting on a chair or the sofa.", "Lift your hips until your body is in a straight line.", "Bring your bottom leg up to the chair, without letting your hips drop.", "To make it easier, rest your knee instead of your foot; hold, then switch sides."),
    "1775-VO2qeJg.gif", repNote = "per side", legs = true, timed = true)

// ---------------------------------------------------------------- Core

private val deadBug = PLAN_DAYS.getValue(DayKey.A).exercises.first { it.id == "0276" }

private val crunch = home("0274", "Crunch", "crunch floor", "Abs", "obliques", BODY, A,
    listOf("Lie on your back, knees bent, feet on the floor.", "Hands behind your head, elbows wide, without pulling on your neck.", "Curl up until your shoulder blades leave the floor.", "Lower slowly."),
    "0274-TFqbd8t.gif")

private val crossCrunch = home("0262", "Cross-body crunch", "cross body crunch", "Abs", "obliques", BODY, A,
    listOf("Lie on your back, one ankle resting on the opposite knee.", "Hands behind your head.", "Curl up and bring the opposite elbow to the raised knee.", "Lower slowly; do all the reps, then switch sides."),
    "0262-rbu5UUb.gif", repNote = "10/side")

private val curlUp = home("3016", "Curl-up", "curl-up", "Abs", "obliques", BODY, S,
    listOf("Lie on your back, one leg bent and the other straight.", "Hands under your lower back to keep its natural curve.", "Lift just your head and shoulders a few centimetres, without bending your neck.", "Pause 2 s and lower."),
    "3016-g2oKspu.gif")

private val reverseCrunch = home("0872", "Reverse crunch", "reverse crunch", "Abs", "obliques, hip flexors", BODY, A,
    listOf("Lie on your back, arms by your sides, knees bent in the air.", "Curl your hips and bring your knees to your chest, lifting your pelvis off the floor.", "Lower slowly until your feet nearly touch the floor.", "No swinging."),
    "0872-nCU1Ekp.gif")

private val tuckCrunch = home("0871", "Tuck crunch", "tuck crunch", "Abs", "hip flexors", BODY, A,
    listOf("Lie on your back, knees to your chest and hands behind your head.", "Curl up and draw your knees in at the same time.", "Lower slowly without putting your feet down."),
    "0871-BMMolZ3.gif")

private val russianTwist = home("0687", "Russian twist", "russian twist", "Obliques", "abs, hip flexors", BODY, S,
    listOf("Sit with your knees bent, leaning back.", "Clasp your hands in front of your chest.", "Twist from side to side, bringing your hands beside your hip.", "To make it harder, lift your feet off the floor."),
    "0687-XVDdcoj.gif", repNote = "10/side")

private val bicycle = home("0003", "Bicycle crunch", "air bike", "Abs", "obliques", BODY, A,
    listOf("Lie on your back, hands behind your head, legs in the air.", "Bring one elbow to the opposite knee as you straighten the other leg.", "Switch sides, as if pedalling.", "Lower back pressed into the floor."),
    "0003-1ZFqTDN.gif", repNote = "10/side")

private val heelTouch = home("0006", "Heel touches", "alternate heel touchers", "Obliques", "abs", BODY, A,
    listOf("Lie on your back, knees bent, feet on the floor slightly apart.", "Lift your shoulders off the floor.", "Bend to the side and touch your heel with your hand.", "Alternate sides without putting your shoulders down."),
    "0006-qaZVsGk.gif", repNote = "10/side")

private val hipRaise = home("0484", "Lying hip raise", "hip raise (bent knee)", "Abs", "hip flexors", BODY, S,
    listOf("Lie on your back, arms by your sides, legs in the air with knees bent.", "Push your feet towards the ceiling and lift your hips off the floor.", "Lower slowly, without swinging."),
    "0484-196HJGw.gif")

private val kneeTuck = home("0138", "Lying knee tuck", "bottoms-up", "Abs", "hip flexors", BODY, S,
    listOf("Lie on your back, legs straight, arms by your sides.", "Bend your knees and bring them to your chest, lifting your hips off the floor.", "Straighten your legs without putting them down."),
    "0138-CI6baTY.gif")

private val sitUp = home("0001", "Three-quarter sit-up", "3/4 sit-up", "Abs", "hip flexors, lower back", BODY, S,
    listOf("Lie on your back, knees bent, feet on the floor.", "Hands behind your head, elbows wide.", "Sit up to about 45°.", "Lower slowly."),
    "0001-2gPfomN.gif")

private val cocoon = home("0260", "Cocoon", "cocoons", "Abs", "hip flexors", BODY, P,
    listOf("Lie on your back, arms overhead and legs straight.", "Bring your knees to your chest and wrap your arms round them, lifting your shoulders.", "Stretch out again without putting your legs or shoulders down."),
    "0260-SLKj2pX.gif")

private val vUp = home("0507", "Jackknife", "jackknife sit-up", "Abs", "hip flexors", BODY, P,
    listOf("Lie on your back, arms straight overhead, legs straight.", "Lift your torso and legs together and reach for your feet.", "Lower slowly without dropping onto the floor."),
    "0507-mbkgB44.gif")

private val elbowKnee = home("2312", "Elbow to knee", "lying elbow to knee", "Abs", "obliques", BODY, S,
    listOf("Lie on your back, knees bent, hands behind your head.", "Curl up and bring one elbow to the opposite knee.", "Lower slowly.", "Alternate sides."),
    "2312-AQIhRjM.gif", repNote = "10/side")

private val kneeTouchCrunch = home("3640", "Knee touch crunch", "knee touch crunch", "Abs", "obliques", BODY, S,
    listOf("Lie on your back, knees bent, hands on your thighs.", "Curl up and slide your hands up to your knees.", "Pause and lower slowly."),
    "3640-dTg95eZ.gif")

private val frogCrunch = home("2429", "Frog crunch", "frog crunch", "Abs", "adductors", BODY, S,
    listOf("Lie on your back, soles of your feet together and knees apart.", "Arms straight out in front.", "Curl up and reach your hands past your feet.", "Lower slowly."),
    "2429-FFRP97T.gif")

private val obliqueCrunch = home("0635", "Oblique crunch", "oblique crunches floor", "Obliques", "abs", BODY, S,
    listOf("Lie on your back and let both knees drop to one side.", "Hands behind your head, shoulders facing the ceiling.", "Curl straight up, without twisting.", "Lower slowly; do all the reps, then switch sides."),
    "0635-QUDd8WS.gif", repNote = "per side")

private val crabToeTouch = home("1468", "Crab toe touch", "crab twist toe touch", "Abs", "shoulders, glutes, obliques", BODY, S,
    listOf("Sit with your hands on the floor behind you and lift your hips.", "Kick one foot up and touch it with the opposite hand.", "Put it down and switch sides.", "Keep your hips up throughout."),
    "1468-xgsGFVM.gif", repNote = "8/side")

private val kneeTapPlank = home("3239", "Plank knee taps", "kneeling plank tap shoulder (male)", "Abs", "shoulders, glutes", BODY, A,
    listOf("Forearm plank, elbows under your shoulders.", "Lower both knees to touch the floor.", "Lift back into the plank without raising your hips.", "Repeat calmly until the time is up."),
    "3239-h1ezqSu.gif", timed = true)

private val shoulderTap = home("3699", "Plank shoulder taps", "shoulder tap", "Abs", "shoulders, obliques", BODY, A,
    listOf("High plank, hands under your shoulders, feet apart.", "Touch one hand to the opposite shoulder without rotating your hips.", "Put it down and switch hands.", "With your feet on a step it gets harder."),
    "3699-yRpV5TC.gif", timed = true)

private val birdDogPlank = home("3665", "Plank with arm and leg reach", "power point plank", "Abs", "shoulders, glutes, lower back", BODY, A,
    listOf("High plank, hands under your shoulders.", "Reach one arm forward and the opposite leg back at the same time.", "Hold 2 s without rotating your hips.", "Return and switch sides."),
    "3665-hCjGsRQ.gif", repNote = "6/side")

private val plankTwist = home("0464", "Plank with twist", "front plank with twist", "Abs", "obliques, shoulders", BODY, A,
    listOf("Forearm plank, body in a straight line.", "Turn your body to one side and reach your top arm to the ceiling.", "Return to the plank slowly.", "Alternate sides."),
    "0464-CosupLu.gif", repNote = "6/side")

private val buttUps = home("0870", "Plank hip raise", "butt-ups", "Abs", "shoulders", BODY, A,
    listOf("Forearm plank, body in a straight line.", "Raise your hips as high as you can, into an inverted V.", "Lower slowly back to the plank, without letting your hips sag."),
    "0870-qcNN2FN.gif")

private val reversePlank = home("3663", "Reverse plank with leg lift", "reverse plank with leg lift", "Glutes", "hamstrings, shoulders, abs", BODY, P,
    listOf("Sit with your legs straight, hands on the floor behind your hips.", "Lift your hips until your body is in a straight line.", "Raise one straight leg, put it down and switch.", "Shoulders away from your ears."),
    "3663-tFToB7l.gif", repNote = "6/side")

private val sidePlank = home("0705", "Side plank", "side bridge v. 2", "Obliques", "abs, glutes", BODY, A,
    listOf("On your side, elbow under your shoulder, legs straight and stacked.", "Lift your hips until your body is in a straight line.", "To make it harder, slowly lower and raise your hips.", "Hold for the time on one side, then switch."),
    "0705-RKjH6Lt.gif", repNote = "per side", timed = true)

private val inclineSidePlank = home("3544", "Side plank on a chair", "bodyweight incline side plank", "Obliques", "abs, shoulders", CHAIR, A,
    listOf("Hand on a sturdy chair or the sofa, arm straight under your shoulder.", "Feet stacked on the floor, body side-on.", "Lift your hips in line with your shoulders and feet.", "Hold for the time on one side, then switch."),
    "3544-5VXmnV5.gif", repNote = "per side", timed = true)

private val sidePlankAbduction = home("1774", "Side plank with leg raise", "side bridge hip abduction", "Glute medius", "obliques, abductors", BODY, A,
    listOf("Side plank on your forearm, body in a straight line.", "Raise your straight top leg.", "Lower slowly without letting your hips drop.", "Do all the reps, then switch sides."),
    "1774-WL4EmxJ.gif", repNote = "per side")

private val crossClimber = home("2466", "Cross-body mountain climber", "bridge - mountain climber (cross body)", "Abs", "obliques, shoulders", BODY, A,
    listOf("High plank, hands under your shoulders.", "Drive one knee under your body to the opposite elbow.", "Return and switch legs.", "Hips low and steady."),
    "2466-9c6T1YX.gif", timed = true)

private val spineTwist = home("2329", "Seated spine twist", "spine twist", "Obliques", "back, abs", BODY, A,
    listOf("Sit with your legs straight and together, arms out at shoulder height.", "Sit up tall.", "Twist to one side as you breathe out, then return to the centre.", "Alternate sides slowly."),
    "2329-2jl9K55.gif", repNote = "6/side")

// ---------------------------------------------------------------- Cardio

private val jumpingJacks = home("3220", "Jumping jacks", "astride jumps (male)", "Cardio", "calves, shoulders", BODY, P,
    listOf("Stand with your feet together, arms by your sides.", "Jump your feet apart as you raise your arms overhead.", "Jump back to the start.", "Land softly on the balls of your feet."),
    "3220-f9lVSSI.gif", timed = true)

private val starJump = home("3223", "Star jump", "star jump (male)", "Cardio", "quads, glutes, shoulders", BODY, P,
    listOf("Squat slightly with your arms close to your body.", "Jump and spread your arms and legs into a star.", "Bring everything back in before you land.", "Land with your knees bent and repeat."),
    "3223-HtfCpfi.gif", timed = true)

private val squatJack = home("3224", "Squat jack", "jack jump (male)", "Cardio", "quads, glutes, adductors", BODY, P,
    listOf("Drop into a deep squat, hands in front.", "Jump high and spread your legs in the air, reaching for your feet.", "Bring your legs together before you land.", "Land softly in the squat and repeat."),
    "3224-1g5bPpA.gif", timed = true)

private val halfSquatJump = home("3222", "Half squat jump", "semi squat jump (male)", "Cardio", "quads, glutes, calves", BODY, P,
    listOf("Feet hip-width apart, drop into a half squat.", "Jump, stretching your whole body.", "Land softly and drop straight back into the half squat."),
    "3222-6FMU51h.gif", timed = true)

private val jumpSquat = home("0514", "Jump squat", "jump squat", "Quads", "glutes, calves", BODY, P,
    listOf("Squat until your thighs are parallel, arms back.", "Jump as high as you can, swinging your arms.", "Land softly with your knees bent and go straight into the next one."),
    "0514-LIlE5Tn.gif", legs = true, timed = true)

private val deepSquatJump = home("3543", "Deep squat jump", "bodyweight drop jump squat", "Glutes", "quads, calves", BODY, P,
    listOf("Drop into a deep squat, hands in front.", "Jump up as high as you can.", "Land softly and go straight back into the deep squat.", "If your knees complain, squat without the jump."),
    "3543-wfotm7S.gif", legs = true)

private val skater = home("3361", "Skater hops", "skater hops", "Cardio", "glutes, quads, calves", BODY, S,
    listOf("Leap to the side and land on one leg.", "The other leg crosses behind, without touching the floor.", "Leap to the other side and repeat.", "Use your arms for momentum."),
    "3361-zfNHMN9.gif", timed = true)

private val highKnees = home("3221", "High knees", "half knee bends (male)", "Cardio", "quads, hip flexors, calves", BODY, S,
    listOf("Run on the spot, bringing your knees up to hip height.", "Arms moving with you.", "Land on the balls of your feet, torso upright."),
    "3221-ia6kIIl.gif", timed = true)

private val wallHighKnees = home("3636", "Wall high knees", "high knee against wall", "Cardio", "quads, hip flexors", WALL, A,
    listOf("Hands on the wall, body leaning forward.", "Drive one knee to your chest and switch quickly, as if running.", "Torso firm, without rounding your back."),
    "3636-ealLwvX.gif", timed = true)

private val scissorJumps = home("3219", "Scissor jumps", "scissor jumps (male)", "Cardio", "quads, glutes", BODY, A,
    listOf("One foot in front and one behind, knees slightly bent.", "Jump and switch legs in the air.", "Arms opposite to legs.", "Land softly and keep going."),
    "3219-Eh2v5Iu.gif", timed = true)

private val quickFeet = home("3552", "Quick feet", "quick feet v. 2", "Cardio", "quads, calves", BODY, A,
    listOf("Half squat, weight on the balls of your feet.", "Very fast, short steps on the spot.", "Arms in front, torso leaning slightly forward."),
    "3552-mweqJin.gif", timed = true)

private val runInPlace = home("0685", "Running on the spot", "run", "Cardio", "quads, hamstrings, calves", BODY, A,
    listOf("Run on the spot, heels kicking up towards your glutes.", "Arms at 90°, moving with you.", "A pace you can keep up to the end."),
    "0685-oLrKqDH.gif", timed = true)

private val skiStep = home("3671", "Ski step", "ski step", "Cardio", "glutes, adductors", BODY, A,
    listOf("Stand with your hands on your hips, knees slightly bent.", "Shift your weight from foot to foot with short side steps.", "Steady rhythm, no jumping."),
    "3671-5MRH8H2.gif", timed = true)

private val stepTouch = home("3672", "Side step with floor touch", "back and forth step", "Cardio", "glutes, quads, obliques", BODY, A,
    listOf("Take a wide step to the side and bend that knee.", "Reach the opposite hand towards your foot.", "Return to the centre and repeat on the other side.", "Steady pace, no jumping."),
    "3672-fNGumX0.gif", timed = true)

private val broadJump = home("1472", "Broad jump", "forward jump", "Quads", "glutes, calves", BODY, S,
    listOf("Feet hip-width apart, arms back.", "Jump forward as far as you can.", "Land softly, bending your knees.", "Walk back to the start."),
    "1472-uZKq7lo.gif", legs = true, timed = true)

private val burpee = home("1160", "Burpee", "burpee", "Cardio", "quads, chest, shoulders, core", BODY, P,
    listOf("From standing, squat and put your hands on the floor.", "Jump your feet back into a plank.", "Jump your feet back to your hands.", "Jump up with your arms overhead."),
    "1160-dK9394r.gif", timed = true)

private val mountainClimber = home("0630", "Mountain climber", "mountain climber", "Cardio", "abs, shoulders, quads", BODY, P,
    listOf("High plank, hands under your shoulders.", "Drive one knee to your chest and back.", "Switch legs quickly, as if running.", "Hips low and steady."),
    "0630-RJgzwny.gif", timed = true)

private val bearCrawl = home("3360", "Bear crawl", "bear crawl", "Cardio", "shoulders, quads, abs", BODY, S,
    listOf("On all fours, knees a few centimetres off the floor.", "Move your opposite hand and foot forward together.", "Back flat and hips low.", "Crawl forwards and backwards in whatever space you have."),
    "3360-0Yz8WdV.gif", timed = true)

private val shadowBoxing = home("2271", "Shadow boxing", "left hook. boxing", "Shoulders", "obliques, cardio", BODY, S,
    listOf("Feet apart, one in front of the other, knees bent.", "Hands up in front of your face.", "Throw hooks and straights, turning your hips and shoulders.", "Brisk pace, without locking out your elbows."),
    "2271-hoXt6wv.gif", timed = true)

private val inchworm = home("1471", "Inchworm", "inchworm", "Abs", "shoulders, hamstrings", BODY, A,
    listOf("From standing, bend over and put your hands on the floor.", "Walk your hands forward into a plank.", "Walk your hands back to your feet and stand up."),
    "1471-ZgsNQ6d.gif", timed = true)

// ---------------------------------------------------------------- Mobility

private val worldsGreatest = home("1604", "World's greatest stretch", "world greatest stretch", "Hips", "hamstrings, spine, shoulders", BODY, A,
    listOf("Take a long step forward and put your hands on the floor inside your front foot.", "Lower the elbow on your front-leg side towards the floor.", "Rotate your torso and reach that arm to the ceiling.", "Put the hand back down; switch sides."),
    "1604-DFGXwZr.gif", repNote = "per side", timed = true)

private val butterfly = home("1494", "Butterfly stretch", "butterfly yoga pose", "Adductors", "hips", BODY, A,
    listOf("Sit with the soles of your feet together, knees apart.", "Hold your feet and sit up tall.", "Let your knees sink slowly, without forcing.", "Lean forward a little for a deeper stretch."),
    "1494-bWlZvXh.gif", timed = true)

private val hugKnees = home("1418", "Knees to chest", "hug keens to chest", "Lower back", "glutes", BODY, A,
    listOf("Lie on your back and hug both knees.", "Pull them gently to your chest.", "Breathe deeply and let your lower back relax."),
    "1418-znP9SIh.gif", timed = true)

private val lyingTwist = home("3639", "Lying twist", "bent knee lying twist (male)", "Obliques", "lower back, glutes", BODY, A,
    listOf("Lie on your back, knees bent and arms out wide.", "Let both knees drop to one side, shoulders on the floor.", "Breathe deeply and hold.", "Switch sides."),
    "3639-6sYyrRX.gif", repNote = "per side", timed = true)

private val rockingFrog = home("2571", "Rocking frog", "rocking frog stretch", "Adductors", "glutes, hips", BODY, A,
    listOf("On all fours, spread your knees as wide as you can, feet turned out.", "Rest on your forearms.", "Rock your hips slowly back and forth."),
    "2571-2Dk4xQV.gif", timed = true)

private val runnersStretch = home("1585", "Runner's stretch", "runners stretch", "Hamstrings", "calves, lower back", BODY, A,
    listOf("Stand with one foot half a step forward, heel on the floor.", "Hinge at the hips with a flat back and reach your hands to your front foot.", "Hold and breathe; switch legs."),
    "1585-0mB6wHO.gif", repNote = "per side", timed = true)

private val hamstringStretch = home("1511", "Lying hamstring stretch", "hamstring stretch", "Hamstrings", "calves", BODY, A,
    listOf("Lie on your back and raise one straight leg.", "Hold behind your thigh or calf.", "Pull gently until you feel the stretch; the other leg stays on the floor.", "Hold, then switch."),
    "1511-99rWm7w.gif", repNote = "per side", timed = true)

private val seatedWide = home("1587", "Seated wide-leg stretch", "seated wide angle pose sequence", "Adductors", "hamstrings, lower back", BODY, A,
    listOf("Sit with your legs straight and wide apart.", "Lean forward with a flat back.", "Bring your chest towards each leg, then the centre."),
    "1587-HIgYKAB.gif", timed = true)

private val sphinx = home("1362", "Sphinx", "sphinx", "Lower back", "abs", BODY, A,
    listOf("Lie face down, elbows under your shoulders.", "Lift your chest, shoulders away from your ears.", "Hips and legs relaxed on the floor; breathe and hold."),
    "1362-DIVyqrU.gif", timed = true)

private val cobra = home("1366", "Cobra", "upward facing dog", "Lower back", "abs, chest", BODY, A,
    listOf("Lie face down, hands beside your chest.", "Straighten your arms and lift your chest, eyes forward.", "Legs and hips relaxed near the floor.", "Breathe and hold."),
    "1366-01qpYSe.gif", timed = true)

private val kneelingLat = home("1346", "Kneeling lat stretch", "kneeling lat stretch", "Lats", "shoulders, lower back", BODY, A,
    listOf("Kneel with your hands on the floor in front.", "Sit back towards your heels, arms straight.", "Walk your hands to one side to stretch that lat more.", "Breathe deeply and hold."),
    "1346-f38OEuO.gif", timed = true)

private val sideBend = home("0794", "Standing side bend", "standing lateral stretch", "Lats", "obliques", BODY, A,
    listOf("Stand with your feet hip-width apart.", "Reach one arm overhead.", "Lean to the opposite side, without twisting.", "Hold, then switch."),
    "0794-1jXLYEw.gif", repNote = "per side", timed = true)

private val spineStretch = home("1363", "Seated spine stretch", "spine stretch", "Lower back", "hamstrings", BODY, A,
    listOf("Sit with your legs straight, hip-width apart, arms forward.", "Curl your spine forward, one vertebra at a time, reaching with your arms.", "Roll back up slowly."),
    "1363-JbC2iaV.gif", timed = true)

private val toeTouch = home("3212", "Toe touch", "basic toe touch (male)", "Hamstrings", "lower back", BODY, A,
    listOf("Stand with your feet hip-width apart, arms overhead.", "Bend forward and reach your hands to your feet, knees soft.", "Roll up slowly, one vertebra at a time, until your arms are overhead again."),
    "3212-BbfB8Gb.gif")

private val stepBackReach = home("1687", "Step back with overhead reach", "posterior step to overhead reach", "Hip flexors", "shoulders, quads, abs", BODY, A,
    listOf("Step back and sink slightly.", "At the same time, reach both arms overhead.", "Feel the stretch at the front of your back hip.", "Return and alternate legs."),
    "1687-ErqK3UL.gif", repNote = "6/side")

private val seatedGlute = home("1424", "Seated glute stretch", "seated glute stretch", "Glutes", "hips, lower back", BODY, A,
    listOf("Sit on the floor and cross one foot over the opposite knee.", "Hug the knee and pull it towards your chest.", "Back straight; hold, then switch sides."),
    "1424-DeDThfG.gif", repNote = "per side", timed = true)

private val piriformis = home("2567", "Piriformis stretch on a chair", "seated piriformis stretch", "Glutes", "hips", CHAIR, A,
    listOf("Sit on the edge of a chair and rest one ankle on the opposite knee.", "With your back straight, lean forward.", "Hold, then switch sides."),
    "2567-QY39eBr.gif", repNote = "per side", timed = true)

private val quadAllFours = home("1512", "All-fours quad stretch", "all fours squad stretch", "Quads", "hip flexors, shoulders", BODY, A,
    listOf("On all fours, knees under your hips.", "Bring one leg back and hold the foot with the hand on the same side.", "Pull your heel towards your glute and hold.", "Switch sides."),
    "1512-qBcKorM.gif", repNote = "per side", timed = true)

private val sideQuad = home("0613", "Side-lying quad stretch", "lying (side) quads stretch", "Quads", "hip flexors", BODY, A,
    listOf("Lie on your side, head resting on your arm.", "Hold your top foot and bring your heel to your glute.", "Knees together, hips forward; hold, then switch."),
    "0613-BWnJR72.gif", repNote = "per side", timed = true)

private val ironCross = home("1419", "Iron cross stretch", "iron cross stretch", "Glutes", "lower back, obliques", BODY, A,
    listOf("Lie on your back, arms out wide.", "Swing one straight leg across your body towards the opposite hand.", "Shoulders on the floor; return and switch."),
    "1419-pZwUsKB.gif", repNote = "6/side")

private val wallCalfStretch = home("1377", "Wall calf stretch", "calf stretch with hands against wall", "Calves", "soleus", WALL, A,
    listOf("Hands on the wall, one foot back with the leg straight.", "Back heel on the floor.", "Lean into the wall until you feel it in your calf.", "Hold, then switch."),
    "1377-m0tCHqc.gif", repNote = "per side", timed = true)

private val chestOpener = home("1167", "Chest opener", "dynamic chest stretch (male)", "Chest", "shoulders", BODY, A,
    listOf("Stand with your arms straight out in front at chest height.", "Open your arms wide and back, chest open.", "Bring them forward again and repeat rhythmically."),
    "1167-3uj0Ozg.gif", timed = true)

private val shoulderStretch = home("0669", "Shoulder stretch", "rear deltoid stretch", "Shoulders", "upper back", BODY, A,
    listOf("Bring one straight arm across your chest.", "With the other hand, pull it in by the elbow.", "Shoulder down; hold, then switch."),
    "0669-xifhB5W.gif", repNote = "per side", timed = true)

private val tricepsStretch = home("0643", "Triceps stretch", "overhead triceps stretch", "Triceps", "shoulders, lats", BODY, A,
    listOf("Raise one arm overhead and bend the elbow.", "With the other hand, pull the elbow behind your head.", "Hold, then switch."),
    "0643-Z5YStHW.gif", repNote = "per side", timed = true)

private val upperBackStretch = home("1365", "Upper back stretch", "upper back stretch", "Upper back", "shoulders", BODY, A,
    listOf("Stand, interlace your fingers and stretch your arms forward.", "Round your upper back and spread your shoulder blades.", "Chin to chest; breathe and hold."),
    "1365-GSDioYu.gif", timed = true)

// ---------------------------------------------------------------- Home plan

private fun rx(sets: Int, reps: String, rpe: String, rest: String) = Prescription(sets, reps, rpe, rest)

/** At-home moves the gym plan borrows for its warm-up and cool-down. */
internal val SHARED_MOVES: List<PlanExercise> get() =
    listOf(worldsGreatest, inchworm, rockingFrog, runnersStretch, kneelingLat, cobra)

/**
 * Doses of the home plan. Reps for the strength work; seconds for holds (A), core in the cardio
 * day (S) and the intervals (P), which go 30/30, then 40/20, then 45/15.
 */
private val HOME_DOSING = Dosing(
    reps = mapOf(
        "B" to mapOf(P to rx(3, "8–12", "7", "75 s"), S to rx(3, "10–15", "7", "60 s"), A to rx(3, "12–15", "7", "45 s")),
        "H" to mapOf(P to rx(4, "8–12", "8", "75 s"), S to rx(3, "12–15", "8", "60 s"), A to rx(3, "12–15", "8", "45 s")),
        "D" to mapOf(P to rx(2, "8–10", "6", "75 s"), S to rx(2, "10–12", "6", "60 s"), A to rx(2, "10–12", "6", "45 s")),
        "F" to mapOf(P to rx(4, "6–10", "8–9", "90 s"), S to rx(3, "8–12", "8–9", "75 s"), A to rx(3, "10–15", "8–9", "45 s")),
        "T" to mapOf(P to rx(3, "6–10", "9", "2 min"), S to rx(2, "8–12", "8", "75 s"), A to rx(2, "10–15", "8", "45 s")),
    ),
    timed = mapOf(
        "B" to mapOf(P to rx(5, "30 s", "7–8", "30 s"), S to rx(3, "30 s", "7", "30 s"), A to rx(3, "30 s", "7", "30 s")),
        "H" to mapOf(P to rx(5, "40 s", "8", "20 s"), S to rx(3, "40 s", "8", "20 s"), A to rx(3, "40 s", "8", "30 s")),
        "D" to mapOf(P to rx(3, "30 s", "6", "30 s"), S to rx(2, "30 s", "6", "30 s"), A to rx(2, "30 s", "6", "30 s")),
        "F" to mapOf(P to rx(5, "45 s", "8–9", "15 s"), S to rx(3, "45 s", "8–9", "15 s"), A to rx(3, "45 s", "8–9", "30 s")),
        "T" to mapOf(P to rx(5, "45 s", "9", "15 s"), S to rx(3, "45 s", "8", "15 s"), A to rx(2, "45 s", "8", "30 s")),
    ),
)

// Warm-up, cool-down: the same in every phase.
private val jogWarmUp = runInPlace.always("4 min", "3–4")
private val stepWarmUp = stepTouch.always("4 min", "3–4")
private val openHips = worldsGreatest.always("30 s per side", "3")
private val walkOut = inchworm.always("45 s", "3")
private val quadCoolDown = quadAllFours.always("30 s per side", "2–3")
private val latCoolDown = kneelingLat.always("45 s", "2–3")
private val gluteCoolDown = seatedGlute.always("30 s per side", "2–3")
private val cobraCoolDown = cobra.always("45 s", "2–3")
private val hamstringCoolDown = runnersStretch.always("30 s per side", "2–3")

/**
 * Twelve weeks at home: three full-body days (Monday, Wednesday, Friday) and a Saturday of
 * intervals and core. Every day has a squat or lunge, a push-up, a towel row, a bridge, a second
 * push, back or core work; each phase swaps in harder versions.
 */
internal val HOME_PLAN = TrainingProgram(
    id = HOME_PLAN_ID,
    name = "Full body at home",
    goal = "Muscle and fitness",
    level = "Beginner to intermediate",
    daysPerWeek = 4,
    weeks = 12,
    sessionMinutes = 55,
    summary = "Three body-weight strength days and a Saturday of intervals and core.",
    rhythmLabel = "3 days + cardio",
    days = listOf(
        day(
            "EA", "Full body A", "Monday",
            listOf(jogWarmUp, openHips, splitSquat, pushUp, towelRow.role(P), gluteBridge, chairDips, backExtension.role(A), deadBug, quadCoolDown),
            listOf(jogWarmUp, openHips, bulgarianSquat, declinePushUp, towelRowOneArm.role(P), chairBridge.role(S), chairDipsStraight, swimmer.role(A), birdDogPlank.clock(), quadCoolDown),
            listOf(jogWarmUp, openHips, pistolSquat, archerPushUp, towelSquatRow.role(P), singleLegBridge, diamondPushUp, swimmer.role(A), shoulderTap, quadCoolDown),
        ),
        day(
            "EB", "Full body B", "Wednesday",
            listOf(stepWarmUp, walkOut, forwardLunge, widePushUp, towelSquatRow.role(P), hinduPushUp, bridgeMarch, standingArcher.note("8/side"), sidePlank, latCoolDown),
            listOf(stepWarmUp, walkOut, walkingLunge.role(P), shoulderTapPushUp, towelRow.role(P), pikeCobra, twistBridge.role(S), backExtension.role(A), sidePlankAbduction.clock("per side"), latCoolDown),
            listOf(stepWarmUp, walkOut, jumpLunge.role(P), clockPushUp, towelRow.role(P), pikeCobra, chairBridge.role(S), standingArcher.note("8/side"), copenhagen, latCoolDown),
        ),
        day(
            "EC", "Full body C", "Friday",
            listOf(jogWarmUp, openHips, overheadSquat.note("15–20"), closePushUp.role(P), towelRow.role(P), chairBridge.role(S), pikeCobra, calfRaise, reverseCrunch, gluteCoolDown),
            listOf(jogWarmUp, openHips, jumpSquat.copy(timed = false), diamondPushUp.role(P), towelSquatRow.role(P), gluteBridge, hinduPushUp, stepCalf, vUp.role(A), gluteCoolDown),
            listOf(jogWarmUp, openHips, deepSquatJump, plyoPushUp.role(P), towelRowOneArm.role(P), chairBridge.role(S), hinduPushUp, donkeyCalf, vUp.role(A), gluteCoolDown),
        ),
        day(
            "ED", "Cardio and core", "Saturday",
            listOf(
                stepWarmUp, walkOut, jumpingJacks, highKnees.role(P), mountainClimber, skater.role(P), squatJack, shadowBoxing.role(P),
                crossClimber.role(S), bicycle.clock().role(S), russianTwist.clock(), cobraCoolDown, hamstringCoolDown,
            ),
            listOf(
                stepWarmUp, walkOut, starJump, highKnees.role(P), mountainClimber, skater.role(P), burpee, quickFeet.role(P),
                crossClimber.role(S), tuckCrunch.clock().role(S), russianTwist.clock(), cobraCoolDown, hamstringCoolDown,
            ),
            listOf(
                stepWarmUp, walkOut, starJump, jumpSquat, mountainClimber, skater.role(P), burpee, shadowBoxing.role(P),
                crossClimber.role(S), cocoon.clock().role(S), russianTwist.clock(), cobraCoolDown, hamstringCoolDown,
            ),
        ),
    ),
    pattern = listOf(0, -1, 1, -1, 2, 3, -1),
    phases = listOf(
        PhaseBand(
            3, "B", "Phase 1 · Base", stage = 0,
            about = "3 sets of 8–12, effort 7. Learn the moves and stop 2–3 reps short of failure. Intervals 30 s / 30 s.",
        ),
        PhaseBand(
            7, "H", "Phase 2 · Volume", stage = 1,
            about = "Harder versions and 4 sets on the main exercises, effort 8. Intervals 40 s / 20 s.",
        ),
        PhaseBand(
            8, "D", "Deload", stage = 1,
            about = "Half the sets, effort 6. Your body recovers for the next phase.",
        ),
        PhaseBand(
            11, "F", "Phase 3 · Intensity", stage = 2,
            about = "The hardest variations: pistol squats, archer push-ups, jumps. 6–10 reps, effort 8–9. Intervals 45 s / 15 s.",
        ),
        PhaseBand(
            12, "T", "Week 12 · Test", stage = 2,
            about = "Fewer sets and 2 min rest. On the last set of each main exercise, as many reps as you can with good form.",
        ),
    ),
    home = true,
    dosing = HOME_DOSING,
)

// ---------------------------------------------------------------- Earlier plans (doses)

/** Full body at home: short sessions, short rests. */
private val BASE_DOSING = Dosing(
    reps = mapOf(
        "C1" to mapOf(P to rx(3, "8–12", "6–7", "60 s"), S to rx(3, "10–12", "7", "60 s"), A to rx(2, "12–15", "7", "45 s")),
        "C2" to mapOf(P to rx(3, "10–12", "7–8", "60 s"), S to rx(3, "10–15", "8", "60 s"), A to rx(3, "12–15", "8", "45 s")),
        "CDL" to mapOf(P to rx(2, "8–10", "6", "60 s"), S to rx(2, "10", "6", "60 s"), A to rx(2, "10–12", "6", "45 s")),
    ),
    timed = mapOf(
        "C1" to mapOf(P to rx(3, "30 s", "6–7", "45 s"), S to rx(3, "30 s", "7", "30 s"), A to rx(2, "30 s", "7", "30 s")),
        "C2" to mapOf(P to rx(3, "40 s", "7–8", "45 s"), S to rx(3, "40 s", "8", "30 s"), A to rx(3, "30 s", "8", "30 s")),
        "CDL" to mapOf(P to rx(2, "30 s", "6", "45 s"), S to rx(2, "30 s", "6", "30 s"), A to rx(2, "20 s", "6", "30 s")),
    ),
)

/** "Strength at home": more sets; the harder variations do the rest. */
private val STRENGTH_DOSING = Dosing(
    reps = mapOf(
        "S1" to mapOf(P to rx(4, "8–12", "7", "75 s"), S to rx(3, "10–15", "7", "60 s"), A to rx(3, "12–15", "7", "45 s")),
        "S2" to mapOf(P to rx(4, "8–12", "8", "90 s"), S to rx(4, "10–12", "8", "60 s"), A to rx(3, "12–15", "8", "45 s")),
        "S3" to mapOf(P to rx(4, "6–10", "8", "90 s"), S to rx(4, "8–12", "8–9", "75 s"), A to rx(3, "10–15", "8–9", "45 s")),
        "SDL" to mapOf(P to rx(3, "8", "6", "75 s"), S to rx(2, "10", "6", "60 s"), A to rx(2, "12", "6", "45 s")),
    ),
    timed = mapOf(
        "S1" to mapOf(P to rx(3, "40 s", "7", "45 s"), S to rx(3, "30 s", "7", "30 s"), A to rx(3, "30 s", "7", "30 s")),
        "S2" to mapOf(P to rx(3, "45 s", "8", "45 s"), S to rx(3, "40 s", "8", "30 s"), A to rx(3, "40 s", "8", "30 s")),
        "S3" to mapOf(P to rx(4, "45 s", "8–9", "45 s"), S to rx(3, "45 s", "8–9", "30 s"), A to rx(3, "45 s", "8–9", "30 s")),
        "SDL" to mapOf(P to rx(2, "30 s", "6", "45 s"), S to rx(2, "30 s", "6", "30 s"), A to rx(2, "30 s", "6", "30 s")),
    ),
)

/** HIIT: work and rest in seconds; every round of a block is one set. */
private val INTERVAL_DOSING = run {
    val timed = mapOf(
        "I1" to mapOf(P to rx(4, "30 s", "7–8", "30 s"), S to rx(3, "30 s", "7–8", "30 s"), A to rx(3, "30 s", "7", "30 s")),
        "I2" to mapOf(P to rx(4, "40 s", "8", "20 s"), S to rx(4, "40 s", "8", "20 s"), A to rx(3, "40 s", "8", "20 s")),
        "I3" to mapOf(P to rx(5, "45 s", "8–9", "15 s"), S to rx(4, "45 s", "8–9", "15 s"), A to rx(2, "45 s", "8", "15 s")),
    )
    Dosing(
        reps = mapOf(
            "I1" to mapOf(P to rx(4, "10–12", "7–8", "30 s"), S to rx(3, "10–12", "7–8", "30 s"), A to rx(3, "10–12", "7", "30 s")),
            "I2" to mapOf(P to rx(4, "12–15", "8", "20 s"), S to rx(4, "12–15", "8", "20 s"), A to rx(3, "12–15", "8", "20 s")),
            "I3" to mapOf(P to rx(5, "12–15", "8–9", "15 s"), S to rx(4, "12–15", "8–9", "15 s"), A to rx(2, "12–15", "8", "15 s")),
        ),
        timed = timed,
    )
}

/** Core and mobility: steady core work, then gentle holds. */
private val MOBILITY_DOSING = Dosing(
    reps = mapOf(
        "M1" to mapOf(P to rx(3, "8–10", "6–7", "45 s"), S to rx(3, "10–12", "7", "30 s"), A to rx(2, "8–10", "5", "30 s")),
        "M2" to mapOf(P to rx(3, "10–12", "7–8", "45 s"), S to rx(3, "12–15", "8", "30 s"), A to rx(2, "10–12", "5", "30 s")),
    ),
    timed = mapOf(
        "M1" to mapOf(P to rx(3, "30 s", "7", "30 s"), S to rx(3, "30 s", "7", "30 s"), A to rx(2, "30 s", "4–5", "15 s")),
        "M2" to mapOf(P to rx(3, "40 s", "8", "30 s"), S to rx(3, "40 s", "8", "30 s"), A to rx(2, "40 s", "4–5", "15 s")),
    ),
)

// ---------------------------------------------------------------- Earlier plans

/** The four at-home plans of the first library, as they were. */
internal val LEGACY_HOME_PROGRAMS: List<TrainingProgram> = listOf(
    TrainingProgram(
        id = "home-full-body",
        name = "Full body at home",
        goal = "Fitness",
        level = "Beginner",
        daysPerWeek = 3,
        weeks = 8,
        sessionMinutes = 30,
        summary = "Three short full-body workouts. Harder versions from week 4.",
        days = listOf(
            day(
                "CA", "Full body A", "Monday",
                listOf(airSquat, inclinePushUp, towelRow, gluteBridge, deadBug, kneeTapPlank),
                listOf(splitSquat, pushUp, towelRowOneArm, bridgeMarch, reverseCrunch, shoulderTap),
            ),
            day(
                "CB", "Full body B", "Wednesday",
                listOf(forwardLunge, kneePushUp, backExtension, chairDips, calfRaise, crunch),
                listOf(lungeTwist, widePushUp, swimmer, chairDipsStraight, singleCalf, crossCrunch),
            ),
            day(
                "CC", "Full body C", "Friday",
                listOf(overheadSquat, closeKneePushUp, pelvicBridge, standingArcher, sideLegRaise, plankTwist),
                listOf(curtsySquat.role(P), closePushUp, singleLegBridge, towelSquatRow.role(A), sidePlankAbduction, buttUps),
            ),
        ),
        pattern = listOf(0, -1, 1, -1, 2, -1, -1),
        phases = listOf(
            PhaseBand(3, "C1", "Phase 1 · Learn the moves", stage = 0),
            PhaseBand(6, "C2", "Phase 2 · Harder versions", stage = 1),
            PhaseBand(7, "CDL", "Deload", stage = 1),
            PhaseBand(8, "C2", "Week 8 · Consolidate", stage = 1),
        ),
        home = true,
        dosing = BASE_DOSING,
    ),
    TrainingProgram(
        id = "home-strength",
        name = "Strength at home",
        goal = "Strength",
        level = "Intermediate",
        daysPerWeek = 4,
        weeks = 12,
        sessionMinutes = 45,
        summary = "Upper and lower body, twice each. Each phase brings harder progressions.",
        days = listOf(
            day(
                "FSA", "Upper A", "Monday",
                listOf(pushUp, towelRow.role(P), hinduPushUp, floorDips, scapPushUp, birdDogPlank),
                listOf(declinePushUp, towelRowOneArm.role(P), pikeCobra, chairDipsStraight, pushUpPlus, plankUpDown),
                listOf(archerPushUp, towelSquatRow.role(P), pushUpSidePlank, sidePushUp, isoWipers, buttUps),
            ),
            day(
                "FIA", "Lower A", "Tuesday",
                listOf(splitSquat, gluteBridge.role(P), forwardLunge.role(S), stepCalf, wallSitMarch, deadBug),
                listOf(bulgarianSquat, chairBridge, walkingLunge, singleCalf, wallSitLeg, reverseCrunch),
                listOf(pistolSquat, singleLegBridge.role(P), jumpLunge, donkeyCalf, copenhagen, vUp.role(A)),
            ),
            day(
                "FSB", "Upper B", "Thursday",
                listOf(widePushUp, towelRowOneArm.role(P), kneelingTriceps, backExtension, bicycle, inclineSidePlank),
                listOf(shoulderTapPushUp, towelRow.role(P), closePushUp, swimmer, heelTouch, sidePlank),
                listOf(clockPushUp, towelSquatRow.role(P), diamondPushUp, swimmer, tuckCrunch, sidePlankAbduction),
            ),
            day(
                "FIB", "Lower B", "Friday",
                listOf(overheadSquat, pelvicBridge.role(P), curtsySquat, sideLegRaise, sideAdduction, calfRaise),
                listOf(overheadSquatTwist, bridgeMarch.role(P), lungeTwist.role(S), standingAbduction, sideAdduction, stepCalf),
                listOf(deepSquatJump, twistBridge, kneeDriveLunge, standingAbduction, sideAdduction, donkeyCalf),
            ),
        ),
        pattern = listOf(0, 1, -1, 2, 3, -1, -1),
        phases = listOf(
            PhaseBand(4, "S1", "Phase 1 · Base", stage = 0),
            PhaseBand(7, "S2", "Phase 2 · Progression", stage = 1),
            PhaseBand(8, "SDL", "Deload", stage = 1),
            PhaseBand(11, "S3", "Phase 3 · Hard variations", stage = 2),
            PhaseBand(12, "S2", "Week 12 · Consolidate", stage = 2),
        ),
        home = true,
        dosing = STRENGTH_DOSING,
    ),
    TrainingProgram(
        id = "home-hiit",
        name = "HIIT at home",
        goal = "Cardio",
        level = "Intermediate",
        daysPerWeek = 3,
        weeks = 6,
        sessionMinutes = 24,
        summary = "Intervals of 30/30, then 40/20 and 45/15. Jumps, burpees and core.",
        days = listOf(
            day(
                "HA", "Legs and jumps", "Monday",
                listOf(jumpingJacks, halfSquatJump, skater, highKnees, scissorJumps, quickFeet),
                listOf(starJump, jumpSquat, skater, jumpLunge.clock().role(S), kneeDriveLunge.clock().role(A), runInPlace),
                listOf(squatJack, jumpSquat, broadJump, jumpLunge.clock().role(S), highKnees.role(A), quickFeet),
            ),
            day(
                "HB", "Full body", "Wednesday",
                listOf(burpee, mountainClimber, bearCrawl, shadowBoxing, inchworm, wallHighKnees),
                listOf(burpee, crossClimber.role(P), bearCrawl, shadowBoxing, inchworm, runInPlace),
                listOf(burpee, mountainClimber, plyoPushUp.clock(), spiderPushUp.clock(), inchworm, highKnees.role(A)),
            ),
            day(
                "HC", "Core and cardio", "Friday",
                listOf(shoulderTap.role(P), bicycle.clock().role(P), russianTwist.clock(), heelTouch.clock().role(S), skiStep, stepTouch),
                listOf(crossClimber.role(P), cocoon.clock(), russianTwist.clock(), tuckCrunch.clock().role(S), plankUpDown.clock(), jumpingJacks.role(A)),
                listOf(mountainClimber, vUp.clock(), russianTwist.clock(), bicycle.clock().role(S), birdDogPlank.clock(), starJump.role(A)),
            ),
        ),
        pattern = listOf(0, -1, 1, -1, 2, -1, -1),
        phases = listOf(
            PhaseBand(2, "I1", "Phase 1 · 30 s / 30 s", stage = 0),
            PhaseBand(4, "I2", "Phase 2 · 40 s / 20 s", stage = 1),
            PhaseBand(6, "I3", "Phase 3 · 45 s / 15 s", stage = 2),
        ),
        home = true,
        dosing = INTERVAL_DOSING,
    ),
    TrainingProgram(
        id = "home-core",
        name = "Core and mobility",
        goal = "Core and mobility",
        level = "Beginner",
        daysPerWeek = 3,
        weeks = 6,
        sessionMinutes = 28,
        summary = "Abs, planks and stretches, in calm half-hour sessions.",
        days = listOf(
            day(
                "MA", "Core and hips", "Tuesday",
                listOf(deadBug.role(P), curlUp, hipRaise, kneeTapPlank.role(P), worldsGreatest, butterfly, hugKnees, hamstringStretch),
                listOf(cocoon, sitUp, kneeTuck, buttUps.role(P), rockingFrog, runnersStretch, lyingTwist, seatedWide),
            ),
            day(
                "MB", "Rotation and spine", "Thursday",
                listOf(sidePlank.role(P), elbowKnee, crabToeTouch, birdDogPlank.role(P), sphinx, kneelingLat, spineTwist, toeTouch),
                listOf(plankTwist.role(P), russianTwist, obliqueCrunch, crossCrunch.role(S), cobra, sideBend, spineStretch, stepBackReach),
            ),
            day(
                "MC", "Hips and shoulders", "Saturday",
                listOf(reversePlank, kneeTouchCrunch, frogCrunch, seatedGlute, quadAllFours, shoulderStretch, tricepsStretch, wallCalfStretch),
                listOf(vUp, tuckCrunch.role(S), heelTouch.role(S), piriformis, sideQuad, upperBackStretch, chestOpener, ironCross),
            ),
        ),
        pattern = listOf(-1, 0, -1, 1, -1, 2, -1),
        phases = listOf(
            PhaseBand(3, "M1", "Phase 1 · Base", stage = 0),
            PhaseBand(6, "M2", "Phase 2 · More time", stage = 1),
        ),
        home = true,
        dosing = MOBILITY_DOSING,
    ),
)
