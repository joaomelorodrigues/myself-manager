package com.myselfmanager.app.mind

import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.isoDayNumber
import kotlinx.datetime.plus

enum class Evidence { STRONG, MODERATE, LIMITED }

data class Citation(val text: String, val url: String)

data class MindExercise(
    val id: String,
    val title: String,
    val minutes: String,
    val trains: String,
    val evidence: Evidence,
    val honest: String,
    val citations: List<Citation>,
    val metric: String,
    val lowerBetter: Boolean,
    val group: String = "essential",
    val essential: Boolean = true,
)

const val MIND_DISCLAIMER =
    "The exercises in Mind are based on tasks used in scientific studies. Research shows that, with practice, you reliably get better at the tasks you train and sometimes at similar ones. There is no solid evidence that they raise IQ or general intelligence, or prevent diseases such as dementia in healthy adults. For brain health, the best-supported habits are physical exercise, sleep, managing stress and staying socially and mentally active. Use Mind as a daily focus habit, not as treatment. This is not medical advice."

const val MIND_FOOTER =
    "Improves the task you train; wider benefits are unproven. Not medical advice."

private val simons = Citation(
    "Simons et al. (2016). Do \"Brain-Training\" Programs Work? Psychological Science in the Public Interest.",
    "https://doi.org/10.1177/1529100616661983",
)
private val basak = Citation(
    "Basak et al. (2020). Differential effects of cognitive training modules. Psychology and Aging.",
    "https://doi.org/10.1037/pag0000442",
)
private val melby2016 = Citation(
    "Melby-Lervåg, Redick and Hulme (2016). Working memory training does not improve intelligence or far transfer. Perspectives on Psychological Science.",
    "https://doi.org/10.1177/1745691616635612",
)
private val enge = Citation(
    "Enge et al. (2014). No evidence for true training and transfer effects after inhibitory control training. J Exp Psychol Learn Mem Cogn.",
    "https://doi.org/10.1037/a0036165",
)

