package com.didyme.glyphe.data

import android.content.Context

/** Deux réglages seulement : pas besoin de DataStore. */
class Settings(context: Context) {
    private val prefs = context.getSharedPreferences("glyphe", Context.MODE_PRIVATE)

    var engineId: String
        get() = prefs.getString("engine", "mlkit") ?: "mlkit"
        set(v) = prefs.edit().putString("engine", v).apply()

    var joinLines: Boolean
        get() = prefs.getBoolean("joinLines", true)
        set(v) = prefs.edit().putBoolean("joinLines", v).apply()
}
