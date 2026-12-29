package com.example.aurasound

import android.content.SharedPreferences
import android.media.audiofx.*
import android.media.audiofx.DynamicsProcessing.*

val BANDS = listOf(31, 62, 125, 250, 500, 1000, 2000, 4000, 8000, 16000)

// preamp, equalizer, compressor and limiter, plus bass and surround, on one audio session
class Effects(session: Int) {
    private val dsp = runCatching {
        DynamicsProcessing(1000, session, Config.Builder(DynamicsProcessing.VARIANT_FAVOR_FREQUENCY_RESOLUTION,
            2, true, BANDS.size, true, 1, false, 0, true).build())
    }.getOrNull()
    private val bass = runCatching { BassBoost(1000, session) }.getOrNull()
    private val surround = runCatching { Virtualizer(1000, session) }.getOrNull()
    private val all = listOfNotNull(dsp, bass, surround)
    val working get() = all.isNotEmpty()

    fun apply(p: SharedPreferences, active: Boolean) {
        dsp?.let { d ->
            runCatching {
                val balance = p.getInt("balance", 0)
                for (ch in 0..1) {
                    // balance turns down the opposite side by up to 20 dB
                    val cut = if (ch == 0) maxOf(0, balance) else maxOf(0, -balance)
                    d.setInputGainbyChannel(ch, p.getInt("preamp", 0) - cut / 5f)
                    BANDS.forEachIndexed { i, hz ->
                        var gain = p.getInt("eq$i", 0).toFloat()
                        if (hz <= 125) gain += p.getInt("toneBass", 0)
                        if (hz >= 4000) gain += p.getInt("treble", 0)
                        d.setPreEqBandByChannelIndex(ch, i, EqBand(true, hz * 1.41f, gain))
                    }
                    d.setMbcBandByChannelIndex(ch, 0, MbcBand(p.getBoolean("compressor", false),
                        20000f, 10f, 150f, 3f, -24f, 6f, -90f, 1f, 0f, 4f))
                    d.setLimiterByChannelIndex(ch, Limiter(true, p.getBoolean("limiter", true), 0, 1f, 60f, 10f, -0.3f, 0f))
                }
            }
        }
        val boost = p.getInt("bass", 0)
        val wide = p.getInt("surround", 0)
        runCatching { bass?.setStrength((boost * 10).toShort()) }
        runCatching { surround?.setStrength((wide * 10).toShort()) }
        // leave the sound untouched by any effect that is set to zero
        val shaped = BANDS.indices.any { p.getInt("eq$it", 0) != 0 } || p.getBoolean("compressor", false) ||
            listOf("preamp", "toneBass", "treble", "balance").any { p.getInt(it, 0) != 0 }
        runCatching { dsp?.enabled = active && shaped }
        runCatching { bass?.enabled = active && boost > 0 }
        runCatching { surround?.enabled = active && wide > 0 }
    }

    fun release() = all.forEach { runCatching { it.release() } }
}
