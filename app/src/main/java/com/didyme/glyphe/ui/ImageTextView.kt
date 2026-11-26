package com.didyme.glyphe.ui

import android.graphics.Bitmap
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.didyme.glyphe.text.Pt
import com.didyme.glyphe.text.Quad
import com.didyme.glyphe.text.Selection
import com.didyme.glyphe.text.TextLayout
import com.didyme.glyphe.translate.Ink
import com.didyme.glyphe.translate.PaintedLine
import com.didyme.glyphe.ui.theme.G
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

private enum class HandleKind { Start, End }

/**
 * L'image, le texte qu'on y a trouvé, et tous les gestes pour le sélectionner.
 *
 * - **appui long** sur un mot : le sélectionne, puis glisser sans lever le doigt étend la sélection ;
 * - **poignées** aux deux bouts : on les tire, une loupe montre ce qu'il y a sous le doigt ;
 * - **double tap** : le mot · **triple** : la ligne · **quadruple** : le bloc ;
 * - **tap** hors sélection : l'efface · tap dedans : affiche ou masque le menu ;
 * - **pincer / deux doigts** : zoom et déplacement ; la sélection reste collée au texte.
 *
 * Tout est calculé dans le repère de l'image : la vue ne fait que convertir le doigt en
 * pixels d'image (`toImg`) et les cadres en pixels d'écran (`toView`).
 */
