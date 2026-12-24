package com.didyme.glyphe.translate

import android.content.res.AssetManager
import com.didyme.glyphe.text.Cjk
import kotlin.math.ln

/**
 * Reconnaît la langue d'un texte entier (sélection d'une autre appli, texte écrit ou collé), parmi
 * les 13 langues de la traduction. Le chinois se reconnaît à son écriture ; pour les autres, même méthode et mêmes profils que Verbatim : classifieur bayésien
 * naïf sur les n-grammes de lettres (1 à 3), 3000 par langue, comptés sur les phrases d'entraînement
 * de FLEURS (`assets/langid.txt`). Il distingue le russe de l'ukrainien et le slovaque du tchèque,
 * ce que les mots outils de [LanguageGuess] (pour les images, en alphabet latin) ne font pas.
 */
class TextLanguage(profiles: String) {
    private class Profile(val counts: HashMap<String, Int>, val total: Double)

    private val profiles: Map<String, Profile> = buildMap {
        var lang: String? = null
        var counts = HashMap<String, Int>()
        var total = 0.0
        fun close() { lang?.let { put(it, Profile(counts, total)) } }
        for (line in profiles.lineSequence()) {
            if (line.isEmpty()) continue
            val tab = line.lastIndexOf('\t')
            if (line[0] == '@') { close(); lang = line.substring(1, tab); counts = HashMap(); total = line.substring(tab + 1).toDouble() }
            else counts[line.substring(0, tab)] = line.substring(tab + 1).toInt()
        }
        close()
    }

    val langs: Set<String> get() = profiles.keys

    /**
     * La langue de [text]. Un texte assez long se reconnaît à ses lettres ; un mot ou deux, à ses
     * mots outils d'abord. `null` : rien à reconnaître (pas de lettres).
     */
    fun guess(text: String): String? {
        // Une longue sélection n'a pas besoin d'être lue en entier.
        val t = text.take(4000)
        if (Cjk.isChinese(t)) return "zh"
        val scores = scores(t)
        val best = scores.maxByOrNull { it.value } ?: return null
        val second = scores.filterKeys { it != best.key }.values.maxOrNull() ?: return best.key
        val clear = t.count { it.isLetter() } >= MIN_LETTERS && best.value - second >= CLEAR
        return if (clear) best.key else LanguageGuess.guess(t) ?: best.key
    }

    /** Log-vraisemblance par n-gramme de chaque langue ; vide sans lettres. */
    private fun scores(text: String): Map<String, Double> {
        val gs = grams(text)
        if (gs.isEmpty()) return emptyMap()
        return profiles.mapValues { (_, p) -> gs.sumOf { ln(((p.counts[it] ?: 0) + 0.5) / p.total) } / gs.size }
    }

    companion object {
        private const val MIN_LETTERS = 8
        /** Écart entre les deux premières langues en dessous duquel les mots outils ont leur mot à dire. */
        private const val CLEAR = 0.1

        /** Les n-grammes d'un texte, découpés comme `verbatim/bench-src/gen_langid.py`. */
        fun grams(text: String): List<String> {
            val sb = StringBuilder(" ")
            for (c in text.lowercase()) {
                if (c.isLetter() || c == '\'') sb.append(c) else if (sb.last() != ' ') sb.append(' ')
            }
            if (sb.last() != ' ') sb.append(' ')
            if (sb.length <= 1) return emptyList()
            val t = sb.toString()
            val out = ArrayList<String>(t.length * 3)
            for (n in 1..3) for (i in 0..t.length - n) t.substring(i, i + n).let { if (it.isNotBlank()) out += it }
            return out
        }

        /**
         * Le texte est-il dans une écriture qu'on sait traduire (latine, cyrillique ou chinoise) ? Le japonais,
         * l'arabe, le grec… ne le sont pas : mieux vaut le dire que de deviner n'importe quoi.
         */
        fun readable(text: String): Boolean {
            if (Cjk.isChinese(text)) return true
            var known = 0
            var other = 0
            for (c in text) if (c.isLetter()) when (Character.UnicodeScript.of(c.code)) {
                Character.UnicodeScript.LATIN, Character.UnicodeScript.CYRILLIC -> known++
                else -> other++
            }
            return known >= other
        }

        @Volatile private var instance: TextLanguage? = null
        fun get(assets: AssetManager): TextLanguage = instance ?: synchronized(this) {
            instance ?: TextLanguage(assets.open("langid.txt").bufferedReader().use { it.readText() }).also { instance = it }
        }
    }
}
