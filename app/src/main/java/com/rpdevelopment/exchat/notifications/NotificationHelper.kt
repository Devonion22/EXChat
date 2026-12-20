package com.rpdevelopment.exchat.notifications

import android.Manifest
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.rpdevelopment.exchat.EXChat
import com.rpdevelopment.exchat.R
import com.rpdevelopment.exchat.views.auth.ActivityLogin

object NotificationHelper {

    fun showNotification(
        context: Context,
        title: String,
        message: String,
        recipientUid: String = "",
        recipientName: String = "",
    ) {
        if ((Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) &&
            (ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED)
        ) {
            return
        }

        val intent = Intent(context, ActivityLogin::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra("recipientUid", recipientUid)
            putExtra("recipientName", recipientName)
        }

        val pendingIntent = PendingIntent.getActivity(
            context,
            if (recipientUid.isNotBlank()) recipientUid.hashCode() else System.currentTimeMillis().toInt(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val notification = NotificationCompat.Builder(context, EXChat.CHAT_MESSAGES_CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(message)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setDefaults(NotificationCompat.DEFAULT_ALL)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()

        val notificationId = if (recipientUid.isNotBlank()) recipientUid.hashCode() else System.currentTimeMillis().toInt()

        try {
            NotificationManagerCompat.from(context).notify(notificationId, notification)
        } catch (_: SecurityException) {
            // Permission missing or revoked
        }
    }
}