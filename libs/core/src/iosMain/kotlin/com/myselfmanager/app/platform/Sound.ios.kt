package com.myselfmanager.app.platform

import kotlinx.cinterop.get
import kotlinx.cinterop.set
import platform.AVFAudio.AVAudioEngine
import platform.AVFAudio.AVAudioFormat
import platform.AVFAudio.AVAudioPCMBuffer
import platform.AVFAudio.AVAudioPlayerNode
import platform.AVFAudio.AVAudioSession
import platform.AVFAudio.AVAudioSessionCategoryAmbient
import platform.AVFAudio.setActive

/** One engine and one player node for the whole app, started on the first sound. */
private object Tones {
    private var engine: AVAudioEngine? = null
    private var player: AVAudioPlayerNode? = null
    private var format: AVAudioFormat? = null
    private var rate = 0

    fun play(samples: FloatArray, sampleRate: Int) {
        val node = ready(sampleRate) ?: return
        val pcm = format ?: return
        val buffer = AVAudioPCMBuffer(pCMFormat = pcm, frameCapacity = samples.size.toUInt())
        val channel = buffer.floatChannelData?.get(0) ?: return
        for (i in samples.indices) channel[i] = samples[i]
        buffer.frameLength = samples.size.toUInt()
        node.scheduleBuffer(buffer, completionHandler = null)
        if (!node.playing) node.play()
    }

    private fun ready(sampleRate: Int): AVAudioPlayerNode? {
        val current = player
        if (current != null && rate == sampleRate && engine?.running == true) return current
        val session = AVAudioSession.sharedInstance()
        session.setCategory(AVAudioSessionCategoryAmbient, error = null)
        session.setActive(true, error = null)
        val newEngine = AVAudioEngine()
        val node = AVAudioPlayerNode()
        val pcm = AVAudioFormat(standardFormatWithSampleRate = sampleRate.toDouble(), channels = 1u)
        newEngine.attachNode(node)
        newEngine.connect(node, to = newEngine.mainMixerNode, format = pcm)
        if (!newEngine.startAndReturnError(null)) return null
        engine?.stop()
        engine = newEngine
        player = node
        format = pcm
        rate = sampleRate
        return node
    }
}

actual fun playPcm(context: PlatformContext, samples: FloatArray, sampleRate: Int) {
    if (samples.isEmpty()) return
    onMain { runCatching { Tones.play(samples, sampleRate) } }
}
