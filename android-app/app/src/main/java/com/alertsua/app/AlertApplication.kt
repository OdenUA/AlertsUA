package com.alertsua.app

import android.app.Application
import android.util.Log
import com.alertsua.app.notifications.NotificationSettingsManager
import org.maplibre.android.MapLibre

class AlertApplication : Application() {
    override fun onCreate() {
        super.onCreate()

        MapLibre.getInstance(this)

        // Initialize notification channel and clean up old channels
        try {
            NotificationSettingsManager(this).ensureNotificationChannel()
        } catch (e: Exception) {
            Log.e("AlertApplication", "Failed to initialize notification channel", e)
        }

        // MobileAds инициализирует ConsentManager — только после согласия (UMP)
    }
}
