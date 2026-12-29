package com.example.aurasound

import android.app.*
import android.content.*
import android.content.pm.ServiceInfo
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.*

val HEADPHONE_TYPES = setOf(AudioDeviceInfo.TYPE_WIRED_HEADPHONES, AudioDeviceInfo.TYPE_WIRED_HEADSET,
    AudioDeviceInfo.TYPE_USB_HEADSET, AudioDeviceInfo.TYPE_BLUETOOTH_A2DP, 26 /* BLE headset */)

class SoundService : Service() {
    private var effects: Effects? = null
    private var headphones = false
    private val handler = Handler(Looper.getMainLooper())
    private val prefs by lazy { getSharedPreferences("sound", MODE_PRIVATE) }
    private val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, _ -> update() }
    // another app took the effect over: build a fresh one shortly afterwards
    private val rebuild = Runnable { effects?.release(); effects = null; check() }

    private val devices = object : AudioDeviceCallback() {
        override fun onAudioDevicesAdded(added: Array<out AudioDeviceInfo>) = check()
        override fun onAudioDevicesRemoved(removed: Array<out AudioDeviceInfo>) = check()
    }

    override fun onBind(i: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        getSystemService(NotificationManager::class.java)
            .createNotificationChannel(NotificationChannel("sound", "AuraSound status", NotificationManager.IMPORTANCE_LOW))
        if (Build.VERSION.SDK_INT >= 34) startForeground(1, note(), ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        else startForeground(1, note())
        prefs.registerOnSharedPreferenceChangeListener(listener)
        getSystemService(AudioManager::class.java).registerAudioDeviceCallback(devices, handler)
        check()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, id: Int) = START_STICKY

    // effects exist only while headphones are connected
    private fun check() {
        headphones = getSystemService(AudioManager::class.java)
            .getDevices(AudioManager.GET_DEVICES_OUTPUTS).any { it.type in HEADPHONE_TYPES }
        if (!headphones) { effects?.release(); effects = null }
        else if (effects == null) effects = Effects {
            handler.removeCallbacks(rebuild)
            handler.postDelayed(rebuild, 3000)
        }
        update()
    }

    private fun note(): Notification = Notification.Builder(this, "sound").setSmallIcon(R.drawable.icon_front)
        .setContentTitle(if (!headphones) "Waiting for headphones"
            else if (effects?.working == true) "AuraSound is on" else "This phone refused the sound effect")
        .setContentIntent(PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE))
        .build()

    private fun update() {
        effects?.apply(prefs, headphones)
        getSystemService(NotificationManager::class.java).notify(1, note())
    }

    override fun onDestroy() {
        handler.removeCallbacks(rebuild)
        prefs.unregisterOnSharedPreferenceChangeListener(listener)
        getSystemService(AudioManager::class.java).unregisterAudioDeviceCallback(devices)
        effects?.release()
        super.onDestroy()
    }
}
