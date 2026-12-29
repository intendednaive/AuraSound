package com.example.aurasound

import android.content.SharedPreferences
import android.media.audiofx.*

val BANDS = listOf(31, 62, 125, 250, 500, 1000, 2000, 4000, 8000, 16000)

// Only Android's standard equalizer, volume and virtualizer effects: the least processing possible
class Effects(session: Int) {
    private val equalizer = runCatching { Equalizer(1000, session) }.getOrNull()
    private val surround = runCatching { Virtualizer(1000, session) }.getOrNull()
    private val loudness = runCatching { LoudnessEnhancer(session) }.getOrNull()
    private val all = listOfNotNull(equalizer, surround, loudness)
    val working get() = all.isNotEmpty()

    fun apply(p: SharedPreferences, active: Boolean) {
        val bass = p.getInt("bass", 0) / 100f
        val volume = p.getInt("preamp", 0)
        equalizer?.let { eq ->
            runCatching {
                val gains = (0 until eq.numberOfBands).map { band ->
                    val hz = eq.getCenterFreq(band.toShort()) / 1000
                    val nearest = BANDS.indices.minByOrNull { Math.abs(Math.log(BANDS[it].toDouble() / hz)) }!!
                    var db = p.getInt("eq$nearest", 0).toFloat()
                    if (hz < 150) db += bass * 9 + p.getInt("toneBass", 0)
                    else if (hz < 600) db -= bass * 2   // keeps a bass boost from sounding muddy
                    if (hz >= 3000) db += p.getInt("treble", 0)
                    db
                }
                // lower everything by the biggest boost so nothing distorts
                val headroom = maxOf(0f, gains.maxOrNull() ?: 0f)
                val cut = minOf(0, volume)
                val range = eq.bandLevelRange
                gains.forEachIndexed { band, db ->
                    val level = ((db - headroom + cut) * 100).toInt().coerceIn(range[0].toInt(), range[1].toInt())
                    eq.setBandLevel(band.toShort(), level.toShort())
                }
                eq.enabled = active && (cut < 0 || gains.any { it != 0f })
            }
        }
        runCatching {
            loudness?.setTargetGain(maxOf(0, volume) * 100)
            loudness?.enabled = active && volume > 0
        }
        runCatching {
            val wide = p.getInt("surround", 0)
            surround?.forceVirtualizationMode(Virtualizer.VIRTUALIZATION_MODE_BINAURAL)
            surround?.setStrength((wide * 10).toShort())
            surround?.enabled = active && wide > 0
        }
    }

    fun release() = all.forEach { runCatching { it.release() } }
}
