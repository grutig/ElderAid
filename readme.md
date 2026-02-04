# Android BLE Bridge


App Android che funziona come \*\*gateway BLE → HTTP\*\*.

Si connette direttamente all’ESP32 (MAC noto), riceve notifiche BLE e inoltra gli eventi a un server remoto via POST HTTP.

Progettata per funzionare \*\*24/7 in background\*\* come servizio foreground resiliente.

---

## Scopo

Trasformare l’ESP32 (BLE peripheral) in un sistema:

ESP32 → Android → Server Internet

senza bisogno di Wi-Fi sull’ESP32.

---

## Funzionalità

* Connessione BLE diretta via MAC (no scan)
* Auto-reconnect continuo
* Foreground Service persistente
* Invio eventi al server HTTP
* Notifiche locali sugli allarmi
* Avvio automatico al boot
* KeepAlive con WorkManager
* Ignora battery optimization
* UI diagnostica live

Pensata per massima affidabilità, non per UX.

---

## Ottimizzazioni affidabilità

Implementate:

* Foreground service
* START_STICKY
* auto-reconnect
* BootReceiver
* WorkManager
* disable battery optimization
* connessione diretta MAC (no scan = più stabile)

Questo rende l’app adatta a:
* monitoraggio domestico
* assistenza anziani
* allarmi
* dispositivi always-on

## Licenza

&copy; Giorgio Rutigliano, 2026, Tutti i diritti riservati

License: CC BY-NC-SA 4.0
This work is licensed under the Creative Commons
Attribution-NonCommercial-ShareAlike 4.0 International License.
Commercial use is NOT permitted.
 

https://www.i8zse.eu/elderaid/