val MIND_EXERCISES: List<MindExercise> = listOf(
    MindExercise(
        "visual-field", "Visual field", "2 min",
        "Processing speed and peripheral attention.",
        Evidence.MODERATE,
        "Improves the speed and attention you train. In people over 65, the ACTIVE trial linked this kind of training to less difficulty with daily tasks; the dementia result is marginal and is no promise. It does not transfer to other neuropsychological tests.",
        listOf(
            Citation("Edwards et al. (2017). Speed of processing training results in lower risk of dementia. Alzheimer's & Dementia: TRCI.", "https://doi.org/10.1016/j.trci.2017.09.002"),
            Citation("Edwards et al. (2018). Systematic review of useful field of view training. Neurosci Biobehav Rev.", "https://doi.org/10.1016/j.neubiorev.2017.11.004"),
            Citation("Rebok et al. (2014). Ten-year effects of the ACTIVE cognitive training trial. J Am Geriatr Soc.", "https://doi.org/10.1111/jgs.12607"),
        ),
        "Threshold (ms)", true, group = "attention",
    ),
    MindExercise(
        "nback", "N-back", "2 min",
        "Working memory: updating what you just saw.",
        Evidence.STRONG,
        "The evidence is strong that you get better at n-back itself. For fluid intelligence and real life, the evidence is limited. The app does not treat this as IQ training.",
        listOf(
            Citation("Soveri et al. (2017). Working memory training revisited. Psychon Bull Rev.", "https://doi.org/10.3758/s13423-016-1217-0"),
            Citation("Au et al. (2015). Improving fluid intelligence with working memory training. Psychon Bull Rev.", "https://doi.org/10.3758/s13423-014-0699-x"),
            melby2016,
        ),
        "Highest N", false, group = "memory",
    ),
    MindExercise(
        "corsi", "Memory span", "2 min",
        "Short-term memory, visual and verbal.",
        Evidence.MODERATE,
        "There are reliable but short-lived gains on similar working-memory tasks. It does not improve reading, arithmetic or reasoning.",
        listOf(
            Citation("Melby-Lervåg and Hulme (2013). Is working memory training effective? Developmental Psychology.", "https://doi.org/10.1037/a0028228"),
            melby2016,
        ),
        "Span", false, group = "memory",
    ),
    MindExercise(
        "stroop", "Stroop", "2 min",
        "Selective attention: the ink colour, not the word.",
        Evidence.LIMITED,
        "Practising Stroop improves Stroop itself. There is little evidence that it improves self-control in general.",
        listOf(enge, simons),
        "Effect (ms)", true, group = "attention",
    ),
    MindExercise(
        "gono", "Go / No-Go", "2 min",
        "Inhibition: tap or hold still.",
        Evidence.LIMITED,
        "Training may have a small, mostly short-term effect. It has not been shown to improve inhibition in general against an active control.",
        listOf(
            Citation("Allom, Mullan and Hagger (2016). Does inhibitory control training improve health behaviour? Health Psychol Rev.", "https://doi.org/10.1080/17437199.2015.1051078"),
            enge,
        ),
        "Errors (red + green)", true, group = "attention",
    ),
    MindExercise(
        "task-switch", "Task switching", "2 min",
        "Flexibility: switching rules quickly.",
        Evidence.MODERATE,
        "There is near transfer to similar switching tasks. One small study also saw wider transfer; not enough to promise it.",
        listOf(
            Citation("Karbach and Kray (2009). How useful is executive control training? Developmental Science.", "https://doi.org/10.1111/j.1467-7687.2009.00846.x"),
            basak,
        ),
        "Switch cost (ms)", true, group = "reasoning",
    ),
    MindExercise(
        "rotation", "Mental rotation", "2 min",
        "Spatial reasoning.",
        Evidence.STRONG,
        "Spatial training has a medium, lasting effect and transfers to other spatial tasks. That is transfer within spatial skills, not a general gain.",
        listOf(Citation("Uttal et al. (2013). The malleability of spatial skills. Psychological Bulletin.", "https://doi.org/10.1037/a0028446")),
        "Correct (%)", false, group = "reasoning",
    ),
    MindExercise(
        "loci", "Memory palace", "3 min",
        "Memorise a list using places you already know.",
        Evidence.MODERATE,
        "The technique improves memorising with the method of loci. It does not make your memory better ‘in general’.",
        listOf(
            Citation("Twomey and Kroneisen (2021). The loci method as a mnemonic device. Q J Exp Psychol.", "https://doi.org/10.1177/1747021821993457"),
            Citation("Dresler et al. (2017). Mnemonic training reshapes brain networks. Neuron.", "https://doi.org/10.1016/j.neuron.2017.02.003"),
        ),
        "Items right", false, group = "memory",
    ),
    MindExercise(
        "recall", "Remember", "1 min",
        "Keep hold of what you choose: numbers, names, facts.",
        Evidence.STRONG,
        "Testing your memory gives better retention than rereading. The effect is among the most solid, but only for the material you practise.",
        listOf(Citation("Adesope, Trevisan and Sundararajan (2017). Rethinking the use of tests. Review of Educational Research.", "https://doi.org/10.3102/0034654316689306")),
        "Right (%)", false, group = "memory",
    ),
    MindExercise(
        "breathe", "Focused breathing", "3–10 min",
        "Sustained attention, and noticing when your mind wanders.",
        Evidence.MODERATE,
        "The average effect is small. It beats doing nothing, but not active controls. Worth it as a focus habit.",
        listOf(
            Citation("Whitfield et al. (2022). Mindfulness-based programs and cognitive function. Neuropsychology Review.", "https://doi.org/10.1007/s11065-021-09519-y"),
            Citation("Basso et al. (2019). Brief daily meditation enhances attention, memory and mood. Behavioural Brain Research.", "https://doi.org/10.1016/j.bbr.2018.08.023"),
        ),
        "Minutes", false, group = "attention",
    ),
    MindExercise(
        "schulte", "Schulte table", "2 min",
        "Visual search and attention.",
        Evidence.LIMITED,
        "There is no verified RCT of this table. Expect gains on the task itself only. Good as a warm-up.",
        listOf(simons),
        "Time (s)", true, group = "attention",
    ),
    MindExercise(
        "hands", "Peace and thumbs-up", "2 min",
        "Two-hand coordination, to a beat.",
        Evidence.MODERATE,
        "Physical exercise that demands coordination has moderate support for executive function. This gesture has not been studied on its own: the evidence for the drill is limited.",
        listOf(
            Citation("Ludyga et al. (2023). Exercise and cognitive training on executive function. Eur J Sport Sci.", "https://doi.org/10.1080/17461391.2022.2099765"),
            Citation("Northey et al. (2018). Exercise interventions for cognitive function in adults older than 50. Br J Sports Med.", "https://doi.org/10.1136/bjsports-2016-096587"),
        ),
        "Tempo (bpm)", false, group = "coordination",
    ),
    MindExercise(
        "arithmetic", "Mental arithmetic", "1 min",
        "Number fluency.",
        Evidence.LIMITED,
        "One trial in older adults saw gains, with no active control and no solid data in young adults. The sure gain is getting faster at the sums you practise.",
        listOf(Citation("Uchida and Kawashima (2008). Reading and solving arithmetic problems. AGE.", "https://doi.org/10.1007/s11357-007-9044-x")),
        "Right / min", false,
        group = "reasoning",
        essential = false,
    ),
    MindExercise(
        "mot", "Tracking", "2 min",
        "Divided attention: following several moving objects.",
        Evidence.LIMITED,
        "Trains following several objects at once; there is no proof that it improves sport or driving.",
        listOf(
            Citation("Vater, Gray and Holcombe (2021). A critical systematic review of the Neurotracker perceptual-cognitive training tool. Psychon Bull Rev.", "https://doi.org/10.3758/s13423-021-01892-2"),
            Citation("Harris et al. (2020). Testing the effects of 3D multiple object tracking training on near, mid and far transfer. Frontiers in Psychology.", "https://doi.org/10.3389/fpsyg.2020.00196"),
        ),
        "Targets", false,
        group = "attention",
        essential = false,
    ),
    MindExercise(
        "change-detection", "Change detection", "2 min",
        "Short-term visual memory.",
        Evidence.LIMITED,
        "Improves spotting visual changes, and very similar tasks.",
        listOf(Citation("Norris, Hall and Gathercole (2019). Can short-term memory be trained? Memory & Cognition.", "https://doi.org/10.3758/s13421-019-00901-z")),
        "Capacity K", false,
        group = "attention",
        essential = false,
    ),
    MindExercise(
        "span", "Sums and letters", "3 min",
        "Working memory under interference.",
        Evidence.MODERATE,
        "Improves working-memory tasks of the same kind; it does not raise reasoning or IQ.",
        listOf(
            Citation("Harrison et al. (2013). Working memory training may increase working memory capacity but not fluid intelligence. Psychological Science.", "https://doi.org/10.1177/0956797613492984"),
            melby2016,
        ),
        "Letters right", false,
        group = "memory",
        essential = false,
    ),
    MindExercise(
        "reasoning", "Relational reasoning", "3 min",
        "Combining relations: matrices and who is bigger than whom.",
        Evidence.LIMITED,
        "You get better at solving this kind of problem; the general gain in reasoning is uncertain in adults.",
        listOf(
            Citation("Mackey et al. (2011). Differential effects of reasoning and speed training in children. Developmental Science.", "https://doi.org/10.1111/j.1467-7687.2010.01005.x"),
            Citation("Mackey, Whitaker and Bunge (2012). Experience-dependent plasticity in white matter microstructure. Frontiers in Neuroanatomy.", "https://doi.org/10.3389/fnana.2012.00032"),
            Citation("Baniqued et al. (2015). Working memory, reasoning, and task switching training. PLoS ONE.", "https://doi.org/10.1371/journal.pone.0142169"),
        ),
        "Rules", false,
        group = "reasoning",
        essential = false,
    ),
    MindExercise(
        "multi", "Dual task", "3 min",
        "Cognitive control when two things happen at once.",
        Evidence.MODERATE,
        "Improves doing two things at once in this kind of task; the effects on other abilities did not last.",
        listOf(
            Citation("Anguera et al. (2013). Video game training enhances cognitive control in older adults. Nature.", "https://doi.org/10.1038/nature12486"),
            Citation("Anguera et al. (2021). Long-term maintenance of multitasking abilities following video game training in older adults. Neurobiology of Aging.", "https://doi.org/10.1016/j.neurobiolaging.2021.02.023"),
        ),
        "Cost (%)", true,
        group = "reasoning",
        essential = false,
    ),
    MindExercise(
        "faces", "Face and name", "3 min",
        "Linking a face to a name with an image.",
        Evidence.MODERATE,
        "Helps you learn names when you use the technique; it does not improve memory for everything.",
        listOf(
            Citation("Chen et al. (2022). Long-term effects of mnemonic training in healthy older adults. Psychology and Aging.", "https://doi.org/10.1037/pag0000712"),
            Citation("Sandberg et al. (2021). Ancient mnemonic in new format. J Gerontol B Psychol Sci Soc Sci.", "https://doi.org/10.1093/geronb/gbaa216"),
        ),
        "Pairs right (%)", false,
        group = "memory",
        essential = false,
    ),
    MindExercise(
        "prospective", "Remember to do", "2 min",
        "Carrying out an intention later.",
        Evidence.MODERATE,
        "The ‘if–then’ technique helps you remember intentions; reminders are still the most effective help.",
        listOf(
            Citation("Tse et al. (2023). Prospective memory training in older adults. Neuropsychology Review.", "https://doi.org/10.1007/s11065-022-09536-5"),
            Citation("Jones, Benge and Scullin (2021). Preserving prospective memory in daily life. Neuropsychology.", "https://doi.org/10.1037/neu0000704"),
        ),
        "Intentions (%)", false,
        group = "memory",
        essential = false,
    ),
    MindExercise(
        "open-monitoring", "Open monitoring", "3–5 min",
        "Noticing what comes up without holding on to it. This is wellbeing, not cognitive training.",
        Evidence.LIMITED,
        "A form of meditation that may help idea generation; early evidence.",
        listOf(
            Citation("Colzato, Ozturk and Hommel (2012). Meditate to create. Frontiers in Psychology.", "https://doi.org/10.3389/fpsyg.2012.00116"),
            Citation("Lippelt, Hommel and Colzato (2014). Focused attention, open monitoring and loving kindness meditation. Frontiers in Psychology.", "https://doi.org/10.3389/fpsyg.2014.01083"),
        ),
        "Minutes", false,
        group = "wellbeing",
        essential = false,
    ),
    MindExercise(
        "gratitude", "Gratitude journal", "1–2 min",
        "Mood and anxiety. Not cognitive training.",
        Evidence.MODERATE,
        "May lift your mood and ease anxiety; it is not cognitive training.",
        listOf(Citation("Diniz et al. (2023). The effects of gratitude interventions. Einstein (São Paulo).", "https://doi.org/10.31744/einstein_journal/2023RW0371")),
        "Days", false,
        group = "wellbeing",
        essential = false,
    ),
    MindExercise(
        "expressive-writing", "Expressive writing", "3 min",
        "Offloading what worries you. Not cognitive training.",
        Evidence.MODERATE,
        "Writing about what worries you has a small positive effect on mental health.",
        listOf(Citation("Frattaroli (2006). Experimental disclosure and its moderators. Psychological Bulletin.", "https://doi.org/10.1037/0033-2909.132.6.823")),
        "Sessions", false,
        group = "wellbeing",
        essential = false,
    ),
)

