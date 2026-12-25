package com.didyme.glyphe

import android.app.Application
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.os.SystemClock
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.didyme.glyphe.data.ImageLoader
import com.didyme.glyphe.data.Recent
import com.didyme.glyphe.data.RecentsStore
import com.didyme.glyphe.data.Settings
import com.didyme.glyphe.ocr.MlKitEngine
import com.didyme.glyphe.ocr.OcrEngine
import com.didyme.glyphe.ocr.OcrRun
import com.didyme.glyphe.ocr.paddle.PaddleEngine
import com.didyme.glyphe.text.Cjk
import com.didyme.glyphe.text.Selection
import com.didyme.glyphe.text.TextLayout
import com.didyme.glyphe.translate.Ink
import com.didyme.glyphe.translate.LanguageGuess
import com.didyme.glyphe.translate.Languages
import com.didyme.glyphe.translate.Overlay
import com.didyme.glyphe.translate.PaintedLine
import com.didyme.glyphe.translate.GemmaTranslator
import com.didyme.glyphe.translate.Translator
import com.didyme.glyphe.models.Autonomy
import com.didyme.glyphe.models.Catalog
import com.didyme.glyphe.models.Download
import com.didyme.glyphe.models.ModelSpec
import com.didyme.glyphe.models.Models
import com.didyme.reserve.client.Reserve
import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class Screen { Home, Reader, Engine, Text, Live }

/** L'image ouverte. [run] est `null` tant que la lecture n'est pas finie. */
data class Doc(
    val recentId: String,
    val bitmap: Bitmap,
    val title: String,
    val decodeMs: Long,
    val run: OcrRun? = null,
    val error: String? = null,
)

/** Mesure répétée d'un moteur sur la même image : médiane et extrêmes du total. */
data class Bench(
    val engineName: String,
    val runs: Int,
    val medianMs: Long,
    val minMs: Long,
    val maxMs: Long,
    val words: Int,
    val backend: String,
    val error: String? = null,
)

data class UiState(
    val screen: Screen = Screen.Home,
    /** Où revient le bouton Retour de l'écran Moteur. */
    val engineFrom: Screen = Screen.Home,
    val doc: Doc? = null,
    val recents: List<Recent> = emptyList(),
    val engineId: String = "mlkit",
    val joinLines: Boolean = true,
    val benching: Boolean = false,
    val bench: List<Bench> = emptyList(),
    val message: String? = null,
    /** Traduction de la sélection, montrée dans une feuille. */
    val sheetTr: Tr? = null,
    /** Traduction posée sur l'image (mode « Traduire »). */
    val imageTr: Tr? = null,
    /** En mode « Traduire » : `false` = on regarde l'original un instant. */
    val showTranslation: Boolean = true,
    val target: String = "fr",
    /** Version autonome : les téléchargements en cours (ou en échec), par modèle. */
    val downloads: Map<String, Download> = emptyMap(),
    /** Version autonome : les modèles téléchargés par Glyphe (écran Réglages). */
    val localModels: List<ModelSpec> = emptyList(),
)

/** [Unknown] : une écriture qu'on ne sait pas encore traduire (texte seulement). */
enum class TrStatus { Working, Missing, NoReserve, Unknown, Failed, Done }

/**
 * Une traduction : de [sel] (toute l'image si `null`), de [src] vers [tgt]. [srcAuto] : la
 * langue de départ a été devinée (bloc par bloc), pas choisie.
 */
data class Tr(
    val sel: Selection?,
    val src: String,
    val tgt: String,
    val srcAuto: Boolean,
    val status: TrStatus = TrStatus.Working,
    /** Modèles à installer (dans Réserve, ou à télécharger dans la version autonome), et leur poids. */
    val missing: List<String> = emptyList(),
    val missingBytes: Long = 0,
    val error: String? = null,
    val source: String = "",
    /** Le texte traduit (les passages déjà dans la langue d'arrivée restent tels quels). */
    val text: String = "",
    val lines: List<PaintedLine> = emptyList(),
    val passages: Int = 0,
    val translated: Int = 0,
    val ms: Long = 0,
    /** Le moteur qui traduit (ou traduira). */
    val engine: String = "Bergamot",
    /** Feuille de la sélection : le choix Gemma / Bergamot est proposé ; [gemma] = Gemma choisi. */
    val canGemma: Boolean = false,
    val gemma: Boolean = false,
    /** Traduit par Gemma sur la puce d'IA. */
    val chip: Boolean = false,
)

