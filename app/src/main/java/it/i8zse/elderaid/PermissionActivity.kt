package it.i8zse.elderaid

/*
 * Project: ElderAid
 * Component: BridgeBLE/PermissionActivity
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


import android.Manifest
import android.content.pm.PackageManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat

class PermissionActivity : ComponentActivity() {

    private val requestPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            // Non ci interessa il risultato, chiudiamo comunque
            finish()
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Se il permesso è già concesso → chiudi
        if (ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        ) {
            finish()
            return
        }

        // Altrimenti chiedi il permesso
        requestPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
    }
}
