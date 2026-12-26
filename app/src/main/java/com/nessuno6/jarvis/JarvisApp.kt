package com.nessuno6.jarvis

import android.app.Application
import com.nessuno6.jarvis.data.JarvisPreferences
import com.nessuno6.jarvis.updater.GitHubUpdater

class JarvisApp : Application() {
    override fun onCreate() {
        super.onCreate()
        GitHubUpdater.ensureNotificationChannel(this)
        if (JarvisPreferences(this).autoCheckUpdatesEnabled) {
            GitHubUpdater.scheduleDailyUpdateCheck(this)
        }
    }
}
