package com.didyme.glyphe.translate

import com.didyme.glyphe.Lang

/**
 * Les langues de la traduction : celles des modèles Bergamot de Réserve (les mêmes que Touche et
 * Verbatim). Toutes sont possibles en langue d'arrivée ; en langue de départ, seules comptent
 * celles que la lecture sait lire (alphabet latin : pas d'ukrainien ni de russe sur une image).
 */
object Languages {
    val ALL = listOf("fr", "en", "es", "de", "it", "pt", "nl", "pl", "cs", "uk", "ru")

    /** Lues par ML Kit et PaddleOCR (modèles latins). */
    val READABLE = listOf("fr", "en", "es", "de", "it", "pt", "nl", "pl", "cs")

    private val NAMES = mapOf(
        "fr" to "Français", "en" to "Anglais", "es" to "Espagnol", "de" to "Allemand", "it" to "Italien",
        "pt" to "Portugais", "nl" to "Néerlandais", "pl" to "Polonais", "cs" to "Tchèque",
        "uk" to "Ukrainien", "ru" to "Russe",
    )

    private val NAMES_EN = mapOf(
        "fr" to "French", "en" to "English", "es" to "Spanish", "de" to "German", "it" to "Italian",
        "pt" to "Portuguese", "nl" to "Dutch", "pl" to "Polish", "cs" to "Czech",
        "uk" to "Ukrainian", "ru" to "Russian",
    )

    /** Le nom dans la langue de l'interface. */
    fun name(code: String) = (if (Lang.french) NAMES else NAMES_EN)[code] ?: code.uppercase()

    /** Le nom en français, quelle que soit l'interface : pour la consigne donnée à Gemma. */
    fun nameFr(code: String) = NAMES[code] ?: code.uppercase()

    /** « de l'anglais vers le français » / « English to French » */
    fun pair(src: String, tgt: String) =
        if (Lang.french) "${from(src)} vers ${to(tgt)}" else "${name(src)} to ${name(tgt)}"

    private fun article(code: String) = if (nameFr(code).first().lowercaseChar() in "aeiouy") "l’" else "le "
    private fun from(code: String) = nameFr(code).lowercase().let { if (article(code) == "l’") "de l’$it" else "du $it" }
    private fun to(code: String) = nameFr(code).lowercase().let { "${article(code)}$it" }
}