fun mindExercise(id: String): MindExercise = MIND_EXERCISES.first { it.id == id }

fun evidenceLabel(evidence: Evidence) = when (evidence) {
    Evidence.STRONG -> "Strong evidence"
    Evidence.MODERATE -> "Moderate evidence"
    Evidence.LIMITED -> "Limited evidence"
}

fun weekB(date: LocalDate): Boolean = isoWeekOfYear(date) % 2 == 1

/** ISO-8601 week number (weeks start on Monday; week 1 holds the year's first Thursday). */
internal fun isoWeekOfYear(date: LocalDate): Int {
    val thursday = date.plus(DayOfWeek.THURSDAY.isoDayNumber - date.dayOfWeek.isoDayNumber, DateTimeUnit.DAY)
    return (thursday.dayOfYear - 1) / 7 + 1
}

/** About 10 minutes. Even ISO weeks are the original core; odd weeks use exercises 13–17. */
fun sessionPlan(date: LocalDate): List<String> {
    val memory = mutableListOf("recall")
    when (date.dayOfWeek) {
        DayOfWeek.MONDAY, DayOfWeek.THURSDAY -> memory += "loci"
        DayOfWeek.TUESDAY, DayOfWeek.SATURDAY -> memory += "faces"
        DayOfWeek.SUNDAY, DayOfWeek.WEDNESDAY -> memory += "prospective"
        else -> Unit
    }
    val extra = weekB(date)
    val core = when (date.dayOfWeek) {
        DayOfWeek.MONDAY -> listOf(if (extra) "span" else "nback")
        DayOfWeek.TUESDAY -> if (extra) listOf("multi") else listOf("task-switch", "stroop")
        DayOfWeek.WEDNESDAY -> if (extra) listOf("change-detection") else listOf("rotation", "schulte")
        DayOfWeek.THURSDAY -> listOf(if (extra) "reasoning" else "nback")
        DayOfWeek.FRIDAY -> if (extra) listOf("mot") else listOf("task-switch", "gono")
        DayOfWeek.SATURDAY -> listOf(if (extra) "reasoning" else "rotation")
        else -> listOf(if (extra) "span" else "corsi")
    }
    return listOf("breathe", "visual-field") + core + memory
}

