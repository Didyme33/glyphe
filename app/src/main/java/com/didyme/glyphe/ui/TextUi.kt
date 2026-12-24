package com.didyme.glyphe.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.didyme.glyphe.L
import com.didyme.glyphe.Tr
import com.didyme.glyphe.TrStatus
import com.didyme.glyphe.ui.theme.G
import com.didyme.glyphe.ui.theme.T
import kotlinx.coroutines.launch

private val Read = T.Body.copy(fontSize = 18.sp, lineHeight = 28.sp)

/** La traduction d'une sélection faite dans une autre appli : aussi haute que son texte, pas plus. */
@Composable
fun QuickSheet(
    tr: Tr?,
    source: String,
    actions: TrActions,
    onCopy: (String) -> Unit,
    onShare: (String) -> Unit,
    /** `null` : le texte sélectionné n'est pas modifiable. */
    onReplace: ((String) -> Unit)?,
    onDismiss: () -> Unit,
) {
    var picking by remember { mutableStateOf(false) }
    BottomPanel(onDismiss) { dismiss ->
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f)) { if (tr != null) PairChip(tr, { picking = !picking }) }
            Spacer(Modifier.width(10.dp))
            RoundIconButton(Ic.Close, L("Fermer", "Close"), dismiss, bg = G.Surf2)
        }
        if (picking && tr != null) {
            BackHandler { picking = false }
            LanguagePicker(tr, actions, Modifier.weight(1f, fill = false)) { picking = false }
            return@BottomPanel
        }
        Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Text(source, style = T.Small, maxLines = 4, overflow = TextOverflow.Ellipsis)
            Hairline()
            if (tr == null) Text(L("Rien à traduire ici.", "Nothing to translate here."), style = T.Small) else Result(tr, actions)
        }
        if (tr != null) EngineRow(tr, actions)
        val out = tr?.takeIf { it.status == TrStatus.Done }?.text
        val rest = Modifier.alpha(if (out != null) 1f else 0.4f)
        when {
            onReplace == null -> Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                SecondaryButton(L("Partager", "Share"), { out?.let(onShare) }, rest.weight(1f), height = 54.dp)
                PrimaryButton(L("Copier", "Copy"), { out?.let(onCopy) }, Modifier.weight(1f), height = 54.dp, enabled = out != null)
            }
            else -> {
                // En texte agrandi, trois boutons ne tiennent pas sur une rangée.
                val large = LocalDensity.current.fontScale > 1.3f
                val replace: @Composable (Modifier) -> Unit = { PrimaryButton(L("Remplacer", "Replace"), { out?.let(onReplace) }, it, height = 54.dp, enabled = out != null) }
                if (large) replace(Modifier.fillMaxWidth())
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    SecondaryButton(L("Partager", "Share"), { out?.let(onShare) }, rest.weight(1f), height = 54.dp)
                    SecondaryButton(L("Copier", "Copy"), { out?.let(onCopy) }, rest.weight(1f), height = 54.dp)
                    if (!large) replace(Modifier.weight(1.15f))
                }
            }
        }
    }
}

/**
 * Un panneau posé en bas de l'écran, par-dessus l'autre appli. Toujours calé en bas, même si son
 * contenu grandit pendant qu'il s'ouvre (ce que la feuille de Material 3 ne fait pas) ; il se ferme
 * en le tirant vers le bas, en touchant la page ou par le geste retour.
 */
@Composable
private fun BottomPanel(onDismiss: () -> Unit, content: @Composable ColumnScope.(dismiss: () -> Unit) -> Unit) {
    val scope = rememberCoroutineScope()
    val open = remember { Animatable(0f) }
    val drag = remember { Animatable(0f) }
    var height by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) { open.animateTo(1f, tween(220)) }
    val dismiss: () -> Unit = { scope.launch { open.animateTo(0f, tween(160)); onDismiss() } }
    BackHandler(onBack = dismiss)
    suspend fun release(v: Float) { if (drag.value > height / 4f || (v > 1800f && drag.value > 0f)) dismiss() else drag.animateTo(0f) }
    // Le texte défile d'abord ; arrivé en haut, continuer à tirer descend le panneau.
    val nested = remember {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (drag.value <= 0f || available.y >= 0f) return Offset.Zero
                val y = available.y.coerceAtLeast(-drag.value)
                scope.launch { drag.snapTo(drag.value + y) }
                return Offset(0f, y)
            }
            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                if (available.y <= 0f || source != NestedScrollSource.UserInput) return Offset.Zero
                scope.launch { drag.snapTo(drag.value + available.y) }
                return Offset(0f, available.y)
            }
            override suspend fun onPreFling(available: Velocity): Velocity {
                if (drag.value <= 0f) return Velocity.Zero
                release(available.y)
                return available
            }
        }
    }
    val max = LocalConfiguration.current.screenHeightDp.dp * 0.85f
    val closeLabel = L("Fermer", "Close")
    Box(Modifier.fillMaxSize()) {
        Box(
            Modifier.fillMaxSize().graphicsLayer { alpha = open.value }.background(G.Bg.copy(alpha = 0.55f))
                .clickable(remember { MutableInteractionSource() }, null, onClickLabel = closeLabel, onClick = dismiss),
        )
        Column(
            Modifier.align(Alignment.BottomCenter).widthIn(max = 640.dp).fillMaxWidth().heightIn(max = max)
                .onSizeChanged { height = it.height }
                .graphicsLayer { translationY = (1 - open.value) * height + drag.value }
                .clip(RoundedCornerShape(topStart = 30.dp, topEnd = 30.dp)).background(G.Surf)
                .draggable(
                    rememberDraggableState { d -> scope.launch { drag.snapTo((drag.value + d).coerceAtLeast(0f)) } }, Orientation.Vertical,
                    onDragStopped = { v -> release(v) },
                )
                .nestedScroll(nested)
                .navigationBarsPadding().padding(start = 22.dp, end = 22.dp, top = 10.dp, bottom = 22.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Box(Modifier.align(Alignment.CenterHorizontally).width(40.dp).height(5.dp).clip(RoundedCornerShape(3.dp)).background(Color(0xFF3A3934)))
            content(dismiss)
        }
    }
}

