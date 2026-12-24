package com.didyme.glyphe.data

import android.content.Context

/** Quelques réglages seulement : pas besoin de DataStore. */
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

    /** « Traduire un écran » : la langue de l'appli à lire, et celle vers laquelle la traduire. */
    var liveSrc: String
        get() = prefs.getString("liveSrc", null) ?: if (target == "zh") "en" else "zh"
        set(v) = prefs.edit().putString("liveSrc", v).apply()

    var liveTgt: String
        get() = prefs.getString("liveTgt", null) ?: target
        set(v) = prefs.edit().putString("liveTgt", v).apply()

    /** Gemma affine la traduction de l'écran quand il s'arrête. */
    var liveGemma: Boolean
        get() = prefs.getBoolean("liveGemma", false)
        set(v) = prefs.edit().putBoolean("liveGemma", v).apply()

    /** Langue de l'interface : « auto » (celle du téléphone), « fr » ou « en ». */
    var uiLang: String
        get() = prefs.getString("uiLang", "auto") ?: "auto"
        set(v) = prefs.edit().putString("uiLang", v).apply()

}