class GlypheViewModel(app: Application) : AndroidViewModel(app) {
    private val store = RecentsStore(app)
    private val settings = Settings(app)

    // Avant tout le reste : les premiers messages sont déjà dans la bonne langue.
    init { Lang.set(Lang.parse(settings.uiLang)) }

    /** Tous les moteurs installés. Le premier est celui par défaut. */
    val engines: List<OcrEngine> = listOf(
        MlKitEngine(),
        PaddleEngine(app),
        PaddleEngine(app, chinese = true),
    )

    private val _state = MutableStateFlow(
        UiState(
            recents = store.list(),
            engineId = settings.engineId.takeIf { id -> engines.any { it.id == id } } ?: engines.first().id,
            joinLines = settings.joinLines,
            target = settings.target,
        )
    )
    val state: StateFlow<UiState> = _state

    private val engine get() = engines.first { it.id == _state.value.engineId }
    private var job: Job? = null

    /** Le message d'erreur complet de chaque moteur qui a échoué au banc (journal LiteRT compris). */
    private val benchErrors = HashMap<String, String>()

    fun open(uri: Uri) = load { ctx ->
        val t0 = SystemClock.elapsedRealtime()
        val bmp = ImageLoader.load(ctx, uri)
        val decode = SystemClock.elapsedRealtime() - t0
        // Enregistrée avant la lecture ; si l'app est fermée entre-temps, elle reste « à relire ».
        val recent = store.save(bmp, L("Image", "Image"), Recent.UNREAD)
        Doc(recent.id, bmp, L("Lecture…", "Reading…"), decode)
    }

    fun openRecent(id: String) = load {
        val t0 = SystemClock.elapsedRealtime()
        val bmp = BitmapFactory.decodeFile(store.image(id).path) ?: error(L("Image introuvable", "Image not found"))
        Doc(id, bmp, L("Lecture…", "Reading…"), SystemClock.elapsedRealtime() - t0)
    }

    private fun load(decode: suspend (Application) -> Doc) {
        job?.cancel()
        forced = null
        _state.update { it.copy(screen = Screen.Reader, doc = null, sheetTr = null, imageTr = null) }
        trJob?.cancel()
        job = viewModelScope.launch {
            val doc = try {
                withContext(Dispatchers.IO) { decode(getApplication()) }
            } catch (e: Exception) {
                _state.update { it.copy(screen = Screen.Home, message = L("Impossible d’ouvrir cette image", "Can’t open this image")) }
                return@launch
            }
            _state.update { it.copy(doc = doc) }
            recognize(doc)
        }
    }

    private suspend fun recognize(doc: Doc) {
        val next = try {
            val run = read(doc.bitmap)
            val title = titleOf(run)
            withContext(Dispatchers.IO) { store.update(doc.recentId, title, run.layout.words.size) }
            doc.copy(run = run, title = title, error = null)
        } catch (e: Exception) {
            doc.copy(title = L("Échec de la lecture", "Reading failed"), error = e.message ?: e.javaClass.simpleName)
        }
        _state.update { s -> if (s.doc?.recentId == doc.recentId) s.copy(doc = next, recents = store.list()) else s }
    }

    /** La langue choisie pour l'image ouverte impose parfois un autre moteur que celui des réglages. */
    private var forced: OcrEngine? = null

    private suspend fun read(bmp: Bitmap): OcrRun {
        forced?.let { return it.recognize(bmp) }
        val run = engine.recognize(bmp)
        if (engine.id == PaddleEngine.CHINESE) return run
        // Aucun mot connu : c'est peut-être du chinois, que les moteurs latins lisent de travers.
        val text = run.layout.text(true)
        if (LanguageGuess.guess(text) != null || text.count { it.isLetter() } > 400) return run
        val zh = engines.first { it.id == PaddleEngine.CHINESE }.recognize(bmp)
        return if (Cjk.isChinese(zh.layout.text(true))) zh else run
    }

