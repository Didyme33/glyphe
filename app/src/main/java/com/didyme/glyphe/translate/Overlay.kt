package com.didyme.glyphe.translate

import com.didyme.glyphe.text.Quad
import com.didyme.glyphe.text.Selection
import com.didyme.glyphe.text.TextLayout

/**
 * Un passage à traduire : un bloc de l'image (un paragraphe, une étiquette), réduit à la
 * sélection. On traduit bloc par bloc — une phrase ne traverse pas deux colonnes — et la
 * traduction est ensuite reposée sur les lignes que le bloc occupait.
 */
data class Passage(
    val block: Int,
    /** Le texte du bloc, lignes fusionnées et césures recollées : ce que lit le traducteur. */
    val source: String,
    /** Le cadre de chaque ligne touchée (du premier au dernier mot sélectionné de la ligne). */
    val lines: List<Quad>,
    /** Le nombre de signes de chaque ligne dans l'original : la place qu'elle offre. */
    val lineChars: List<Int>,
)

/** Une ligne de traduction posée sur l'image, à la place d'une ligne de l'original. */
data class OverlayLine(val quad: Quad, val text: String)

object Overlay {
    /** Les passages de [sel] (toute l'image si `null`), bloc par bloc, dans l'ordre de lecture. */
    fun passages(layout: TextLayout, sel: Selection? = null): List<Passage> {
        val range = sel ?: layout.all ?: return emptyList()
        val out = ArrayList<Passage>()
        var i = range.start
        while (i <= range.end) {
            val block = layout.words[i].block
            var j = i
            while (j + 1 <= range.end && layout.words[j + 1].block == block) j++
            val quads = ArrayList<Quad>()
            val chars = ArrayList<Int>()
            var a = i
            while (a <= j) {
                val line = layout.words[a].line
                var b = a
                while (b + 1 <= j && layout.words[b + 1].line == line) b++
                quads += Quad.span(layout.words[a].quad, layout.words[b].quad)
                chars += (a..b).sumOf { layout.words[it].text.length } + (b - a)
                a = b + 1
            }
            out += Passage(block, layout.text(Selection(i, j), joinLines = true), quads, chars)
            i = j + 1
        }
        return out
    }

    /**
     * Habille [words] dans des lignes de largeurs [caps] (dans l'unité de [measure]), mot après
     * mot, en passant à la ligne suivante quand le mot ne tient plus. `null` si le texte déborde
     * de la dernière ligne. Les lignes en trop restent vides.
     */
    fun wrap(words: List<String>, caps: List<Float>, measure: (String) -> Float): List<String>? {
        val out = MutableList(caps.size) { "" }
        var k = 0
        for (w in words) {
            while (true) {
                if (k >= caps.size) return null
                val next = if (out[k].isEmpty()) w else out[k] + " " + w
                if (measure(next) <= caps[k]) { out[k] = next; break }
                if (out[k].isEmpty()) return null // un seul mot trop large pour la ligne
                k++
            }
        }
        return out
    }

    /**
     * Répartit [translation] sur les lignes du passage, en proportion de la place que chaque
     * ligne avait dans l'original : une traduction plus longue se tasse un peu partout plutôt
     * que de déborder sur la dernière ligne. Un mot n'est jamais coupé.
     */
    fun distribute(p: Passage, translation: String): List<OverlayLine> {
        val words = translation.split(Regex("\\s+")).filter { it.isNotEmpty() }
        val n = p.lines.size
        if (n == 0) return emptyList()
        if (n == 1 || words.isEmpty()) return p.lines.mapIndexed { k, q -> OverlayLine(q, if (k == 0) words.joinToString(" ") else "") }

        val cap = p.lineChars.map { it.coerceAtLeast(1).toFloat() }
        val totalCap = cap.sum()
        val totalLen = words.sumOf { it.length } + (words.size - 1).toFloat()
        // Fin de chaque ligne, en signes de la traduction. Plus courte que l'original, elle remplit
        // les lignes du haut à leur place d'origine (les dernières restent vides) ; plus longue, elle
        // se répartit en proportion.
        val span = maxOf(totalLen, totalCap)
        val ends = FloatArray(n)
        var acc = 0f
        for (k in 0 until n) { acc += cap[k]; ends[k] = span * acc / totalCap }

        val per = List(n) { ArrayList<String>() }
        var pos = 0f
        var line = 0
        for (w in words) {
            val mid = pos + w.length / 2f
            while (line < n - 1 && mid > ends[line]) line++
            per[line] += w
            pos += w.length + 1
        }
        return p.lines.mapIndexed { k, q -> OverlayLine(q, per[k].joinToString(" ")) }
    }
}
