package com.didyme.glyphe.translate

import android.content.Context
import android.util.Log
import com.didyme.glyphe.models.Catalog
import com.didyme.glyphe.models.ModelSpec
import com.didyme.glyphe.models.Models
import com.didyme.reserve.client.Reserve
import com.didyme.reserve.client.ReserveFs
import com.google.ai.edge.litertlm.Backend
import com.google.ai.edge.litertlm.Contents
import com.google.ai.edge.litertlm.Conversation
import com.google.ai.edge.litertlm.ConversationConfig
import com.google.ai.edge.litertlm.Engine
import com.google.ai.edge.litertlm.EngineConfig
import com.google.ai.edge.litertlm.Message
import com.google.ai.edge.litertlm.MessageCallback
import com.google.ai.edge.litertlm.SamplerConfig
import kotlinx.coroutines.Job
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.ScheduledFuture
import java.util.concurrent.ScheduledThreadPoolExecutor
import java.util.concurrent.TimeUnit
import kotlin.coroutines.coroutineContext

/**
 * Traduction de la sélection par Gemma 4 E2B (LiteRT-LM, sur le CPU), comme le bandeau de Touche :
 * plus naturelle que Bergamot, quelques secondes par texte. Le modèle est téléchargé par Glyphe
 * (version autonome) ou emprunté à Réserve ; la préparation de LiteRT-LM (≈ 790 Mo) reste chez Glyphe. Gemma est libéré après 5 min sans usage.
 * Un seul fil : LiteRT-LM n'est pas appelé de deux endroits à la fois.
 */
class GemmaTranslator private constructor(context: Context) {
    private val ctx = context.applicationContext
    private val pool = ScheduledThreadPoolExecutor(1) { r -> Thread(r, "gemma") }
    private val thread = pool.asCoroutineDispatcher()
    private var engine: Engine? = null
    private var hooked = false
    private var lent = false
    private var idle: ScheduledFuture<*>? = null
    @Volatile private var current: Conversation? = null

    val spec: ModelSpec? by lazy { Catalog.get(ctx)[MODEL] }

    val sizeBytes get() = spec?.sizeBytes ?: 0L

    /** Gemma est téléchargé ici, ou dans Réserve. */
    fun installed(): Boolean = Models.isLocal(ctx, MODEL) || try { MODEL in Reserve.installed(ctx) } catch (_: Exception) { false }

    /**
     * Traduit [text] de [src] vers [tgt] ; [onText] reçoit le texte complet au fil de l'écriture.
     * [photo] : le texte a été lu sur une image, avec ses coupures de lignes.
     * Annuler la coroutine arrête Gemma.
     */
    suspend fun translate(text: String, src: String, tgt: String, photo: Boolean = true, onText: (String) -> Unit): String {
        val job = coroutineContext[Job]
        return withContext(thread) {
            idle?.cancel(false)
            val e = prepare()
            val config = ConversationConfig(
                systemInstruction = Contents.of(if (photo) SYSTEM else SYSTEM.replace("un texte lu sur une photo", "un texte")),
                samplerConfig = SamplerConfig(topK = 40, topP = 0.9, temperature = 0.3, seed = 1234),
                maxOutputToken = (text.length / 2 + 200).coerceAtMost(CONTEXT / 2),
            )
            val out = e.createConversation(config).use { conv ->
                current = conv
                val handle = job?.invokeOnCompletion { if (it != null) conv.cancelProcess() }
                val sb = StringBuilder()
                val done = CountDownLatch(1)
                var failure: Throwable? = null
                conv.sendMessageAsync(prompt(text, src, tgt, photo), object : MessageCallback {
                    override fun onMessage(message: Message) { sb.append(message.toString()); onText(clean(sb.toString())) }
                    override fun onDone() { done.countDown() }
                    override fun onError(throwable: Throwable) { failure = throwable; done.countDown() }
                })
                done.await()
                handle?.dispose()
                current = null
                failure?.let { throw it }
                clean(sb.toString())
            }
            idle = pool.schedule({ close() }, 5, TimeUnit.MINUTES)
            out
        }
    }

