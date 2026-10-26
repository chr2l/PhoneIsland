package com.maitre.island

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow

/** Réglages persistants. La clé API reste sur le téléphone (SharedPreferences privées). */
object Prefs {
    const val DEFAULT_MODEL = "claude-sonnet-5-5"

    private fun sp(c: Context) = c.getSharedPreferences("island", Context.MODE_PRIVATE)

    /** Décalage vertical de l'île en dp, observé en direct par l'overlay. */
    val offsetDp = MutableStateFlow(6)

    fun load(c: Context) {
        offsetDp.value = sp(c).getInt("offset_dp", 6)
    }

    fun setOffset(c: Context, dp: Int) {
        offsetDp.value = dp
        sp(c).edit().putInt("offset_dp", dp).apply()
    }

    fun apiKey(c: Context): String = sp(c).getString("api_key", "") ?: ""
    fun setApiKey(c: Context, key: String) = sp(c).edit().putString("api_key", key.trim()).apply()

    fun model(c: Context): String = sp(c).getString("model", DEFAULT_MODEL) ?: DEFAULT_MODEL
    fun setModel(c: Context, model: String) =
        sp(c).edit().putString("model", model.trim().ifEmpty { DEFAULT_MODEL }).apply()
}
