package com.didyme.glyphe.live

import android.annotation.SuppressLint
import android.app.Activity
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.Rect
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.hardware.input.InputManager
import android.media.Image
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.os.IBinder
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import android.view.WindowInsets
import android.view.WindowManager
import androidx.annotation.RequiresApi
import com.didyme.glyphe.L
import com.didyme.glyphe.Lang
import com.didyme.glyphe.MainActivity
import com.didyme.glyphe.R
import com.didyme.glyphe.data.Settings
import com.didyme.glyphe.ocr.MlKitEngine
import com.didyme.glyphe.ocr.paddle.PaddleEngine
import com.didyme.glyphe.text.Cjk
import com.didyme.glyphe.text.Quad
import com.didyme.glyphe.translate.GemmaTranslator
import com.didyme.glyphe.translate.LanguageGuess
import com.didyme.glyphe.translate.Overlay
import com.didyme.glyphe.translate.Passage
import com.didyme.glyphe.translate.Translator
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.android.asCoroutineDispatcher
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.abs

/** Ce que montrent le bouton flottant et son panneau. */
data class LiveState(
    val src: String,
    val tgt: String,
    val reading: Boolean = true,
    /** On regarde l'original : la traduction est cachée. */
    val original: Boolean = false,
    val gemmaInstalled: Boolean = false,
    val gemma: Boolean = false,
    /** Gemma écrit en ce moment. */
    val refining: Boolean = false,
    /** La paire choisie n'est pas installée. */
    val missing: Boolean = false,
    /** Tout l'écran est partagé, pas une seule appli. */
    val whole: Boolean = false,
    /** Ce qui empêche de traduire cet écran (capture interdite, écran partagé). */
    val problem: String? = null,
)

/**
 * La traduction d'un écran en direct. Android prête l'image d'une seule appli, choisie par
 * l'utilisateur, ou de tout l'écran ; Glyphe y lit le texte quand elle s'arrête de bouger, le traduit et pose la
 * traduction par-dessus. Les touchers vont à l'appli.
 *
 * Tout l'écran partagé ([whole]), l'image contient aussi ce que Glyphe y pose. Il sait exactement quoi :
 * il remet à la place de ses plaques ce qu'il avait lu dessous ([clean]), et annonce à [Motion] ce que
 * chaque point va devenir ([announce]). Rien ne clignote, et la traduction ne se relit pas elle-même.
 *
 * Rien n'est écrit : l'image lue remplace la précédente en mémoire, et les traductions déjà faites
 * (gardées pour ne pas les refaire) disparaissent avec le service.
 */
@RequiresApi(34)
class LiveService : Service() {
    private val main = Handler(Looper.getMainLooper())
    private val thread = HandlerThread("ecran").apply { start() }
    private val handler = Handler(thread.looper)
    private val dispatcher = handler.asCoroutineDispatcher()
    private val scope = CoroutineScope(SupervisorJob() + dispatcher)
    private lateinit var settings: Settings
    private lateinit var translator: Translator
    private lateinit var gemma: GemmaTranslator
    private val latin = lazy { MlKitEngine() }
    private val chinese = lazy { PaddleEngine(applicationContext, chinese = true) }

    private var projection: MediaProjection? = null
    private var display: VirtualDisplay? = null
    private var reader: ImageReader? = null
    private var windows: LiveWindows? = null
    private var opacity = 0.8f

    private lateinit var state: MutableStateFlow<LiveState>

    // --- Tout ce qui suit ne se touche que sur le fil « ecran ».
    private val motion = Motion()
    private var image: Image? = null
    private var frameW = 0
    private var frameH = 0
    /** La taille de l'appli captée, si Android l'a dite : autre que l'écran, elle est en écran partagé. */
    private var content: Pair<Int, Int>? = null
    /** L'écran vient de tourner : l'image prêtée n'est pas encore à la bonne échelle. */
    private var turning = false
    private var reading: Job? = null
    private var refine: Job? = null
    /** Compte les changements d'écran ou de langue : une lecture commencée avant ne se pose plus. */
    private var era = 0
    /** L'image de la dernière lecture : le calque se calcule d'après elle. */
    private var under: Bitmap? = null
    private var spare: Bitmap? = null
    private var shown: List<Passage> = emptyList()
    private var lines: List<Pair<Quad, List<Pair<String, Quad>>>> = emptyList()
    private val fast = memory()
    private val fine = memory()
    private lateinit var layer: Layer
    /** Tout l'écran est partagé, et non une seule appli. */
    private var whole = false
    /** Les plaques affichées en ce moment. */
    private var plates: List<Plate> = emptyList()
    /** Celles qu'une autre vient de remplacer, et quand. */
    private var fading: List<Pair<Long, Plate>> = emptyList()
    /** Des images sont passées sans être comparées. */
    private var unseen = false

