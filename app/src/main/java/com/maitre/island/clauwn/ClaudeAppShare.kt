package com.maitre.island.clauwn

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import androidx.core.content.FileProvider
import java.io.File

/**
 * Envoie la capture à l'appli Claude installée sur le téléphone (ton compte habituel,
 * pas besoin de clé API). Si l'appli n'est pas là, on ouvre le menu de partage Android.
 */
object ClaudeAppShare {
    const val CLAUDE_PACKAGE = "com.anthropic.claude"

    fun isInstalled(context: Context): Boolean =
        context.packageManager.getLaunchIntentForPackage(CLAUDE_PACKAGE) != null

    fun share(context: Context, image: Bitmap, prompt: String) {
        val dir = File(context.cacheDir, "shots").apply { mkdirs() }
        val file = File(dir, "clauwn.jpg")
        file.outputStream().use { image.compress(Bitmap.CompressFormat.JPEG, 90, it) }
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", file)

        val text = prompt.ifBlank { "Qu'est-ce que je vois ici ? Explique-le et propose ce que je peux faire." }
        // Certaines applis ignorent le texte joint à une image : on le met aussi dans le presse-papiers.
        context.getSystemService(ClipboardManager::class.java)
            .setPrimaryClip(ClipData.newPlainText("ClauWn", text))

        val send = Intent(Intent.ACTION_SEND).apply {
            type = "image/jpeg"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_TEXT, text)
            clipData = ClipData.newRawUri("ClauWn", uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        try {
            context.startActivity(Intent(send).setPackage(CLAUDE_PACKAGE))
        } catch (e: ActivityNotFoundException) {
            context.startActivity(
                Intent.createChooser(send, "Envoyer à…").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        }
    }
}
