package com.notlovedbygod.scriptable.util

import android.Manifest
import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.notlovedbygod.scriptable.MainActivity
import com.notlovedbygod.scriptable.R
import java.util.concurrent.atomic.AtomicInteger

object Notifications {
    const val CHANNEL_SCRIPTS = "scripts"
    const val CHANNEL_RESULTS = "results"

    private val nextId = AtomicInteger((System.currentTimeMillis() % 100_000).toInt() + 1000)

    fun newId(): Int = nextId.incrementAndGet()

    fun createChannels(context: Context) {
        ensureChannel(context, CHANNEL_SCRIPTS, "Уведомления скриптов")
        ensureChannel(context, CHANNEL_RESULTS, "Результаты фоновых запусков")
    }

    fun ensureChannel(context: Context, id: String, name: String) {
        val manager = context.getSystemService(NotificationManager::class.java)
        if (manager.getNotificationChannel(id) == null) {
            manager.createNotificationChannel(
                NotificationChannel(id, name, NotificationManager.IMPORTANCE_DEFAULT),
            )
        }
    }

    fun hasPermission(context: Context): Boolean {
        val granted = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED
        return granted && NotificationManagerCompat.from(context).areNotificationsEnabled()
    }

    fun openAppIntent(context: Context): PendingIntent = PendingIntent.getActivity(
        context,
        0,
        Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    fun builder(context: Context, channel: String, title: String, body: String): NotificationCompat.Builder =
        NotificationCompat.Builder(context, channel)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setContentIntent(openAppIntent(context))
            .setAutoCancel(true)

    /** Показывает уведомление, если есть разрешение. Возвращает false, если его нет. */
    @SuppressLint("MissingPermission")
    fun post(context: Context, id: Int, builder: NotificationCompat.Builder): Boolean {
        if (!hasPermission(context)) return false
        NotificationManagerCompat.from(context).notify(id, builder.build())
        return true
    }
}
