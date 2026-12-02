package com.myself.app.workout

import com.myself.app.platform.isAfter
import com.myself.app.platform.isIos
import com.myself.app.platform.isBefore
import com.myself.app.platform.minusDays
import com.myself.app.platform.plusDays
import kotlinx.datetime.LocalDate
import kotlinx.datetime.daysUntil
import kotlinx.datetime.isoDayNumber

enum class DayMark { DONE, MISSED, TODAY, AHEAD }

data class CalendarCell(
    val week: Int,
    val dayId: String,
    val date: LocalDate,
    val mark: DayMark,
)

data class SessionRecap(
    val volumeKg: Double,
    val setsDone: Int,
    val setsPlanned: Int,
    val prs: List<String>,
)

fun sessionVolume(session: WorkoutSession): Double =
    session.exercises.sumOf { exercise ->
        exercise.sets.filter { it.done }.sumOf { set -> (set.kg ?: 0.0) * (set.reps ?: 0) }
    }

fun personalRecords(session: WorkoutSession, earlier: List<WorkoutSession>): List<String> =
    session.exercises.mapNotNull { exercise ->
        val best = exercise.sets.filter { it.done }.mapNotNull { it.kg }.maxOrNull() ?: return@mapNotNull null
        val previousBest = earlier
            .flatMap { it.exercises }
            .filter { it.id == exercise.id }
            .flatMap { it.sets }
            .mapNotNull { it.kg }
            .maxOrNull()
        if (previousBest == null || best > previousBest) {
            "${exercise.name} · ${formatKg(best)} kg"
        } else {
            null
        }
    }

fun recap(session: WorkoutSession, earlier: List<WorkoutSession>): SessionRecap = SessionRecap(
    volumeKg = sessionVolume(session),
    setsDone = session.exercises.sumOf { exercise -> exercise.sets.count { it.done } },
    setsPlanned = session.exercises.sumOf { it.sets.size },
    prs = personalRecords(session, earlier),
)

/**
 * Finished sessions that count for [program] from [start]: its own and those of the plans it
 * replaced (the first gym plans for the gym plan, the first at-home plans for the home plan).
 * Their week numbers carry on, since a replaced plan keeps its start date.
 */
fun sessionsOfPlan(history: List<WorkoutSession>, program: TrainingProgram, start: LocalDate): List<WorkoutSession> =
    history.filter { session ->
        val date = runCatching { LocalDate.parse(session.date) }.getOrNull()
        session.finishedAt != null && date != null && !date.isBefore(start) &&
            (session.planId == program.id || currentPlanId(session.planId) == program.id)
    }

/** Weeks 1–12, or more for a plan of yours that runs longer and is past week 12. */
private fun chartWeeks(history: List<WorkoutSession>): IntRange =
    1..maxOf(PLAN_WEEKS, history.filter { it.finishedAt != null }.maxOfOrNull { it.week } ?: 0)

fun weeklyVolume(history: List<WorkoutSession>): List<Pair<Int, Double>> =
    chartWeeks(history).map { week ->
        week to history.filter { it.week == week && it.finishedAt != null }.sumOf { sessionVolume(it) }
    }

/** Sets done per plan week, for plans without loads (at home), where kg × reps says nothing. */
fun weeklySets(history: List<WorkoutSession>): List<Pair<Int, Double>> =
    chartWeeks(history).map { week ->
        week to history.filter { it.week == week && it.finishedAt != null }
            .sumOf { session -> session.exercises.sumOf { exercise -> exercise.sets.count { it.done } } }
            .toDouble()
    }

/** Most reps in one set per exercise, newest exercises first. Timed sets do not count. */
fun bestReps(history: List<WorkoutSession>, limit: Int = 4): List<Pair<String, Int>> =
    history.sortedByDescending { it.date }
        .flatMap { session -> session.exercises }
        .groupBy { it.name }
        .mapNotNull { (name, logged) ->
            val best = logged.flatMap { it.sets }.filter { it.done && it.seconds == null }.mapNotNull { it.reps }.maxOrNull()
            best?.takeIf { it > 0 }?.let { name to it }
        }
        .take(limit)

data class WeekDot(val label: String, val state: String, val today: Boolean = false)

/**
 * This week, Monday to Sunday: the days with a finished workout are done (whatever plan it was
 * saved with), and with a plan today is marked. Nothing is planned: you pick when to train.
 */
fun weekStrip(today: LocalDate, finished: List<WorkoutSession>, hasPlan: Boolean): List<WeekDot> {
    val labels = listOf("2ª", "3ª", "4ª", "5ª", "6ª", "Sá", "D")
    val monday = today.mondayOfWeek()
    val done = trainedDates(finished)
    return labels.mapIndexed { index, label ->
        val date = monday.plusDays(index.toLong())
        val state = when {
            date.toString() in done -> "feito"
            hasPlan && date == today -> "hoje"
            else -> "sem treino"
        }
        WeekDot(label, state, today = date == today)
    }
}

