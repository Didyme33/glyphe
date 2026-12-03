package com.didyme.glyphe.data

import android.content.Context

/** Trois réglages seulement : pas besoin de DataStore. */
class Settings(context: Context) {
    private val prefs = context.getSharedPreferences("glyphe", Context.MODE_PRIVATE)

    var engineId: String
        get() = prefs.getString("engine", "mlkit") ?: "mlkit"
        set(v) = prefs.edit().putString("engine", v).apply()

    var joinLines: Boolean
        get() = prefs.getBoolean("joinLines", true)
        set(v) = prefs.edit().putBoolean("joinLines", v).apply()

    /** La langue vers laquelle on traduit (le français tant qu'on n'en a pas choisi une autre). */
    var target: String
        get() = prefs.getString("target", "fr") ?: "fr"
        set(v) = prefs.edit().putString("target", v).apply()

    /** La sélection se traduit avec Gemma si on l a choisi (Bergamot par défaut). L image reste sur Bergamot. */
    var translateGemma: Boolean
        get() = prefs.getBoolean("translateGemma", false)
        set(v) = prefs.edit().putBoolean("translateGemma", v).apply()
}