    /** Le début de la première ligne : c'est ce qu'on reconnaît d'un coup d'œil dans les récents. */
    private fun titleOf(run: OcrRun): String {
        val l = run.layout
        if (l.isEmpty) return L("Sans texte", "No text")
        val first = l.lines.first()
        val t = (first.firstWord..first.lastWord).fold("") { a, i -> Cjk.join(a, l.words[i].text) }
        return if (t.length <= 28) t else t.take(27).trimEnd() + "…"
    }

    fun rerun() {
        val doc = _state.value.doc ?: return
        job?.cancel()
        trJob?.cancel()
        _state.update { it.copy(doc = doc.copy(run = null), sheetTr = null, imageTr = null) }
        job = viewModelScope.launch { recognize(doc) }
    }

    fun selectEngine(id: String) {
        if (id == _state.value.engineId) return
        settings.engineId = id
        forced = null
        _state.update { it.copy(engineId = id) }
        if (_state.value.doc != null) rerun()
    }

    fun setJoinLines(v: Boolean) {
        settings.joinLines = v
        _state.update { it.copy(joinLines = v) }
    }

    /** Relit l'image ouverte [runs] fois avec chaque moteur, après un passage de chauffe. */
    fun benchmark(runs: Int = 5) {
        val bmp = _state.value.doc?.bitmap ?: return
        benchErrors.clear()
        if (_state.value.benching) return
        _state.update { it.copy(benching = true, bench = emptyList()) }
        viewModelScope.launch {
            val out = ArrayList<Bench>()
            for (e in engines) {
                try {
                    e.recognize(bmp) // chauffe : chargement du modèle, compilation du graphe
                    val runsOf = (1..runs).map { e.recognize(bmp) }
                    val totals = runsOf.map { it.totalMs }.sorted()
                    out += Bench(e.name, runs, totals[runs / 2], totals.first(), totals.last(), runsOf.last().layout.words.size, runsOf.last().backend)
                } catch (x: Exception) {
                    out += Bench(e.name, 0, 0, 0, 0, 0, "", error = x.message?.lineSequence()?.firstOrNull() ?: x.javaClass.simpleName)
                    benchErrors[e.name] = x.message ?: x.javaClass.simpleName
                }
                _state.update { it.copy(bench = out.toList()) }
            }
            _state.update { it.copy(benching = false) }
        }
    }

    /** Le rapport à copier et à renvoyer : tout ce qu'il faut pour diagnostiquer sans le téléphone. */
    fun report(): String {
        val s = _state.value
        val d = s.doc
        return buildString {
            appendLine("Glyphe ${BuildConfig.VERSION_NAME} (${BuildConfig.BUILD_TYPE})")
            appendLine("Appareil : ${Build.MANUFACTURER} ${Build.MODEL} · ${socModel()} · Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})")
            appendLine("Moteur : ${engine.name}")
            if (d != null) {
                appendLine("Image : ${d.bitmap.width}×${d.bitmap.height} px · décodage ${d.decodeMs} ms")
                d.run?.let { r ->
                    appendLine("Exécuté sur : ${r.backend}")
                    r.stages.forEach { (k, v) -> appendLine("$k : $v ms") }
                    appendLine("Mots : ${r.layout.words.size} · lignes : ${r.layout.lines.size} · blocs : ${r.layout.blockCount}")
                    r.notes.forEach { appendLine("  LiteRT : $it") }
                }
                d.error?.let { appendLine("Erreur : $it") }
            }
            listOfNotNull(s.sheetTr?.let { "feuille" to it }, s.imageTr?.let { "image" to it }).forEach { (k, t) ->
                appendLine("Traduction ($k) : ${t.src}→${t.tgt}${if (t.srcAuto) " (devinée)" else ""} · ${t.status} · ${t.translated}/${t.passages} passages · ${t.ms} ms" +
                    (t.error?.let { " · $it" } ?: "") + (if (t.missing.isNotEmpty()) " · manque ${t.missing.joinToString()}" else ""))
            }
            gemma.chipReport()?.let { appendLine("Puce d'IA : $it") }
            s.bench.forEach {
                if (it.error != null) appendLine("Banc ${it.engineName} : ÉCHEC — ${benchErrors[it.engineName] ?: it.error}")
                else appendLine("Banc ${it.engineName} ×${it.runs} : médiane ${it.medianMs} ms (min ${it.minMs}, max ${it.maxMs}) · ${it.words} mots · ${it.backend}")
            }
        }.trimEnd()
    }

