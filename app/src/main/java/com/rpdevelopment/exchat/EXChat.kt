package com.rpdevelopment.exchat

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.os.Build
import com.rpdevelopment.exchat.ui.AppLanguage
import dagger.hilt.android.HiltAndroidApp

@HiltAndroidApp
class EXChat : Application() {
    override fun onCreate() {
        super.onCreate()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val localizedContext = AppLanguage.wrap(this)
            val channel = NotificationChannel(
                CHAT_MESSAGES_CHANNEL_ID,
                localizedContext.getString(R.string.chat_notifications_channel),
                NotificationManager.IMPORTANCE_HIGH,
            ).apply {
                description = localizedContext.getString(R.string.chat_notifications_description)
            }
            getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
    }

    companion object {
        const val CHAT_MESSAGES_CHANNEL_ID = "chat_messages"
    }
}
