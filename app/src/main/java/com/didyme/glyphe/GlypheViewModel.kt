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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class Screen { Home, Reader, Engine }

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
)

class GlypheViewModel(app: Application) : AndroidViewModel(app) {
    private val store = RecentsStore(app)
    private val settings = Settings(app)

    /** Tous les moteurs installés. Le premier est celui par défaut. */
    val engines: List<OcrEngine> = listOf(
        MlKitEngine(),
        PaddleEngine(app),
    )

    private val _state = MutableStateFlow(
        UiState(
            recents = store.list(),
            engineId = settings.engineId.takeIf { id -> engines.any { it.id == id } } ?: engines.first().id,
            joinLines = settings.joinLines,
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
        val recent = store.save(bmp, "Image", Recent.UNREAD)
        Doc(recent.id, bmp, "Lecture…", decode)
    }

    fun openRecent(id: String) = load {
        val t0 = SystemClock.elapsedRealtime()
        val bmp = BitmapFactory.decodeFile(store.image(id).path) ?: error("Image introuvable")
        Doc(id, bmp, "Lecture…", SystemClock.elapsedRealtime() - t0)
    }

    private fun load(decode: suspend (Application) -> Doc) {
        job?.cancel()
        _state.update { it.copy(screen = Screen.Reader, doc = null) }
        job = viewModelScope.launch {
            val doc = try {
                withContext(Dispatchers.IO) { decode(getApplication()) }
            } catch (e: Exception) {
                _state.update { it.copy(screen = Screen.Home, message = "Impossible d’ouvrir cette image") }
                return@launch
            }
            _state.update { it.copy(doc = doc) }
            recognize(doc)
        }
    }

    private suspend fun recognize(doc: Doc) {
        val next = try {
            val run = engine.recognize(doc.bitmap)
            val title = titleOf(run)
            withContext(Dispatchers.IO) { store.update(doc.recentId, title, run.layout.words.size) }
            doc.copy(run = run, title = title, error = null)
        } catch (e: Exception) {
            doc.copy(title = "Échec de la lecture", error = e.message ?: e.javaClass.simpleName)
        }
        _state.update { s -> if (s.doc?.recentId == doc.recentId) s.copy(doc = next, recents = store.list()) else s }
    }

    /** Le début de la première ligne : c'est ce qu'on reconnaît d'un coup d'œil dans les récents. */
    private fun titleOf(run: OcrRun): String {
        val l = run.layout
        if (l.isEmpty) return "Sans texte"
        val first = l.lines.first()
        val t = (first.firstWord..first.lastWord).joinToString(" ") { l.words[it].text }
        return if (t.length <= 28) t else t.take(27).trimEnd() + "…"
    }

    fun rerun() {
        val doc = _state.value.doc ?: return
        job?.cancel()
        _state.update { it.copy(doc = doc.copy(run = null)) }
        job = viewModelScope.launch { recognize(doc) }
    }

    fun selectEngine(id: String) {
        if (id == _state.value.engineId) return
        settings.engineId = id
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

    fun say(msg: String) = _state.update { it.copy(message = msg) }
    fun consumeMessage() = _state.update { it.copy(message = null) }

    override fun onCleared() {
        engines.forEach { it.close() }
    }
}

private fun socModel(): String = if (Build.VERSION.SDK_INT >= 31) Build.SOC_MODEL else "SoC inconnu"
