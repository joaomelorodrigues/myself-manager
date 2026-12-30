package com.myselfmanager.app.platform

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import java.util.concurrent.Executors

/** One thread plays clips in turn; game sounds are short, so they queue rather than overlap. */
private val soundThread = Executors.newSingleThreadExecutor { runnable ->
    Thread(runnable, "myself-manager-sound").apply { isDaemon = true }
}

actual fun playPcm(context: PlatformContext, samples: FloatArray, sampleRate: Int) {
    if (samples.isEmpty()) return
    runCatching {
        soundThread.execute {
            runCatching {
                val track = AudioTrack.Builder()
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_GAME)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                            .build(),
                    )
                    .setAudioFormat(
                        AudioFormat.Builder()
                            .setEncoding(AudioFormat.ENCODING_PCM_FLOAT)
                            .setSampleRate(sampleRate)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                            .build(),
                    )
                    .setTransferMode(AudioTrack.MODE_STATIC)
                    .setBufferSizeInBytes(samples.size * 4)
                    .build()
                try {
                    track.write(samples, 0, samples.size, AudioTrack.WRITE_BLOCKING)
                    track.play()
                    Thread.sleep(samples.size * 1000L / sampleRate + 30)
                } finally {
                    runCatching { track.stop() }
                    track.release()
                }
            }
        }
    }
}
