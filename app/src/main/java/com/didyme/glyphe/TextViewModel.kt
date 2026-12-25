package com.didyme.glyphe

import android.app.Application
import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.didyme.glyphe.data.Settings
import com.didyme.glyphe.models.Autonomy
import com.didyme.glyphe.models.Catalog
import com.didyme.glyphe.models.Download
import com.didyme.glyphe.translate.Direction
import com.didyme.glyphe.translate.GemmaTranslator
import com.didyme.glyphe.translate.LanguageGuess
import com.didyme.glyphe.translate.TextLanguage
import com.didyme.glyphe.translate.TextParts
import com.didyme.glyphe.translate.Translator
import com.didyme.reserve.client.Reserve
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class TextState(
    val input: String = "",
    /** `null` : rien à traduire. */
    val tr: Tr? = null,
    /** Les langues et le moteur choisis, quand il n'y a rien à traduire. */
    val idle: Tr,
    val downloads: Map<String, Download> = emptyMap(),
)

/**
 * La traduction d'un texte : sélection d'une autre appli ([TranslateActivity]), ou texte écrit ou
 * collé dans l'accueil. Rien n'est gardé : ni le texte ni sa traduction ne quittent la mémoire vive.
 */
class TextViewModel(app: Application) : AndroidViewModel(app) {
    private val settings = Settings(app)

    init { Lang.set(Lang.parse(settings.uiLang)) }

    val translator = Translator.get(app)
    private val gemma = GemmaTranslator.get(app)
    val downloads = Autonomy.downloads(app)

    private var job: Job? = null
    /** Langue de départ choisie (`null` = deviner). */
    private var src: String? = null
    /** Langue d'arrivée choisie pour ce texte (`null` = selon la langue de départ). */
    private var tgt: String? = null
    /** Le moteur choisi pour ce texte (`null` : celui des réglages, si Gemma est installé). */
    private var choice: Boolean? = null
    @Volatile private var installed = false
    /** Gemma traduit-il de [from] vers [to] ? Langue inconnue ([from] vide) : comme si elle lui allait. */
    private fun wantGemma(from: String, to: String) = choice ?: (settings.gemmaFirst && installed && GemmaTranslator.suits(from, to))
    private val direction get() = Direction(settings.target, settings.away)

    private val _state = MutableStateFlow(TextState(idle = idle()))
    val state: StateFlow<TextState> = _state

    private fun idle(): Tr {
        val from = src ?: ""
        val to = tgt ?: src?.let(direction::target) ?: direction.home
        val g = wantGemma(from, to)
        return Tr(null, from, to, src == null, canGemma = true, gemma = g, engine = if (g) "Gemma" else "Bergamot")
    }

    /** Le texte a changé. [typing] : on attend que la frappe s'arrête un instant. */
    fun setInput(text: String, typing: Boolean = false) {
        if (text == _state.value.input && _state.value.tr != null) return
        _state.update { it.copy(input = text) }
        start(if (!typing) 0 else if (_state.value.let { it.tr ?: idle() }.gemma) 1200 else 250)
    }

    fun clear() {
        job?.cancel()
        _state.update { it.copy(input = "", tr = null, idle = idle()) }
    }

    /** On quitte l'écran : ni le texte ni ce qui avait été choisi pour lui ne reste. */
    fun reset() {
        src = null; tgt = null; choice = null
        clear()
    }

    fun setLanguages(from: String?, to: String) {
        val shown = _state.value.let { it.tr ?: it.idle }
        // Changer seulement la langue de départ ne dit rien de celle qu'on lit.
        if (to != shown.tgt) direction.chosen(from ?: shown.src, to).let { settings.target = it.home; settings.away = it.away }
        src = from; tgt = to
        start()
    }

    /** Échange les langues ; la traduction prend la place du texte. */
    fun swap() {
        val t = _state.value.let { it.tr ?: it.idle }
        val text = if (t.status == TrStatus.Done && t.translated > 0) t.text else _state.value.input
        src = t.tgt; tgt = t.src.ifEmpty { direction.target(t.tgt) }
        _state.update { it.copy(input = text) }
        start()
    }

    fun setGemma(on: Boolean) { choice = on; start() }

    fun retry() = start()

    /** Réserve vient peut-être d'installer ce qui manquait. */
    fun retryMissing() {
        if (_state.value.tr?.status.let { it == TrStatus.Missing || it == TrStatus.NoReserve }) start()
    }

