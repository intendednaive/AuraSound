package com.example.aurasound

import android.content.SharedPreferences
import android.media.audiofx.AudioEffect
import android.media.audiofx.DynamicsProcessing
import android.media.audiofx.Virtualizer
import kotlin.math.pow

// One phone-wide effect chain: many narrow bands give a smooth curve, a limiter prevents clipping
class Effects(onLostControl: () -> Unit) {
    private var cutoffs = FloatArray(0)
    private var dsp: DynamicsProcessing? = null
    private val surround = runCatching { Virtualizer(Int.MAX_VALUE, 0) }.getOrNull()

    init {
        // some phones accept fewer bands
        for (count in listOf(128, 127, 32)) {
            dsp = runCatching {
                val config = DynamicsProcessing.Config.Builder(DynamicsProcessing.VARIANT_FAVOR_FREQUENCY_RESOLUTION,
                    2, true, count, false, 0, false, 0, true).setPreferredFrameDuration(60f).build()
                DynamicsProcessing(Int.MAX_VALUE, 0, config)
            }.getOrNull()
            if (dsp != null) {
                cutoffs = FloatArray(count) { 20f * 1000f.pow((it + 1f) / count) }
                break
            }
        }
        dsp?.setControlStatusListener(AudioEffect.OnControlStatusChangeListener { _, granted -> if (!granted) onLostControl() })
    }

    val working get() = dsp != null

    fun apply(p: SharedPreferences, active: Boolean) {
        val bass = p.getInt("bass", 0) / 10f        // 0 to +10 dB
        val treble = p.getInt("treble", 0).toFloat()
        val volume = p.getInt("preamp", 0).toFloat()
        val wide = p.getInt("surround", 0)
        dsp?.let { d ->
            runCatching {
                val eq = DynamicsProcessing.Eq(true, true, cutoffs.size)
                cutoffs.forEachIndexed { i, hz ->
                    // smooth shelves: bass fades out above 120 Hz, treble fades in around 5 kHz
                    val gain = bass / (1 + (hz / 120f).pow(2)) + treble / (1 + (5000f / hz).pow(2))
                    eq.setBand(i, DynamicsProcessing.EqBand(true, hz, gain))
                }
                val room = maxOf(0f, bass, treble) / 2
                for (ch in 0..1) {
                    d.setPreEqByChannelIndex(ch, eq)
                    d.setInputGainbyChannel(ch, volume - room)
                    d.setLimiterByChannelIndex(ch, DynamicsProcessing.Limiter(true, true, 0, 1f, 60f, 10f, -2f, 0f))
                }
                d.enabled = active && (bass != 0f || treble != 0f || volume != 0f)
            }
        }
        runCatching {
            surround?.setStrength((wide * 10).toShort())
            surround?.enabled = active && wide > 0
        }
    }

    fun release() {
        runCatching { dsp?.release() }
        runCatching { surround?.release() }
    }
}
