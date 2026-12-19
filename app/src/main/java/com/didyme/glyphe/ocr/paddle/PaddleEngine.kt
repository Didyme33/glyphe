package com.didyme.glyphe.ocr.paddle

import com.didyme.glyphe.L
import android.content.Context
import com.didyme.glyphe.L
import android.graphics.Bitmap
import com.didyme.glyphe.L
import android.os.Process
import com.didyme.glyphe.L
import android.os.SystemClock
import com.didyme.glyphe.L
import com.didyme.glyphe.ocr.OcrEngine
import com.didyme.glyphe.L
import com.didyme.glyphe.ocr.OcrRun
import com.didyme.glyphe.L
import com.didyme.glyphe.text.Blocks
import com.didyme.glyphe.L
import com.didyme.glyphe.text.Quad
import com.didyme.glyphe.L
import com.didyme.glyphe.text.TextLayoutBuilder
import com.didyme.glyphe.L
import kotlinx.coroutines.Dispatchers
import com.didyme.glyphe.L
import kotlinx.coroutines.sync.Mutex
import com.didyme.glyphe.L
import kotlinx.coroutines.sync.withLock
import com.didyme.glyphe.L
import kotlinx.coroutines.withContext
import com.didyme.glyphe.L
import org.tensorflow.lite.DataType
import com.didyme.glyphe.L
import org.tensorflow.lite.Interpreter
import com.didyme.glyphe.L
import java.io.FileInputStream
import com.didyme.glyphe.L
import java.nio.ByteBuffer
import com.didyme.glyphe.L
import java.nio.ByteOrder
import com.didyme.glyphe.L
import java.nio.MappedByteBuffer
import com.didyme.glyphe.L
import java.nio.channels.FileChannel
import com.didyme.glyphe.L
import kotlin.math.ceil
import com.didyme.glyphe.L
import kotlin.math.hypot
import com.didyme.glyphe.L
import kotlin.math.max
import com.didyme.glyphe.L
import kotlin.math.min
import com.didyme.glyphe.L
import kotlin.math.roundToInt

/**
 * PaddleOCR PP-OCRv5 — détection DBNet mobile + reconnaissance latine mobile (32 langues,
 * dont français, anglais, tchèque, allemand, polonais) — sur LiteRT.
 *
 * Modèles float32 sur le CPU, avec XNNPack sur 4 cœurs.
 *
 * Précision mesurée sur la page de test (`models-src/proto.py`) : 0,76 % d'erreur par
 * caractère. Les modèles sortent de `models-src/surgery2.py` (réécritures exactes).
 *
 * Le TPU a été essayé puis abandonné le 26/09/2026 : sur Pixel 9 (Tensor G4, Android 17),
 * NNAPI accepte le graphe mais le pilote `google-edgetpu` échoue à le compiler
 * (GENERAL_FAILURE), sans autre détail. Le GPU (délégué LiteRT) a été retiré ensuite :
 * nettement plus lent que le CPU sur ce même Pixel, d'après l'essai de l'utilisateur.
 */
class PaddleEngine(private val context: Context) : OcrEngine {
    // Identifiant inchangé depuis la 0.2 : le moteur choisi dans les réglages reste valide.
    override val id = "paddle-cpu"
    override val name = "PaddleOCR"
    override val description get() = L("PP-OCRv5 latin, 32 langues · CPU, 4 cœurs", "PP-OCRv5 Latin, 32 languages · CPU, 4 cores")

    private val mutex = Mutex()
    private var session: Session? = null

    private class Session(
        val det: Interpreter,
        val rec: Interpreter,
        val backend: String,
        val notes: List<String>,
        val loadMs: Long,
    )

