package it.i8zse.elderaid

/*
 * Project: ElderAid
 * Component: BridgeBLE/NotificationHelper
 * Description: Un sistema leggero di allarme remoto basato su ESP32, Android e FastAPI.
 * https://github.com/grutig
 *
 * Copyright: Giorgio L. Rutigliano, 2026, all rights reserved
 *
 * License: CC BY-NC-SA 4.0
 * Attribution-NonCommercial-ShareAlike
 * Commercial use is NOT permitted.
 *
 * This software is provided "as is", without warranty.
 */


import android.R
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.os.Build
import android.os.Handler
import android.os.Looper
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat


object NotificationHelper {

    const val CHANNEL_ID = "alert_channel"

    fun createChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Allarmi ESP32",
                NotificationManager.IMPORTANCE_HIGH
            )
            val nm = context.getSystemService(NotificationManager::class.java)
            nm.createNotificationChannel(channel)
        }
    }

    fun buildForeground(context: Context): Notification {
        return NotificationCompat.Builder(context, CHANNEL_ID)
            .setContentTitle("Monitor BLE attivo")
            .setContentText("In attesa del bridge BLE…")
            .setSmallIcon(R.drawable.stat_sys_data_bluetooth)
            .build()
    }

    fun showAlert(context: Context, event: Int) {
        val text = when (event) {
            1 -> "Allarme: Tasto 1"
            2 -> "Allarme: Tasto 2"
            3 -> "Allarme: Tasto 3"
            4 -> "Allarme: Tasto 4"
            99 -> "Heartbeat ricevuto"
            else -> "Evento sconosciuto"
        }

        if (event != 99) {
            val notificationId = event.hashCode()
            val manager = NotificationManagerCompat.from(context)

            val notif = NotificationCompat.Builder(context, CHANNEL_ID)
                .setContentTitle("Evento ESP32")
                .setContentText(text)
                .setSmallIcon(R.drawable.stat_notify_more)
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .build()

            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            nm.notify((System.currentTimeMillis() % Int.MAX_VALUE).toInt(), notif)

            // Timeout 30 secondi
            Handler(Looper.getMainLooper()).postDelayed({
                manager.cancel(notificationId)
            }, 30_000)

        }
    }
}
