package com.myselfmanager.app.migration

import com.myselfmanager.app.mind.MindFile
import com.myselfmanager.app.platform.PlatformContext
import com.myselfmanager.app.platform.preferences

/*
 * Mind's names as an older version saved them, in Portuguese until December 2026: the exercises'
 * ids in mind files and backups, and the games' sound switch. The names the whole app shares are
 * in core's LegacyNames.kt.
 */

private val MIND_IDS = mapOf(
    "campo" to "visual-field",
    "troca" to "task-switch",
    "rotacao" to "rotation",
    "recordar" to "recall",
    "respirar" to "breathe",
    "maos" to "hands",
    "contas" to "arithmetic",
    "mudanca" to "change-detection",
    "raciocinio" to "reasoning",
    "rostos" to "faces",
    "prospetiva" to "prospective",
    "abrir" to "open-monitoring",
    "gratidao" to "gratitude",
    "escrita" to "expressive-writing",
    "jogo-tom" to "game-tone",
    "jogo-intruso" to "game-odd-one-out",
    "jogo-chuva" to "game-rain",
    "jogo-eco" to "game-echo",
    "jogo-ponteiro" to "game-clock-hand",
)

fun englishMindId(id: String): String = MIND_IDS[id] ?: id

fun MindFile.inEnglish(): MindFile = copy(
    attempts = attempts.map { it.copy(exercise = englishMindId(it.exercise)) },
    games = games.mapKeys { englishMindId(it.key) },
    notes = notes.map { it.copy(kind = englishMindId(it.kind)) },
)

/** The games' sound switch moved from "mente_jogos"/"som" to [file]/[key]. */
fun migrateGamesPrefs(context: PlatformContext, file: String, key: String) {
    val old = context.preferences("mente_jogos")
    if (!old.contains("som")) return
    val new = context.preferences(file)
    if (!new.contains(key)) new.edit().putBoolean(key, old.getBoolean("som", true)).commit()
    old.edit().remove("som").commit()
}
