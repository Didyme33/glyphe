package com.didyme.glyphe.translate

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

    fun name(code: String) = NAMES[code] ?: code.uppercase()

    /** « de l'anglais vers le français » */
    fun pair(src: String, tgt: String) = "${from(src)} vers ${to(tgt)}"

    private fun article(code: String) = if (name(code).first().lowercaseChar() in "aeiouy") "l’" else "le "
    private fun from(code: String) = name(code).lowercase().let { if (article(code) == "l’") "de l’$it" else "du $it" }
    private fun to(code: String) = name(code).lowercase().let { "${article(code)}$it" }
}