    private fun memory() = object : LinkedHashMap<String, String>(64, 0.75f, true) {
        override fun removeEldestEntry(e: MutableMap.MutableEntry<String, String>?) = size > 1500
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val grant = intent?.takeIf { it.action != STOP }?.let {
            @Suppress("DEPRECATION") it.getParcelableExtra<Intent>(GRANT)
        }
        if (grant == null || projection != null) { finish(); return START_NOT_STICKY }
        settings = Settings(this)
        Lang.set(Lang.parse(settings.uiLang))
        translator = Translator.get(this)
        gemma = GemmaTranslator.get(this)
        startForeground(ID, notification(), ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION)
        // Au plus ce qu'Android accepte pour laisser passer les touchers.
        opacity = getSystemService(InputManager::class.java).maximumObscuringOpacityForTouch.coerceIn(0.5f, 1f)
        layer = Layer(opacity)
        whole = intent.getBooleanExtra(WHOLE, false)
        state = MutableStateFlow(LiveState(settings.liveSrc, settings.liveTgt, whole = whole))
        val p = try { getSystemService(MediaProjectionManager::class.java).getMediaProjection(Activity.RESULT_OK, grant)!! } catch (e: Exception) { finish(); return START_NOT_STICKY }
        projection = p
        p.registerCallback(callback, handler)
        val b = bounds()
        frameW = b.width(); frameH = b.height()
        statusBar = statusBarHeight()
        val r = newReader()
        reader = r
        display = p.createVirtualDisplay("Glyphe", frameW, frameH, resources.displayMetrics.densityDpi, DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR, r.surface, null, handler)
        windows = LiveWindows(this, state, opacity, LiveWindows.Actions(
            stop = ::finish,
            original = { state.update { it.copy(original = !it.original) }; windows?.refresh(); scope.launch { announce(plates, plates, false) } },
            gemma = { on -> state.value.let { if (GemmaTranslator.suits(it.src, it.tgt)) settings.liveGemma = on }; scope.launch { state.update { it.copy(gemma = on) }; refine?.cancel(); refine = null; repaint(state.value); if (on) refine(state.value) } },
            languages = { src, tgt -> if (src != null) { settings.liveSrc = src; settings.liveTgt = tgt; scope.launch { fast.clear(); fine.clear(); state.update { it.copy(src = src, tgt = tgt, gemma = it.gemmaInstalled && byGemma(src, tgt)) }; again() } } },
            pairState = { src, tgt -> if (translator.missing(src, tgt).isEmpty()) L("prêt", "ready") else com.didyme.glyphe.ui.mo(translator.sizeOf(translator.missing(src, tgt))) },
            open = ::openGlyphe,
        )).also { it.show() }
        running.value = true
        scope.launch {
            val g = gemma.installed()
            state.update { it.copy(gemmaInstalled = g, gemma = g && byGemma(it.src, it.tgt)) }
            while (isActive) { tick(); delay(100) }
        }
        return START_NOT_STICKY
    }

    /** Gemma affine-t-il d'office ? Pas dans les langues où Bergamot est meilleur ; le panneau permet de l'essayer. */
    private fun byGemma(src: String, tgt: String) = settings.liveGemma && GemmaTranslator.suits(src, tgt)

    private fun bounds(): Rect = getSystemService(WindowManager::class.java).maximumWindowMetrics.bounds

    @SuppressLint("WrongConstant")
    private fun newReader() = ImageReader.newInstance(frameW, frameH, PixelFormat.RGBA_8888, 3)

    private val callback = object : MediaProjection.Callback() {
        override fun onStop() { main.post(::finish) }
        /**
         * Android redit aussi la taille quand rien n'a changé : à chaque passage de l'écran de 120 à
         * 60 Hz et retour, jusqu'à deux fois par seconde. Tout effacer à ce moment-là faisait sauter la
         * traduction, et la redessiner relançait l'écran à 120 Hz. Seule compte la première annonce
         * après une rotation : elle dit que l'image est maintenant à sa place.
         */
        override fun onCapturedContentResize(width: Int, height: Int) {
            val size = width to height
            if (size == content && !turning) return
            turning = false
            content = size
            resize()
        }
        override fun onCapturedContentVisibilityChanged(isVisible: Boolean) { main.post { windows?.visible(isVisible) } }
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        scope.launch { if (bounds().let { it.width() != frameW || it.height() != frameH }) resize() }
    }

