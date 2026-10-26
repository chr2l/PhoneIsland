package com.maitre.island.clauwn

import android.graphics.Bitmap
import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL

/** Appel minimal à l'API Messages d'Anthropic, sans dépendance externe. */
object ClaudeClient {
    private const val ENDPOINT = "https://api.anthropic.com/v1/messages"
    private const val MAX_EDGE = 1568 // au-delà, l'API redimensionne de toute façon

    private const val SYSTEM = """Tu es ClauWn, l'assistant intégré à la Dynamic Island d'un téléphone Android.
On te montre une capture (ou une partie) de l'écran de l'utilisateur, parfois avec le texte détecté à l'écran.
Réponds en français, de façon courte et directement utile : l'utilisateur lit ta réponse dans une petite bulle.
Si on te demande une action (répondre à un message, traduire, résumer, extraire une info), donne directement le résultat prêt à copier."""

    suspend fun ask(
        apiKey: String,
        model: String,
        prompt: String,
        image: Bitmap?,
        screenText: String?,
    ): String = withContext(Dispatchers.IO) {
        require(apiKey.isNotBlank()) { "Ajoute ta clé API Claude dans l'appli Island." }

        val content = JSONArray()
        image?.let {
            content.put(JSONObject()
                .put("type", "image")
                .put("source", JSONObject()
                    .put("type", "base64")
                    .put("media_type", "image/jpeg")
                    .put("data", encode(it))))
        }
        val text = buildString {
            append(prompt.ifBlank { "Qu'est-ce que je vois ici ? Explique-le et propose ce que je peux faire." })
            if (!screenText.isNullOrBlank()) {
                append("\n\n<texte_ecran>\n").append(screenText).append("\n</texte_ecran>")
            }
        }
        content.put(JSONObject().put("type", "text").put("text", text))

        val body = JSONObject()
            .put("model", model)
            .put("max_tokens", 1024)
            .put("system", SYSTEM)
            .put("messages", JSONArray().put(JSONObject().put("role", "user").put("content", content)))

        val conn = (URL(ENDPOINT).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 15_000
            readTimeout = 60_000
            doOutput = true
            setRequestProperty("content-type", "application/json")
            setRequestProperty("x-api-key", apiKey)
            setRequestProperty("anthropic-version", "2023-06-01")
        }
        try {
            conn.outputStream.use { it.write(body.toString().toByteArray()) }
            val ok = conn.responseCode in 200..299
            val raw = (if (ok) conn.inputStream else conn.errorStream).bufferedReader().use { it.readText() }
            val json = JSONObject(raw)
            if (!ok) {
                val msg = json.optJSONObject("error")?.optString("message") ?: raw
                error("Erreur ${conn.responseCode} : $msg")
            }
            val blocks = json.getJSONArray("content")
            (0 until blocks.length())
                .map { blocks.getJSONObject(it) }
                .filter { it.optString("type") == "text" }
                .joinToString("\n") { it.getString("text") }
                .trim()
        } finally {
            conn.disconnect()
        }
    }

    private fun encode(src: Bitmap): String {
        val scale = MAX_EDGE.toFloat() / maxOf(src.width, src.height)
        val bmp = if (scale < 1f) {
            Bitmap.createScaledBitmap(src, (src.width * scale).toInt(), (src.height * scale).toInt(), true)
        } else src
        val out = ByteArrayOutputStream()
        bmp.compress(Bitmap.CompressFormat.JPEG, 85, out)
        return Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
    }
}
