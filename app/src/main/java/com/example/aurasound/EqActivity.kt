package com.example.aurasound

import android.app.Activity
import android.media.AudioManager
import android.os.Bundle
import android.widget.*

class EqActivity : Activity() {
    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        build()
    }

    private fun build() {
        val prefs = getSharedPreferences("sound", MODE_PRIVATE)
        val saved = getSharedPreferences("presets", MODE_PRIVATE)
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(48, 24, 48, 48) }
        fun label(text: String) = TextView(this).apply { this.text = text; textSize = 16f; setPadding(0, 24, 0, 4); box.addView(this) }
        fun button(text: String, action: () -> Unit) =
            box.addView(Button(this).apply { this.text = text; setOnClickListener { action() } })
        fun slider(name: String, key: String, low: Int, high: Int, unit: String) {
            val title = label("$name: ${prefs.getInt(key, 0)} $unit")
            box.addView(SeekBar(this).apply {
                min = low; max = high; progress = prefs.getInt(key, 0)
                setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                    override fun onProgressChanged(s: SeekBar, p: Int, user: Boolean) {
                        prefs.edit().putInt(key, p).apply(); title.text = "$name: $p $unit"
                    }
                    override fun onStartTrackingTouch(s: SeekBar) {}
                    override fun onStopTrackingTouch(s: SeekBar) {}
                })
            })
        }
        fun toggle(name: String, key: String, default: Boolean) = box.addView(Switch(this).apply {
            text = name; isChecked = prefs.getBoolean(key, default)
            setOnCheckedChangeListener { _, on -> prefs.edit().putBoolean(key, on).apply() }
        })

        slider("Preamp", "preamp", -15, 15, "dB")
        BANDS.forEachIndexed { i, hz -> slider(if (hz < 1000) "$hz Hz" else "${hz / 1000} kHz", "eq$i", -15, 15, "dB") }
        slider("Bass tone", "toneBass", -10, 10, "dB")
        slider("Treble tone", "treble", -10, 10, "dB")
        slider("Balance (left to right)", "balance", -100, 100, "")
        toggle("Limiter (prevents clipping)", "limiter", true)
        toggle("Compressor (evens out volume)", "compressor", false)

        label("Built-in presets")
        Presets.builtIn.forEach { (name, gains) -> button(name) { Presets.bands(prefs, gains); build() } }

        label("My presets (hold to delete)")
        val name = EditText(this).apply { hint = "Preset name"; setSingleLine() }
        box.addView(name)
        button("Save current settings") {
            val n = name.text.toString().trim()
            if (n.isNotEmpty()) { saved.edit().putString("user:$n", Presets.text(prefs)).apply(); build() }
        }
        button("Always use these with the connected headphones") {
            val device = getSystemService(AudioManager::class.java).getDevices(AudioManager.GET_DEVICES_OUTPUTS)
                .find { it.type in HEADPHONE_TYPES }
            if (device == null) Toast.makeText(this, "Connect headphones first", Toast.LENGTH_SHORT).show()
            else {
                saved.edit().putString("device:${device.productName}", Presets.text(prefs)).apply()
                Toast.makeText(this, "Saved for ${device.productName}", Toast.LENGTH_SHORT).show()
            }
        }
        saved.all.keys.filter { it.startsWith("user:") }.sorted().forEach { key ->
            box.addView(Button(this).apply {
                text = key.removePrefix("user:")
                setOnClickListener { Presets.load(prefs, saved.getString(key, "")!!); build() }
                setOnLongClickListener { saved.edit().remove(key).apply(); build(); true }
            })
        }
        setContentView(ScrollView(this).apply { fitsSystemWindows = true; addView(box) })
    }
}
