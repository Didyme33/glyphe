package com.didyme.glyphe.ocr

import android.graphics.Bitmap
import android.graphics.Point
import android.graphics.Rect
import com.didyme.glyphe.text.Pt
import com.didyme.glyphe.text.Quad
import com.didyme.glyphe.text.TextLayoutBuilder
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.Text
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.tasks.await
import android.os.SystemClock

/**
 * ML Kit Text Recognition v2, modèle latin **embarqué dans l'APK** : aucune connexion,
 * même au premier lancement.
 */
class MlKitEngine : OcrEngine {
    override val id = "mlkit"
    override val name = "ML Kit v2"
    override val description get() = com.didyme.glyphe.L("Modèle latin de Google, embarqué dans l’application", "Google’s Latin model, bundled with the app")

    private val recognizer by lazy { TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS) }

    override suspend fun recognize(bitmap: Bitmap): OcrRun {
        val t0 = SystemClock.elapsedRealtime()
        val result = recognizer.process(InputImage.fromBitmap(bitmap, 0)).await()
        val t1 = SystemClock.elapsedRealtime()
        val layout = toLayout(result, bitmap.width, bitmap.height)
        val t2 = SystemClock.elapsedRealtime()
        return OcrRun(
            layout = layout,
            engineId = id,
            backend = com.didyme.glyphe.L("choisi par ML Kit (non exposé)", "chosen by ML Kit (not exposed)"),
            stages = listOf(com.didyme.glyphe.L("Reconnaissance", "Recognition") to (t1 - t0), com.didyme.glyphe.L("Mise en page", "Layout") to (t2 - t1)),
        )
    }

    override fun close() = recognizer.close()

    private fun toLayout(text: Text, w: Int, h: Int): com.didyme.glyphe.text.TextLayout {
        val b = TextLayoutBuilder(w, h)
        for (block in text.textBlocks) {
            val lines = block.lines.map { line ->
                line.elements.mapNotNull { el -> quadOf(el.cornerPoints, el.boundingBox)?.let { el.text to it } }
            }.filter { it.isNotEmpty() }
            b.reflowedBlock(lines, block.recognizedLanguage.takeUnless { it.isBlank() || it == "und" })
        }
        return b.build()
    }

    private fun quadOf(points: Array<Point>?, box: Rect?): Quad? = when {
        points != null && points.size == 4 -> Quad(
            Pt(points[0].x.toFloat(), points[0].y.toFloat()),
            Pt(points[1].x.toFloat(), points[1].y.toFloat()),
            Pt(points[2].x.toFloat(), points[2].y.toFloat()),
            Pt(points[3].x.toFloat(), points[3].y.toFloat()),
        )
        box != null -> Quad.ofRect(box.left.toFloat(), box.top.toFloat(), box.right.toFloat(), box.bottom.toFloat())
        else -> null
    }
}
