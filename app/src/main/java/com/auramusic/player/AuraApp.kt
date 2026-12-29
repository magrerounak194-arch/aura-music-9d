package com.auramusic.player

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.os.Build
import android.util.Log
import com.auramusic.player.data.AuraPreferences
import java.io.File

/**
 * Application bootstrap with CrashGuard protection so unexpected runtime issues
 * are safely captured without leaving corrupted playback state.
 */
class AuraApp : Application() {

    lateinit var prefs: AuraPreferences
        private set

    override fun onCreate() {
        super.onCreate()
        instance = this
        prefs = AuraPreferences(this)
        setupNotificationChannel()
        installCrashGuard()
    }

    private fun setupNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = getSystemService(NotificationManager::class.java) ?: return
            val channel = NotificationChannel(
                PLAYBACK_CHANNEL_ID,
                "Aura Music Playback",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Controls for music playback and spatial audio"
                setShowBadge(false)
                lockscreenVisibility = android.app.Notification.VISIBILITY_PUBLIC
            }
            manager.createNotificationChannel(channel)
        }
    }

    private fun installCrashGuard() {
        val defaultHandler = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            try {
                val logFile = File(filesDir, "last_crash.log")
                val text = buildString {
                    appendLine("Thread: ${thread.name}")
                    appendLine("Time: ${System.currentTimeMillis()}")
                    appendLine(Log.getStackTraceString(throwable))
                }
                logFile.writeText(text.take(8000))
            } catch (_: Throwable) {
                // Never throw while handling a crash
            }
            defaultHandler?.uncaughtException(thread, throwable)
        }
    }

    companion object {
        const val PLAYBACK_CHANNEL_ID = "aura_playback_channel"

        @Volatile
        lateinit var instance: AuraApp
            private set
    }
}
