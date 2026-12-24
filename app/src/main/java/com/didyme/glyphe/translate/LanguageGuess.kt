package com.didyme.glyphe.translate

import com.didyme.glyphe.text.Cjk

/**
 * Devine la langue d'un texte lu sur une image, sans modèle : mots outils les plus fréquents de
 * chaque langue, plus quelques lettres qui n'appartiennent qu'à une ou deux d'entre elles.
 *
 * Suffit pour choisir le sens de la traduction (l'utilisateur peut toujours corriger) et marche
 * pareil avec les deux moteurs de lecture : PaddleOCR ne donne aucune langue, ML Kit pas toujours.
 */
object LanguageGuess {
    private val STOP: Map<String, Set<String>> = mapOf(
        "fr" to "le la les un une des du de et est sont pas pour dans sur avec ce cette qui que ne au aux il elle nous vous ils en mais ou où plus par se son sa ses leur je tu y été être avoir fait très tout".words(),
        "en" to "the a an and is are was were be been of to in on for with that this it not you he she we they at by from or but have has had will would can there their which what all if do does your our".words(),
        "es" to "el la los las un una unos y es son no para en con por que del al se lo su sus como más pero está están muy ya también hay este esta usted ser fue sin sobre".words(),
        "de" to "der die das und ist sind nicht ein eine einen mit für auf den dem des zu im in von es sie wir ich auch sich bei aus nach wie oder aber noch nur wird werden kann über".words(),
        "it" to "il lo la gli le un una e è sono non per con di del della che si da in al alla dei delle questo questa come più ma anche ha hanno essere molto sul nel".words(),
        "pt" to "o a os as um uma e é são não para com de do da dos das que em no na por se mais mas como ao seu sua também foi muito pelo pela isso este esta".words(),
        "nl" to "de het een en is zijn niet van voor met op in te dat die er dit ook aan als bij maar om naar of uit wat wordt worden kan je we hij zij ze ik".words(),
        "pl" to "i w na z do nie jest to się że jak ale o od po dla są czy tak co przez jego jej już tylko może być był było oraz który która które".words(),
        "cs" to "a v na je se že s z do to jsou není jak ale o od po pro by jsem jeho její už jen může být byl bylo který která které také tak aby nebo".words(),
        "sk" to "a v na je sa si že s z zo do to sú nie ako ale o od po pre pri by som jeho jej už len môže byť bol bola bolo ktorý ktorá ktoré tiež tak aby alebo".words(),
    )

    /** Lettres propres à une langue (ou presque) : un indice fort même sur deux ou trois mots. */
    private val LETTERS: Map<Char, String> = buildMap {
        "çœ".forEach { put(it, "fr") }
        "ñ¿¡".forEach { put(it, "es") }
        "ß".forEach { put(it, "de") }
        "ãõ".forEach { put(it, "pt") }
        "łąęśźżń".forEach { put(it, "pl") }
        "řěů".forEach { put(it, "cs") }
        "ľĺŕ".forEach { put(it, "sk") }
    }

    /**
     * La langue la plus probable parmi [Languages.READABLE], ou `null` si le texte ne dit rien
     * (chiffres, noms propres, un seul mot inconnu). [hint] (la langue que ML Kit a cru voir)
     * départage les cas douteux.
     */
    fun guess(text: String, hint: String? = null): String? {
        if (Cjk.isChinese(text)) return "zh"
        val score = HashMap<String, Float>()
        val tokens = text.lowercase().split(Regex("[^\\p{L}']+")).flatMap { it.split('\'', '’') }.filter { it.isNotEmpty() }
        for (t in tokens) {
            val hits = STOP.filterValues { t in it }.keys
            // Un mot outil commun à plusieurs langues (« de », « in ») compte moins.
            for (l in hits) score[l] = (score[l] ?: 0f) + 1f / hits.size
        }
        for (c in text.lowercase()) LETTERS[c]?.let { score[it] = (score[it] ?: 0f) + 1.5f }
        if (hint != null && hint in Languages.READABLE) score[hint] = (score[hint] ?: 0f) + 0.75f
        val best = score.maxByOrNull { it.value } ?: return null
        return best.key.takeIf { best.value >= 1f }
    }

    /** Le texte contient-il quelque chose à traduire (des lettres, pas seulement des chiffres et signes) ? */
    fun hasWords(text: String) = text.count { it.isLetter() } >= 2 || text.any(Cjk::isHan)

    private fun String.words() = split(' ').filter { it.isNotEmpty() }.toSet()
}