    /** L'écran a tourné, ou l'appli a changé de taille. */
    private fun resize() {
        val b = bounds()
        if (b.width() != frameW || b.height() != frameH) {
            frameW = b.width(); frameH = b.height()
            statusBar = statusBarHeight()
            image?.close(); image = null
            val r = newReader()
            display?.resize(frameW, frameH, resources.displayMetrics.densityDpi)
            display?.surface = r.surface
            reader?.close()
            reader = r
            under = null; spare = null
            turning = true
        }
        again()
        val c = content
        val part = !whole && c != null && (abs(c.first - frameW) > 2 || abs(c.second - frameH) > 2)
        state.update { it.copy(problem = if (part) L("Mettez l’appli en plein écran", "Make the app full screen") else null) }
    }

    /** Langue ou écran changés : on repart de l'écran tel qu'il est. */
    private fun again() {
        era++
        reading?.cancel(); refine?.cancel(); refine = null
        put(emptyList(), emptyList())
        lines = emptyList()
        motion.reset()
        state.update { it.copy(reading = true, refining = false, missing = false) }
    }

    // --- Regarder -------------------------------------------------------------------------------

    private fun tick() {
        val now = SystemClock.elapsedRealtime()
        val next = try { reader?.acquireLatestImage() } catch (_: IllegalStateException) { null }
        if (next != null) {
            image?.close()
            image = next
            unseen = true
            // Tout l'écran a été choisi dans la fenêtre d'Android.
            if (!whole && sharesWholeScreen(next)) { whole = true; content = null; state.update { it.copy(whole = true, problem = null) }; again() }
        }
        val im = image ?: return
        if (whole && windows?.busy(now) == true) return
        if (unseen) {
            // Une case tue le reste jusqu'à ce qu'elle soit posée : l'image est alors à revoir.
            unseen = whole && !motion.settled(now)
            motion.feed(samples(im), now)?.let(::moved)
        }
        if (reading?.isActive != true && motion.ready(now)) read(now)
    }

    /** Un point sur [Motion.COLS] × [Motion.ROWS], pris directement dans la mémoire de l'image. */
    private fun samples(im: Image): ByteArray {
        val p = im.planes[0]
        val buf = p.buffer
        val out = ByteArray(Motion.COLS * Motion.ROWS)
        val masks = masks()
        var o = 0
        for (y in 0 until Motion.ROWS) {
            val row = (y * 2 + 1) * im.height / (2 * Motion.ROWS) * p.rowStride
            for (x in 0 until Motion.COLS) {
                val px = (x * 2 + 1) * im.width / (2 * Motion.COLS)
                val i = row + px * p.pixelStride
                if (masks.any { it.contains(px, (y * 2 + 1) * im.height / (2 * Motion.ROWS)) }) out[o++] = 0 else out[o++] = (((buf.get(i).toInt() and 255) + 2 * (buf.get(i + 1).toInt() and 255) + (buf.get(i + 2).toInt() and 255)) shr 2).toByte()
            }
        }
        return out
    }

    private fun moved(tiles: BooleanArray) {
        val many = tiles.count { it } > Motion.TILES * 35 / 100
        if (many) { reading?.cancel(); refine?.cancel(); refine = null; era++ }
        val kept = if (many) emptyList() else shown.filterNot { p -> p.lines.any { Motion.touches(tiles, it, frameW, frameH) } }
        if (kept.size != shown.size) {
            shown = kept
            val keep = kept.toSet()
            windows?.keep(keep)
            val (stay, gone) = plates.partition { it.passage in keep }
            plates = stay
            // Tout a bougé : l'image dira d'elle-même ce qu'il en est.
            if (!many) announce(gone, emptyList(), true)
        }
    }

    // --- Tout l'écran : Glyphe dans l'image --------------------------------------------------------

    /** Ce qui ne se regarde pas : la barre d'état (l'heure, les icônes) et notre bouton. */
    private fun masks(): List<Rect> = if (!whole) emptyList() else listOfNotNull(Rect(0, 0, frameW, statusBar), button())

    private fun button(): Rect? = windows?.buttonBounds()?.let { r -> Rect(r).apply { val m = (6 * resources.displayMetrics.density).toInt(); inset(-m, -m) } }

    /** La hauteur de la barre d'état, relue quand l'écran tourne. */
    private var statusBar = 0