    override suspend fun recognize(bitmap: Bitmap): OcrRun = withContext(Dispatchers.Default) {
        mutex.withLock {
            val stages = ArrayList<Pair<String, Long>>()
            val s = session ?: open().also {
                session = it
                stages += L("Chargement du modèle", "Model loading") to it.loadMs
            }
            val t0 = SystemClock.elapsedRealtime()
            val w = bitmap.width
            val h = bitmap.height
            val pixels = IntArray(w * h).also { bitmap.getPixels(it, 0, w, 0, 0, w, h) }
            val k = DET_SIZE.toFloat() / max(w, h)
            val detIn = detInput(bitmap, k)
            val t1 = SystemClock.elapsedRealtime()

            val prob = FloatArray(DET_SIZE * DET_SIZE)
            val detOut = ByteBuffer.allocateDirect(prob.size * 4).order(ByteOrder.nativeOrder())
            s.det.run(detIn, detOut)
            detOut.rewind()
            detOut.asFloatBuffer().get(prob)
            val t2 = SystemClock.elapsedRealtime()

            val lines = DbPostprocess.mergeRows(DbPostprocess.run(prob, DET_SIZE, k, w, h))
            val t3 = SystemClock.elapsedRealtime()

            val outShape = s.rec.getOutputTensor(0).shape() // [1, T, C]
            val steps = outShape[1]
            val classes = outShape[2]
            val ctc = Ctc(charset)
            val recIn = ByteBuffer.allocateDirect(REC_H * REC_W * 3 * 4).order(ByteOrder.nativeOrder())
            val recOut = ByteBuffer.allocateDirect(steps * classes * 4).order(ByteOrder.nativeOrder())
            val logits = FloatArray(steps * classes)
            val recognized = ArrayList<List<Pair<String, Quad>>>()
            var pieces = 0
            for (line in lines) {
                val words = ArrayList<Pair<String, Quad>>()
                for (piece in split(line.quad, pixels, w, h)) {
                    pieces++
                    val cropW = sampleLine(piece, pixels, w, h, recIn)
                    recOut.rewind()
                    s.rec.run(recIn, recOut)
                    recOut.rewind()
                    recOut.asFloatBuffer().get(logits)
                    val d = ctc.decode(logits, steps, classes)
                    words += Ctc.words(d, piece, REC_W.toFloat() / steps, cropW)
                }
                if (words.isNotEmpty()) recognized += words
            }
            val t4 = SystemClock.elapsedRealtime()

            val b = TextLayoutBuilder(w, h)
            for (block in Blocks.group(recognized)) b.reflowedBlock(block)
            val layout = b.build()
            val t5 = SystemClock.elapsedRealtime()

            stages += L("Prétraitement", "Preprocessing") to (t1 - t0)
            stages += L("Détection", "Detection") to (t2 - t1)
            stages += L("Découpe des lignes", "Line cropping") to (t3 - t2)
            stages += L("Reconnaissance ($pieces segments)", "Recognition ($pieces segments)") to (t4 - t3)
            stages += L("Mise en page", "Layout") to (t5 - t4)
            OcrRun(layout, id, s.backend, stages, s.notes)
        }
    }

    // ------------------------------------------------------------------ chargement

    private val charset by lazy {
        Ctc.charsetOf(context.assets.open("paddle/latin_dict.txt").readBytes().toString(Charsets.UTF_8))
    }

    private fun open(): Session {
        val t0 = SystemClock.elapsedRealtime()
        val detModel = map(DET_FP32)
        val recModel = map(REC_FP32)
        val before = TfliteLog.mark()
        val notes = ArrayList<String>()

        fun options() = Interpreter.Options().setNumThreads(4)

        val det: Interpreter
        val rec: Interpreter
        try {
            det = Interpreter(detModel, options())
            rec = try {
                Interpreter(recModel, options())
            } catch (e: Exception) {
                det.close()
                throw e
            }
        } catch (e: Exception) {
            val log = TfliteLog.since(before)
            throw IllegalStateException(
                (e.message ?: e.javaClass.simpleName) + log.joinToString("") { "\n$it" }
            )
        }
        // Formes fixes : on vérifie plutôt que de lire de travers un modèle remplacé.
        check(det.getInputTensor(0).shape().contentEquals(intArrayOf(1, DET_SIZE, DET_SIZE, 3))) { "entrée de détection inattendue" }
        check(rec.getInputTensor(0).shape().contentEquals(intArrayOf(1, REC_H, REC_W, 3))) { "entrée de reconnaissance inattendue" }
        check(det.getInputTensor(0).dataType() == DataType.FLOAT32) { "les modèles doivent avoir des entrées float" }

        val log = TfliteLog.since(before)
        notes += log
        val backend = "CPU · XNNPack · " + TfliteLog.delegation(log).describe()
        return Session(det, rec, backend, notes, SystemClock.elapsedRealtime() - t0)
    }

    private fun map(asset: String): MappedByteBuffer {
        val fd = context.assets.openFd(asset)
        FileInputStream(fd.fileDescriptor).use { input ->
            return input.channel.map(FileChannel.MapMode.READ_ONLY, fd.startOffset, fd.declaredLength)
        }
    }

