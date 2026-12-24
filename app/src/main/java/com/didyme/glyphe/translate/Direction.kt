package com.didyme.glyphe.translate

/**
 * Le sens de la traduction d'un texte. On lit dans sa langue ([home]) ; un texte déjà dans cette
 * langue part vers l'autre ([away] : l'anglais, ou la dernière langue choisie pour écrire à quelqu'un).
 */
data class Direction(val home: String, val away: String) {
    fun target(src: String): String = if (src != home) home else if (away != home) away else if (home == "en") "fr" else "en"

    /** L'utilisateur a choisi de traduire [src] vers [tgt] : on retient ce que ce choix dit. */
    fun chosen(src: String, tgt: String): Direction = if (src == home) copy(away = tgt) else copy(home = tgt)
}
