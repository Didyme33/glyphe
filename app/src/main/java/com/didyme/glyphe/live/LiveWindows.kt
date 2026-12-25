package com.didyme.glyphe.live

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.PixelFormat
import android.graphics.Rect
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.view.WindowManager.LayoutParams
import androidx.annotation.RequiresApi
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.didyme.glyphe.translate.Passage
import com.didyme.glyphe.ui.LiveButton
import com.didyme.glyphe.ui.LivePanel
import com.didyme.glyphe.ui.theme.GlypheTheme
import kotlinx.coroutines.flow.StateFlow

/**
 * Les fenêtres posées sur l'autre appli : la traduction (les touchers la traversent), le bouton
 * Glyphe, et le panneau qu'il ouvre. Tout se fait sur le fil principal.
 */
@RequiresApi(34)
class LiveWindows(
    private val context: Context,
    private val state: StateFlow<LiveState>,
    opacity: Float,
    private val actions: Actions,
) {
    class Actions(
        val stop: () -> Unit,
        val original: () -> Unit,
        val gemma: (Boolean) -> Unit,
        val languages: (String?, String) -> Unit,
        val pairState: (String, String) -> String,
        val open: () -> Unit,
    )

    private val wm = context.getSystemService(WindowManager::class.java)
    private val main = Handler(Looper.getMainLooper())
    private val density = context.resources.displayMetrics.density
    private val owner = Owner()

    private val sheet = Sheet(context)
    private val sheetParams = LayoutParams(
        LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT, LayoutParams.TYPE_APPLICATION_OVERLAY,
        LayoutParams.FLAG_NOT_TOUCHABLE or LayoutParams.FLAG_NOT_FOCUSABLE or LayoutParams.FLAG_LAYOUT_IN_SCREEN or LayoutParams.FLAG_LAYOUT_NO_LIMITS,
        PixelFormat.TRANSLUCENT,
    ).apply {
        alpha = opacity
        layoutInDisplayCutoutMode = LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
        fitInsetsTypes = 0
        windowAnimations = 0
        title = "Glyphe, traduction"
    }

    private val button = compose { val s by state.collectAsState(); LiveButton(s, ::openPanel, ::drag) }
    private val buttonParams = floating(LayoutParams.WRAP_CONTENT, 0).apply {
        gravity = Gravity.BOTTOM or Gravity.END
        x = (14 * density).toInt(); y = (88 * density).toInt() // au-dessus des onglets que beaucoup d'applis ont en bas
        title = "Glyphe"
    }

    private var panel: ComposeView? = null
    private var shown = false
    private var closed = false
    @Volatile private var bounds: Rect? = null
    /** Le panneau est ouvert ou le bouton bouge : sur un écran entier partagé, l'image n'est pas à lire. */
    @Volatile private var busyUntil = 0L

    private fun floating(width: Int, flags: Int) = LayoutParams(
        width, LayoutParams.WRAP_CONTENT, LayoutParams.TYPE_APPLICATION_OVERLAY,
        LayoutParams.FLAG_NOT_FOCUSABLE or LayoutParams.FLAG_NOT_TOUCH_MODAL or flags, PixelFormat.TRANSLUCENT,
    )

    fun show() {
        owner.start()
        wm.addView(sheet, sheetParams)
        wm.addView(button, buttonParams)
        shown = true
        button.viewTreeObserver.addOnDrawListener { locate() }
    }

    /** Où est le bouton à l'écran, une fois dessiné ; sert à reconnaître un partage de l'écran entier. */
    private fun locate() {
        if (button.width == 0) return
        val p = IntArray(2).also(button::getLocationOnScreen)
        val r = Rect(p[0], p[1], p[0] + button.width, p[1] + button.height)
        // Pris en compte un peu plus tard : l'image captée est en retard sur l'écran.
        main.postDelayed({ bounds = r.takeIf { !closed && button.visibility == View.VISIBLE } }, 150)
    }

    fun buttonBounds(): Rect? = bounds

    fun busy(now: Long) = now < busyUntil

    private fun busyFor(ms: Long) { busyUntil = SystemClock.elapsedRealtime() + ms }

    fun plates(plates: List<Plate>) { main.post { sheet.set(plates) } }

    /** Ne garde que les plaques de ces passages : les autres ont bougé. */
    fun keep(passages: Set<Passage>) { main.post { sheet.keep(passages) } }

    /** L'appli traduite n'est plus à l'écran : rien ne doit rester sur la suivante. */
    fun visible(on: Boolean) {
        if (closed || !shown) return
        if (!on) closePanel()
        sheet.visibility = if (on) View.VISIBLE else View.INVISIBLE
        button.visibility = if (on) View.VISIBLE else View.GONE
    }

    private fun drag(dx: Float, dy: Float) {
        val b = wm.maximumWindowMetrics.bounds
        buttonParams.x = (buttonParams.x - dx).toInt().coerceIn(0, (b.width() - button.width).coerceAtLeast(0))
        buttonParams.y = (buttonParams.y - dy).toInt().coerceIn(0, (b.height() - button.height - 48 * density).toInt().coerceAtLeast(0))
        if (!closed) { busyFor(400); wm.updateViewLayout(button, buttonParams); button.post(::locate) }
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun openPanel() {
        if (panel != null || closed) return
        val v = compose {
            val s by state.collectAsState()
            LivePanel(s, actions, ::closePanel)
        }
        v.setOnTouchListener { _, e -> if (e.action == MotionEvent.ACTION_OUTSIDE) { closePanel(); true } else false }
        val screen = wm.maximumWindowMetrics.bounds
        val width = minOf(screen.width() - (24 * density).toInt(), (560 * density).toInt())
        wm.addView(v, floating(width, LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH).apply {
            gravity = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
            y = (12 * density).toInt()
            title = "Glyphe, panneau"
        })
        panel = v
        busyUntil = Long.MAX_VALUE
        button.visibility = View.GONE
        bounds = null
    }

    private fun closePanel() {
        panel?.let { wm.removeView(it); busyFor(500) }
        panel = null
        if (sheet.visibility == View.VISIBLE) button.visibility = View.VISIBLE
    }

    fun close() {
        if (closed) return
        closePanel()
        closed = true
        bounds = null
        if (shown) { wm.removeView(sheet); wm.removeView(button) }
        owner.stop()
    }

    private fun compose(content: @Composable () -> Unit) = ComposeView(context).apply {
        setViewTreeLifecycleOwner(owner)
        setViewTreeSavedStateRegistryOwner(owner)
        setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnDetachedFromWindow)
        setContent { GlypheTheme { content() } }
    }

    init {
        // « Voir l'original » cache la traduction sans la perdre.
        sheet.hidden = { state.value.original }
    }

    /** Compose demande un cycle de vie, qu'un service n'a pas. */
    private class Owner : LifecycleOwner, SavedStateRegistryOwner {
        private val registry = LifecycleRegistry(this)
        private val saved = SavedStateRegistryController.create(this)
        override val lifecycle: Lifecycle get() = registry
        override val savedStateRegistry get() = saved.savedStateRegistry
        fun start() { saved.performRestore(Bundle()); registry.currentState = Lifecycle.State.RESUMED }
        fun stop() { registry.currentState = Lifecycle.State.DESTROYED }
    }

    /** La traduction, dans le repère de l'écran. */
    private class Sheet(context: Context) : View(context) {
        private var plates: List<Plate> = emptyList()
        private val at = IntArray(2)
        var hidden: () -> Boolean = { false }

        fun set(p: List<Plate>) { plates = p; invalidate() }
        fun keep(passages: Set<Passage>) = set(plates.filter { it.passage in passages })

        override fun onDraw(canvas: Canvas) {
            if (hidden()) return
            getLocationOnScreen(at)
            for (p in plates) canvas.drawBitmap(p.bitmap, (p.x - at[0]).toFloat(), (p.y - at[1]).toFloat(), null)
        }
    }

    fun refresh() { main.post { sheet.invalidate() } }
}
