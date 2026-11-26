package com.didyme.glyphe.translate

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Typeface
import com.didyme.glyphe.text.Pt
import com.didyme.glyphe.text.Quad
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.hypot

/** Une ligne de traduction prête à peindre : son cadre élargi, et les couleurs prises sur l'image. */
class PaintedLine(val quad: Quad, val cover: Quad, val text: String, val paper: Int, val ink: Int, val size: Float, val scaleX: Float)

/**
 * Peint la traduction par-dessus l'image, à la manière d'un correcteur liquide : chaque ligne
 * de l'original est recouverte de la couleur du papier autour d'elle, puis réécrite avec la
 * couleur de son encre. Les couleurs sont prises sur l'image même, ligne par ligne : un titre
 * blanc sur bandeau rouge reste blanc sur rouge.
 */
object Ink {
    /**
     * Prépare la peinture de chaque passage traduit. Un passage garde une seule taille de lettres :
     * la plus grande (au plus celle de l'original) qui fait tenir la traduction dans ses lignes,
     * habillée mot à mot ; une ligne peut se resserrer de 10 % au plus.
     */
    @Synchronized fun paint(bitmap: Bitmap, passages: List<Pair<Passage, String>>): List<PaintedLine> = passages.flatMap { (p, text) ->
        val (lines, size) = fitPassage(p, text)
        lines.map { l ->
            val cover = grow(l.quad, 0.22f, 0.30f)
            val paper = paper(bitmap, grow(l.quad, 0.38f, 0.45f))
            val w = l.quad.tl.distanceTo(l.quad.tr)
            measurePaint.textScaleX = 1f
            measurePaint.textSize = size
            val natural = if (l.text.isEmpty()) 0f else measurePaint.measureText(l.text)
            val sx = if (natural > w && natural > 0f) w / natural else 1f
            PaintedLine(l.quad, cover, l.text, paper, ink(bitmap, l.quad, paper), size, sx)
        }
    }

    /** Pour mesurer hors du fil principal ([textPaint] sert au dessin). */
    private val measurePaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply {
        typeface = Typeface.create("sans-serif", Typeface.NORMAL)
    }

    private fun fitPassage(p: Passage, text: String): Pair<List<OverlayLine>, Float> {
        val textPaint = measurePaint
        val words = text.split(Regex("\\s+")).filter { it.isNotEmpty() }
        val heights = p.lines.map { it.height }.sorted()
        val h = heights[heights.size / 2]
        textPaint.textScaleX = 1f
        textPaint.textSize = 100f
        val fm = textPaint.fontMetrics
        // Taille telle que les lettres (hampes et jambages compris) remplissent la hauteur de la ligne.
        val full = h * 100f / (fm.descent - fm.ascent) * 1.08f
        val caps = p.lines.map { it.tl.distanceTo(it.tr) / 0.9f }
        val cache = HashMap<String, Float>()
        fun at(f: Float): List<String>? = Overlay.wrap(words, caps) { s -> cache.getOrPut(s) { textPaint.measureText(s) } * full * f / 100f }
        textPaint.textSize = 100f
        at(1f)?.let { return p.lines.zip(it).map { (q, t) -> OverlayLine(q, t) } to full }
        var best: List<String>? = null
        var lo = 0.3f
        var hi = 1f
        repeat(10) {
            val mid = (lo + hi) / 2
            val r = at(mid)
            if (r != null) { best = r; lo = mid } else hi = mid
        }
        val fitted = best ?: return Overlay.distribute(p, text) to full * lo
        return p.lines.zip(fitted).map { (q, t) -> OverlayLine(q, t) } to full * lo
    }

    /** La couleur du papier : médiane des points pris sur un cadre un peu plus large que la ligne. */
    private fun paper(b: Bitmap, ring: Quad): Int {
        val px = ArrayList<Int>()
        val c = ring.corners
        for (s in 0 until 4) {
            val a = c[s]
            val z = c[(s + 1) % 4]
            for (k in 0 until 24) sample(b, a + (z - a) * (k / 24f))?.let { px += it }
        }
        if (px.isEmpty()) return 0xFFFFFFFF.toInt()
        return median(px)
    }

