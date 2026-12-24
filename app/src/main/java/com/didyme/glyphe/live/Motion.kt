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

    /** Un nouveau relevé ([COLS] × [ROWS] points). Rend les cases qui viennent de changer, ou `null`. */
    fun feed(samples: ByteArray, now: Long): BooleanArray? {
        require(samples.size == COLS * ROWS)
        val before = last
        last = samples
        val changed = BooleanArray(TILES)
        if (before == null) changed.fill(true) else {
            val n = IntArray(TILES)
            for (i in samples.indices) {
                if (abs((samples[i].toInt() and 255) - (before[i].toInt() and 255)) > 10) n[i / COLS / TILE_H * ACROSS + i % COLS / TILE_W]++
            }
            for (t in n.indices) changed[t] = n[t] >= if (noise[t] >= 2) TILE_W * TILE_H * 3 / 10 else 2
        }
        if (changed.none { it }) return null
        if (dirty.none { it }) firstDirtyAt = now
        for (t in changed.indices) if (changed[t]) { dirty[t] = true; movedAt[t] = now }
        return changed
    }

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
    fun reset() { last = null; dirty.fill(true); movedAt.fill(0); noise.fill(0); firstDirtyAt = 0; lastReadAt = Long.MIN_VALUE / 2 }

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