fun currentStreak(finished: List<WorkoutSession>, today: LocalDate): Int {
    val dates = finished
        .filter { it.finishedAt != null }
        .mapNotNull { runCatching { LocalDate.parse(it.date) }.getOrNull() }
        .distinct()
        .sortedDescending()
    if (dates.isEmpty() || dates.first().isBefore(today.minusDays(6))) return 0
    var count = 1
    for (index in 1 until dates.size) {
        val gap = dates[index].daysUntil(dates[index - 1])
        if (gap in 1..7) count++ else break
    }
    return count
}

/** Dates (ISO text) with a finished workout. */
private fun trainedDates(sessions: List<WorkoutSession>): Set<String> =
    sessions.filter { it.finishedAt != null }.map { it.date }.toSet()

/** Nothing is planned or missed: the calendar marks the days trained, and nothing else. */
fun trainedCalendar(finished: List<WorkoutSession>): List<CalendarCell> =
    finished.filter { it.finishedAt != null }.mapNotNull { session ->
        val date = runCatching { LocalDate.parse(session.date) }.getOrNull() ?: return@mapNotNull null
        CalendarCell(session.week, session.day, date, DayMark.DONE)
    }.distinctBy { it.date }

/** Health store named in [simpleMessage]: Health Connect on Android, Apple Health on iOS. */
private val HEALTH_STORE: String get() = if (isIos) "Apple Health" else "Health Connect"

/** Short Portuguese line for banners. Technical NAS text stays out of the main screens. */
fun simpleMessage(raw: String?): String {
    if (raw.isNullOrBlank()) return "Sem novidades."
    val head = raw
        .substringBefore(" DSM response:")
        .substringBefore(" Earlier attempt")
        .replace(Regex("\\(error \\d+\\)"), "")
        .replace(Regex("(?i)error \\d+"), "")
        .trim()
    return when {
        head.contains("OpenVPN", true) || head.contains("unreachable", true) || head.contains("não está acessível", true) ->
            "O NAS não está acessível. Os dados ficam no telemóvel."
        head.contains("revoked", true) || head.contains("device token", true) || head.contains("já não reconhece", true) ->
            "O NAS já não reconhece este telemóvel. É preciso um código novo."
        head.contains("one-time", true) || head.contains("autenticador", true) ->
            "O NAS pediu o código do autenticador."
        head.contains("password", true) || head.contains("palavra-passe", true) || head.contains("username", true) ->
            "O NAS não aceitou o nome ou a palavra-passe."
        head.contains("permission", true) || head.contains("permissão", true) ->
            "Falta permissão no $HEALTH_STORE."
        head.contains("not installed", true) || head.contains("not available", true) || head.contains("não está instalado", true) ->
            "O $HEALTH_STORE não está disponível."
        head.contains("needs an update", true) ->
            "O $HEALTH_STORE precisa de uma atualização."
        head.contains("incomplete", true) || head.contains("Falta configurar", true) || head.contains("Save NAS", true) ->
            "Falta configurar o NAS."
        head.contains("empty days", true) ->
            head.replace("Skipped ", "").replace(" empty days.", " dias sem dados foram ignorados.")
        head.contains("history cleared", true) || head.contains("limpo", true) ->
            "Histórico de sincronização limpo."
        head.contains("Connected", true) || head.contains("Ligação ao NAS", true) ->
            "Ligação ao NAS confirmada."
        head.contains("Uploaded", true) || head.contains("concluída", true) || head.contains("Treinos enviados", true) ->
            "Sincronização concluída."
        head.contains("Ligado.") || head.contains("Definições do NAS") || head.startsWith("A falar") || head.startsWith("A entrar") ->
            head.take(180)
        head.contains("queued", true) || head.contains("fila", true) ->
            "Fica na fila e tenta outra vez quando houver rede."
        head.contains("Nothing to upload", true) || head.contains("Nothing was uploaded", true) ->
            "Nada novo para enviar."
        head.contains("Sync finished", true) ->
            "Sincronização concluída."
        head.contains("folder", true) ->
            "A pasta do NAS não é válida. Confirma em Definições."
        head.contains("NAS URL", true) ->
            if (head.contains("http")) "O endereço do NAS tem de começar por http:// ou https://." else "O endereço do NAS não é válido."
        else -> if (head.any { it.isLetter() && it.code > 127 } || head.contains("O ") || head.contains("A ")) {
            head.take(180)
        } else {
            "Não foi possível terminar. Os dados ficam no telemóvel."
        }
    }
}
