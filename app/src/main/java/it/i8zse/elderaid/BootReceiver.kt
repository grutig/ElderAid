package it.i8zse.elderaid

/*
 * Project: ElderAid
 * Component: BridgeBLE/BootReceiver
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

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper
import androidx.core.content.ContextCompat

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_BOOT_COMPLETED) {

            android.util.Log.d("ElderAid", "BOOT_COMPLETED ricevuto")

            Handler(Looper.getMainLooper()).postDelayed({
                try {
                    android.util.Log.d("ElderAid", "Avvio service")
                    ContextCompat.startForegroundService(
                        context,
                        Intent(context, BleService::class.java)
                    )
                } catch (e: Exception) {
                    android.util.Log.e("ElderAid", "Errore avvio service", e)
                    BleService.log("BOOT: errore ${e.message}")
                }
            }, 3000) // 3 secondi di delay
        }
    }
}