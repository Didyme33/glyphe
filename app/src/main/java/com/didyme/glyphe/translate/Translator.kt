package com.didyme.glyphe.translate

import android.content.Context
import com.didyme.glyphe.models.Catalog
import com.didyme.glyphe.text.Cjk
import com.didyme.glyphe.models.ModelSpec
import com.didyme.glyphe.models.Models
import com.didyme.reserve.client.Reserve
import com.didyme.reserve.client.ReserveFs
import com.didyme.verbatim.engine.Bergamot
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.withContext
import java.util.concurrent.Executors

/**
 * Traduction hors ligne par Bergamot (le moteur de Firefox Translations), comme dans Touche et
 * Verbatim : un modèle par sens X↔EN, les autres paires passent par l'anglais. Un modèle
 * téléchargé par Glyphe (version autonome) est lu dans son dossier ; sinon il est emprunté à
 * Réserve et apparaît à Bergamot sous `/reserve/<id>/…` (couche native ReserveFs). Tous les
 * appels passent par un seul fil, comme l'exige la bibliothèque.
 */
class Translator private constructor(context: Context) {
    private val ctx = context.applicationContext
    private val thread = Executors.newSingleThreadExecutor { r -> Thread(r, "traduction") }.asCoroutineDispatcher()
    private val service by lazy { Bergamot.nativeService(256) }
    private val loaded = HashMap<String, Long>()
    private val lent = HashSet<String>()
    private var hooked = false

    /** Les modèles Bergamot du catalogue. */
    val catalog: Map<String, ModelSpec> by lazy { Catalog.get(ctx).filterValues { it.engine == "bergamot" } }

    /** Réserve est installée et nous prête ses modèles. */
    fun reserveAvailable() = Reserve.available(ctx)

    /** Les modèles qui manquent pour src→tgt (vide : prêt). */
    fun missing(src: String, tgt: String): List<String> {
        val inst = installed()
        return route(catalog.keys, src, tgt).filterNot { it in inst }
    }

    @Volatile private var installedAt = 0L
    @Volatile private var installedSet: Set<String> = emptySet()

    /** Les modèles téléchargés ici ou dans Réserve, relus au plus une fois par seconde (le choix des langues en demande dix d'un coup). */
    private fun installed(): Set<String> {
        val now = android.os.SystemClock.elapsedRealtime()
        if (now - installedAt > 1000) { installedSet = Models.installed(ctx); installedAt = now }
        return installedSet
    }

    fun sizeOf(ids: List<String>) = ids.sumOf { catalog[it]?.sizeBytes ?: 0L }

    /** Traduit chaque texte (ordre et nombre conservés), phrase par phrase. */
    suspend fun translate(texts: List<String>, src: String, tgt: String): List<String> = withContext(thread) {
        if (texts.isEmpty() || src == tgt) return@withContext texts
        val r = route(catalog.keys, src, tgt)
        require(r.isNotEmpty()) { "Paire non prise en charge : $src→$tgt" }
        // Bergamot traduit mieux phrase par phrase ; on recolle ensuite chaque texte.
        val split = texts.map { sentences(it) }
        val flat = split.flatten().map { it.trim() }
        val keep = flat.map { LanguageGuess.hasWords(it) }
        // Une phrase en capitales (titre, panneau) se traduit mal telle quelle (« DAILY » →
        // « QUADIQUE ») : on la traduit en minuscules, puis on remet les capitales.
        val caps = flat.map { isShouting(it) }
        val todo = flat.filterIndexed { i, _ -> keep[i] }.map { if (isShouting(it)) sentenceCase(it) else it }.toTypedArray()
        val done = if (todo.isEmpty()) emptyArray() else when (r.size) {
            1 -> Bergamot.nativeTranslate(service, load(r[0]), todo)
            else -> Bergamot.nativePivot(service, load(r[0]), load(r[1]), todo)
        }
        var k = 0
        val out = flat.mapIndexed { i, s -> if (keep[i]) done[k++].let { if (caps[i]) it.uppercase() else it } else s }
        var at = 0
        split.map { parts -> out.subList(at, at + parts.size).also { at += parts.size }.filter { it.isNotEmpty() }.fold("", Cjk::join) }
            .let { all -> if (tgt == "zh") all.map(Cjk::punctuate) else all }
    }

