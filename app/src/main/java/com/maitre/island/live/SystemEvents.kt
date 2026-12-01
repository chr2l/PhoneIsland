package com.maitre.island.live

import android.Manifest
import android.bluetooth.BluetoothClass
import android.bluetooth.BluetoothDevice
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.media.AudioManager
import android.os.BatteryManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import androidx.core.content.ContextCompat

/**
 * Événements du téléphone qui ne passent pas par les notifications :
 * branchement du chargeur, connexion d'écouteurs Bluetooth, changement de mode sonnerie.
 */
class SystemEvents(private val ctx: Context) {

    private val handler = Handler(Looper.getMainLooper())
    private var registered = false

    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(c: Context, intent: Intent) {
            runCatching {
                when (intent.action) {
                    Intent.ACTION_POWER_CONNECTED -> onCharging()
                    AudioManager.RINGER_MODE_CHANGED_ACTION -> if (!isInitialStickyBroadcast) onRinger(intent)
                    BluetoothDevice.ACTION_ACL_CONNECTED -> onBluetooth(intent)
                    ACTION_BT_BATTERY -> onBluetoothBattery(intent)
                }
            }
        }
    }

    fun start() {
        if (registered) return
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_POWER_CONNECTED)
            addAction(AudioManager.RINGER_MODE_CHANGED_ACTION)
            addAction(BluetoothDevice.ACTION_ACL_CONNECTED)
            addAction(ACTION_BT_BATTERY)
        }
        // Exporté : la batterie des écouteurs est envoyée par l'appli Bluetooth du système.
        ContextCompat.registerReceiver(ctx, receiver, filter, ContextCompat.RECEIVER_EXPORTED)
        registered = true
    }

    fun stop() {
        if (!registered) return
        runCatching { ctx.unregisterReceiver(receiver) }
        handler.removeCallbacksAndMessages(null)
        registered = false
    }

    // ---------- Charge ----------

    private fun onCharging() {
        if (!LiveFeature.Charging.isOn(ctx)) return
        val bm = ctx.getSystemService(BatteryManager::class.java)
        val level = bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY).takeIf { it in 0..100 }
        val minutes = runCatching { bm.computeChargeTimeRemaining() }.getOrDefault(-1)
            .let { if (it > 0) (it / 60000).toInt() else -1 }
        val below = LiveFeature.Charging.chargeBelow(ctx)
        if (below < 100 && level != null && level >= below) return
        val text = when {
            level == 100 -> "Chargé"
            minutes > 0 -> "Plein dans " + formatDuration(minutes)
            else -> "En charge"
        }
        LiveRepository.showAlert(IslandAlert(0, AlertKind.Charging, "Charge", text, level = level))
    }

    // ---------- Mode sonnerie ----------

    private fun onRinger(intent: Intent) {
        if (!LiveFeature.Ringer.isOn(ctx)) return
        val mode = intent.getIntExtra(AudioManager.EXTRA_RINGER_MODE, AudioManager.RINGER_MODE_NORMAL)
        val title = when (mode) {
            AudioManager.RINGER_MODE_SILENT -> "Silencieux"
            AudioManager.RINGER_MODE_VIBRATE -> "Vibreur"
            else -> "Sonnerie"
        }
        LiveRepository.showAlert(IslandAlert(0, AlertKind.Ringer, title, ringerMode = mode))
    }

    // ---------- Écouteurs Bluetooth ----------

    private fun canUseBluetooth() = Build.VERSION.SDK_INT < 31 ||
        ContextCompat.checkSelfPermission(ctx, Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED

    @Suppress("MissingPermission")
    private fun onBluetooth(intent: Intent) {
        if (!LiveFeature.Bluetooth.isOn(ctx) || !canUseBluetooth()) return
        val device = intent.device() ?: return
        // Seulement les appareils audio (écouteurs, casques, enceintes).
        if (device.bluetoothClass?.majorDeviceClass != BluetoothClass.Device.Major.AUDIO_VIDEO) return
        val name = device.alias ?: device.name ?: "Écouteurs"
        LiveRepository.showAlert(
            IslandAlert(0, AlertKind.Bluetooth, name, "Connecté", level = batteryOf(device), device = device.address)
        )
        // La batterie arrive souvent une ou deux secondes après la connexion.
        handler.postDelayed({
            val lvl = batteryOf(device) ?: return@postDelayed
            LiveRepository.updateAlert { if (it.device == device.address) it.copy(level = lvl) else null }
        }, 2500)
    }

    private fun onBluetoothBattery(intent: Intent) {
        if (!canUseBluetooth()) return
        val device = intent.device() ?: return
        val lvl = intent.getIntExtra(EXTRA_BT_BATTERY, -1).takeIf { it in 0..100 } ?: return
        LiveRepository.updateAlert { if (it.device == device.address) it.copy(level = lvl) else null }
    }

    /** getBatteryLevel() existe sur tous les Android récents mais n'est pas public. */
    private fun batteryOf(device: BluetoothDevice): Int? = runCatching {
        device.javaClass.getMethod("getBatteryLevel").invoke(device) as Int
    }.getOrNull()?.takeIf { it in 0..100 }

    @Suppress("DEPRECATION")
    private fun Intent.device(): BluetoothDevice? =
        if (Build.VERSION.SDK_INT >= 33) getParcelableExtra(BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java)
        else getParcelableExtra(BluetoothDevice.EXTRA_DEVICE)

    private companion object {
        const val ACTION_BT_BATTERY = "android.bluetooth.device.action.BATTERY_LEVEL_CHANGED"
        const val EXTRA_BT_BATTERY = "android.bluetooth.device.extra.BATTERY_LEVEL"

        fun formatDuration(min: Int) = if (min >= 60) "${min / 60} h ${"%02d".format(min % 60)}" else "$min min"
    }
}