    fun deleteRecent(id: String) {
        store.delete(id)
        _state.update { it.copy(recents = store.list()) }
    }

    fun go(screen: Screen) = _state.update {
        if (screen == Screen.Engine) it.copy(screen = screen, engineFrom = it.screen) else it.copy(screen = screen)
    }

    fun back() = _state.update {
        when (it.screen) {
            Screen.Engine -> it.copy(screen = if (it.engineFrom == Screen.Reader && it.doc != null) Screen.Reader else Screen.Home)
            else -> it.copy(screen = Screen.Home)
        }
    }

    /** Change la langue de l'interface, tout de suite et pour les prochains lancements. */
    fun setUiLang(c: Lang.Choice) {
        settings.uiLang = c.code
        Lang.set(c)
    }

    fun say(msg: String) = _state.update { it.copy(message = msg) }
    fun consumeMessage() = _state.update { it.copy(message = null) }

    // --- Traduction ---------------------------------------------------------------------------------

    val translator = Translator.get(app)
    val gemma = GemmaTranslator.get(app)
    private var trJob: Job? = null
    private var sheetJob: Job? = null

    /** Réserve a installé ou supprimé un modèle : on relance ce qui attendait. */
    private val reserveWatch = object : ContentObserver(Handler(Looper.getMainLooper())) {
        override fun onChange(selfChange: Boolean) {
            viewModelScope.launch {
                translator.forget()
                gemma.forget()
                retryMissing()
            }
        }
    }

    init {
        try { app.contentResolver.registerContentObserver(Reserve.MODELS, true, reserveWatch) } catch (_: Exception) {}
    }

    // --- Téléchargements (version autonome) ------------------------------------------------------

    /** La file de téléchargement ; `null` dans la version « reserve », qui n'a pas le réseau. */
    val downloads = Autonomy.downloads(app)

    private val downloadWatch: () -> Unit = {
        val before = _state.value.downloads
        val now = downloads?.snapshot().orEmpty()
        _state.update { it.copy(downloads = now) }
        // Un modèle a quitté la file sans erreur : il est arrivé (ou a été annulé). Ce qui
        // l'attendait repart.
        val gone = before.keys - now.keys
        if (gone.isNotEmpty()) {
            refreshLocalModels()
            viewModelScope.launch {
                release(gone)
                retryMissing()
            }
        }
    }

    init {
        downloads?.let { q ->
            q.addListener(downloadWatch)
            _state.update { it.copy(downloads = q.snapshot()) }
            refreshLocalModels()
        }
    }

    /** Télécharge [ids] (version autonome). */
    fun download(ids: List<String>) {
        val q = downloads ?: return
        val all = Catalog.get(getApplication())
        q.enqueue(ids.mapNotNull { all[it] })
    }

    fun cancelDownload(ids: List<String>) { ids.forEach { downloads?.cancel(it) } }

    /** Les moteurs lâchent [ids] : ils rouvriront le modèle là où il est désormais (ou le diront manquant). */
    private suspend fun release(ids: Set<String>) {
        if (ids.any { it in GemmaTranslator.ALL }) gemma.forget()
        if (ids.any { it !in GemmaTranslator.ALL }) translator.forget()
    }

    private fun refreshLocalModels() {
        if (downloads == null) return
        viewModelScope.launch {
            val app = getApplication<Application>()
            val list = withContext(Dispatchers.IO) {
                val all = Catalog.get(app)
                Models.local(app).mapNotNull { all[it] }.sortedWith(compareBy({ it.engine != "litert" }, { it.name }))
            }
            _state.update { it.copy(localModels = list) }
        }
    }

    /** Supprime un modèle téléchargé par Glyphe : les moteurs le lâchent d'abord. */
    fun deleteModel(id: String) {
        viewModelScope.launch {
            release(setOf(id))
            withContext(Dispatchers.IO) { Models.delete(getApplication(), id) }
            refreshLocalModels()
        }
    }

