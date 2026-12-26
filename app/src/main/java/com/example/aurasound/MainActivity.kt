package com.example.aurasound

import android.app.Activity
import android.content.ComponentName
import android.content.Intent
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
        status = label("")
        box.addView(Button(this).apply { text = "Enable for all apps (needs Shizuku)"; setOnClickListener { enableAll() } })
        label("Sound mode")
        val names = listOf("Balanced", "Movie", "Music", "Voice")
        val group = RadioGroup(this)
        names.forEachIndexed { i, name ->
            group.addView(RadioButton(this).apply { id = i + 1; text = name })
        }
        group.check(prefs.getInt("preset", 0) + 1)
        group.setOnCheckedChangeListener { _, id -> prefs.edit().putInt("preset", id - 1).apply() }
        box.addView(group)

        fun slider(name: String, key: String, default: Int) {
            val title = label("$name: ${prefs.getInt(key, default)}%")
            box.addView(SeekBar(this).apply {
                max = 100; progress = prefs.getInt(key, default)
                setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                    override fun onProgressChanged(s: SeekBar, p: Int, user: Boolean) {
                        prefs.edit().putInt(key, p).apply(); title.text = "$name: $p%"
                    }
                    override fun onStartTrackingTouch(s: SeekBar) {}
                    override fun onStopTrackingTouch(s: SeekBar) {}
                })
            })
        }
        slider("Bass", "bass", 30)
        slider("Surround", "surround", 50)
        slider("Volume boost", "loudness", 10)
        label("High volume or boost over long periods can damage your hearing.")
        setContentView(ScrollView(this).apply { fitsSystemWindows = true; addView(box) })

        if (Build.VERSION.SDK_INT >= 33) requestPermissions(arrayOf("android.permission.POST_NOTIFICATIONS"), 1)
        if (prefs.getBoolean("on", false)) startForegroundService(Intent(this, SoundService::class.java))
    }
}
