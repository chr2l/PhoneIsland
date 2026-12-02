package com.maitre.island

import android.content.Context
import android.net.Uri
import org.json.JSONObject

/**
 * Sauvegarde et restauration de tous les réglages de l'île dans un fichier .json
 * (choisi par l'utilisateur : Téléchargements, Drive…). Pratique avant de réinstaller.
 */
object SettingsBackup {
    private const val VERSION = 1

    fun export(c: Context, uri: Uri): Boolean = runCatching {
        val prefs = JSONObject()
        c.getSharedPreferences("island", Context.MODE_PRIVATE).all.forEach { (k, v) ->
            val o = when (v) {
                is Boolean -> JSONObject().put("t", "b").put("v", v)
                is Int -> JSONObject().put("t", "i").put("v", v)
                is Long -> JSONObject().put("t", "l").put("v", v)
                is Float -> JSONObject().put("t", "f").put("v", v.toDouble())
                is String -> JSONObject().put("t", "s").put("v", v)
                is Set<*> -> JSONObject().put("t", "ss").put("v", org.json.JSONArray(v.map { it.toString() }))
                else -> null
            }
            if (o != null) prefs.put(k, o)
        }
        val root = JSONObject().put("app", "island").put("version", VERSION).put("prefs", prefs)
        c.contentResolver.openOutputStream(uri, "wt")!!.use { it.write(root.toString(2).toByteArray()) }
    }.isSuccess

    /** Remplace les réglages actuels par ceux du fichier. Faux si le fichier n'est pas une sauvegarde d'Island. */
    fun import(c: Context, uri: Uri): Boolean = runCatching {
        val text = c.contentResolver.openInputStream(uri)!!.use { it.readBytes().toString(Charsets.UTF_8) }
        val root = JSONObject(text)
        require(root.optString("app") == "island")
        val prefs = root.getJSONObject("prefs")
        val e = c.getSharedPreferences("island", Context.MODE_PRIVATE).edit().clear()
        prefs.keys().forEach { k ->
            val o = prefs.getJSONObject(k)
            when (o.getString("t")) {
                "b" -> e.putBoolean(k, o.getBoolean("v"))
                "i" -> e.putInt(k, o.getInt("v"))
                "l" -> e.putLong(k, o.getLong("v"))
                "f" -> e.putFloat(k, o.getDouble("v").toFloat())
                "s" -> e.putString(k, o.getString("v"))
                "ss" -> {
                    val a = o.getJSONArray("v")
                    e.putStringSet(k, (0 until a.length()).map { a.getString(it) }.toSet())
                }
            }
        }
        e.commit()
        Prefs.load(c)
    }.isSuccess
}
