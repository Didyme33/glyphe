package com.didyme.glyphe.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import kotlin.math.max
import kotlin.math.roundToInt

object ImageLoader {
    /**
     * Côté le plus long conservé. Au-delà, la reconnaissance ralentit sans lire mieux :
     * une page entière photographiée à 12 Mpx garde des lettres de plus de 20 px de haut.
     */
    const val MAX_SIDE = 3072

    /**
     * Décode en mémoire logicielle (un bitmap « matériel » ne se lit pas pixel à pixel)
     * et applique l'orientation EXIF, ce que fait `ImageDecoder` de lui-même.
     */
    fun load(context: Context, uri: Uri): Bitmap {
        val source = ImageDecoder.createSource(context.contentResolver, uri)
        return ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            val w = info.size.width
            val h = info.size.height
            val longest = max(w, h)
            if (longest > MAX_SIDE) {
                val k = MAX_SIDE.toFloat() / longest
                decoder.setTargetSize((w * k).roundToInt(), (h * k).roundToInt())
            }
        }
    }
}
