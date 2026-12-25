package com.didyme.glyphe.translate

import android.content.Context
import android.util.Log
import com.didyme.glyphe.models.Catalog
import com.didyme.glyphe.text.Cjk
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
    suspend fun translate(text: String, src: String, tgt: String, photo: Boolean = true, onText: (String) -> Unit): String =
        ask(if (photo) SYSTEM else SYSTEM.replace("un texte lu sur une photo", "un texte"), prompt(text, src, tgt, photo), Cjk.weight(text) / 2 + 200, onText)

    /**
     * Traduit les textes d'un écran d'appli, dans l'ordre ; [onLine] reçoit chacun dès qu'il est écrit.
     * Une ligne que Gemma oublie ou numérote mal n'est pas rendue : la traduction de Bergamot reste.
     */
    suspend fun translateLines(lines: List<String>, src: String, tgt: String, onLine: (Int, String) -> Unit) {
        val seen = HashSet<Int>()
        fun take(all: String, complete: Boolean) {
            for ((i, t) in numbered(if (complete) all else all.substringBeforeLast('\n', ""))) if (i in lines.indices && seen.add(i)) onLine(i, t)
        }
        val out = ask(SCREEN, screenPrompt(lines, src, tgt), lines.sumOf(Cjk::weight) + 12 * lines.size + 100) { take(it, false) }
        take(out, true)
    }

    private suspend fun ask(system: String, prompt: String, maxTokens: Int, onText: (String) -> Unit): String {
        val job = coroutineContext[Job]
        return withContext(thread) {
            idle?.cancel(false)
            val e = prepare()
            val config = ConversationConfig(
                systemInstruction = Contents.of(system),
                samplerConfig = SamplerConfig(topK = 40, topP = 0.9, temperature = 0.3, seed = 1234),
                maxOutputToken = maxTokens.coerceAtMost(CONTEXT / 2),
            )
            val out = e.createConversation(config).use { conv ->
                current = conv
                val handle = job?.invokeOnCompletion { if (it != null) conv.cancelProcess() }
                val sb = StringBuilder()
                val done = CountDownLatch(1)
                var failure: Throwable? = null
                conv.sendMessageAsync(prompt, object : MessageCallback {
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

        fun fits(text: String) = Cjk.weight(text) <= MAX_CHARS

        private val SYSTEM = """
            Tu es un traducteur. On te donne un texte lu sur une photo, et la langue dans laquelle le traduire.
            Réponds uniquement par la traduction : pas de guillemets, pas de titre, pas de commentaire, pas d'explication.
            Traduis fidèlement mais naturellement, comme l'écrirait une personne dont c'est la langue maternelle.
            Garde les noms propres, les chiffres, les prix, les dates et les liens exacts. Garde les paragraphes.
        """.trimIndent()

        private val SCREEN = """
            Tu traduis les textes affichés par une application de téléphone : boutons, titres, menus, messages.
            On te donne des lignes numérotées. Réponds par les mêmes lignes, avec les mêmes numéros, traduites, et rien d'autre.
            Sois court, comme dans une vraie application. Garde les noms propres, les chiffres, les prix et les dates exacts.
        """.trimIndent()

        private fun screenPrompt(lines: List<String>, src: String, tgt: String) =
            "Traduis en ${Languages.nameFr(tgt).lowercase()}${if (tgt == "zh") " simplifié" else ""} (l'application est en ${Languages.nameFr(src).lowercase()}).\n\n" +
                lines.mapIndexed { i, s -> "${i + 1}. ${s.replace('\n', ' ')}" }.joinToString("\n")

        private val NUMBERED = Regex("""^\s*(\d{1,3})\s*[.)、．]\s*(\S.*)$""")

        /** Les lignes numérotées de [out], à partir de 0. */
        fun numbered(out: String): List<Pair<Int, String>> = out.lines().mapNotNull { l ->
            NUMBERED.find(l)?.let { it.groupValues[1].toInt() - 1 to it.groupValues[2].trim() }
        }

        /**
         * La langue d'arrivée est redite après le texte. Sans cela, Gemma se laissait porter par celle qu'il venait
         * de lire : 4 phrases espagnoles sur 25 et 2 portugaises rendues sans être traduites, aucune depuis.
         * Le chinois n'avait pas ce défaut, et ce rappel n'y améliore rien : il garde la consigne d'avant.
         */
        fun prompt(text: String, src: String, tgt: String, photo: Boolean = true): String {
            val from = Languages.nameFr(src).lowercase()
            val to = Languages.nameFr(tgt).lowercase() + if (tgt == "zh") " simplifié" else ""
            val cut = if (photo) "Il vient d'une photo : une phrase peut être coupée en fin de ligne, recolle-la." else ""
            if (src == "zh") return "Traduis ce texte en $to (il est sans doute en $from). $cut\n\nTexte :\n$text"
            return "Traduis ce texte ${Languages.pairFr(src, tgt)}${if (tgt == "zh") " simplifié" else ""}. $cut" +
                "\n\nTexte en $from :\n$text\n\nTraduction en $to :"
        }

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
