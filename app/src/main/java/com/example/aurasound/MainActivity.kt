package com.example.aurasound

import android.app.Activity
import android.content.ComponentName
import android.content.Intent
import android.content.res.ColorStateList
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.os.IBinder
import rikka.shizuku.Shizuku
import android.os.Build
import android.os.Bundle
import android.widget.*

class MainActivity : Activity() {
    private lateinit var status: TextView

    private val connection = object : ServiceConnection {
        override fun onServiceConnected(n: ComponentName, b: IBinder) {
            runCatching { IGrant.Stub.asInterface(b).grant() }
            showStatus()
        }
        override fun onServiceDisconnected(n: ComponentName) {}
    }

    private fun showStatus() {
        status.text = if (checkSelfPermission("android.permission.DUMP") == PackageManager.PERMISSION_GRANTED)
            "All-app detection: ON" else "All-app detection: OFF"
    }

    private fun enableAll() {
        if (!Shizuku.pingBinder()) return Toast.makeText(this, "Start the Shizuku app first", Toast.LENGTH_LONG).show()
        if (Shizuku.checkSelfPermission() != PackageManager.PERMISSION_GRANTED) {
            Toast.makeText(this, "Allow the request, then tap again", Toast.LENGTH_LONG).show()
            return Shizuku.requestPermission(1)
        }
        Shizuku.bindUserService(Shizuku.UserServiceArgs(ComponentName(packageName, GrantService::class.java.name))
            .daemon(false).processNameSuffix("grant").version(1), connection)
    }

    override fun onResume() { super.onResume(); showStatus() }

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
        box.addView(Switch(this).apply {
            text = "Also use on the phone speaker"; textSize = 16f
            isChecked = prefs.getBoolean("speaker", false)
            setOnCheckedChangeListener { _, on -> prefs.edit().putBoolean("speaker", on).apply() }
        })
        box.addView(Switch(this).apply {
            text = "Attach to each player (only if sliders do nothing)"; textSize = 16f
            isChecked = prefs.getBoolean("perApp", false)
            setOnCheckedChangeListener { _, on -> prefs.edit().putBoolean("perApp", on).apply() }
        })
        val supported = runCatching {
            val v = android.media.audiofx.Virtualizer(0, 0)
            v.strengthSupported.also { v.release() }
        }.getOrDefault(false)
        label(if (supported) "Surround: your phone reports support" else "Surround: not supported on this phone")
        status = label("")
        box.addView(Button(this).apply { text = "Enable for all apps (needs Shizuku)"; setOnClickListener { enableAll() } })
        box.addView(curve)
        box.addView(Button(this).apply {
            text = "Reset to clean sound"
            setOnClickListener {
                val e = prefs.edit()
                (BANDS.indices.map { "eq$it" } + listOf("preamp", "toneBass", "treble", "balance", "bass", "surround"))
                    .forEach { e.putInt(it, 0) }
                e.putBoolean("compressor", false).apply()
                recreate()
            }
        })
        label("Sound mode")
        val names = listOf("Auto", "Movie", "Music", "Voice", "Gaming")
        val group = RadioGroup(this)
        names.forEachIndexed { i, name ->
            group.addView(RadioButton(this).apply { id = i + 1; text = name })
        }
        group.check(prefs.getInt("preset", 0) + 1)
        group.setOnCheckedChangeListener { _, id ->
            val mode = id - 1
            // each mode sets the equalizer and surround strength together
            Presets.bands(prefs, listOf(listOf(2, 2, 1, 0, 0, 0, 0, 1, 2, 2), listOf(5, 4, 2, 0, 0, 1, 2, 2, 3, 2),
                listOf(3, 3, 2, 0, -1, 0, 1, 2, 3, 3), listOf(-4, -3, -1, 1, 3, 4, 4, 2, 0, -1),
                listOf(3, 3, 1, -1, -1, 1, 3, 4, 3, 2))[mode])
            prefs.edit().putInt("preset", mode).putInt("surround", listOf(0, 50, 0, 0, 40)[mode]).apply()
            recreate()
        }
        box.addView(group)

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
        box.addView(Button(this).apply {
            text = "Equalizer"; setOnClickListener { startActivity(Intent(context, EqActivity::class.java)) }
        })
        slider("Bass boost", "bass", 0)
        slider("Treble", "treble", 0, -10, 10, " dB")
        slider("Surround", "surround", 0)
        slider("Volume", "preamp", 0, -15, 15, " dB")
        label("High volume or boost over long periods can damage your hearing.")
        setContentView(ScrollView(this).apply { fitsSystemWindows = true; setBackgroundColor(0xFF0B0C10.toInt()); addView(box) })

        if (Build.VERSION.SDK_INT >= 33) requestPermissions(arrayOf("android.permission.POST_NOTIFICATIONS"), 1)
        if (prefs.getBoolean("on", false)) startForegroundService(Intent(this, SoundService::class.java))
    }
}
