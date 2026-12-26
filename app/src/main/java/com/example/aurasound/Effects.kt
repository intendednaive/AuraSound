package com.example.aurasound

import android.content.SharedPreferences
import android.media.audiofx.*

// One set of effects attached to an audio session (0 = the whole phone, where supported)
class Effects(session: Int) {
    private val equalizer = runCatching { Equalizer(1000, session) }.getOrNull()
    private val bass = runCatching { BassBoost(1000, session) }.getOrNull()
    private val surround = runCatching { Virtualizer(1000, session) }.getOrNull()
    private val loudness = runCatching { LoudnessEnhancer(session) }.getOrNull()
    private val all = listOfNotNull(equalizer, bass, surround, loudness)
    val working get() = all.isNotEmpty()

    fun apply(p: SharedPreferences, active: Boolean) {
        val preset = p.getInt("preset", 0)
        equalizer?.let { eq ->
            runCatching {
                val range = eq.bandLevelRange
                for (band in 0 until eq.numberOfBands) {
                    val hz = eq.getCenterFreq(band.toShort()) / 1000
                    // gains in millibels for low, middle and high bands
                    val gains = when (preset) {
                        1 -> Triple(400, 0, 300)    // Movie
                        2 -> Triple(300, -100, 350) // Music
                        3 -> Triple(-200, 450, 100) // Voice
                        else -> Triple(200, 0, 200) // Balanced
                    }
                    val gain = if (hz < 250) gains.first else if (hz < 4000) gains.second else gains.third
                    eq.setBandLevel(band.toShort(), gain.coerceIn(range[0].toInt(), range[1].toInt()).toShort())
                }
            }
        }
        runCatching { bass?.setStrength((p.getInt("bass", 30) * 10).toShort()) }
        runCatching { surround?.setStrength((p.getInt("surround", 50) * 10).toShort()) }
        runCatching { loudness?.setTargetGain(p.getInt("loudness", 10) * 10) }
        all.forEach { runCatching { it.enabled = active } }
    }

    fun release() = all.forEach { runCatching { it.release() } }
}
