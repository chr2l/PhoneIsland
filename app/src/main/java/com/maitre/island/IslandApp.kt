package com.maitre.island

import android.app.Application
import com.maitre.island.crash.CrashLog

/** Démarre avant tout le reste : branche le journal des plantages. */
class IslandApp : Application() {
    override fun onCreate() {
        super.onCreate()
        CrashLog.install(this)
    }
}