    /**
     * La couleur de l'encre : parmi les points de la ligne, ceux qui s'écartent le plus du papier
     * (les lettres). Si l'écart est trop faible (photo floue), noir ou blanc selon le papier.
     */
    private fun ink(b: Bitmap, q: Quad, paper: Int): Int {
        val px = ArrayList<Int>()
        for (i in 1..9) for (j in 1..40) {
            val u = j / 41f
            val v = i / 10f
            val top = q.tl + (q.tr - q.tl) * u
            val bottom = q.bl + (q.br - q.bl) * u
            sample(b, top + (bottom - top) * v)?.let { px += it }
        }
        val lp = luma(paper)
        val far = px.sortedByDescending { abs(luma(it) - lp) }.take((px.size / 10).coerceAtLeast(1))
        if (far.isEmpty()) return contrast(paper)
        val inkC = median(far)
        return if (abs(luma(inkC) - lp) < 60) contrast(paper) else inkC
    }

    private fun contrast(paper: Int) = if (luma(paper) > 128) 0xFF111111.toInt() else 0xFFF5F5F5.toInt()

    private fun sample(b: Bitmap, p: Pt): Int? {
        val x = p.x.toInt()
        val y = p.y.toInt()
        return if (x in 0 until b.width && y in 0 until b.height) b.getPixel(x, y) else null
    }

    private fun luma(c: Int) = (0.299f * ((c shr 16) and 255) + 0.587f * ((c shr 8) and 255) + 0.114f * (c and 255))

    private fun median(px: List<Int>): Int {
        fun ch(shift: Int) = px.map { (it shr shift) and 255 }.sorted()[px.size / 2]
        return (0xFF shl 24) or (ch(16) shl 16) or (ch(8) shl 8) or ch(0)
    }

    /** Élargit un cadre de [v] fois sa hauteur en haut et en bas, [h] fois sa hauteur à gauche et à droite. */
    fun grow(q: Quad, v: Float, h: Float): Quad {
        val height = q.height
        val down = unit(q.bl - q.tl, Pt(0f, 1f)) * (height * v)
        val right = unit(q.tr - q.tl, Pt(1f, 0f)) * (height * h)
        return Quad(q.tl - down - right, q.tr - down + right, q.br + down + right, q.bl + down - right)
    }

    private fun unit(p: Pt, fallback: Pt): Pt {
        val n = hypot(p.x, p.y)
        return if (n == 0f) fallback else p * (1f / n)
    }

    // --- Peinture -------------------------------------------------------------------------------

    private val paperPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply {
        typeface = Typeface.create("sans-serif", Typeface.NORMAL)
    }

    /** Peint [lines] dans le repère de l'image (le canevas porte déjà le zoom et le déplacement). */
    fun draw(canvas: Canvas, lines: List<PaintedLine>) {
        val path = Path()
        for (l in lines) {
            paperPaint.color = l.paper
            path.reset()
            l.cover.corners.let { c -> path.moveTo(c[0].x, c[0].y); for (k in 1..3) path.lineTo(c[k].x, c[k].y); path.close() }
            canvas.drawPath(path, paperPaint)
        }
        for (l in lines) if (l.text.isNotEmpty()) drawText(canvas, l)
    }

    private fun drawText(canvas: Canvas, l: PaintedLine) {
        val q = l.quad
        val h = q.height
        if (h <= 0f) return
        textPaint.color = l.ink
        textPaint.textSize = l.size
        textPaint.textScaleX = l.scaleX
        val m = textPaint.fontMetrics
        val baseline = (h - (m.descent - m.ascent)) / 2f - m.ascent
        canvas.save()
        canvas.translate(q.tl.x, q.tl.y)
        canvas.rotate(Math.toDegrees(atan2((q.tr.y - q.tl.y).toDouble(), (q.tr.x - q.tl.x).toDouble())).toFloat())
        canvas.drawText(l.text, 0f, baseline, textPaint)
        canvas.restore()
    }
}