    private fun statusBarHeight() = getSystemService(WindowManager::class.java).maximumWindowMetrics.windowInsets.getInsetsIgnoringVisibility(WindowInsets.Type.statusBars()).top

    /** Dit à [Motion] ce que l'image va montrer là où des plaques partent ([gone]) et arrivent ([come]). */
    private fun announce(gone: List<Plate>, come: List<Plate>, reread: Boolean) {
        val b = under
        if (!whole || b == null || gone.isEmpty() && come.isEmpty()) return
        val at = ArrayList<Int>(); val to = ArrayList<Byte>()
        val hidden = state.value.original
        val masks = masks()
        for (y in 0 until Motion.ROWS) for (x in 0 until Motion.COLS) {
            val px = (x * 2 + 1) * frameW / (2 * Motion.COLS)
            val py = (y * 2 + 1) * frameH / (2 * Motion.ROWS)
            fun on(p: Plate) = px >= p.x && px < p.right && py >= p.y && py < p.bottom
            val new = come.firstOrNull(::on)
            if (new == null && gone.none(::on) || masks.any { it.contains(px, py) }) continue
            val c = b.getPixel(px, py)
            at += y * Motion.COLS + x
            to += luma(if (new == null || hidden) c else Layer.shown(new.bitmap.getPixel(px - new.x, py - new.y), c, opacity))
        }
        motion.own(at.toIntArray(), to.toByteArray(), SystemClock.elapsedRealtime(), reread)
        unseen = true
    }

    private fun luma(c: Int) = (((c shr 16 and 255) + 2 * (c shr 8 and 255) + (c and 255)) shr 2).toByte()

    /** L'écran sans Glyphe : sous nos plaques, ce qui y était ; à la place du bouton et de l'heure, un aplat. */
    private fun clean(b: Bitmap) {
        val canvas = Canvas(b)
        val before = under
        val now = SystemClock.elapsedRealtime()
        // Une plaque remplacée à l'instant est peut-être encore dans l'image.
        fading = fading.filter { now - it.first < Motion.SETTLE }
        if (before != null && !state.value.original) for (p in plates + fading.map { it.second }) Rect(p.x, p.y, p.right, p.bottom).let { canvas.drawBitmap(before, it, it, null) }
        for (r in masks()) {
            flat.color = b.getPixel(r.left.coerceIn(0, frameW - 1), (if (r.top <= 0) r.bottom else r.top).coerceIn(0, frameH - 1))
            canvas.drawRect(r, flat)
        }
    }

    private val flat = Paint()

    /**
     * Écran entier partagé : notre propre bouton est dans l'image. On le reconnaît à ses couleurs, à
     * l'endroit où il est posé.
     */
    private fun sharesWholeScreen(im: Image): Boolean {
        val r = windows?.buttonBounds() ?: return false
        if (r.left < 0 || r.top < 0 || r.right > im.width || r.bottom > im.height || r.width() < 20) return false
        val p = im.planes[0]
        var accent = 0; var dark = 0; var n = 0
        for (y in r.top until r.bottom step 2) for (x in r.left until r.right step 2) {
            val i = y * p.rowStride + x * p.pixelStride
            val c = IntArray(3) { p.buffer.get(i + it).toInt() and 255 }
            n++
            if (abs(c[0] - 0xFF) < 12 && abs(c[1] - 0xC2) < 12 && abs(c[2] - 0x1A) < 20) accent++
            if (abs(c[0] - 0x0C) < 6 && abs(c[1] - 0x0C) < 6 && abs(c[2] - 0x0B) < 6) dark++
        }
        return accent * 100 > n && dark * 100 > 45 * n
    }

    // --- Lire et traduire -----------------------------------------------------------------------

    private fun bitmap(im: Image): Bitmap {
        val p = im.planes[0]
        val stride = p.rowStride / p.pixelStride
        val b = spare?.takeIf { it.width == stride && it.height == im.height && it !== under } ?: Bitmap.createBitmap(stride, im.height, Bitmap.Config.ARGB_8888)
        p.buffer.rewind()
        b.copyPixelsFromBuffer(p.buffer)
        return b
    }