    private fun prepare(): Engine {
        engine?.let { return it }
        val m = spec ?: error("Gemma absent du catalogue")
        val local = Models.isLocal(ctx, MODEL)
        // Depuis LiteRT-LM 0.20, les poids externes sont lus par libLiteRt.so : on la branche aussi.
        if (!local && !hooked) { System.loadLibrary("LiteRt"); ReserveFs.hook("libLiteRt.so"); System.loadLibrary("litertlm_jni"); ReserveFs.hook("liblitertlm_jni.so"); hooked = true }
        if (!local && !lent) { Reserve.lend(ctx, MODEL, com.didyme.glyphe.L("Traduire le texte sélectionné", "Translate the selected text")); lent = true }
        val t0 = System.nanoTime()
        val cache = File(ctx.noBackupFilesDir, "litertlm-cache").apply { mkdirs() }
        val e = Engine(EngineConfig(
            modelPath = if (local) File(Models.dir(ctx, MODEL), m.path("model")).path else "/reserve/$MODEL/${m.path("model")}",
            backend = Backend.CPU(threadCount = 4),
            maxNumTokens = CONTEXT,
            cacheDir = cache.absolutePath,
        )).apply { initialize() }
        Log.i("Glyphe", "traduction : Gemma prêt en ${(System.nanoTime() - t0) / 1_000_000} ms")
        engine = e
        return e
    }

    /** Un modèle a changé (téléchargé, ou changé dans Réserve) : on rechargera, et on empruntera de nouveau. */
    fun forget() { pool.execute { close(); lent = false } }

    private fun close() { engine?.close(); engine = null }

    companion object {
        @Volatile private var instance: GemmaTranslator? = null

        /** Un seul Gemma pour toute l'appli : il occupe plusieurs centaines de mégaoctets. */
        fun get(ctx: Context): GemmaTranslator = instance ?: synchronized(this) { instance ?: GemmaTranslator(ctx).also { instance = it } }

        const val MODEL = "gemma-4-e2b-litert"
        /** Contexte : texte + traduction. Au moins 2 048 (en dessous, LiteRT-LM refuse d'allouer). */
        const val CONTEXT = 2048
        /** Au-delà, le texte ne tient pas avec sa traduction : Bergamot s'en charge. */
        const val MAX_CHARS = 2400

        private val SYSTEM = """
            Tu es un traducteur. On te donne un texte lu sur une photo, et la langue dans laquelle le traduire.
            Réponds uniquement par la traduction : pas de guillemets, pas de titre, pas de commentaire, pas d'explication.
            Traduis fidèlement mais naturellement, comme l'écrirait une personne dont c'est la langue maternelle.
            Garde les noms propres, les chiffres, les prix, les dates et les liens exacts. Garde les paragraphes.
        """.trimIndent()

        fun prompt(text: String, src: String, tgt: String, photo: Boolean = true) =
            "Traduis ce texte en ${Languages.nameFr(tgt).lowercase()} (il est sans doute en ${Languages.nameFr(src).lowercase()}). " +
                (if (photo) "Il vient d'une photo : une phrase peut être coupée en fin de ligne, recolle-la." else "") + "\n\nTexte :\n$text"

        /** Sans jetons de contrôle, ni guillemets autour de toute la réponse. */
        fun clean(out: String): String {
            var s = out
                .replace(Regex("<\\|channel>.*?<channel\\|>", RegexOption.DOT_MATCHES_ALL), "")
                .replace(Regex("<\\|[a-z_]+\\|?>|<[a-z_]+\\|>|<(start|end)_of_turn>"), "")
                .trim()
            for ((a, b) in listOf("«" to "»", "\"" to "\"", "“" to "”")) {
                if (s.length > 2 && s.startsWith(a) && s.endsWith(b) && s.indexOf(b, 1) == s.length - b.length) s = s.substring(a.length, s.length - b.length).trim()
            }
            return s
        }
    }
}
