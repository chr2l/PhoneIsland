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
                    Intent.ACTION_BATTERY_CHANGED -> onBattery(intent, isInitialStickyBroadcast)
                    ACTION_HOTSPOT -> onHotspot(intent)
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
            addAction(Intent.ACTION_BATTERY_CHANGED)
            addAction(ACTION_HOTSPOT)
        }
        // Exporté : la batterie des écouteurs est envoyée par l'appli Bluetooth du système.
        ContextCompat.registerReceiver(ctx, receiver, filter, ContextCompat.RECEIVER_EXPORTED)
        registered = true
        startedAt = System.currentTimeMillis()
        watchCallMode()
        watchNetwork()
        watchTorch()
    }

    /** Au démarrage, Android redonne l'état actuel (Wi-Fi déjà connecté, lampe éteinte…) : on ne l'annonce pas. */
    private var startedAt = 0L
    private fun warmingUp() = System.currentTimeMillis() - startedAt < 3000

    // ---------- Batterie faible ----------

    private var lastBattery = -1

    private fun onBattery(intent: Intent, initial: Boolean) {
        val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
        val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, 100).coerceAtLeast(1)
        if (level < 0) return
        val pct = level * 100 / scale
        val plugged = intent.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0
        val was = lastBattery
        lastBattery = pct
        if (initial || was < 0 || plugged || !LiveFeature.BatteryLow.isOn(ctx)) return
        val crossed = LOW_LEVELS.firstOrNull { pct <= it && was > it } ?: return
        val text = if (crossed <= 10) "Branche vite le téléphone" else "Pense à le recharger"
        LiveRepository.showAlert(IslandAlert(0, AlertKind.BatteryLow, "Batterie faible", text, level = pct))
    }

    // ---------- Wi-Fi et VPN ----------

    private val callbacks = mutableListOf<android.net.ConnectivityManager.NetworkCallback>()

    private fun watchNetwork() {
        val cm = ctx.getSystemService(android.net.ConnectivityManager::class.java) ?: return
        fun watch(kind: AlertKind, request: android.net.NetworkRequest) {
            val networks = mutableSetOf<android.net.Network>()
            val cb = object : android.net.ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: android.net.Network) {
                    val first = networks.isEmpty()
                    networks += network
                    if (first) handler.post { onNetwork(kind, true) }
                }

                override fun onLost(network: android.net.Network) {
                    networks -= network
                    if (networks.isEmpty()) handler.post { onNetwork(kind, false) }
                }
            }
            runCatching { cm.registerNetworkCallback(request, cb) }.onSuccess { callbacks += cb }
        }
        val T = android.net.NetworkCapabilities.TRANSPORT_WIFI
        watch(AlertKind.Wifi, android.net.NetworkRequest.Builder().addTransportType(T).build())
        watch(
            AlertKind.Vpn,
            android.net.NetworkRequest.Builder()
                .addTransportType(android.net.NetworkCapabilities.TRANSPORT_VPN)
                .removeCapability(android.net.NetworkCapabilities.NET_CAPABILITY_NOT_VPN)
                .build(),
        )
    }

    private fun onNetwork(kind: AlertKind, on: Boolean) {
        if (warmingUp() || !LiveFeature.Network.isOn(ctx)) return
        val (title, text) = when (kind) {
            AlertKind.Vpn -> "VPN" to if (on) "Activé" else "Désactivé"
            else -> "Wi-Fi" to if (on) "Connecté" else "Déconnecté"
        }
        LiveRepository.showAlert(IslandAlert(0, kind, title, text, on = on))
    }

    // ---------- Partage de connexion ----------

    private var hotspotOn: Boolean? = null

    private fun onHotspot(intent: Intent) {
        val on = when (intent.getIntExtra("wifi_state", -1)) {
            13 -> true // activé
            11 -> false // désactivé
            else -> return
        }
        val was = hotspotOn
        hotspotOn = on
        if (was == null && warmingUp() || was == on || !LiveFeature.Network.isOn(ctx)) return
        LiveRepository.showAlert(
            IslandAlert(0, AlertKind.Hotspot, "Partage de connexion", if (on) "Activé" else "Désactivé", on = on)
        )
    }

    // ---------- Lampe torche ----------

    private var torch: android.hardware.camera2.CameraManager.TorchCallback? = null
    private val torchState = HashMap<String, Boolean>()

    private fun watchTorch() {
        val cam = ctx.getSystemService(android.hardware.camera2.CameraManager::class.java) ?: return
        val cb = object : android.hardware.camera2.CameraManager.TorchCallback() {
            override fun onTorchModeChanged(cameraId: String, enabled: Boolean) {
                val was = torchState.put(cameraId, enabled)
                // Premier appel = état actuel au démarrage : rien à annoncer.
                if (was == null || was == enabled || !LiveFeature.Flashlight.isOn(ctx)) return
                LiveRepository.showAlert(
                    IslandAlert(0, AlertKind.Flashlight, "Lampe torche", if (enabled) "Allumée" else "Éteinte", on = enabled)
                )
            }
        }
        runCatching { cam.registerTorchCallback(cb, handler) }.onSuccess { torch = cb }
    }

    // ---------- Fin d'appel instantanée ----------

    private var modeListener: AudioManager.OnModeChangedListener? = null
    private var lastMode = AudioManager.MODE_NORMAL

    /**
     * Le mode du son change à chaque appel (sonnerie, appel téléphonique, appel internet).
     * Quand il revient à « normal », l'appel est fini : l'île le retire tout de suite.
     * Aucune permission n'est nécessaire (Android 12 et plus).
     */
    private fun watchCallMode() {
        if (Build.VERSION.SDK_INT < 31) return
        val am = ctx.getSystemService(AudioManager::class.java) ?: return
        lastMode = am.mode
        val l = AudioManager.OnModeChangedListener { mode ->
            val was = lastMode
            lastMode = mode
            when {
                mode == AudioManager.MODE_NORMAL && was != AudioManager.MODE_NORMAL -> {
                    LiveReader.onCallEnded()
                    CallAudio.reset(ctx)
                }
                mode == AudioManager.MODE_IN_CALL || mode == AudioManager.MODE_IN_COMMUNICATION -> CallAudio.refresh(ctx)
            }
        }
        runCatching { am.addOnModeChangedListener(ContextCompat.getMainExecutor(ctx), l) }.onSuccess { modeListener = l }
    }

    fun stop() {
        if (!registered) return
        runCatching { ctx.unregisterReceiver(receiver) }
        if (Build.VERSION.SDK_INT >= 31) modeListener?.let { l ->
            runCatching { ctx.getSystemService(AudioManager::class.java).removeOnModeChangedListener(l) }
        }
        modeListener = null
        ctx.getSystemService(android.net.ConnectivityManager::class.java)?.let { cm ->
            callbacks.forEach { runCatching { cm.unregisterNetworkCallback(it) } }
        }
        callbacks.clear()
        torch?.let { cb -> runCatching { ctx.getSystemService(android.hardware.camera2.CameraManager::class.java).unregisterTorchCallback(cb) } }
        torch = null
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
        LiveRepository.showAlert(IslandAlert(0, AlertKind.Charging, chargeTitle(), chargeText(level, minutes), level = level))
        // La puissance et le temps restant se stabilisent une ou deux secondes après le branchement.
        handler.postDelayed({
            val m = runCatching { bm.computeChargeTimeRemaining() }.getOrDefault(-1).let { if (it > 0) (it / 60000).toInt() else -1 }
            LiveRepository.updateAlert {
                if (it.kind == AlertKind.Charging) it.copy(title = chargeTitle(), text = chargeText(it.level, m)) else null
            }
        }, 2500)
    }

    private fun batteryIntent(): Intent? =
        ctx.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))

    /** « Charge rapide » au-delà de 15 W, « Charge sans fil » sur un chargeur à induction. */
    private fun chargeTitle(): String {
        val wireless = batteryIntent()?.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) == BatteryManager.BATTERY_PLUGGED_WIRELESS
        val w = watts()
        return when {
            wireless -> "Charge sans fil"
            w != null && w >= 15 -> "Charge rapide"
            else -> "Charge"
        }
    }

    private fun chargeText(level: Int?, minutes: Int): String {
        val base = when {
            level == 100 -> "Chargé"
            minutes > 0 -> "Plein dans " + formatDuration(minutes)
            else -> "En charge"
        }
        return watts()?.let { "$base · $it W" } ?: base
    }

    /**
     * Puissance de charge approximative = courant × tension.
     * Selon les marques, le courant est donné en µA ou en mA, positif ou négatif : on prend la valeur absolue.
     */
    private fun watts(): Int? = runCatching {
        val bm = ctx.getSystemService(BatteryManager::class.java)
        var microAmps = kotlin.math.abs(bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_NOW).toLong())
        if (microAmps in 1..20_000) microAmps *= 1000 // donné en mA
        val milliVolts = batteryIntent()?.getIntExtra(BatteryManager.EXTRA_VOLTAGE, 0) ?: 0
        val w = (microAmps * milliVolts / 1_000_000_000.0).toInt()
        w.takeIf { it in 1..200 }
    }.getOrNull()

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
        const val ACTION_HOTSPOT = "android.net.wifi.WIFI_AP_STATE_CHANGED"
        val LOW_LEVELS = listOf(10, 20)

        fun formatDuration(min: Int) = if (min >= 60) "${min / 60} h ${"%02d".format(min % 60)}" else "$min min"
    }
}
