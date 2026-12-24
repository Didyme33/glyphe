package com.didyme.glyphe.translate

/**
 * Un texte à traduire ligne par ligne, sans rien perdre de sa forme : les lignes vides, les retraits
 * et les espaces autour (« Remplacer » remet la traduction exactement à la place de l'original).
 */
class TextParts private constructor(private val parts: List<Part>) {
    /** [core] se traduit ; [before] et [after] (espaces, saut de ligne) sont rendus tels quels. */
    private class Part(val before: String, val core: String, val after: String)

    val sources: List<String> get() = parts.map { it.core }

    /** Le texte entier, avec [translated] à la place de [sources] (les premières seulement : la suite manque encore). */
    fun join(translated: List<String>): String = buildString {
        parts.zip(translated).forEach { (p, t) -> append(p.before).append(t).append(p.after) }
    }

    companion object {
        fun of(text: String): TextParts {
            val lines = text.split('\n').map { it.removeSuffix("\r") }
            val out = ArrayList<Part>()
            var i = 0
            while (i < lines.size) {
                val sb = StringBuilder(lines[i])
                // Un message coupé à largeur fixe : la phrase continue sur la ligne suivante.
                while (i + 1 < lines.size && wrapped(lines[i], lines[i + 1])) { i++; sb.append(' ').append(lines[i].trim()) }
                val s = sb.toString()
                val core = s.trim()
                val start = if (core.isEmpty()) s.length else s.indexOf(core)
                out += Part(s.substring(0, start), core, s.substring(start + core.length) + if (i + 1 < lines.size) "\n" else "")
                i++
            }
            return TextParts(out)
        }

        /** [a] est une ligne pleine qui ne finit pas sa phrase, et [b] la continue en minuscule. */
        private fun wrapped(a: String, b: String): Boolean {
            val end = a.trimEnd()
            return end.length in 50..100 && end.last().let { it.isLetterOrDigit() || it == ',' } &&
                b.isNotEmpty() && b.first().isLowerCase()
        }
    }
}
