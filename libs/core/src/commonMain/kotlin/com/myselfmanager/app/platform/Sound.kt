package com.myselfmanager.app.platform

/**
 * Plays a short mono clip of float samples (−1..1) once, without blocking the caller.
 * Android: a static `AudioTrack` on a background thread. iOS: `AVAudioEngine` with an ambient
 * audio session, so the silent switch and other apps' audio are respected. Errors are swallowed:
 * a missing sound must never break a screen.
 */
expect fun playPcm(context: PlatformContext, samples: FloatArray, sampleRate: Int)
