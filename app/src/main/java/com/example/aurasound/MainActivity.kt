package com.example.aurasound

import android.app.Activity
import android.content.Intent
import android.content.res.ColorStateList
import android.os.Build
import android.os.Bundle
import android.widget.*

class MainActivity : Activity() {
    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        val prefs = getSharedPreferences("sound", MODE_PRIVATE)
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(48, 48, 48, 48) }
        val curve = CurveView(this, prefs)
        fun label(text: String) = TextView(this).apply { this.text = text; textSize = 16f; setPadding(0, 32, 0, 8); box.addView(this) }

        box.addView(Switch(this).apply {
            text = "Turn on automatically with headphones"; textSize = 18f
            isChecked = prefs.getBoolean("on", false)
            setOnCheckedChangeListener { _, on ->
                prefs.edit().putBoolean("on", on).apply()
                val service = Intent(context, SoundService::class.java)
                if (on) startForegroundService(service) else stopService(service)
            }
        })
        fun slider(name: String, key: String, default: Int, low: Int = 0, high: Int = 100, unit: String = "%") {
            val title = label("$name: ${prefs.getInt(key, default)}$unit")
            box.addView(SeekBar(this).apply {
                val color = COLORS.getOrNull(SOUNDS.indexOf(key))
                if (color != null) {
                    title.setTextColor(color)
                    progressTintList = ColorStateList.valueOf(color)
                    thumbTintList = ColorStateList.valueOf(color)
                }
                min = low; max = high; progress = prefs.getInt(key, default)
                setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                    override fun onProgressChanged(s: SeekBar, p: Int, user: Boolean) {
                        curve.focus = key; prefs.edit().putInt(key, p).apply(); title.text = "$name: $p$unit"
                    }
                    override fun onStartTrackingTouch(s: SeekBar) {}
                    override fun onStopTrackingTouch(s: SeekBar) {}
                })
            })
        }
        box.addView(curve)
        slider("Bass", "bass", 0)
        slider("Treble", "treble", 0, -10, 10, " dB")
        slider("Surround", "surround", 0)
        slider("Volume", "preamp", 0, -15, 15, " dB")
        label("High volume or boost over long periods can damage your hearing.")
        setContentView(ScrollView(this).apply { fitsSystemWindows = true; setBackgroundColor(0xFF0B0C10.toInt()); addView(box) })

        if (Build.VERSION.SDK_INT >= 33) requestPermissions(arrayOf("android.permission.POST_NOTIFICATIONS"), 1)
        if (prefs.getBoolean("on", false)) startForegroundService(Intent(this, SoundService::class.java))
    }
}