/** Écrire ou coller un texte : il se traduit pendant la frappe. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TextScreen(
    input: String,
    tr: Tr?,
    /** Les langues et le moteur choisis, avant d'avoir écrit. */
    idle: Tr,
    actions: TrActions,
    onInput: (String) -> Unit,
    onPaste: () -> Unit,
    onClear: () -> Unit,
    onSwap: () -> Unit,
    onCopy: (String) -> Unit,
    onShare: (String) -> Unit,
    onBack: () -> Unit,
) {
    var picking by remember { mutableStateOf(false) }
    // Clavier ouvert, la place va au texte et à sa traduction.
    val typing = WindowInsets.isImeVisible
    val shown = tr ?: idle
    Column(
        Modifier.fillMaxSize().background(G.Bg).statusBarsPadding().navigationBarsPadding().imePadding()
            .padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        if (!typing) Row(verticalAlignment = Alignment.CenterVertically) {
            RoundIconButton(Ic.Back, L("Retour", "Back"), onBack, bg = G.Surf2)
            Spacer(Modifier.width(12.dp))
            Text(L("Traduire", "Translate"), style = T.Title)
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f)) { PairChip(shown, { picking = true }) }
            Spacer(Modifier.width(10.dp))
            RoundIconButton(Ic.Swap, L("Inverser les langues", "Swap languages"), onSwap, bg = G.Surf2)
        }
        Column(
            Modifier.fillMaxWidth().weight(1f).clip(RoundedCornerShape(24.dp)).background(G.Surf).padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            val label = L("Texte à traduire", "Text to translate")
            BasicTextField(
                input, onInput,
                Modifier.fillMaxWidth().weight(1f).semantics { contentDescription = label },
                textStyle = Read, cursorBrush = SolidColor(G.Accent),
                decorationBox = { field ->
                    if (input.isEmpty()) Text(L("Écrivez ou collez un texte", "Type or paste some text"), style = Read.copy(color = G.Ink2))
                    field()
                },
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                SecondaryButton(L("Coller", "Paste"), onPaste, Modifier.width(124.dp), icon = Ic.Paste, height = 44.dp)
                Spacer(Modifier.weight(1f))
                if (input.isNotEmpty()) RoundIconButton(Ic.Close, L("Effacer le texte", "Clear the text"), onClear, bg = G.Surf2)
            }
        }
        Column(Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState()).padding(start = 18.dp, end = 18.dp, top = 4.dp)) {
            if (tr != null) Result(tr, actions)
        }
        if (!typing) {
            EngineRow(shown, actions)
            val out = tr?.takeIf { it.status == TrStatus.Done }?.text?.trim()
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                SecondaryButton(L("Partager", "Share"), { out?.let(onShare) }, Modifier.weight(1f).alpha(if (out != null) 1f else 0.4f), height = 54.dp)
                PrimaryButton(L("Copier", "Copy"), { out?.let(onCopy) }, Modifier.weight(1f), height = 54.dp, enabled = out != null)
            }
        }
    }
    if (picking) LanguageSheet(shown, actions) { picking = false }
}

/** La traduction, ce qui l'empêche, ou ce qui en est déjà écrit. */
@Composable
private fun Result(tr: Tr, actions: TrActions) = when {
    tr.status == TrStatus.Working && tr.text.isNotBlank() -> Text(tr.text.trim(), style = Read.copy(color = G.Ink.copy(alpha = 0.7f)))
    tr.status != TrStatus.Done -> TrNotice(tr, actions)
    else -> SelectionContainer { Text(tr.text.trim(), style = Read) }
}

@Composable
private fun EngineRow(tr: Tr, actions: TrActions) = Row(verticalAlignment = Alignment.CenterVertically) {
    Text(
        when {
            tr.gemma && tr.engine != "Gemma" -> L("trop long pour Gemma", "too long for Gemma")
            tr.engine == "Gemma" && tr.status == TrStatus.Working && tr.text.isNotEmpty() -> L("Gemma écrit…", "Gemma is writing…")
            else -> L("hors ligne", "offline")
        },
        style = T.Meta, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis,
    )
    EngineChip(tr.gemma, actions.setGemma)
}

/** L'entrée de l'accueil vers [TextScreen]. */
@Composable
fun TextCard(onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(G.Surf).tap(onClick = onClick).padding(horizontal = 18.dp, vertical = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Ic.Translate, null, tint = G.Accent, modifier = Modifier.size(26.dp))
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(L("Traduire du texte", "Translate text"), style = T.Strong)
            Text(L("Écrire ou coller, 12 langues", "Type or paste, 12 languages"), style = T.Small)
        }
        Icon(Ic.Forward, null, tint = G.Ink2, modifier = Modifier.size(20.dp))
    }
}