    /** Gemma pour la feuille ouverte seulement : chaque nouvelle traduction repart de Bergamot. */
    private var sheetGemma = false

    /** Traduit la sélection dans une feuille, avec Bergamot. */
    fun translateSelection(sel: Selection) { sheetGemma = false; startTr(sheet = true, sel = sel, src = null) }

    /** Pose la traduction sur l'image : toute l'image, ou seulement [sel]. */
    fun translateImage(sel: Selection? = null) {
        _state.update { it.copy(sheetTr = null, showTranslation = true) }
        startTr(sheet = false, sel = sel, src = null)
    }

    /** Gemma ou Bergamot pour la feuille ouverte : elle est retraduite (non retenu). */
    fun setGemma(on: Boolean) {
        sheetGemma = on
        retryTr(true)
    }

    fun closeSheetTr() { sheetJob?.cancel(); _state.update { it.copy(sheetTr = null) } }
    fun closeImageTr() { trJob?.cancel(); _state.update { it.copy(imageTr = null) } }
    fun toggleOriginal() = _state.update { it.copy(showTranslation = !it.showTranslation) }

    /** Change les langues de la traduction en cours ([src] `null` = deviner). La langue d'arrivée est retenue. */
    fun setLanguages(sheet: Boolean, src: String?, tgt: String) {
        settings.target = tgt
        _state.update { it.copy(target = tgt) }
        val cur = (if (sheet) _state.value.sheetTr else _state.value.imageTr) ?: return
        val doc = _state.value.doc
        val zh = engines.first { it.id == PaddleEngine.CHINESE }
        val read = doc?.run?.engineId
        // L'image a été lue avec l'autre alphabet : on la relit, et la sélection ne vaut plus rien.
        if (doc != null && read != null && src != null && src != "en" && (src == "zh") != (read == zh.id)) {
            forced = if (src == "zh") zh else engine.takeIf { it.id != zh.id } ?: engines.first()
            job?.cancel(); trJob?.cancel(); sheetJob?.cancel()
            _state.update { it.copy(doc = doc.copy(run = null), sheetTr = null, imageTr = null, showTranslation = true) }
            job = viewModelScope.launch { recognize(doc); startTr(false, null, src, tgt) }
            return
        }
        startTr(sheet, cur.sel, src, tgt)
    }

    /** Relance (après installation dans Réserve, ou après un échec). */
    fun retryTr(sheet: Boolean) {
        val cur = (if (sheet) _state.value.sheetTr else _state.value.imageTr) ?: return
        startTr(sheet, cur.sel, cur.src.takeUnless { cur.srcAuto }, cur.tgt)
    }

    fun retryMissing() {
        val s = _state.value
        if (s.sheetTr?.status == TrStatus.Missing || s.sheetTr?.status == TrStatus.NoReserve) retryTr(true)
        if (s.imageTr?.status == TrStatus.Missing || s.imageTr?.status == TrStatus.NoReserve) retryTr(false)
    }