    private fun read(now: Long) {
        val im = image ?: return
        if (state.value.problem != null) { motion.read(now); state.update { it.copy(reading = false) }; return }
        val touched = motion.read(now)
        val mine = era
        val b = bitmap(im)
        if (whole) clean(b)
        val button = if (whole) button() else null
        val w = frameW
        val h = frameH
        val s = state.value
        state.update { it.copy(reading = true) }
        reading = scope.launch {
            try {
                if (translator.missing(s.src, s.tgt).isNotEmpty()) { state.update { it.copy(missing = true, reading = false) }; return@launch }
                val run = if (s.src == "zh") {
                    val m = PaddleEngine.Memory({ Motion.touches(touched, it, w, h) }, lines)
                    chinese.value.recognize(b, m).also { if (era == mine) lines = m.lines }
                } else latin.value.recognize(b)
                val t1 = SystemClock.elapsedRealtime()
                val found = Overlay.passages(run.layout).filter { p -> translatable(p.source, s.src, s.tgt) && (button == null || p.lines.none { hits(it, button) }) }
                val todo = found.map { it.source }.distinct().filter { it !in fast }
                translator.translate(todo, s.src, s.tgt).forEachIndexed { i, t -> fast[todo[i]] = tidy(todo[i], t) }
                if (era != mine) return@launch
                val same = found.map { it.source } == shown.map { it.source }
                motion.done(same)
                val unsettled = motion.unsettled()
                val still = found.filterNot { p -> p.lines.any { Motion.touches(unsettled, it, w, h) } }
                spare = under; under = b
                put(still, layer.plates(b, texts(still, s)))
                // Des durées et des nombres, jamais le texte de l'écran.
                Log.i("Glyphe", "écran : ${run.totalMs} ms de lecture, ${SystemClock.elapsedRealtime() - t1} ms de traduction (${todo.size} neufs), ${still.size} passages")
                state.update { it.copy(reading = false, problem = if (run.layout.isEmpty && black(b)) L("Cette appli interdit les captures", "This app blocks captures") else null) }
                if (s.gemma) refine(s)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                Log.w("Glyphe", "écran : échec", e)
                state.update { it.copy(reading = false, problem = L("Échec de la lecture", "Reading failed")) }
            }
        }
    }

    /** À moitié sous le bouton : la phrase serait lue avec un trou. */
    private fun hits(q: Quad, r: Rect) = q.corners.let { c -> c.minOf { it.x } < r.right && c.maxOf { it.x } > r.left && c.minOf { it.y } < r.bottom && c.maxOf { it.y } > r.top }

    private fun translatable(t: String, src: String, tgt: String) =
        if (src == "zh") t.any(Cjk::isHan) else LanguageGuess.hasWords(t) && !ADDRESS.matches(t) && LanguageGuess.guess(t) != tgt

    /** Ce qu'il y a à poser : une adresse ou un nom que la traduction laisse tel quel n'est pas recouvert. */
    private fun texts(passages: List<Passage>, s: LiveState) = passages.map { it to best(it.source, s) }
        .filter { (p, t) -> !t.filter(Char::isLetterOrDigit).equals(p.source.filter(Char::isLetterOrDigit), ignoreCase = true) }

    private fun best(t: String, s: LiveState) = (if (s.gemma) fine[t] else null) ?: fast[t] ?: t

    /** Un bouton ne finit pas par un point : les deux moteurs en ajoutent volontiers un. */
    private fun tidy(source: String, out: String) =
        if (out.endsWith('.') && !out.endsWith("..") && source.trimEnd().lastOrNull()?.let { it.isLetterOrDigit() } == true) out.dropLast(1) else out

    private fun black(b: Bitmap): Boolean {
        for (y in 1..40) for (x in 1..20) if (b.getPixel(x * frameW / 21, y * frameH / 41) and 0xFFFFFF != 0) return false
        return true
    }

