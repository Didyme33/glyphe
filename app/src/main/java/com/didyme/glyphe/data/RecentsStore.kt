package com.didyme.glyphe.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import org.json.JSONObject
import java.io.File

data class Recent(val id: String, val title: String, val words: Int, val createdAt: Long) {
    val unread get() = words == UNREAD

    companion object {
        /** Lecture jamais terminée (application fermée pendant l'analyse, par exemple). */
        const val UNREAD = -1
    }
}

/**
 * Les images déjà lues, dans le stockage privé de l'application : une copie JPEG et
 * une fiche JSON par image. Le texte n'est pas conservé — relire une image prend moins
 * d'une seconde et évite qu'une fiche diverge de ce que le moteur rendrait aujourd'hui.
 */
class RecentsStore(context: Context) {
    private val dir = File(context.filesDir, "recents").apply { mkdirs() }

    fun list(): List<Recent> = dir.listFiles { f -> f.extension == "json" }.orEmpty()
        .mapNotNull { f ->
            runCatching {
                val o = JSONObject(f.readText())
                Recent(f.nameWithoutExtension, o.getString("title"), o.getInt("words"), o.getLong("createdAt"))
            }.getOrNull()
        }
        .sortedByDescending { it.createdAt }

    fun save(bitmap: Bitmap, title: String, words: Int): Recent {
        val now = System.currentTimeMillis()
        val id = now.toString()
        File(dir, "$id.jpg").outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, 92, it) }
        File(dir, "$id.json").writeText(
            JSONObject().put("title", title).put("words", words).put("createdAt", now).toString()
        )
        prune()
        return Recent(id, title, words, now)
    }

    fun update(id: String, title: String, words: Int) {
        val f = File(dir, "$id.json")
        if (!f.exists()) return
        val o = JSONObject(f.readText()).put("title", title).put("words", words)
        f.writeText(o.toString())
    }

    fun image(id: String): File = File(dir, "$id.jpg")

    fun thumbnail(id: String, targetPx: Int): Bitmap? {
        val f = image(id)
        if (!f.exists()) return null
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(f.path, bounds)
        var sample = 1
        while (bounds.outWidth / (sample * 2) >= targetPx && bounds.outHeight / (sample * 2) >= targetPx) sample *= 2
        return BitmapFactory.decodeFile(f.path, BitmapFactory.Options().apply { inSampleSize = sample })
    }

    fun delete(id: String) {
        File(dir, "$id.jpg").delete()
        File(dir, "$id.json").delete()
    }

    private fun prune() {
        list().drop(MAX).forEach { delete(it.id) }
    }

    private companion object {
        const val MAX = 40
    }
}
