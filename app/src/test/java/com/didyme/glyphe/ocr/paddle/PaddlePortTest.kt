package com.didyme.glyphe.ocr.paddle

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.zip.GZIPInputStream
import kotlin.math.abs

/**
 * Le port Kotlin contre le prototype Python (`models-src/proto.py`), sur les sorties
 * **réelles** du modèle pour la page de test. Si l'un des deux change d'algorithme,
 * ces tests le disent.
 */
class PaddlePortTest {
    private fun res(name: String) = javaClass.classLoader!!.getResourceAsStream("fixtures/$name")!!

    private val expected by lazy {
        JSONObject(GZIPInputStream(res("page_expected.json.gz")).readBytes().toString(Charsets.UTF_8))
    }

    private val prob by lazy {
        val bytes = GZIPInputStream(res("page_prob.f32.gz")).readBytes()
        val fb = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN).asFloatBuffer()
        FloatArray(fb.remaining()).also { fb.get(it) }
    }

    @Test fun `la détection retrouve les mêmes lignes que le prototype, au demi-pixel près`() {
        val got = DbPostprocess.run(prob, 960, expected.getDouble("k").toFloat(), expected.getInt("w"), expected.getInt("h"))
        val want = expected.getJSONArray("boxes")
        assertEquals(want.length(), got.size)
        for (i in 0 until want.length()) {
            val w = want.getJSONObject(i)
            val q = w.getJSONArray("quad")
            val corners = got[i].quad.corners
            for (c in 0 until 4) {
                val p = q.getJSONArray(c)
                assertTrue("ligne $i coin $c : ${corners[c]} ≠ $p", abs(corners[c].x - p.getDouble(0)) < 0.5)
                assertTrue("ligne $i coin $c : ${corners[c]} ≠ $p", abs(corners[c].y - p.getDouble(1)) < 0.5)
            }
            assertEquals(w.getDouble("score"), got[i].score.toDouble(), 1e-3)
        }
    }

    @Test fun `le décodage CTC rend le même texte et les mêmes pas que le prototype`() {
        val charset = Ctc.charsetOf(res("latin_dict.txt").readBytes().toString(Charsets.UTF_8))
        assertEquals(504, charset.size)
        val recs = expected.getJSONArray("recs")
        for (i in 0 until recs.length()) {
            val r = recs.getJSONObject(i)
            val arr = r.getJSONArray("logits")
            val logits = FloatArray(arr.length()) { arr.getDouble(it).toFloat() }
            val d = Ctc(charset).decode(logits, r.getInt("T"), r.getInt("C"))
            assertEquals(r.getString("text"), d.text)
            val steps = r.getJSONArray("steps")
            assertEquals((0 until steps.length()).map { steps.getInt(it) }, d.steps.toList())
        }
    }
}

class TfliteLogTest {
    @Test fun `compte les nœuds confiés au délégué`() {
        val d = TfliteLog.delegation(listOf("Replacing 212 out of 316 node(s) with delegate (TfLiteGpuDelegateV2) node, yielding 3 partitions."))
        assertEquals("212/316 nœuds", d.describe())
        assertEquals("aucun nœud délégué (tout sur CPU)", TfliteLog.delegation(emptyList()).describe())
    }
}

class MergeRowsTest {
    private fun line(x0: Float, x1: Float, y: Float) =
        DetectedLine(com.didyme.glyphe.text.Quad.ofRect(x0, y, x1, y + 20f), 0.9f)

    @Test fun `les fragments d'une ligne sont recollés, pas les lignes voisines ni une colonne éloignée`() {
        val merged = DbPostprocess.mergeRows(listOf(
            line(0f, 100f, 0f), line(120f, 200f, 1f), // même ligne, blanc de 20 px = 1 hauteur
            line(0f, 180f, 30f),                        // ligne suivante
            line(300f, 400f, 0f),                       // colonne à 100 px = 5 hauteurs
        ))
        assertEquals(3, merged.size)
        val first = merged.minBy { it.quad.tl.x + it.quad.tl.y }
        assertEquals(0f, first.quad.tl.x, 0.01f)
        assertEquals(200f, first.quad.tr.x, 0.01f)
    }
}
