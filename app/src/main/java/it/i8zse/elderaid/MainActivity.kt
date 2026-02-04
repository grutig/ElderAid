package it.i8zse.elderaid

/*
 * Project: ElderAid
 * Component: BridgeBLE/mainActivity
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
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.location.LocationManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.activity.ComponentActivity
import androidx.activity.viewModels
import androidx.core.content.ContextCompat
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.ViewModel
import android.net.Uri
import android.os.PowerManager
import android.provider.Settings
import androidx.work.*
import java.util.concurrent.TimeUnit

class MainActivity : ComponentActivity() {

    private val vm: StatusViewModel by viewModels()

    private val handler = Handler(Looper.getMainLooper())
    private val updateRunnable = object : Runnable {
        override fun run() {
            vm.refreshStatus(this@MainActivity)
            handler.postDelayed(this, 2000)
        }
    }

    private val REQ_BLE_PERMISSIONS = 1001
    private val blePermissions = arrayOf(
        Manifest.permission.BLUETOOTH_SCAN,
        Manifest.permission.BLUETOOTH_CONNECT
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        requestPermissions()
        ensureBlePermissions()
        disableBatteryOptimization()
        scheduleKeepAlive()

        val intent = Intent(this, BleService::class.java)

        // Avvia WorkManager
        scheduleKeepAlive()

        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
            startForegroundService(intent)
        } else {
            startService(intent)
        }


        val scroll = ScrollView(this)
        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(40, 80, 40, 80)
        }

        val statusText = TextView(this).apply {
            textSize = 18f
        }

        val restartButton = Button(this).apply {
            text = "Riavvia servizio BLE"
            setOnClickListener {

                BleService.log("Richiesto riavvio servizio BLE")

                // 1. Ferma il servizio
                stopService(Intent(this@MainActivity, BleService::class.java))

                // 2. Aspetta 300 ms per evitare crash
                Handler(Looper.getMainLooper()).postDelayed({
                    // 3. Riavvia come foreground service
                    startForegroundService(Intent(this@MainActivity, BleService::class.java))
                }, 300)
            }
        }


        val closeButton = Button(this).apply {
            text = "Chiudi"
            setOnClickListener { finish() }
        }

	val logText = TextView(this).apply { 
            textSize = 14f 
            setPadding(0, 40, 0, 0) 
        }

	layout.addView(statusText)
        layout.addView(restartButton)
        layout.addView(closeButton)
	layout.addView(logText)
        

        scroll.addView(layout)
        setContentView(scroll)

        vm.statusText.observe(this) { status ->
            val parts = status.split("=== LOG ===")

            statusText.text = parts[0].trim()

            if (parts.size > 1) {
                logText.text = "=== LOG ===\n" + parts[1].trim()
            } else {
                logText.text = "=== LOG ===\n(nessun log)"
            }
        }

        vm.refreshStatus(this)
        handler.post(updateRunnable)
    }

    private fun scheduleKeepAlive() {
        val constraints = Constraints.Builder()
            .setRequiresBatteryNotLow(false)
            .build()

        val workRequest = PeriodicWorkRequestBuilder<KeepAliveWorker>(
            15, TimeUnit.MINUTES // minimo permesso da Android
        )
            .setConstraints(constraints)
            .build()

        WorkManager.getInstance(this).enqueueUniquePeriodicWork(
            "elderaid_keepalive",
            ExistingPeriodicWorkPolicy.KEEP,
            workRequest
        )

        BleService.log("WorkManager schedulato")
    }

    private fun requestPermissions() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            requestPermissions(
                arrayOf(
                    Manifest.permission.BLUETOOTH_CONNECT,
                    Manifest.permission.BLUETOOTH_SCAN,
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.POST_NOTIFICATIONS
                ),
                100
            )
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            requestPermissions(
                arrayOf(
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_BACKGROUND_LOCATION
                ),
                100
            )
        }
    }

    private fun disableBatteryOptimization() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            val intent = Intent()
            val packageName = packageName
            val pm = getSystemService(Context.POWER_SERVICE) as PowerManager

            if (!pm.isIgnoringBatteryOptimizations(packageName)) {
                intent.action = Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS
                intent.data = Uri.parse("package:$packageName")
                startActivity(intent)
            }
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        handler.removeCallbacks(updateRunnable)
    }

    private fun ensureBlePermissions() {
        if (android.os.Build.VERSION.SDK_INT >= 31) {
            val missing = blePermissions.any {
                ContextCompat.checkSelfPermission(this, it) != PackageManager.PERMISSION_GRANTED
            }
            if (missing) {
                requestPermissions(blePermissions, REQ_BLE_PERMISSIONS)
            }
        }
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)

        if (requestCode == REQ_BLE_PERMISSIONS) {
            if (grantResults.all { it == PackageManager.PERMISSION_GRANTED }) {
                BleService.log("Permessi BLE concessi")
            } else {
                BleService.log("Permessi BLE negati")
            }
        }
    }
}

class StatusViewModel : ViewModel() {

    val statusText = MutableLiveData<String>()

    fun refreshStatus(context: Context) {

        val gpsEnabled = try {
            val lm = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
            lm.isProviderEnabled(LocationManager.GPS_PROVIDER)
        } catch (_: Exception) { false }

        val permScan = ContextCompat.checkSelfPermission(
            context, Manifest.permission.BLUETOOTH_SCAN
        ) == PackageManager.PERMISSION_GRANTED

        val permConnect = ContextCompat.checkSelfPermission(
            context, Manifest.permission.BLUETOOTH_CONNECT
        ) == PackageManager.PERMISSION_GRANTED

        val permNotif = if (android.os.Build.VERSION.SDK_INT >= 33) {
            ContextCompat.checkSelfPermission(
                context, Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else true

        val s = """
            === DIAGNOSTICA BLE ===
            Aggiornato: ${System.currentTimeMillis()}
            
            Connessione BLE: ${BleService.connectionState}
            Ultimo evento: ${BleService.lastEvent}
            Ultimo heartbeat: ${BleService.lastHeartbeat}
            MAC ESP32: ${BleService.lastMac}
            Ultimo errore: ${BleService.lastError}
            === LOG ===
            ${BleService.debugLog.joinToString("\n")}
        """.trimIndent()

        /*
            === PERMESSI ===
            BLUETOOTH_SCAN: $permScan
            BLUETOOTH_CONNECT: $permConnect
            POST_NOTIFICATIONS: $permNotif

            GPS attivo: $gpsEnabled
        */

        statusText.postValue(s)
    }
}
