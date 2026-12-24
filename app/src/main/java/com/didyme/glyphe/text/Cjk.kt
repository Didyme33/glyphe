package com.didyme.glyphe.text

import java.lang.Character.UnicodeScript

/**
 * Le chinois s'écrit sans espaces : un caractère y tient lieu de mot, pour la sélection au doigt
 * comme pour passer à la ligne. Tout ce qui en découle (découper, recoller) est ici.
 */
object Cjk {
    /** Idéogramme (les plus rares, hors du plan de base, se reconnaissent à leur première moitié). */
    fun isHan(c: Char) = UnicodeScript.of(c.code) == UnicodeScript.HAN || c.code in 0xD840..0xD88F

    /** Caractère de pleine largeur : idéogramme, kana, ponctuation chinoise. */
    fun isWide(c: Char) = isHan(c) || c.code in 0x3000..0x30FF || c.code in 0xFF00..0xFFEF

    /** [a] puis [b] s'écrivent sans espace entre eux. */
    fun glued(a: String, b: String) = a.isNotEmpty() && b.isNotEmpty() && (isWide(a.last()) || a.last().isLowSurrogate() || isWide(b.first()))

    /** Est-ce du chinois ? Au moins un idéogramme pour cinq lettres (il vaut un mot), et pas de kana (japonais). */
    fun isChinese(text: String): Boolean {
        val han = text.count(::isHan)
        return han > 0 && han * 5 >= text.count { it.isLetter() } && text.none { it.code in 0x3041..0x30FA }
    }

    /** Les mots de [text] : ceux que séparent des espaces, et chaque caractère chinois, avec la ponctuation qui le suit. */
    fun tokens(text: String): List<String> {
        val out = ArrayList<String>()
        for (w in text.split(SPACES)) {
            var from = 0
            for (i in 1 until w.length) {
                val a = w[i - 1]
                val b = w[i]
                if (b.isLowSurrogate() || !(isWide(a) || a.isLowSurrogate() || isWide(b)) || b in CLOSING || a in OPENING) continue
                out += w.substring(from, i); from = i
            }
            if (from < w.length) out += w.substring(from)
        }
        return out
    }

    /** Recolle des mots : une espace, sauf autour d'un caractère chinois. */
    fun join(a: String, b: String) = if (a.isEmpty() || glued(a, b)) a + b else "$a $b"

    /** La longueur d'un texte en lettres latines : un idéogramme en vaut trois une fois traduit. */
    fun weight(text: String) = text.length + 2 * text.count(::isHan)

    /** La ponctuation latine que laisse un traducteur après un caractère chinois, en pleine largeur. */
    fun punctuate(text: String): String {
        val sb = StringBuilder(text)
        for (i in 1 until sb.length) if (isWide(sb[i - 1])) HALF.indexOf(sb[i]).takeIf { it >= 0 }?.let { sb[i] = FULL[it] }
        return sb.toString()
    }

    private const val HALF = ",!?;:"
    private const val FULL = "，！？；："
    private val SPACES = Regex("\\s+")
    private const val CLOSING = "，。！？；：、）】》」』”’…％,.!?;:)%"
    private const val OPENING = "（【《「『“‘("
}
