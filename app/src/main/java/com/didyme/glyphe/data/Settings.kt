package com.didyme.glyphe.data

import android.content.Context

/** Cinq réglages seulement : pas besoin de DataStore. */
class Settings(context: Context) {
    private val prefs = context.getSharedPreferences("glyphe", Context.MODE_PRIVATE)

    var engineId: String
        get() = prefs.getString("engine", "mlkit") ?: "mlkit"
        set(v) = prefs.edit().putString("engine", v).apply()

    var joinLines: Boolean
        get() = prefs.getBoolean("joinLines", true)
        set(v) = prefs.edit().putBoolean("joinLines", v).apply()

    /** La langue vers laquelle on traduit : celle de l'interface tant qu'on n'en a pas choisi une autre. */
    var target: String
        get() = prefs.getString("target", null) ?: com.didyme.glyphe.Lang.current
        set(v) = prefs.edit().putString("target", v).apply()

    /** La langue vers laquelle part un texte déjà écrit dans [target] : l'anglais, ou la dernière choisie. */
    var away: String
        get() = prefs.getString("away", null) ?: if (target == "en") "fr" else "en"
        set(v) = prefs.edit().putString("away", v).apply()

    /** Langue de l'interface : « auto » (celle du téléphone), « fr » ou « en ». */
    var uiLang: String
        get() = prefs.getString("uiLang", "auto") ?: "auto"
        set(v) = prefs.edit().putString("uiLang", v).apply()

}
