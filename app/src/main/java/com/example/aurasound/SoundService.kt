package com.example.aurasound

import android.app.*
import android.content.*
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.media.audiofx.AudioEffect
import android.os.*

val HEADPHONE_TYPES = setOf(AudioDeviceInfo.TYPE_WIRED_HEADPHONES, AudioDeviceInfo.TYPE_WIRED_HEADSET,
    AudioDeviceInfo.TYPE_USB_HEADSET, AudioDeviceInfo.TYPE_BLUETOOTH_A2DP, 26 /* BLE headset */)

class SoundService : Service() {
    private var global: Effects? = null
    private val sessions = HashMap<Int, Effects>()
    private var headphones = false
    private var lastDevice: String? = null
    private val prefs by lazy { getSharedPreferences("sound", MODE_PRIVATE) }
    private val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, _ -> check() }

    private val devices = object : AudioDeviceCallback() {
        override fun onAudioDevicesAdded(added: Array<out AudioDeviceInfo>) = check()
        override fun onAudioDevicesRemoved(removed: Array<out AudioDeviceInfo>) = check()
    }

    // music players announce their sessions, used when phone-wide effects aren't allowed
    private val players = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) {
            val id = i.getIntExtra(AudioEffect.EXTRA_AUDIO_SESSION, 0)
            if (id == 0 || !prefs.getBoolean("perApp", false)) return
            if (i.action == AudioEffect.ACTION_OPEN_AUDIO_EFFECT_CONTROL_SESSION)
                {
                sessions.remove(id)?.release()
                dropGlobal()
                sessions[id] = Effects(id)
            }
            else sessions.remove(id)?.release()
            update()
        }
    }

    override fun onBind(i: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        getSystemService(NotificationManager::class.java)
            .createNotificationChannel(NotificationChannel("sound", "AuraSound status", NotificationManager.IMPORTANCE_LOW))
        if (Build.VERSION.SDK_INT >= 34) startForeground(1, note(), ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        else startForeground(1, note())
        global = Effects(0).takeIf { it.working }
        val filter = IntentFilter(AudioEffect.ACTION_OPEN_AUDIO_EFFECT_CONTROL_SESSION)
        filter.addAction(AudioEffect.ACTION_CLOSE_AUDIO_EFFECT_CONTROL_SESSION)
        if (Build.VERSION.SDK_INT >= 33) registerReceiver(players, filter, RECEIVER_EXPORTED)
        else registerReceiver(players, filter)
        prefs.registerOnSharedPreferenceChangeListener(listener)
        getSystemService(AudioManager::class.java).registerAudioDeviceCallback(devices, Handler(Looper.getMainLooper()))
        check()
        handler.post(scan)
    }

    private val handler = Handler(Looper.getMainLooper())

    // with the DUMP permission, look up the audio session of every app that is playing
    private val scan = object : Runnable {
        override fun run() {
            if (headphones && prefs.getBoolean("perApp", false) && checkSelfPermission("android.permission.DUMP") == PackageManager.PERMISSION_GRANTED) kotlin.concurrent.thread {
                val found = runCatching {
                    Runtime.getRuntime().exec(arrayOf("dumpsys", "audio")).inputStream.bufferedReader().readLines()
                        .filter { "AudioPlaybackConfiguration" in it && ("USAGE_MEDIA" in it || "USAGE_GAME" in it) }
                        .mapNotNull { Regex("sessionId:(\\d+)").find(it)?.groupValues?.get(1)?.toIntOrNull() }
                        .filter { it > 0 }.toSet()
                }.getOrNull()
                handler.post {
                    if (found != null && !stopped) {
                        if (found.isNotEmpty()) dropGlobal()
                        for (id in found) if (id !in sessions) sessions[id] = Effects(id)
                        for (id in sessions.keys - found) sessions.remove(id)?.release()
                        update()
                    }
                }
            }
            handler.postDelayed(this, 3000)
        }
    }
    private var stopped = false

    override fun onStartCommand(intent: Intent?, flags: Int, id: Int) = START_STICKY

    private fun check() {
        val device = getSystemService(AudioManager::class.java)
            .getDevices(AudioManager.GET_DEVICES_OUTPUTS).find { it.type in HEADPHONE_TYPES }
        headphones = prefs.getBoolean("speaker", false) || device != null
        val name = device?.productName?.toString()
        if (name != lastDevice) {
            lastDevice = name
            getSharedPreferences("presets", MODE_PRIVATE).getString("device:$name", null)?.let { Presets.load(prefs, it) }
        }
        update()
    }

    private fun note(): Notification = Notification.Builder(this, "sound").setSmallIcon(R.drawable.icon_front)
        .setContentTitle(if (headphones) "AuraSound is on" else "Waiting for headphones")
        .setContentText(if (sessions.isEmpty()) "Phone-wide mode" else "Boosting ${sessions.size} audio stream(s)")
        .setContentIntent(PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE))
        .build()

    // phone-wide effects are removed, not just switched off, once a player is found
    private fun dropGlobal() {
        global?.release()
        global = null
    }

    private fun update() {
        // phone-wide effects only while no single player is known, so they never stack
        // default: one set of effects for the whole phone, so nothing changes between songs
        if (!prefs.getBoolean("perApp", false)) {
            sessions.values.forEach { it.release() }
            sessions.clear()
            if (global == null) global = Effects(0).takeIf { it.working }
        }
        global?.apply(prefs, headphones)
        sessions.values.forEach { it.apply(prefs, headphones) }
        getSystemService(NotificationManager::class.java).notify(1, note())
    }

    override fun onDestroy() {
        stopped = true
        handler.removeCallbacks(scan)
        prefs.unregisterOnSharedPreferenceChangeListener(listener)
        unregisterReceiver(players)
        getSystemService(AudioManager::class.java).unregisterAudioDeviceCallback(devices)
        global?.release()
        sessions.values.forEach { it.release() }
        super.onDestroy()
    }
}