    private fun startTr(sheet: Boolean, sel: Selection?, src: String?, tgtPref: String? = null) {
        val doc = _state.value.doc ?: return
        val layout = doc.run?.layout ?: return
        val passages = Overlay.passages(layout, sel)
        val hints = layout.blockLanguages
        val whole = passages.joinToString("\n") { it.source }
        // Un mot seul ne dit pas sa langue : on regarde alors toute l'image.
        val dominant = src ?: LanguageGuess.guess(whole, dominantHint(layout))
            ?: LanguageGuess.guess(layout.text(true), dominantHint(layout)) ?: dominantHint(layout) ?: "en"
        // Un texte déjà dans la langue d'arrivée : on le traduit vers l'anglais (ou le français).
        val pref = tgtPref ?: _state.value.target
        val tgt = if (dominant == pref && tgtPref == null) (if (pref == "en") "fr" else "en") else pref
        val langs = passages.map { p ->
            when {
                !LanguageGuess.hasWords(p.source) -> null
                // Dans une page en chinois, une étiquette en lettres latines est un nom, ou déjà lisible.
                dominant == "zh" && !Cjk.isChinese(p.source) -> LanguageGuess.guess(p.source)
                src != null -> src
                else -> LanguageGuess.guess(p.source, hints.getOrNull(p.block)) ?: dominant
            }?.takeIf { it != tgt }
        }
        val source = passages.joinToString("\n\n") { it.source }
        val wantGemma = sheet && sheetGemma
        // Gemma pour la sélection, sauf texte trop long pour son contexte.
        val useGemma = wantGemma && GemmaTranslator.fits(source) && langs.any { it != null }
        val base = Tr(sel, dominant, tgt, src == null, source = source, passages = passages.size,
            engine = if (useGemma) "Gemma" else "Bergamot", canGemma = sheet, gemma = wantGemma)
        fun put(t: Tr) = _state.update { s ->
            if (s.doc?.recentId != doc.recentId) s
            else if (sheet) s.copy(sheetTr = t) else s.copy(imageTr = t)
        }
        put(base)
        val job = viewModelScope.launch {
            val t0 = SystemClock.elapsedRealtime()
            try {
                val used = langs.filterNotNull().distinct()
                if (used.isNotEmpty() && downloads == null && !translator.reserveAvailable()) { put(base.copy(status = TrStatus.NoReserve)); return@launch }
                if (useGemma) {
                    withContext(Dispatchers.IO) { if (gemma.installed()) null else gemma.toInstall() }?.let { g ->
                        put(base.copy(status = TrStatus.Missing, missing = listOf(g.id), missingBytes = g.sizeBytes))
                        return@launch
                    }
                    var last = 0L
                    val out = gemma.translate(source, dominant, tgt) { partial ->
                        // Au plus un rafraîchissement toutes les 80 ms.
                        val now = SystemClock.elapsedRealtime()
                        if (now - last > 80) { last = now; put(base.copy(text = partial)) }
                    }
                    put(base.copy(
                        status = TrStatus.Done, text = out,
                        translated = if (same(out, source)) 0 else passages.size, ms = SystemClock.elapsedRealtime() - t0, chip = gemma.onChip,
                    ))
                    return@launch
                }
                val missing = used.flatMap { withContext(Dispatchers.IO) { translator.missing(it, tgt) } }.distinct()
                if (missing.isNotEmpty()) {
                    put(base.copy(status = TrStatus.Missing, missing = missing, missingBytes = translator.sizeOf(missing)))
                    return@launch
                }
                val out = passages.map { it.source }.toMutableList()
                for (l in used) {
                    val idx = langs.indices.filter { langs[it] == l }
                    val done = translator.translate(idx.map { passages[it].source }, l, tgt)
                    idx.forEachIndexed { k, i -> out[i] = done[k] }
                }
                // Rendu identique (un nom, un prix) : rien à poser sur l'image.
                val changed = passages.indices.filter { langs[it] != null && !same(out[it], passages[it].source) }
                val lines = if (sheet) emptyList() else withContext(Dispatchers.Default) {
                    Ink.paint(doc.bitmap, changed.map { passages[it] to out[it] })
                }
                put(base.copy(
                    status = TrStatus.Done, text = out.joinToString("\n\n"), lines = lines,
                    translated = changed.size, ms = SystemClock.elapsedRealtime() - t0,
                ))
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Throwable) {
                put(base.copy(status = TrStatus.Failed, error = e.message ?: e.javaClass.simpleName))
            }
        }
        // Une feuille et l'image se traduisent chacune de leur côté : seule la précédente du même genre est annulée.
        if (sheet) { sheetJob?.cancel(); sheetJob = job } else { trJob?.cancel(); trJob = job }
    }

    private fun same(a: String, b: String) = a.filter { it.isLetterOrDigit() }.equals(b.filter { it.isLetterOrDigit() }, ignoreCase = true)

    private fun dominantHint(l: TextLayout) = l.blockLanguages.filterNotNull().filter { it in Languages.READABLE }
        .groupingBy { it }.eachCount().maxByOrNull { it.value }?.key

    override fun onCleared() {
        engines.forEach { it.close() }
        try { getApplication<Application>().contentResolver.unregisterContentObserver(reserveWatch) } catch (_: Exception) {}
        downloads?.removeListener(downloadWatch)
    }
}

private fun socModel(): String = if (Build.VERSION.SDK_INT >= 31) Build.SOC_MODEL else "SoC inconnu"
