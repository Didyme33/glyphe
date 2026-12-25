package com.didyme.glyphe.live

import com.didyme.glyphe.text.Quad
import kotlin.math.abs

/**
 * Ce qui bouge à l'écran, vu sur une grille de points relevés dix fois par seconde. L'écran est
 * partagé en cases : la traduction posée sur une case qui change est retirée tout de suite, et on
 * ne relit que lorsque les cases touchées se sont calmées. Une case qui n'arrête pas de bouger
 * (vidéo, animation) n'empêche pas de lire le reste.
 */
class Motion {
    private var last: ByteArray? = null
    private val movedAt = LongArray(TILES)
    /** Changée depuis la dernière lecture. */
    private val dirty = BooleanArray(TILES)
    private var firstDirtyAt = 0L
    private var lastReadAt = Long.MIN_VALUE / 2
    /** Lectures de suite qui n'ont rien donné de neuf dans cette case : un curseur, une horloge. */
    private val noise = IntArray(TILES)
    private var reading = BooleanArray(TILES)
    /** Jusqu'à quand une case n'est pas regardée : Glyphe vient d'y poser ou d'y retirer quelque chose. */
    private val quiet = LongArray(TILES)
    /** Les points dont la valeur a été annoncée par [own], jusqu'à ce qu'on les ait revus. */
    private val mine = BooleanArray(COLS * ROWS)
    private var wrong = 0
    /** Les annonces ne tombent pas juste (le volet des notifications passe devant nos plaques) : on prend l'image telle qu'elle est. */
    private var trusting = false

    /** Un nouveau relevé ([COLS] × [ROWS] points). Rend les cases qui viennent de changer, ou `null`. */
    fun feed(samples: ByteArray, now: Long): BooleanArray? {
        require(samples.size == COLS * ROWS)
        val before = last
        if (before != null) hush(before, samples, now)
        last = samples
        val changed = BooleanArray(TILES)
        if (before == null) changed.fill(true) else {
            val n = IntArray(TILES)
            for (i in samples.indices) {
                if (abs((samples[i].toInt() and 255) - (before[i].toInt() and 255)) > 10) n[tile(i)]++
            }
            for (t in n.indices) changed[t] = n[t] >= if (noise[t] >= 2) TILE_W * TILE_H * 3 / 10 else 2
        }
        if (changed.none { it }) return null
        if (dirty.none { it }) firstDirtyAt = now
        for (t in changed.indices) if (changed[t]) { dirty[t] = true; movedAt[t] = now }
        return changed
    }

    /**
     * Écran entier partagé : ce que Glyphe pose est dans l'image. Les points [at] vont prendre les valeurs
     * [values] ; leurs cases ne sont comparées qu'une fois la chose faite, et à ces valeurs-là. Un vrai
     * changement survenu entre-temps se voit donc encore.
     */
    fun own(at: IntArray, values: ByteArray, now: Long, reread: Boolean) {
        val l = last ?: return
        for (k in at.indices) {
            val i = at[k]
            l[i] = values[k]
            mine[i] = true
            val t = tile(i)
            quiet[t] = now + SETTLE
            if (reread) { if (dirty.none { it }) firstDirtyAt = now; dirty[t] = true; movedAt[t] = now }
        }
    }

    /** Le temps que tout ce que Glyphe a posé soit à l'écran. */
    fun settled(now: Long) = quiet.all { now >= it }

    /** Garde l'ancienne valeur des cases tues, et vérifie que les annonces tombent juste. */
    private fun hush(before: ByteArray, samples: ByteArray, now: Long) {
        var told = 0; var off = 0; var rest = 0; var moved = 0
        for (i in samples.indices) {
            if (now < quiet[tile(i)]) { samples[i] = before[i]; continue }
            val far = abs((samples[i].toInt() and 255) - (before[i].toInt() and 255)) > 10
            if (mine[i]) { told++; if (far) off++ } else { rest++; if (far) moved++ }
        }
        if (told < 40) return
        // Tout est calme ailleurs, mais nos propres points ne sont pas ce qu'on attendait.
        if (off * 2 > told && moved * 50 < rest) { if (++wrong >= 2) trusting = true }
        else if (off * 10 < told) { wrong = 0; trusting = false }
        for (i in samples.indices) if (mine[i] && now >= quiet[tile(i)]) {
            mine[i] = false
            if (trusting) before[i] = samples[i]
        }
    }

    private fun tile(i: Int) = i / COLS / TILE_H * ACROSS + i % COLS / TILE_W

    private fun calm(t: Int, now: Long) = now - movedAt[t] >= CALM

    /** Est-ce le moment de lire ? */
    fun ready(now: Long): Boolean {
        val d = dirty.indices.filter { dirty[it] }
        if (d.isEmpty()) return false
        if (d.all { calm(it, now) }) return true
        return now - firstDirtyAt >= RESTLESS && now - lastReadAt >= RESTLESS && d.any { calm(it, now) }
    }

    /** On lit maintenant. Rend les cases touchées depuis la lecture précédente. */
    fun read(now: Long): BooleanArray {
        lastReadAt = now
        reading = dirty.copyOf()
        for (t in dirty.indices) if (calm(t, now)) dirty[t] = false
        firstDirtyAt = now
        return reading
    }

    /** La lecture est finie ; [same] : elle a rendu le même texte qu'avant. */
    fun done(same: Boolean) {
        for (t in noise.indices) if (reading[t]) noise[t] = if (same) noise[t] + 1 else 0
    }

    /** Tout relire (autre langue, écran tourné). */
    fun reset() { last = null; dirty.fill(true); movedAt.fill(0); noise.fill(0); quiet.fill(0); mine.fill(false); firstDirtyAt = 0; lastReadAt = Long.MIN_VALUE / 2 }

    /** Les cases qui bougent encore, ou qui ont changé depuis le début de la lecture. */
    fun unsettled(): BooleanArray = dirty.copyOf()

    companion object {
        const val COLS = 108
        const val ROWS = 240
        private const val TILE_W = 9
        private const val TILE_H = 10
        const val ACROSS = COLS / TILE_W
        const val DOWN = ROWS / TILE_H
        const val TILES = ACROSS * DOWN
        /** Une case immobile depuis ce temps est calme (ms). */
        const val CALM = 350L
        /** Entre un ordre d'affichage et l'image captée qui le montre (ms), avec de la marge. */
        const val SETTLE = 300L
        /** Au-delà, on lit le reste sans attendre une case qui bouge toujours (ms). */
        const val RESTLESS = 1500L

        /** Le cadre [l],[t],[r],[b] (en pixels d'une image [w] × [h]) touche-t-il une de ces cases ? */
        fun touches(tiles: BooleanArray, l: Float, t: Float, r: Float, b: Float, w: Int, h: Int): Boolean {
            val x0 = (l * ACROSS / w).toInt().coerceIn(0, ACROSS - 1)
            val x1 = (r * ACROSS / w).toInt().coerceIn(0, ACROSS - 1)
            val y0 = (t * DOWN / h).toInt().coerceIn(0, DOWN - 1)
            val y1 = (b * DOWN / h).toInt().coerceIn(0, DOWN - 1)
            for (y in y0..y1) for (x in x0..x1) if (tiles[y * ACROSS + x]) return true
            return false
        }

        fun touches(tiles: BooleanArray, q: Quad, w: Int, h: Int) = q.corners.let { c ->
            touches(tiles, c.minOf { it.x }, c.minOf { it.y }, c.maxOf { it.x }, c.maxOf { it.y }, w, h)
        }
    }
}