@Composable
fun ImageTextView(
    bitmap: Bitmap,
    layout: TextLayout?,
    selection: Selection?,
    onSelection: (Selection?) -> Unit,
    menuVisible: Boolean,
    onMenuVisible: (Boolean) -> Unit,
    onDragging: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    /** La traduction peinte sur l'image (mode « Traduire »), ou `null`. */
    overlay: List<PaintedLine>? = null,
    /** Une traduction est en cours : le balayage lumineux reprend. */
    busy: Boolean = false,
    menu: @Composable () -> Unit,
) {
    val image = remember(bitmap) { bitmap.asImageBitmap() }
    val density = LocalDensity.current
    val haptics = LocalHapticFeedback.current

    var viewSize by remember { mutableStateOf(IntSize.Zero) }
    var scale by remember(bitmap) { mutableFloatStateOf(0f) } // 0 = pas encore ajusté à la vue
    var offset by remember(bitmap) { mutableStateOf(Offset.Zero) }
    var loupeAt by remember { mutableStateOf<Offset?>(null) }

    fun fitScale() = if (viewSize.width == 0) 1f
    else min(viewSize.width.toFloat() / bitmap.width, viewSize.height.toFloat() / bitmap.height)

    /** Garde l'image dans la vue : centrée tant qu'elle est plus petite, bord à bord sinon. */
    fun clamp(s: Float, o: Offset): Offset {
        val w = bitmap.width * s
        val h = bitmap.height * s
        val x = if (w <= viewSize.width) (viewSize.width - w) / 2 else o.x.coerceIn(viewSize.width - w, 0f)
        val y = if (h <= viewSize.height) (viewSize.height - h) / 2 else o.y.coerceIn(viewSize.height - h, 0f)
        return Offset(x, y)
    }

    if (scale == 0f && viewSize != IntSize.Zero) {
        scale = fitScale()
        offset = clamp(scale, Offset.Zero)
    }

    fun toView(p: Pt) = Offset(p.x * scale + offset.x, p.y * scale + offset.y)
    fun toImg(v: Offset) = Pt((v.x - offset.x) / scale, (v.y - offset.y) / scale)

    val lineQuads = remember(layout) { layout?.lines?.map { pad(it.quad) }.orEmpty() }
    val highlights = remember(layout, selection) {
        if (layout == null || selection == null) emptyList() else layout.highlight(selection).map { pad(it) }
    }

    // Lu depuis le détecteur de gestes, qui vit plus longtemps qu'une sélection.
    val hl by rememberUpdatedState(highlights)

    // Positions des poignées à l'écran : la barre suit le bord du premier et du dernier mot.
    val knobR = with(density) { 7.dp.toPx() }
    fun handleGeometry(kind: HandleKind): Triple<Offset, Offset, Offset>? {
        if (hl.isEmpty()) return null
        return if (kind == HandleKind.Start) {
            val q = hl.first()
            val top = toView(q.tl)
            val bottom = toView(q.bl)
            Triple(top, bottom, top + (top - bottom).unit() * knobR)
        } else {
            val q = hl.last()
            val top = toView(q.tr)
            val bottom = toView(q.br)
            Triple(top, bottom, bottom + (bottom - top).unit() * knobR)
        }
    }

    val scan = rememberInfiniteTransition(label = "scan")
    val scanY by scan.animateFloat(
        0f, 1f, infiniteRepeatable(tween(1400, easing = LinearEasing), RepeatMode.Reverse), label = "scanY"
    )

    val cur by rememberUpdatedState(Triple(layout, selection, menuVisible))
    val onSel by rememberUpdatedState(onSelection)
    val onMenu by rememberUpdatedState(onMenuVisible)
    val onDrag by rememberUpdatedState(onDragging)

    // Suivi des taps successifs pour distinguer simple, double, triple, quadruple.
    var lastTapAt by remember { mutableLongStateOf(0L) }
    var lastTapPos by remember { mutableStateOf(Offset.Zero) }
    var tapCount by remember { mutableStateOf(0) }

    Box(
        modifier
            .fillMaxSize()
            .onSizeChanged {
                val refit = scale == 0f || scale == fitScale()
                viewSize = it
                if (refit) {
                    scale = fitScale()
                    offset = clamp(scale, Offset.Zero)
                }
            }
            .pointerInput(bitmap) {
                val slopPx = 14.dp.toPx()
                val handleHit = 30.dp.toPx()
                val tapRadius = 48.dp.toPx()

                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val (lay, sel, _) = cur

                    /** Glisser : une borne reste fixe, l'autre suit le doigt (décalé de [grab]). */
                    suspend fun AwaitPointerEventScope.dragSelect(
                        id: PointerId, fixed: Int, grab: Offset,
                    ) {
                        if (lay == null) return
                        onDrag(true)
                        onMenu(false)
                        var last = cur.second
                        while (true) {
                            val ev = awaitPointerEvent()
                            val c = ev.changes.firstOrNull { it.id == id } ?: break
                            if (!c.pressed) break
                            val target = c.position + grab
                            loupeAt = target
                            val w = lay.nearestWord(toImg(target)) ?: continue
                            val next = Selection.between(fixed, w.index)
                            if (next != last) {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                last = next
                                onSel(next)
                            }
                            c.consume()
                        }
                        loupeAt = null
                        onDrag(false)
                        onMenu(true)
                    }

                    // 1. Une poignée ? On la saisit tout de suite, sans attendre d'appui long.
                    if (sel != null && lay != null) {
                        val hit = HandleKind.entries.mapNotNull { k ->
                            val (a, b, knob) = handleGeometry(k) ?: return@mapNotNull null
                            val d = min(
                                (down.position - knob).getDistance(),
                                segDist(down.position, a, b) + handleHit / 3,
                            )
                            if (d <= handleHit) k to d else null
                        }.minByOrNull { it.second }?.first
                        if (hit != null) {
                            down.consume()
                            val (a, b, _) = handleGeometry(hit)!!
                            val grab = (a + b) / 2f - down.position
                            val fixed = if (hit == HandleKind.Start) sel.end else sel.start
                            dragSelect(down.id, fixed, grab)
                            return@awaitEachGesture
                        }
                    }

                    // 2. Attendre de savoir ce que fait le doigt : lever, bouger, deuxième doigt, ou rester.
                    var outcome = 0 // 1 = levé, 2 = bougé ou pincé
                    var upPos = down.position
                    val timedOut = withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
                        while (outcome == 0) {
                            val ev = awaitPointerEvent()
                            val c = ev.changes.firstOrNull { it.id == down.id }
                            outcome = when {
                                ev.changes.count { it.pressed } >= 2 -> 2
                                c == null -> 1
                                !c.pressed -> { upPos = c.position; 1 }
                                (c.position - down.position).getDistance() > viewConfiguration.touchSlop -> 2
                                else -> 0
                            }
                        }
                    } == null

                    when {
                        timedOut -> {
                            // Appui long : le mot sous le doigt, puis on étend en glissant.
                            val w = lay?.wordAt(toImg(down.position), slopPx / scale)
                            if (w != null) {
                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                onSel(Selection(w.index, w.index))
                                dragSelect(down.id, w.index, Offset.Zero)
                            } else {
                                transform { z, p, c -> applyTransform(z, p, c, scale, offset, ::fitScale, ::clamp) { s, o -> scale = s; offset = o } }
                            }
                        }
                        outcome == 1 -> {
                            val now = System.currentTimeMillis()
                            tapCount = if (now - lastTapAt < viewConfiguration.doubleTapTimeoutMillis * 1.5 &&
                                (upPos - lastTapPos).getDistance() < tapRadius
                            ) tapCount + 1 else 1
                            lastTapAt = now
                            lastTapPos = upPos
                            if (lay == null) return@awaitEachGesture
                            val p = toImg(upPos)
                            when (tapCount) {
                                1 -> when {
                                    sel == null -> Unit
                                    lay.highlight(sel).any { it.distanceTo(p) <= slopPx / scale } -> onMenu(!cur.third)
                                    else -> { onSel(null); onMenu(false) }
                                }
                                else -> lay.wordAt(p, slopPx / scale)?.let { w ->
                                    val s = when (tapCount) {
                                        2 -> Selection(w.index, w.index)
                                        3 -> lay.lineSelection(w.index)
                                        else -> lay.blockSelection(w.index)
                                    }
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onSel(s)
                                    onMenu(true)
                                }
                            }
                        }
                        else -> transform { z, p, c -> applyTransform(z, p, c, scale, offset, ::fitScale, ::clamp) { s, o -> scale = s; offset = o } }
                    }
                }
            }
    ) {
        Canvas(Modifier.fillMaxSize()) {
            if (scale == 0f) return@Canvas

            fun DrawScope.scene(s: Float, o: Offset) {
                withTransform({
                    translate(o.x, o.y)
                    scale(s, s, pivot = Offset.Zero)
                }) {
                    drawImage(
                        image,
                        dstSize = IntSize(bitmap.width, bitmap.height),
                        filterQuality = FilterQuality.Medium,
                    )
                    if (overlay != null) drawIntoCanvas { Ink.draw(it.nativeCanvas, overlay) }
                    else for (q in lineQuads) drawPath(q.path(), G.Lift)
                    for (q in highlights) drawPath(q.path(), G.Highlight)
                }
            }

            scene(scale, offset)

            if (layout == null || busy) {
                // Lecture (ou traduction) en cours : un balayage lumineux sur l'image.
                val top = offset.y
                val h = bitmap.height * scale
                val band = 90.dp.toPx()
                val y = top + (h - band) * scanY
                if (layout == null) drawRect(Color(0x66000000), topLeft = Offset(offset.x, top), size = Size(bitmap.width * scale, h))
                drawRect(
                    Brush.verticalGradient(
                        0f to Color.Transparent, 0.5f to G.Accent.copy(alpha = 0.35f), 1f to Color.Transparent,
                        startY = y, endY = y + band,
                    ),
                    topLeft = Offset(offset.x, y), size = Size(bitmap.width * scale, band),
                )
            }

            for (k in HandleKind.entries) {
                val (a, b, knob) = handleGeometry(k) ?: continue
                drawLine(G.Handle, a, b, strokeWidth = 2.dp.toPx())
                drawCircle(G.HandleRing, knobR + 2.dp.toPx(), knob)
                drawCircle(G.Handle, knobR, knob)
            }

            loupeAt?.let { at ->
                val lw = 132.dp.toPx()
                val lh = 88.dp.toPx()
                val m = 1.7f
                val cx = at.x.coerceIn(lw / 2 + 8.dp.toPx(), size.width - lw / 2 - 8.dp.toPx())
                val cy = max(lh / 2 + 8.dp.toPx(), at.y - 84.dp.toPx())
                val center = Offset(cx, cy)
                val box = Rect(center - Offset(lw / 2, lh / 2), Size(lw, lh))
                val rr = RoundRect(box, CornerRadius(lh / 2))
                drawRoundRect(Color(0x66000000), box.topLeft + Offset(0f, 6.dp.toPx()), Size(lw, lh), CornerRadius(lh / 2))
                val clip = Path().apply { addRoundRect(rr) }
                clipPath(clip) {
                    drawRect(G.Bg, box.topLeft, Size(lw, lh))
                    scene(scale * m, center + (offset - at) * m)
                }
                drawRoundRect(G.Rule, box.topLeft, Size(lw, lh), CornerRadius(lh / 2), style = Stroke(1.dp.toPx()))
            }
        }

        if (menuVisible && highlights.isNotEmpty()) {
            val margin = with(density) { 10.dp.toPx() }
            val gap = with(density) { 22.dp.toPx() }
            Box(
                Modifier.layout { measurable, constraints ->
                    val p = measurable.measure(constraints.copy(minWidth = 0, minHeight = 0))
                    val pts = highlights.flatMap { it.corners }.map { toView(it) }
                    val top = pts.minOf { it.y }
                    val bottom = pts.maxOf { it.y }
                    val cx = (pts.minOf { it.x } + pts.maxOf { it.x }) / 2
                    val x = (cx - p.width / 2).coerceIn(margin, max(margin, constraints.maxWidth - p.width - margin))
                    val above = top - gap - p.height
                    val below = bottom + gap
                    val y = when {
                        above >= margin -> above
                        below + p.height <= constraints.maxHeight - margin -> below
                        else -> margin // sélection plus grande que la vue : en haut
                    }
                    layout(constraints.maxWidth, constraints.maxHeight) {
                        p.place(IntOffset(x.roundToInt(), y.roundToInt()))
                    }
                }
            ) { menu() }
        }
    }
}