    /**
     * L'écran est resté immobile : Gemma reprend, de haut en bas, les textes qu'il n'a pas encore
     * vus. Il suit l'écran : après chaque lot, il regarde de nouveau ce qui est affiché.
     */
    private fun refine(s: LiveState) {
        if (refine?.isActive == true) return
        val tried = HashSet<String>()
        refine = scope.launch {
            delay(700)
            try {
                while (true) {
                    val pack = ArrayList<String>()
                    var weight = 0
                    for (t in shown.map { it.source }.distinct()) {
                        if (t in fine || t in tried || !GemmaTranslator.fits(t)) continue
                        if (pack.size == 12 || pack.isNotEmpty() && weight + Cjk.weight(t) > 700) break
                        pack += t; weight += Cjk.weight(t)
                    }
                    if (pack.isEmpty()) break
                    tried += pack
                    state.update { it.copy(refining = true) }
                    // Rappelé depuis le fil de Gemma.
                    gemma.translateLines(pack, s.src, s.tgt) { i, t -> scope.launch { if (same(s)) { fine[pack[i]] = tidy(pack[i], t); repaint(s) } } }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                Log.w("Glyphe", "écran : Gemma a échoué", e)
            } finally {
                state.update { it.copy(refining = false) }
            }
        }
    }

    private fun same(s: LiveState) = state.value.let { it.src == s.src && it.tgt == s.tgt && it.gemma == s.gemma }

    private var painted = 0L
    private var repaint: Job? = null

    /** Refait les plaques, au plus trois fois par seconde pendant que Gemma écrit. */
    private fun repaint(s: LiveState) {
        if (repaint?.isActive == true) return
        repaint = scope.launch {
            delay((painted + 300 - SystemClock.elapsedRealtime()).coerceAtLeast(0))
            val b = under
            if (b != null && shown.isNotEmpty() && same(s)) put(shown, layer.plates(b, texts(shown, s)))
            painted = SystemClock.elapsedRealtime()
        }
    }

    private fun put(passages: List<Passage>, new: List<Plate>) {
        shown = passages
        windows?.plates(new)
        val (same, changed) = new.partition { n -> plates.any { it.x == n.x && it.y == n.y && it.bitmap.sameAs(n.bitmap) } }
        val replaced = plates.filterNot { p -> same.any { it.x == p.x && it.y == p.y && it.bitmap.sameAs(p.bitmap) } }
        if (whole) SystemClock.elapsedRealtime().let { now -> fading = fading.filter { now - it.first < Motion.SETTLE } + replaced.map { now to it } }
        announce(replaced, changed, false)
        plates = new
    }

    // --- Vie du service -------------------------------------------------------------------------

    private fun openGlyphe() {
        startActivity(Intent(this, MainActivity::class.java).setAction(MainActivity.LIVE).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    private fun notification(): Notification {
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CHANNEL, L("Traduction d’un écran", "Screen translation"), NotificationManager.IMPORTANCE_LOW))
        val stop = PendingIntent.getService(this, 1, Intent(this, LiveService::class.java).setAction(STOP), PendingIntent.FLAG_IMMUTABLE)
        val open = PendingIntent.getActivity(this, 2, Intent(this, MainActivity::class.java).setAction(MainActivity.LIVE), PendingIntent.FLAG_IMMUTABLE)
        return Notification.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_translate)
            .setContentTitle(L("Glyphe traduit un écran", "Glyphe is translating a screen"))
            .setContentText(L("Sur le téléphone, sans rien garder", "On the phone, nothing is kept"))
            .setContentIntent(open).setOngoing(true)
            .addAction(Notification.Action.Builder(null, L("Arrêter", "Stop"), stop).build())
            .build()
    }

    /** Sur le fil principal. */
    private fun finish() {
        windows?.close(); windows = null
        projection?.let { p -> projection = null; p.unregisterCallback(callback); p.stop() }
        stopSelf()
    }

    override fun onDestroy() {
        running.value = false
        finish()
        scope.cancel()
        handler.post {
            display?.release(); image?.close(); reader?.close()
            thread.quitSafely()
        }
        // Une lecture peut encore finir sa dernière ligne : le moteur se ferme derrière elle.
        if (chinese.isInitialized()) chinese.value.closeLater()
        if (latin.isInitialized()) latin.value.close()
        super.onDestroy()
    }

    companion object {
        const val GRANT = "accord"
        private const val WHOLE = "ecran-entier"

        /** Une adresse web ou de courriel se montre telle quelle : traduite, elle tromperait.
         * Les icônes voisines d'une barre d'adresse se lisent comme des signes isolés. */
        val ADDRESS = Regex("""(\S\s+)*\S*\w[./@:]\w\S*(\s+\S)*""")
        private const val STOP = "com.didyme.glyphe.STOP"
        private const val CHANNEL = "ecran"
        private const val ID = 7

        val running = MutableStateFlow(false)

        /** [whole] : tout l'écran a été demandé à Android, et non une seule appli. */
        fun start(ctx: Context, grant: Intent, whole: Boolean) {
            ctx.startForegroundService(Intent(ctx, LiveService::class.java).putExtra(GRANT, grant).putExtra(WHOLE, whole))
        }

        fun stop(ctx: Context) { ctx.startService(Intent(ctx, LiveService::class.java).setAction(STOP)) }

        /** Partager une seule appli : à partir d'Android 14. */
        val supported get() = Build.VERSION.SDK_INT >= 34
    }
}