    /** Un modèle a changé (téléchargé, réinstallé ou supprimé) : on rechargera, et on empruntera de nouveau. */
    suspend fun forget() = withContext(thread) {
        installedAt = 0L
        loaded.values.forEach(Bergamot::nativeFree)
        loaded.clear()
        lent.clear()
    }

    private fun load(id: String): Long = loaded.getOrPut(id) {
        val m = catalog.getValue(id)
        val dir = lend(m)
        Bergamot.nativeLoad("""
            models: [$dir/${m.path("model")}]
            vocabs: [$dir/${m.path("vocab")}, $dir/${m.files["vocab-target"] ?: m.path("vocab")}]
            shortlist: [$dir/${m.path("shortlist")}, false]
            beam-size: 1
            normalize: 1.0
            word-penalty: 0
            max-length-break: 128
            mini-batch-words: 1024
            workspaces: 128
            max-length-factor: 2.0
            skip-cost: true
            cpu-threads: 0
            quiet: true
            quiet-translation: true
            gemm-precision: int8shiftAlphaAll
            alignment: soft
        """.trimIndent())
    }

    private fun lend(m: ModelSpec): String {
        // Téléchargé par Glyphe (version autonome) : un dossier ordinaire, rien à emprunter.
        if (Models.isLocal(ctx, m.id)) return Models.dir(ctx, m.id).path
        if (!hooked) {
            System.loadLibrary("bergamot-jni")
            ReserveFs.hook("libbergamot-jni.so")
            hooked = true
        }
        if (lent.add(m.id)) {
            try { Reserve.lend(ctx, m.id, com.didyme.glyphe.L("Traduire des images et du texte", "Translate images and text")) } catch (e: Exception) { lent.remove(m.id); throw e }
        }
        return "/reserve/${m.id}"
    }

    companion object {
        @Volatile private var instance: Translator? = null

        /** Un seul moteur pour toute l'appli : l'image, la feuille des autres applis et l'écran de texte. */
        fun get(ctx: Context): Translator = instance ?: synchronized(this) { instance ?: Translator(ctx).also { instance = it } }

        /** Les modèles de src→tgt : un, ou deux par l'anglais. Vide si la paire n'existe pas. */
        fun route(models: Set<String>, src: String, tgt: String): List<String> {
            val r = when {
                src == tgt -> return emptyList()
                src == "en" || tgt == "en" -> listOf("bergamot-$src-$tgt")
                else -> listOf("bergamot-$src-en", "bergamot-en-$tgt")
            }
            return if (r.all { it in models }) r else emptyList()
        }

        /** Tout en capitales, et assez de lettres pour que ce ne soit pas un sigle. */
        fun isShouting(s: String): Boolean {
            val letters = s.filter { it.isLetter() }
            return letters.length >= 4 && letters.all { it.isUpperCase() }
        }

        fun sentenceCase(s: String) = s.lowercase().replaceFirstChar { it.uppercase() }

        /** Découpe un texte en phrases (séparateurs gardés). */
        fun sentences(text: String): List<String> {
            val out = ArrayList<String>()
            val sb = StringBuilder()
            for (i in text.indices) {
                val c = text[i]
                sb.append(c)
                val next = text.getOrNull(i + 1)
                // La ponctuation chinoise n'est pas suivie d'une espace ; un guillemet fermant reste avec sa phrase.
                val wide = c in "。！？" || c in "”」』）" && text.getOrNull(i - 1)?.let { it in "。！？" } == true
                if (if (wide) next == null || next !in "。！？”」』）" else c in ".!?\n" && (next == null || next.isWhitespace())) {
                    out += sb.toString(); sb.clear()
                }
            }
            if (sb.isNotEmpty()) out += sb.toString()
            return out
        }
    }
}
