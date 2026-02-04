package it.i8zse.elderaid

/*
 * Project: ElderAid
 * Component: BridgeBLE/BleService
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
import android.app.AlarmManager
import android.app.PendingIntent
import android.app.Service
import android.bluetooth.*
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.SystemClock
import androidx.annotation.RequiresPermission
import java.net.HttpURLConnection
import java.net.URL
import java.util.UUID

class BleService : Service() {

    companion object {
        var connectionState = "Sconosciuto"
        var lastEvent = ""
        var lastHeartbeat = ""
        var lastMac = ""
        var lastError = ""
        val debugLog = mutableListOf<String>()

        fun log(msg: String) {
            val line = "${System.currentTimeMillis()}  $msg"
            debugLog.add(line)
            if (debugLog.size > 30) debugLog.removeAt(0)
        }
    }

    // MAC ESP32
    private val deviceMac = "00:00:00:00:00:00"
    // SERVICE UUID
    private val SERVICE_UUID = UUID.fromString("0000aaaa-0000-1000-8000-00805f9b34fb")
    private val CHARACTERISTIC_UUID = UUID.fromString("0000aaab-0000-1000-8000-00805f9b34fb")

    private var gatt: BluetoothGatt? = null
    private val handler = Handler(Looper.getMainLooper())

    override fun onBind(intent: Intent?): IBinder? = null

    @RequiresPermission(Manifest.permission.BLUETOOTH_CONNECT)
    override fun onCreate() {
        super.onCreate()

        NotificationHelper.createChannel(this)
        startForeground(1, NotificationHelper.buildForeground(this))

        log("BleService avviato (connessione diretta)")

        connectionState = "Avvio"
        connectDirect()
    }

    @RequiresPermission(Manifest.permission.BLUETOOTH_CONNECT)
    override fun onDestroy() {
        super.onDestroy()
        gatt?.close()
        gatt = null
        log("BleService distrutto")
    }

    // -------------------------------------------------------------------------
    // CONNESSIONE DIRETTA VIA MAC
    // -------------------------------------------------------------------------

    @RequiresPermission(Manifest.permission.BLUETOOTH_CONNECT)
    private fun connectDirect() {
        try {
            val manager = getSystemService(BLUETOOTH_SERVICE) as BluetoothManager
            val adapter = manager.adapter

            if (adapter == null || !adapter.isEnabled) {
                log("Bluetooth non pronto, retry tra 2s")
                retryConnect()
                return
            }

            val device = adapter.getRemoteDevice(deviceMac)
            lastMac = deviceMac

            log("Connessione diretta a $deviceMac")

            connectionState = "Connessione..."

            gatt = device.connectGatt(
                this,
                false,
                gattCallback,
                BluetoothDevice.TRANSPORT_LE
            )

        } catch (e: Exception) {
            lastError = e.message ?: "Errore sconosciuto"
            log("Errore connessione diretta: $lastError")
            retryConnect()
        }
    }

    @RequiresPermission(Manifest.permission.BLUETOOTH_CONNECT)
    private fun retryConnect() {
        handler.postDelayed(@androidx.annotation.RequiresPermission(android.Manifest.permission.BLUETOOTH_CONNECT) {
            connectDirect()
        }, 2000)
    }

    // -------------------------------------------------------------------------
    // CALLBACK GATT
    // -------------------------------------------------------------------------

    private val gattCallback = object : BluetoothGattCallback() {

        @RequiresPermission(Manifest.permission.BLUETOOTH_CONNECT)
        override fun onConnectionStateChange(gatt: BluetoothGatt, status: Int, newState: Int) {

            log("onConnectionStateChange status=$status newState=$newState")

            if (status != BluetoothGatt.GATT_SUCCESS) {
                log("Errore GATT ($status), chiudo e retry tra 5s")
                gatt.close()
                this@BleService.gatt = null
                handler.postDelayed({ connectDirect() }, 5000)
                return
            }

            if (newState == BluetoothProfile.STATE_CONNECTED) {
                log("Connesso a $deviceMac")
                connectionState = "Connesso"
                gatt.discoverServices()
            }

            if (newState == BluetoothProfile.STATE_DISCONNECTED) {
                log("Disconnesso, chiudo GATT e retry tra 3s")
                gatt.close()
                this@BleService.gatt = null
                handler.postDelayed({ connectDirect() }, 3000)
            }
        }

        @RequiresPermission(Manifest.permission.BLUETOOTH_CONNECT)
        override fun onServicesDiscovered(gatt: BluetoothGatt, status: Int) {
            log("Servizi scoperti")
            lastEvent = "Servizi scoperti"

            val service = gatt.getService(SERVICE_UUID)
            if (service == null) {
                log("Servizio non trovato, retry tra 2s")
                retryConnect()
                return
            }

            val characteristic = service.getCharacteristic(CHARACTERISTIC_UUID)
            if (characteristic == null) {
                log("Caratteristica non trovata, retry tra 2s")
                retryConnect()
                return
            }

            enableNotifications(gatt, characteristic)
            sendToServer(99)

        }

        override fun onCharacteristicChanged(
            gatt: BluetoothGatt,
            characteristic: BluetoothGattCharacteristic
        ) {
            val data = characteristic.value
            val text = data?.joinToString(" ") { "%02X".format(it) } ?: "null"

            log("Evento BLE: $text")
            lastEvent = "Evento: $text"
            val event = parseEvent(data)
            sendToServer(event)
            if (event != 99) {
                NotificationHelper.showAlert(this@BleService, event)
            }
        }

        private fun parseEvent(data: ByteArray?): Int {
            if (data == null || data.isEmpty()) return -1

            return when (data[0].toInt()) {
                0x01 -> 1
                0x02 -> 2
                0x03 -> 3
                0x04 -> 4
                0x63 -> 99   // heartbeat (0x63 = 99)
                else -> -1
            }
        }

        private fun sendToServer(event: Int) {
            Thread {
                try {
                    val url = URL("https://<remote server>/alert")
                    val params = "device_id=LIDDIA&event_type=$event"
                    val conn = (url.openConnection() as HttpURLConnection).apply {
                        requestMethod = "POST"
                        doOutput = true
                        setRequestProperty("Content-Type", "application/x-www-form-urlencoded")
                    }
                    conn.outputStream.use { it.write(params.toByteArray()) }
                    conn.inputStream.close()
                    log("Evento $event inviato al server")
                } catch (e: Exception) {
                    lastError = e.message ?: "Errore sconosciuto"
                    log("Errore invio server: $lastError")
                }
            }.start()
        }

    }

    // -------------------------------------------------------------------------
    // ABILITAZIONE NOTIFICHE
    // -------------------------------------------------------------------------

    @RequiresPermission(Manifest.permission.BLUETOOTH_CONNECT)
    private fun enableNotifications(
        gatt: BluetoothGatt,
        characteristic: BluetoothGattCharacteristic
    ) {
        log("Attivo notifiche su ${characteristic.uuid}")

        gatt.setCharacteristicNotification(characteristic, true)

        val cccd = characteristic.getDescriptor(
            UUID.fromString("00002902-0000-1000-8000-00805f9b34fb")
        )

        if (cccd != null) {
            cccd.value = BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE
            gatt.writeDescriptor(cccd)
            log("CCCD scritto")
        } else {
            log("CCCD non trovato")
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        // Assicura che il service si riavvii se viene killato
        return START_STICKY
    }

    override fun onTaskRemoved(intent: Intent?) {
        super.onTaskRemoved(intent)

        // Riavvia il service se l'utente chiude l'app dallo switcher
        val restartIntent = Intent(applicationContext, BleService::class.java)
        val pendingIntent = PendingIntent.getService(
            applicationContext,
            1,
            restartIntent,
            PendingIntent.FLAG_ONE_SHOT or PendingIntent.FLAG_IMMUTABLE
        )

        val alarmManager = getSystemService(Context.ALARM_SERVICE) as AlarmManager
        alarmManager.set(
            AlarmManager.ELAPSED_REALTIME,
            SystemClock.elapsedRealtime() + 1000,
            pendingIntent
        )
    }
}
