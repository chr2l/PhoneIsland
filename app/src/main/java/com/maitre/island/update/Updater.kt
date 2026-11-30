package com.maitre.island.update

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.net.Uri
import android.provider.Settings
import android.widget.Toast
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL

/** État du bouton « Mettre à jour ». */
sealed interface UpdateState {
    data object Idle : UpdateState
    data class Downloading(val percent: Int) : UpdateState
    data object Installing : UpdateState
    data class Error(val message: String) : UpdateState
}

/**
 * Mise à jour depuis l'appli : télécharge la dernière version publiée sur GitHub
 * puis ouvre l'écran d'installation d'Android (sans passer par le navigateur).
 */
object Updater {
    const val APK_URL = "https://github.com/chr2l/PhoneIsland/releases/download/latest/island.apk"

    val state = MutableStateFlow<UpdateState>(UpdateState.Idle)

    /** Android demande d'autoriser Island à installer des applis, une seule fois. */
    fun canInstall(c: Context) = c.packageManager.canRequestPackageInstalls()

    fun openInstallPermission(c: Context) {
        c.startActivity(
            Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${c.packageName}"))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }

    suspend fun update(c: Context) {
        if (state.value is UpdateState.Downloading || state.value is UpdateState.Installing) return
        state.value = UpdateState.Downloading(0)
        try {
            withContext(Dispatchers.IO) { downloadAndInstall(c.applicationContext) }
            state.value = UpdateState.Installing
        } catch (e: Exception) {
            state.value = UpdateState.Error(e.message ?: e.toString())
        }
    }

    private fun downloadAndInstall(c: Context) {
        val conn = (URL(APK_URL).openConnection() as HttpURLConnection).apply {
            instanceFollowRedirects = true
            connectTimeout = 15_000
            readTimeout = 30_000
        }
        try {
            if (conn.responseCode != 200) error("téléchargement impossible (code ${conn.responseCode})")
            val total = conn.contentLengthLong
            val installer = c.packageManager.packageInstaller
            val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL)
                .apply { setAppPackageName(c.packageName) }
            val sessionId = installer.createSession(params)
            installer.openSession(sessionId).use { session ->
                session.openWrite("island.apk", 0, if (total > 0) total else -1).use { out ->
                    conn.inputStream.use { input ->
                        val buf = ByteArray(64 * 1024)
                        var done = 0L
                        while (true) {
                            val n = input.read(buf)
                            if (n < 0) break
                            out.write(buf, 0, n)
                            done += n
                            if (total > 0) state.value = UpdateState.Downloading((done * 100 / total).toInt())
                        }
                    }
                    session.fsync(out)
                }
                val callback = PendingIntent.getBroadcast(
                    c, sessionId,
                    Intent(c, InstallResultReceiver::class.java),
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE,
                )
                session.commit(callback.intentSender)
            }
        } finally {
            conn.disconnect()
        }
    }
}

/** Réponse d'Android pendant l'installation : on affiche l'écran de confirmation. */
class InstallResultReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, intent: Intent) {
        when (intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                @Suppress("DEPRECATION")
                val confirm = intent.getParcelableExtra<Intent>(Intent.EXTRA_INTENT) ?: return
                c.startActivity(confirm.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }
            PackageInstaller.STATUS_SUCCESS -> Updater.state.value = UpdateState.Idle
            else -> {
                val msg = intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE) ?: "installation annulée"
                Updater.state.value = UpdateState.Error(msg)
                Toast.makeText(c, "Mise à jour : $msg", Toast.LENGTH_LONG).show()
            }
        }
    }
}
