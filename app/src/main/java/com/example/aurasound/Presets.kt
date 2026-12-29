package com.example.aurasound

import android.content.SharedPreferences

object Presets {
    private val keys = (0..9).map { "eq$it" } + listOf("preamp", "toneBass", "treble")

    val builtIn = linkedMapOf(
        "Flat" to listOf(0, 0, 0, 0, 0, 0, 0, 0, 0, 0),
        "Rock" to listOf(5, 4, 2, 0, -1, -1, 1, 3, 4, 4),
        "Pop" to listOf(-1, 1, 3, 4, 3, 1, 0, 1, 2, 2),
        "Jazz" to listOf(3, 2, 1, 2, -1, -1, 0, 1, 2, 3),
        "Classical" to listOf(3, 2, 1, 0, 0, 0, -1, 1, 2, 3),
        "Bass boost" to listOf(7, 6, 4, 2, 0, 0, 0, 0, 0, 0),
        "Vocal" to listOf(-3, -2, -1, 1, 3, 4, 3, 2, 0, -1))

    fun bands(p: SharedPreferences, gains: List<Int>) {
        val e = p.edit()
        gains.forEachIndexed { i, g -> e.putInt("eq$i", g) }
        e.apply()
    }

    fun text(p: SharedPreferences) = keys.joinToString(",") { p.getInt(it, 0).toString() }

    fun load(p: SharedPreferences, text: String) {
        val e = p.edit()
        text.split(",").zip(keys).forEach { (value, key) -> e.putInt(key, value.toIntOrNull() ?: 0) }
        e.apply()
    }
}
