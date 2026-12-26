package com.example.aurasound

import kotlin.system.exitProcess

// runs through Shizuku, which is allowed to grant the DUMP permission
class GrantService : IGrant.Stub() {
    override fun grant() {
        Runtime.getRuntime().exec(arrayOf("pm", "grant", "com.example.aurasound", "android.permission.DUMP")).waitFor()
    }
    override fun destroy() { exitProcess(0) }
}
