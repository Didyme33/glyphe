package com.didyme.glyphe

import android.app.Application
import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.provider.Settings as AndroidSettings
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.didyme.glyphe.data.Settings
import com.didyme.glyphe.models.Autonomy
import com.didyme.glyphe.models.Catalog
import com.didyme.glyphe.models.Download
import com.didyme.glyphe.translate.GemmaTranslator
import com.didyme.glyphe.translate.Languages
import com.didyme.glyphe.translate.Translator
import com.didyme.reserve.client.Reserve
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class LivePrep(
    /** Les langues, et ce qui manque pour elles ([TrStatus.Done] : tout est là). */
    val pair: Tr,
    /** Glyphe peut s'afficher par-dessus les autres applis. */
    val overlay: Boolean = false,
    /** Tout l'écran, plutôt qu'une seule appli. */
    val whole: Boolean = false,
    val downloads: Map<String, Download> = emptyMap(),
)

/** L'écran « Traduire un écran » : ce qu'il faut réunir avant de commencer. */
class LiveViewModel(app: Application) : AndroidViewModel(app) {
    private val settings = Settings(app)
    val translator = Translator.get(app)
    val downloads = Autonomy.downloads(app)

    private val _state = MutableStateFlow(LivePrep(pair(), whole = settings.liveWhole))
    val state: StateFlow<LivePrep> = _state

    private fun pair() = Tr(null, settings.liveSrc, settings.liveTgt, srcAuto = false)

    /** Relit l'état : une permission vient d'être donnée, un modèle d'arriver. */
    fun refresh() {
        viewModelScope.launch {
            val p = pair()
            val done = withContext(Dispatchers.IO) {
                if (downloads == null && !translator.reserveAvailable()) p.copy(status = TrStatus.NoReserve)
                else translator.missing(p.src, p.tgt).let { ids ->
                    if (ids.isEmpty()) p.copy(status = TrStatus.Done) else p.copy(status = TrStatus.Missing, missing = ids, missingBytes = translator.sizeOf(ids))
                }
            }
            _state.update { it.copy(pair = done, overlay = AndroidSettings.canDrawOverlays(getApplication())) }
        }
    }

    fun setLanguages(src: String?, tgt: String) {
        settings.liveSrc = src ?: return
        settings.liveTgt = tgt
        refresh()
    }

    fun setWhole(on: Boolean) { settings.liveWhole = on; _state.update { it.copy(whole = on) } }

    /** Une langue qu'on ne sait pas lire à l'écran (russe, ukrainien) ne peut pas devenir celle de départ. */
    val canSwap get() = settings.liveTgt in Languages.READABLE

    fun swap() { if (canSwap) setLanguages(settings.liveTgt, settings.liveSrc) }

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
            GemmaTranslator.get(getApplication()).forget()
            refresh()
        }
    }

    init {
        try { app.contentResolver.registerContentObserver(Reserve.MODELS, true, reserveWatch) } catch (_: Exception) {}
        downloads?.let { q -> q.addListener(downloadWatch); _state.update { it.copy(downloads = q.snapshot()) } }
        refresh()
    }

    override fun onCleared() {
        try { getApplication<Application>().contentResolver.unregisterContentObserver(reserveWatch) } catch (_: Exception) {}
        downloads?.removeListener(downloadWatch)
    }
}
