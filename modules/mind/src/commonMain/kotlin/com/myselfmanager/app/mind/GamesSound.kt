package com.myselfmanager.app.mind

import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.min
import kotlin.math.sin

/*
 * Game sounds are synthesised, not shipped as files: a few short notes with a soft attack and
 * a quick decay, quiet enough to sit under other audio.
 */

data class Note(val hz: Float, val ms: Int, val gain: Float = 1f)

enum class Blip { TICK, RIGHT, WRONG, LEVEL_UP, START, RECORD }

fun blipNotes(blip: Blip): List<Note> = when (blip) {
    Blip.TICK -> listOf(Note(1568f, 28, 0.55f))
    Blip.RIGHT -> listOf(Note(880f, 60), Note(1318.5f, 120))
    Blip.WRONG -> listOf(Note(311.1f, 90, 0.9f), Note(233.1f, 170, 0.9f))
    Blip.LEVEL_UP -> listOf(Note(659.3f, 60), Note(784f, 60), Note(987.8f, 60), Note(1318.5f, 150))
    Blip.START -> listOf(Note(523.3f, 70), Note(784f, 120))
    Blip.RECORD -> listOf(Note(784f, 80), Note(987.8f, 80), Note(1174.7f, 80), Note(1568f, 240))
}

/** Major pentatonic from C5: any order of keys in Echo sounds like a tune. */
private val PAD_HZ = listOf(523.25f, 587.33f, 659.25f, 783.99f, 880f, 1046.5f, 1174.66f, 1318.51f, 1567.98f)

fun padNotes(pad: Int): List<Note> = listOf(Note(PAD_HZ[pad.mod(PAD_HZ.size)], 180))

const val SOUND_RATE = 22050

/**
 * Mono float samples for [notes] played one after another. Each note is a sine with a soft
 * second partial, a 4 ms attack, an exponential decay and a 12 ms release, so nothing clicks.
 */
fun synthesize(notes: List<Note>, sampleRate: Int = SOUND_RATE, volume: Float = 0.16f): FloatArray {
    val sizes = notes.map { it.ms * sampleRate / 1000 }
    val out = FloatArray(sizes.sum())
    val attack = (0.004 * sampleRate).toInt().coerceAtLeast(1)
    val release = (0.012 * sampleRate).toInt().coerceAtLeast(1)
    var offset = 0
    notes.forEachIndexed { index, note ->
        val count = sizes[index]
        for (i in 0 until count) {
            val t = i.toDouble() / sampleRate
            val envelope = min(1.0, i / attack.toDouble()) * exp(-t * 9.0) * min(1.0, (count - 1 - i) / release.toDouble())
            val phase = 2 * PI * note.hz * t
            val wave = (sin(phase) + 0.22 * sin(2 * phase)) / 1.22
            out[offset + i] = (wave * envelope * volume * note.gain).toFloat()
        }
        offset += count
    }
    return out
}