    override fun close() {
        session?.let { s ->
            s.det.close()
            s.rec.close()
        }
        session = null
    }

    // ------------------------------------------------------------------ entrées

    /** L'image réduite (côté long 960), en BGR normalisé ImageNet, complétée de zéros. */
    private fun detInput(bitmap: Bitmap, k: Float): ByteBuffer {
        val nw = max(1, (bitmap.width * k).roundToInt())
        val nh = max(1, (bitmap.height * k).roundToInt())
        val small = Bitmap.createScaledBitmap(bitmap, nw, nh, true)
        val px = IntArray(nw * nh).also { small.getPixels(it, 0, nw, 0, 0, nw, nh) }
        if (small !== bitmap) small.recycle()
        // Rempli dans un tableau puis copié d'un bloc : un `put` par valeur coûte cher.
        val a = FloatArray(DET_SIZE * DET_SIZE * 3)
        for (y in 0 until nh) {
            var o = y * DET_SIZE * 3
            var i = y * nw
            for (x in 0 until nw) {
                val c = px[i++]
                a[o++] = ((c and 0xFF) / 255f - 0.485f) / 0.229f
                a[o++] = ((c shr 8 and 0xFF) / 255f - 0.456f) / 0.224f
                a[o++] = ((c shr 16 and 0xFF) / 255f - 0.406f) / 0.225f
            }
        }
        val buf = ByteBuffer.allocateDirect(a.size * 4).order(ByteOrder.nativeOrder())
        buf.asFloatBuffer().put(a)
        return buf
    }

    /**
     * Échantillonne la ligne en 48 px de haut, BGR normalisé [-1, 1], bilinéaire, dans [out].
     * La largeur utile est rendue ; le reste de l'entrée est rempli de zéros (le gris moyen).
     */
    private fun sampleLine(q: Quad, px: IntArray, w: Int, h: Int, out: ByteBuffer): Int {
        val top = hypot(q.tr.x - q.tl.x, q.tr.y - q.tl.y)
        val side = hypot(q.bl.x - q.tl.x, q.bl.y - q.tl.y)
        val cw = min(REC_W, max(1, (REC_H * top / max(side, 1f)).roundToInt()))
        out.rewind()
        val f = out.asFloatBuffer()
        for (yy in 0 until REC_H) {
            val v = if (REC_H == 1) 0f else yy / (REC_H - 1f)
            for (xx in 0 until REC_W) {
                if (xx >= cw) { f.put(0f); f.put(0f); f.put(0f); continue }
                val u = if (cw == 1) 0f else xx / (cw - 1f)
                val sx = (1 - v) * ((1 - u) * q.tl.x + u * q.tr.x) + v * ((1 - u) * q.bl.x + u * q.br.x)
                val sy = (1 - v) * ((1 - u) * q.tl.y + u * q.tr.y) + v * ((1 - u) * q.bl.y + u * q.br.y)
                val fx = sx.coerceIn(0f, w - 1.001f)
                val fy = sy.coerceIn(0f, h - 1.001f)
                val ix = fx.toInt()
                val iy = fy.toInt()
                val dx = fx - ix
                val dy = fy - iy
                val c00 = px[iy * w + ix]
                val c10 = px[iy * w + ix + 1]
                val c01 = px[(iy + 1) * w + ix]
                val c11 = px[(iy + 1) * w + ix + 1]
                val w00 = (1 - dx) * (1 - dy)
                val w10 = dx * (1 - dy)
                val w01 = (1 - dx) * dy
                val w11 = dx * dy
                var shift = 0
                while (shift <= 16) { // B, G, R : l'ordre des canaux d'entraînement de PaddleOCR
                    val a = (c00 shr shift and 0xFF) * w00 + (c10 shr shift and 0xFF) * w10 +
                        (c01 shr shift and 0xFF) * w01 + (c11 shr shift and 0xFF) * w11
                    f.put(a / 127.5f - 1f)
                    shift += 8
                }
            }
        }
        return cw
    }

