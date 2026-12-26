package com.example.aurasound

import android.app.*
import android.content.*
import android.content.pm.ServiceInfo
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.media.audiofx.AudioEffect
import android.os.*

class SoundService : Service() {
    private var global: Effects? = null
    private val sessions = HashMap<Int, Effects>()
    private var headphones = false
    private val prefs by lazy { getSharedPreferences("sound", MODE_PRIVATE) }
    private val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, _ -> update() }

    private val devices = object : AudioDeviceCallback() {
        override fun onAudioDevicesAdded(added: Array<out AudioDeviceInfo>) = check()
        override fun onAudioDevicesRemoved(removed: Array<out AudioDeviceInfo>) = check()
    }

    // music players announce their sessions, used when phone-wide effects aren't allowed
    private val players = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) {
            val id = i.getIntExtra(AudioEffect.EXTRA_AUDIO_SESSION, 0)
            if (id == 0 || global != null) return
            if (i.action == AudioEffect.ACTION_OPEN_AUDIO_EFFECT_CONTROL_SESSION)
                sessions.getOrPut(id) { Effects(id) }.apply(prefs, headphones)
            else sessions.remove(id)?.release()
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
    }

    override fun onStartCommand(intent: Intent?, flags: Int, id: Int) = START_STICKY

    private fun check() {
        val types = setOf(AudioDeviceInfo.TYPE_WIRED_HEADPHONES, AudioDeviceInfo.TYPE_WIRED_HEADSET,
            AudioDeviceInfo.TYPE_USB_HEADSET, AudioDeviceInfo.TYPE_BLUETOOTH_A2DP, 26 /* BLE headset */)
        headphones = getSystemService(AudioManager::class.java)
            .getDevices(AudioManager.GET_DEVICES_OUTPUTS).any { it.type in types }
        update()
    }

    private fun note(): Notification = Notification.Builder(this, "sound").setSmallIcon(R.drawable.icon_front)
        .setContentTitle(if (headphones) "AuraSound is on" else "Waiting for headphones")
        .setContentIntent(PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE))
        .build()

    private fun update() {
        global?.apply(prefs, headphones)
        sessions.values.forEach { it.apply(prefs, headphones) }
        getSystemService(NotificationManager::class.java).notify(1, note())
    }

    override fun onDestroy() {
        prefs.unregisterOnSharedPreferenceChangeListener(listener)
        unregisterReceiver(players)
        getSystemService(AudioManager::class.java).unregisterAudioDeviceCallback(devices)
        global?.release()
        sessions.values.forEach { it.release() }
        super.onDestroy()
    }
}
