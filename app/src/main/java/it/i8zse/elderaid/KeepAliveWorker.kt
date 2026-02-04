package it.i8zse.elderaid

/*
 * Project: ElderAid
 * Component: BridgeBLE/KeepAliveWorker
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

import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat
import androidx.work.Worker
import androidx.work.WorkerParameters

class KeepAliveWorker(context: Context, params: WorkerParameters) : Worker(context, params) {

    override fun doWork(): Result {
        BleService.log("WorkManager: verifico BleService")

        try {
            // Riavvia il service (se è già attivo non fa nulla)
            ContextCompat.startForegroundService(
                applicationContext,
                Intent(applicationContext, BleService::class.java)
            )

            BleService.log("WorkManager: BleService verificato/riavviato")
            return Result.success()
        } catch (e: Exception) {
            BleService.log("WorkManager: errore ${e.message}")
            return Result.retry()
        }
    }
}