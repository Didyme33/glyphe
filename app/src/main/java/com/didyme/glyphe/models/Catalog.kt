package com.didyme.glyphe.models

import android.content.Context
import android.os.Build
import org.json.JSONArray

/**
 * Un modèle du catalogue de Réserve (`assets/catalog.json` : ses entrées Bergamot et Gemma, copiées
 * telles quelles. Les adresses y sont épinglées sur une version, pour que la version autonome
 * télécharge exactement le fichier que Réserve prête).
 */
class ModelSpec(
    val id: String, val name: String, val engine: String, val sizeBytes: Long,
    /** Les fichiers : rôle, chemin, adresse épinglée, taille et empreinte. */
    val entries: List<ModelFile>,
    /** Fait pour une seule puce (« Tensor G6 ») ; null : pour tous les téléphones. */
    val soc: String? = null,
) {
    val files: Map<String, String> = entries.associate { it.role to it.path }

    fun path(role: String): String = files[role] ?: error("$id : fichier « $role » absent du catalogue")
}

class ModelFile(val role: String, val path: String, val url: String, val size: Long, val sha256: String)

object Catalog {
    @Volatile private var all: Map<String, ModelSpec>? = null

    fun get(ctx: Context): Map<String, ModelSpec> = all ?: synchronized(this) {
        all ?: forDevice(parse(ctx.assets.open("catalog.json").bufferedReader().use { it.readText() }), if (Build.VERSION.SDK_INT >= 31) Build.SOC_MODEL else "").also { all = it }
    }

    /** Sans les modèles faits pour une autre puce que [soc]. */
    fun forDevice(all: Map<String, ModelSpec>, soc: String) = all.filterValues { it.soc == null || it.soc == soc }

    fun parse(json: String): Map<String, ModelSpec> {
        val arr = JSONArray(json)
        return (0 until arr.length()).associate { i ->
            val o = arr.getJSONObject(i)
            val files = o.getJSONArray("files")
            val m = ModelSpec(
                o.getString("id"), o.optString("name", o.getString("id")), o.getString("engine"), o.getLong("sizeBytes"),
                (0 until files.length()).map { files.getJSONObject(it).let { f ->
                    ModelFile(f.getString("role"), f.getString("path"), f.optString("url"), f.getLong("size"), f.optString("sha256"))
                } },
                o.optString("soc").ifEmpty { null },
            )
            m.id to m
        }
    }
}