    /**
     * Une ligne très longue (plus de deux fois l'entrée du modèle une fois ramenée à 48 px
     * de haut) est coupée en morceaux, chacun à l'endroit le plus vide autour de la coupe
     * idéale, pour ne pas trancher un mot. En deçà, la réduction horizontale est tolérée :
     * sur la page de test, des lignes réduites de 1,7× se lisent sans perte.
     */
    private fun split(q: Quad, px: IntArray, w: Int, h: Int): List<Quad> {
        val top = hypot(q.tr.x - q.tl.x, q.tr.y - q.tl.y)
        val side = max(1f, hypot(q.bl.x - q.tl.x, q.bl.y - q.tl.y))
        val natural = REC_H * top / side
        if (natural <= 2 * REC_W) return listOf(q)
        val n = ceil(natural / (1.6f * REC_W)).toInt()
        // Contraste de chaque colonne de la ligne, échantillonnée à la hauteur du modèle.
        val cols = natural.roundToInt()
        val contrast = FloatArray(cols) { c ->
            val u = c / (cols - 1f)
            var lo = 255f
            var hi = 0f
            for (r in 0 until REC_H step 3) {
                val v = r / (REC_H - 1f)
                val sx = ((1 - v) * ((1 - u) * q.tl.x + u * q.tr.x) + v * ((1 - u) * q.bl.x + u * q.br.x)).coerceIn(0f, w - 1f)
                val sy = ((1 - v) * ((1 - u) * q.tl.y + u * q.tr.y) + v * ((1 - u) * q.bl.y + u * q.br.y)).coerceIn(0f, h - 1f)
                val c0 = px[sy.toInt() * w + sx.toInt()]
                val l = 0.299f * (c0 shr 16 and 0xFF) + 0.587f * (c0 shr 8 and 0xFF) + 0.114f * (c0 and 0xFF)
                lo = min(lo, l); hi = max(hi, l)
            }
            hi - lo
        }
        val cuts = ArrayList<Float>()
        cuts += 0f
        for (i in 1 until n) {
            val ideal = (cols * i / n.toFloat()).roundToInt()
            val radius = (cols / n / 6).coerceAtLeast(4)
            var best = ideal
            for (c in max(1, ideal - radius)..min(cols - 2, ideal + radius)) if (contrast[c] < contrast[best]) best = c
            cuts += best / (cols - 1f)
        }
        cuts += 1f
        return (0 until n).map { Ctc.sub(q, cuts[it], cuts[it + 1]) }
    }

    companion object {
        const val DET_SIZE = 960
        const val REC_H = 48
        const val REC_W = 640

        /**
         * Modèles float32 : 0,76 % d'erreur par caractère sur la page de test.
         */
        const val DET_FP32 = "paddle/det_fp32.tflite"
        const val REC_FP32 = "paddle/rec_fp32.tflite"

    }
}

/**
 * Ce que LiteRT écrit dans le journal de l'application en créant un interpréteur :
 * combien de nœuds XNNPack a pris, et pourquoi la création a échoué le cas échéant.
 *
 * Une application peut lire son propre journal, sans permission : c'est ainsi que le
 * rapport sait où le calcul a vraiment eu lieu, sans câble ni `adb`.
 */
internal object TfliteLog {
    private val REPLACING = Regex("""Replacing (\d+) out of (\d+) node\(s\) with delegate \((\w+)\)""")

    data class Delegation(val parts: List<Triple<Int, Int, String>>) {
        fun describe(): String =
            if (parts.isEmpty()) L("aucun nœud délégué (tout sur CPU)", "no delegated node (all on CPU)")
            else parts.joinToString(" · ") { (n, of, _) -> L("$n/$of nœuds", "$n/$of nodes") }
    }

    /** Les lignes du journal utiles au diagnostic : tout ce que dit LiteRT. */
    private fun read(): List<String> = try {
        val p = ProcessBuilder("logcat", "-d", "-v", "tag", "--pid=${Process.myPid()}")
            .redirectErrorStream(true).start()
        p.inputStream.bufferedReader().readLines().also { p.waitFor() }
            .filter { line ->
                val tag = line.substringAfter('/', "").substringBefore(':').trim()
                tag == "tflite"
            }
    } catch (e: Exception) {
        emptyList()
    }

    fun mark(): Int = read().size

    fun since(mark: Int): List<String> = read().drop(mark)
        .map { it.substringAfter(": ", it) }
        .filter { l -> "Initialized TensorFlow Lite" !in l }
        .distinct()

    fun delegation(lines: List<String>) = Delegation(
        lines.mapNotNull { REPLACING.find(it) }.map { m ->
            Triple(m.groupValues[1].toInt(), m.groupValues[2].toInt(), m.groupValues[3])
        }
    )
}