/** Pincer et glisser jusqu'à ce que tous les doigts soient levés. */
private suspend fun AwaitPointerEventScope.transform(
    apply: (zoom: Float, pan: Offset, centroid: Offset) -> Unit,
) {
    while (true) {
        val ev = awaitPointerEvent()
        if (ev.changes.none { it.pressed }) break
        val z = ev.calculateZoom()
        val p = ev.calculatePan()
        if (z != 1f || p != Offset.Zero) apply(z, p, ev.calculateCentroid(useCurrent = true))
        ev.changes.forEach { if (it.positionChanged()) it.consume() }
    }
}

private inline fun applyTransform(
    zoom: Float, pan: Offset, centroid: Offset,
    scale: Float, offset: Offset,
    fit: () -> Float, clamp: (Float, Offset) -> Offset,
    set: (Float, Offset) -> Unit,
) {
    val f = fit()
    val s = (scale * zoom).coerceIn(f, f * 8f)
    val k = s / scale
    val o = centroid - (centroid - offset) * k + pan
    set(s, clamp(s, o))
}

/** Élargit un cadre de texte pour que le surlignage respire autour des lettres. */
private fun pad(q: Quad): Quad {
    val h = q.height
    val down = (q.bl - q.tl).let { val n = hypot(it.x, it.y); if (n == 0f) Pt(0f, 1f) else it * (1f / n) }
    val right = (q.tr - q.tl).let { val n = hypot(it.x, it.y); if (n == 0f) Pt(1f, 0f) else it * (1f / n) }
    val v = down * (h * 0.12f)
    val r = right * (h * 0.08f)
    return Quad(q.tl - v - r, q.tr - v + r, q.br + v + r, q.bl + v - r)
}

private fun Quad.path() = Path().apply {
    moveTo(tl.x, tl.y); lineTo(tr.x, tr.y); lineTo(br.x, br.y); lineTo(bl.x, bl.y); close()
}

private fun Offset.unit(): Offset {
    val d = getDistance()
    return if (d == 0f) Offset(0f, -1f) else this / d
}

private fun segDist(p: Offset, a: Offset, b: Offset): Float {
    val ab = b - a
    val len2 = ab.x * ab.x + ab.y * ab.y
    if (len2 == 0f) return (p - a).getDistance()
    val t = (((p - a).x * ab.x + (p - a).y * ab.y) / len2).coerceIn(0f, 1f)
    return (p - (a + ab * t)).getDistance()
}