/**
 * Whether [date]'s session is done: each of its exercises has a result logged that day. An empty deck and
 * a palace without places log nothing when they are passed over, so they are not waited for.
 */
fun sessionDone(file: MindFile, date: LocalDate): Boolean {
    val logged = file.attempts.filter { attemptDay(it.at) == date.toString() }.map { it.exercise }.toSet()
    return sessionPlan(date).all { id ->
        id in logged ||
            (id == "recall" && dueCards(file.cards, date).isEmpty()) ||
            (id == "loci" && file.places.size < 3)
    }
}

fun breathMinutes(date: LocalDate): Int {
    val weekend = date.dayOfWeek == DayOfWeek.SATURDAY || date.dayOfWeek == DayOfWeek.SUNDAY
    return if (weekend) 10 else 3
}

data class MindPlace(
    val page: String,
    val queue: List<String> = emptyList(),
    val step: Int = 0,
    val exerciseId: String? = null,
    val engaged: Boolean = false,
    val confirmLeave: Boolean = false,
)

sealed interface MindBack {
    data class Update(val place: MindPlace) : MindBack
    data object Close : MindBack
}

/** System back. A run (or a game) in progress asks before leaving and never records a score. */
fun mindBack(place: MindPlace): MindBack = when {
    place.confirmLeave -> MindBack.Update(place.copy(confirmLeave = false))
    place.page == "hub" -> MindBack.Close
    place.page == "info" -> MindBack.Update(place.copy(page = "hub", exerciseId = null))
    (place.page == "play" || place.page == "game") && place.engaged -> MindBack.Update(place.copy(confirmLeave = true))
    place.page == "play" || place.page == "game" -> MindBack.Update(leaveExercise(place))
    else -> MindBack.Close
}

/** X or back always lands on the Mind list. Exercises already finished in a session keep their score. */
fun leaveExercise(place: MindPlace): MindPlace =
    place.copy(page = "hub", exerciseId = null, queue = emptyList(), step = 0, engaged = false, confirmLeave = false)

fun stair(level: Int, streak: Int, correct: Boolean, min: Int, max: Int): Pair<Int, Int> {
    if (!correct) return level.minus(1).coerceAtLeast(min) to 0
    val next = streak + 1
    return if (next >= 2) level.plus(1).coerceAtMost(max) to 0 else level to next
}
