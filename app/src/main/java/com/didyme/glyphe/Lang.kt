package com.didyme.glyphe

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.util.Locale

/**
 * La langue de l'interface : français si le téléphone est en français, anglais sinon.
 * Le choix peut être forcé dans l'écran Moteur.
 *
 * Les textes sont écrits sur place, dans les deux langues, par [L] : l'interface est
 * petite, et un texte se lit mieux à côté du code qui l'affiche que dans un fichier de
 * ressources. [current] est un état Compose : changer de langue redessine l'écran tout de
 * suite, sans recréer l'activité. Le ViewModel lit la même valeur pour ses messages.
 */
object Lang {
    /** Ce que l'utilisateur a choisi : suivre le système, ou forcer une langue. */
    enum class Choice(val code: String) { AUTO("auto"), FR("fr"), EN("en") }

    var choice by mutableStateOf(Choice.AUTO)
        private set

    /** La langue effective : « fr » ou « en ». */
    val current: String get() = when (choice) {
        Choice.FR -> "fr"
        Choice.EN -> "en"
        Choice.AUTO -> system()
    }

    val french: Boolean get() = current == "fr"

    fun set(c: Choice) { choice = c }

    fun system(): String = if (Locale.getDefault().language == "fr") "fr" else "en"

    /** La locale des nombres (« 1,5 Go » ou « 1.5 GB »). */
    val locale: Locale get() = if (french) Locale.FRANCE else Locale.US

    fun parse(code: String?): Choice = Choice.entries.firstOrNull { it.code == code } ?: Choice.AUTO
}

/** Le texte dans la langue de l'interface. */
fun L(fr: String, en: String): String = if (Lang.french) fr else en

/** « 1 mot », « 3 mots » / « 1 word », « 3 words » : le pluriel en « s » vaut pour les deux langues ici. */
fun plural(n: Int, fr: String, en: String) = L(fr, en).let { if (n == 1) "1 $it" else "$n ${it}s" }
