package com.didyme.glyphe.live

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.text.TextUtils
import com.didyme.glyphe.text.Cjk
import com.didyme.glyphe.text.Quad
import com.didyme.glyphe.translate.Ink
import com.didyme.glyphe.translate.Passage
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min

/** La traduction d'un passage, prête à poser : une petite image et sa place à l'écran. */
class Plate(val passage: Passage, val bitmap: Bitmap, val x: Int, val y: Int) {
    val right get() = x + bitmap.width
    val bottom get() = y + bitmap.height
}

/**
 * Fabrique le calque posé sur l'autre appli.
 *
 * Android ne laisse les touchers traverser un calque que s'il reste un peu transparent (80 % au
 * plus) : l'original se verrait au travers. On connaît l'image qui est dessous, on calcule donc le
 * calque qui, une fois mélangé à elle, donne exactement ce qu'on veut voir :
 * `calque = (voulu − (1 − a) · dessous) / a`. Fond et encre sont ramenés dans ce que ce calcul
 * permet : un fond blanc devient gris clair, une couleur ne change presque pas.
 */
class Layer(private val opacity: Float) {
    private val paint = TextPaint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply { typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL) }
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)

    /** Une plaque par passage de [texts], sans qu'elles se recouvrent. [under] : l'écran tel qu'il a été lu. */
    fun plates(under: Bitmap, texts: List<Pair<Passage, String>>): List<Plate> {
        val spots = texts.map { spot(it.first, under) }
        // Une plaque peut s'étendre dans le vide à côté de son texte, jamais sur un autre.
        val taken = spots.map { it?.cover }.toMutableList()
        return texts.mapIndexedNotNull { i, (p, t) ->
            val s = spots[i] ?: return@mapIndexedNotNull null
            plate(under, p, t, s, taken.filterIndexed { k, _ -> k != i }.filterNotNull())?.also { taken[i] = Rect(it.x, it.y, it.right, it.bottom) }
        }
    }

    /** Où est vraiment le texte : la détection dessine des cadres bien plus grands que les lettres. */
    private class Spot(val cover: Rect, val size: Float, val paper: Int, val ink: Int)

    private fun spot(p: Passage, b: Bitmap): Spot? {
        val paper = paper(b, box(p.lines[0], b) ?: return null)
        val ink = Ink.ink(b, p.lines[0], paper)
        val far = max(24, distance(ink, paper) * 2 / 5)
        val all = Rect()
        val heights = ArrayList<Int>()
        for (q in p.lines) {
            val r = box(q, b) ?: continue
            val w = r.width()
            val px = IntArray(w * r.height()).also { b.getPixels(it, 0, w, r.left, r.top, w, r.height()) }
            val t = Rect(Int.MAX_VALUE, Int.MAX_VALUE, Int.MIN_VALUE, Int.MIN_VALUE)
            for (i in px.indices) if (distance(px[i], paper) > far) {
                val x = r.left + i % w; val y = r.top + i / w
                if (x < t.left) t.left = x
                if (x >= t.right) t.right = x + 1
                if (y < t.top) t.top = y
                if (y >= t.bottom) t.bottom = y + 1
            }
            if (t.left > t.right || t.height() < r.height() / 4) t.set(r)
            heights += t.height()
            if (all.isEmpty) all.set(t) else all.union(t)
        }
        if (heights.isEmpty() || all.isEmpty) return null
        val h = heights.sorted()[heights.size / 2]
        val pad = max(3, (h * 0.18f).toInt())
        all.inset(-pad * 2, -pad)
        if (!all.intersect(0, 0, b.width, b.height)) return null
        // Un idéogramme occupe presque toute la hauteur du corps de la police, une lettre latine moins.
        return Spot(all, h / if (p.source.any(Cjk::isHan)) 0.92f else 0.85f, paper, ink)
    }

    private fun box(q: Quad, b: Bitmap): Rect? {
        val c = q.corners
        val r = Rect(c.minOf { it.x }.toInt(), c.minOf { it.y }.toInt(), c.maxOf { it.x }.toInt() + 1, c.maxOf { it.y }.toInt() + 1)
        return r.takeIf { it.intersect(0, 0, b.width, b.height) && it.width() > 3 && it.height() > 3 }
    }

    /** Le fond : la couleur la plus fréquente du cadre, les lettres en couvrant bien moins de la moitié. */
    private fun paper(b: Bitmap, r: Rect): Int {
        val count = HashMap<Int, IntArray>()
        for (y in r.top until r.bottom step 2) for (x in r.left until r.right step 2) {
            val c = b.getPixel(x, y)
            val n = count.getOrPut(c shr 3 and 0x1F1F1F) { IntArray(4) }
            n[0]++; n[1] += Color.red(c); n[2] += Color.green(c); n[3] += Color.blue(c)
        }
        val n = count.values.maxBy { it[0] }
        return Color.rgb(n[1] / n[0], n[2] / n[0], n[3] / n[0])
    }

    private fun distance(a: Int, b: Int) = max(abs(Color.red(a) - Color.red(b)), max(abs(Color.green(a) - Color.green(b)), abs(Color.blue(a) - Color.blue(b))))

    private fun plate(b: Bitmap, p: Passage, text: String, spot: Spot, others: List<Rect>): Plate? {
        if (text.isBlank()) return null
        val cover = spot.cover
        val h = spot.size
        val paper = spot.paper
        val ink = spot.ink

        // La place libre autour : le fond uni, jusqu'au texte voisin ou au bord.
        val margin = (h * 0.35f).toInt()
        fun free(r: Rect) = r.left >= margin && r.right <= b.width - margin && others.none { Rect.intersects(it, r) } && plain(b, r, paper)
        var left = cover.left
        while (free(Rect(left - STEP - margin / 2, cover.top, left, cover.bottom))) left -= STEP
        var right = cover.right
        while (free(Rect(right, cover.top, right + STEP + margin / 2, cover.bottom))) right += STEP
        val freeLeft = cover.left - left
        val freeRight = right - cover.right
        // Un texte centré (un bouton) reste centré, une valeur calée à droite reste à droite.
        val lefts = p.lines.map { it.tl.x }
        val align = when {
            p.lines.size > 1 && lefts.max() - lefts.min() < h * 0.5f -> Layout.Alignment.ALIGN_NORMAL
            freeLeft > h * 0.4f && abs(freeLeft - freeRight) < 0.2f * max(freeLeft, freeRight) + h * 0.2f -> Layout.Alignment.ALIGN_CENTER
            freeLeft > 3 * (freeRight + h) -> Layout.Alignment.ALIGN_OPPOSITE
            else -> Layout.Alignment.ALIGN_NORMAL
        }
        val box = Rect(cover)
        when (align) {
            Layout.Alignment.ALIGN_CENTER -> min(freeLeft, freeRight).let { box.left -= it; box.right += it }
            Layout.Alignment.ALIGN_OPPOSITE -> box.left = left
            else -> box.right = right
        }
        val room = (h * 0.9f).toInt()
        while (cover.top - box.top < room && box.top > 0 && others.none { Rect.intersects(it, Rect(box.left, box.top - 5, box.right, box.top)) } && plain(b, Rect(box.left, box.top - 4, box.right, box.top), paper)) box.top -= 2
        while (box.bottom - cover.bottom < room && box.bottom < b.height && others.none { Rect.intersects(it, Rect(box.left, box.bottom, box.right, box.bottom + 5)) } && plain(b, Rect(box.left, box.bottom, box.right, box.bottom + 4), paper)) box.bottom += 2

        val pad = max(3, (h * 0.16f).toInt())
        val layout = fit(text.trim(), box.width() - 2 * pad, cover.height(), box.height(), h, max(h * 0.55f, 18f), align)
        val textW = (0 until layout.lineCount).maxOf { ceil(layout.getLineWidth(it)).toInt() } + 2 * pad
        val textL = when (align) {
            Layout.Alignment.ALIGN_CENTER -> box.centerX() - textW / 2
            Layout.Alignment.ALIGN_OPPOSITE -> box.right - textW
            else -> box.left
        }
        // Le texte reste à la hauteur de l'original, et glisse s'il déborderait de la place libre.
        val top = (cover.centerY() - layout.height / 2).coerceIn(box.top, max(box.top, box.bottom - layout.height))
        val r = Rect(min(cover.left, textL), min(cover.top, top), max(cover.right, textL + textW), max(cover.bottom, top + layout.height))
        if (!r.intersect(0, 0, b.width, b.height)) return null

        val w = r.width()
        val hh = r.height()
        val under = IntArray(w * hh).also { b.getPixels(it, 0, w, r.left, r.top, w, hh) }
        val lo = intArrayOf(255, 255, 255)
        val hi = IntArray(3)
        for (c in under) for (z in 0..2) { val v = c shr (16 - 8 * z) and 255; if (v < lo[z]) lo[z] = v; if (v > hi[z]) hi[z] = v }
        val out = Bitmap.createBitmap(w, hh, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        fill.color = reachable(paper, lo, hi, opacity)
        layout.paint.color = reachable(ink, lo, hi, opacity)
        canvas.drawRoundRect(RectF(0f, 0f, w.toFloat(), hh.toFloat()), h * 0.2f, h * 0.2f, fill)
        canvas.save()
        canvas.translate((box.left + pad - r.left).toFloat(), (top - r.top).toFloat())
        layout.draw(canvas)
        canvas.restore()
        val px = IntArray(w * hh).also { out.getPixels(it, 0, w, 0, 0, w, hh) }
        for (i in px.indices) px[i] = compensate(px[i], under[i], opacity)
        out.setPixels(px, 0, w, 0, 0, w, hh)
        return Plate(p, out, r.left, r.top)
    }

    /**
     * La plus grande taille, au plus [size], qui fait tenir [text] : d'abord dans la hauteur de
     * l'original ([height]), et en prenant la place libre ([maxHeight]) plutôt que de trop rapetisser.
     */
    private fun fit(text: String, width: Int, height: Int, maxHeight: Int, size: Float, least: Float, align: Layout.Alignment): StaticLayout {
        val w = width.coerceAtLeast(8)
        paint.textSize = 100f
        val widest = Cjk.tokens(text).maxOfOrNull { paint.measureText(it) } ?: 0f
        fun at(s: Float, lines: Int = Int.MAX_VALUE): StaticLayout {
            paint.textSize = s
            return StaticLayout.Builder.obtain(text, 0, text.length, TextPaint(paint), w)
                .setAlignment(align).setIncludePad(false).setMaxLines(lines).setEllipsize(TextUtils.TruncateAt.END).build()
        }
        var s = size
        while (s > least) {
            if (widest * s / 100f <= w) {
                val l = at(s)
                if (l.height <= if (s > size * 0.8f) height else maxHeight) return l
            }
            s *= 0.94f
        }
        val lines = (maxHeight / (least * 1.18f)).toInt().coerceAtLeast(1)
        return at(least, lines)
    }

    /** Tous les points de [r] ont-ils la couleur du fond ? */
    private fun plain(b: Bitmap, r: Rect, paper: Int): Boolean {
        if (r.left < 0 || r.top < 0 || r.right > b.width || r.bottom > b.height) return false
        var x = r.left
        while (x < r.right) {
            var y = r.top
            while (y < r.bottom) {
                if (distance(b.getPixel(x, y), paper) > 10) return false
                y += 3
            }
            x += 3
        }
        return true
    }

    companion object {
        private const val STEP = 8

        /** La couleur la plus proche de [c] que le calque peut donner partout au-dessus d'une image allant de [lo] à [hi]. */
        fun reachable(c: Int, lo: IntArray, hi: IntArray, a: Float): Int {
            fun ch(shift: Int, i: Int): Int {
                val least = ceil((1 - a) * hi[i]).toInt().coerceAtMost(255)
                val most = (255 * a + (1 - a) * lo[i]).toInt()
                return (c shr shift and 255).coerceIn(min(least, most), max(least, most)) shl shift
            }
            return (255 shl 24) or ch(16, 0) or ch(8, 1) or ch(0, 2)
        }

        /** Ce que l'écran montre là où le calque [plate] est posé à l'opacité [a] sur [under]. */
        fun shown(plate: Int, under: Int, a: Float): Int {
            val k = a * (plate ushr 24) / 255f
            fun ch(shift: Int) = (k * (plate shr shift and 255) + (1 - k) * (under shr shift and 255) + 0.5f).toInt().coerceIn(0, 255) shl shift
            return (255 shl 24) or ch(16) or ch(8) or ch(0)
        }

        /** Le point du calque qui, posé à l'opacité [a] sur [under], montre [wanted]. Les coins transparents le restent. */
        fun compensate(wanted: Int, under: Int, a: Float): Int {
            val alpha = wanted ushr 24
            if (alpha == 0) return 0
            fun ch(shift: Int) = (((wanted shr shift and 255) - (1 - a) * (under shr shift and 255)) / a + 0.5f).toInt().coerceIn(0, 255) shl shift
            return (alpha shl 24) or ch(16) or ch(8) or ch(0)
        }
    }
}