    private fun start(wait: Long = 0) {
        job?.cancel()
        val text = _state.value.input
        if (!LanguageGuess.hasWords(text)) { _state.update { it.copy(tr = null, idle = idle()) }; return }
        job = viewModelScope.launch {
            delay(wait)
            var base: Tr? = null
            installed = withContext(Dispatchers.IO) { gemma.installed() }
            fun put(t: Tr) = _state.update { if (it.input == text) it.copy(tr = t) else it }
            try {
                val from = src ?: withContext(Dispatchers.Default) {
                    if (TextLanguage.readable(text)) TextLanguage.get(getApplication<Application>().assets).guess(text) else null
                }
                val to = (tgt ?: from?.let(direction::target) ?: settings.target)
                    // « Deviner » vers le français, et le texte est déjà en français.
                    .let { if (it == from) direction.target(from) else it }
                val wantGemma = wantGemma(from ?: "", to)
                val useGemma = wantGemma && GemmaTranslator.fits(text)
                val b = Tr(null, from ?: "", to, src == null, source = text.trim(), engine = if (useGemma) "Gemma" else "Bergamot", canGemma = true, gemma = wantGemma)
                base = b
                if (from == null) { put(b.copy(status = TrStatus.Unknown)); return@launch }
                // Pendant la frappe, la traduction précédente reste affichée jusqu'à la nouvelle.
                put(b.copy(text = _state.value.tr?.takeIf { it.src == from && it.tgt == to && it.gemma == wantGemma }?.text.orEmpty()))
                if (!installed && downloads == null && !translator.reserveAvailable()) { put(b.copy(status = TrStatus.NoReserve)); return@launch }
                val t0 = SystemClock.elapsedRealtime()
                var last = b
                if (useGemma) {
                    (if (installed) null else withContext(Dispatchers.IO) { gemma.toInstall() })?.let { g ->
                        put(b.copy(status = TrStatus.Missing, missing = listOf(g.id), missingBytes = g.sizeBytes)); return@launch
                    }
                    var shown = 0L
                    try {
                        val out = gemma.translate(text.trim(), from, to, photo = false) { partial ->
                            val now = SystemClock.elapsedRealtime()
                            if (now - shown > 80) { shown = now; put(b.copy(text = partial)) }
                        }
                        put(done(b.copy(chip = gemma.onChip), out, t0))
                        return@launch
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Throwable) {
                        android.util.Log.w("Glyphe", "texte : Gemma a échoué, Bergamot prend la suite", e)
                        last = b.copy(engine = "Bergamot", gemma = false, gemmaFailed = true)
                        base = last
                        put(last)
                    }
                }
                val missing = withContext(Dispatchers.IO) { translator.missing(from, to) }
                if (missing.isNotEmpty()) { put(last.copy(status = TrStatus.Missing, missing = missing, missingBytes = translator.sizeOf(missing))); return@launch }
                val parts = TextParts.of(text)
                val out = ArrayList<String>()
                var at = 0
                while (at < parts.sources.size) {
                    // Par paquets : un long texte s'affiche au fur et à mesure, et s'arrête si on ferme.
                    var end = at; var chars = 0
                    while (end < parts.sources.size && (end == at || chars < 1500)) { chars += parts.sources[end].length; end++ }
                    out += translator.translate(parts.sources.subList(at, end), from, to)
                    at = end
                    if (at < parts.sources.size) put(last.copy(text = parts.join(out).trim()))
                }
                put(done(last, parts.join(out), t0))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                base?.let { put(it.copy(status = TrStatus.Failed, error = e.message ?: e.javaClass.simpleName)) }
            }
        }
    }

    private fun done(b: Tr, out: String, t0: Long) =
        b.copy(status = TrStatus.Done, text = out, translated = 1, passages = 1, ms = SystemClock.elapsedRealtime() - t0)

    // --- Modèles ------------------------------------------------------------------------------------

    fun download(ids: List<String>) {
        val all = Catalog.get(getApplication())
        downloads?.enqueue(ids.mapNotNull { all[it] })
    }

    fun cancelDownload(ids: List<String>) { ids.forEach { downloads?.cancel(it) } }

    private val reserveWatch = object : ContentObserver(Handler(Looper.getMainLooper())) {
        override fun onChange(selfChange: Boolean) { modelsChanged() }
    }

    private val downloadWatch: () -> Unit = {
        val before = _state.value.downloads
        val now = downloads?.snapshot().orEmpty()
        _state.update { it.copy(downloads = now) }
        if ((before.keys - now.keys).isNotEmpty()) modelsChanged()
    }

    private fun modelsChanged() {
        viewModelScope.launch {
            translator.forget()
            gemma.forget()
            refreshGemma()
            retryMissing()
        }
    }

    /** Gemma est-il là ? Le choix du moteur le montre avant même d'avoir écrit. */
    private fun refreshGemma() {
        viewModelScope.launch {
            installed = withContext(Dispatchers.IO) { gemma.installed() }
            _state.update { it.copy(idle = idle()) }
        }
    }

    init {
        refreshGemma()
        try { app.contentResolver.registerContentObserver(Reserve.MODELS, true, reserveWatch) } catch (_: Exception) {}
        downloads?.let { q -> q.addListener(downloadWatch); _state.update { it.copy(downloads = q.snapshot()) } }
    }

    override fun onCleared() {
        try { getApplication<Application>().contentResolver.unregisterContentObserver(reserveWatch) } catch (_: Exception) {}
        downloads?.removeListener(downloadWatch)
    }
}
