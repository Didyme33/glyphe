package com.didyme.glyphe.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.didyme.glyphe.Doc
import com.didyme.glyphe.Tr
import com.didyme.glyphe.TrStatus
import androidx.activity.compose.BackHandler
import com.didyme.glyphe.text.Selection
import com.didyme.glyphe.ui.theme.G
import com.didyme.glyphe.ui.theme.Mono
import com.didyme.glyphe.ui.theme.T
import kotlinx.coroutines.delay

/** Ce que l'appelant sait faire d'un texte : le système Android, pas l'écran. */
class TextActions(
    val copy: (String) -> Unit,
    val share: (String) -> Unit,
    val search: (String) -> Unit,
    val say: (String) -> Unit,
)

/** La traduction, vue de l'écran de lecture. */
class TrState(
    val sheet: Tr?,
    val image: Tr?,
    val showTranslation: Boolean,
    val sheetActions: TrActions,
    val imageActions: TrActions,
    val translateSelection: (Selection) -> Unit,
    val translateImage: (Selection?) -> Unit,
    val closeSheet: () -> Unit,
    val closeImage: () -> Unit,
    val toggleOriginal: () -> Unit,
)

private sealed interface Bottom {
    data object Actions : Bottom
    data class Dragging(val count: Int) : Bottom
    data class Copied(val words: Int, val joined: Boolean) : Bottom
}

@Composable
fun ReaderScreen(
    doc: Doc?,
    engineName: String,
    joinLines: Boolean,
    onJoinLines: (Boolean) -> Unit,
    actions: TextActions,
    tr: TrState,
    onBack: () -> Unit,
    onEngine: () -> Unit,
) {
    val key = doc?.recentId
    val layout = doc?.run?.layout
    var selection by remember(key) { mutableStateOf<Selection?>(null) }
    var menu by remember(key) { mutableStateOf(false) }
    var dragging by remember(key) { mutableStateOf(false) }
    var copied by remember(key) { mutableStateOf<Bottom.Copied?>(null) }
    var sheet by remember(key) { mutableStateOf(false) }
    var everSelected by remember(key) { mutableStateOf(false) }
    var trLangs by remember(key) { mutableStateOf(false) }
    val imageTr = tr.image

    BackHandler(enabled = imageTr != null) { tr.closeImage() }

    LaunchedEffect(copied) {
        if (copied != null) {
            delay(2200)
            copied = null
        }
    }

    fun copy(sel: Selection) {
        val l = layout ?: return
        actions.copy(l.text(sel, joinLines))
        copied = Bottom.Copied(sel.count, joinLines)
        menu = false
    }

    val wordCount = layout?.words?.size ?: 0
    val subtitle = when {
        doc == null -> "Ouverture…"
        doc.error != null -> "Échec · ${doc.error}"
        layout == null -> "Lecture · $engineName"
        wordCount == 0 -> "Aucun texte · $engineName"
        else -> "${plural(wordCount, "mot")} · $engineName"
    }

    Box(Modifier.fillMaxSize().background(G.Bg)) {
        Column(Modifier.fillMaxSize()) {
            Row(
                Modifier.fillMaxWidth().statusBarsPadding().height(64.dp).padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                RoundIconButton(Ic.Back, "Retour", onBack)
                Spacer(Modifier.size(8.dp))
                Column(Modifier.weight(1f)) {
                    Text(doc?.title ?: "…", style = T.Strong, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(subtitle, style = T.Meta, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                RoundIconButton(Ic.Gauge, "Moteur", onEngine)
            }

            Box(Modifier.weight(1f).fillMaxWidth()) {
                if (doc == null) {
                    CircularProgressIndicator(Modifier.align(Alignment.Center), color = G.Accent, strokeWidth = 2.dp)
                } else {
                    ImageTextView(
                        bitmap = doc.bitmap,
                        layout = layout,
                        selection = selection,
                        onSelection = {
                            selection = it
                            if (it != null) everSelected = true
                        },
                        overlay = imageTr?.takeIf { it.status == TrStatus.Done && tr.showTranslation }?.lines,
                        busy = imageTr?.status == TrStatus.Working,
                        menuVisible = menu,
                        onMenuVisible = { menu = it },
                        onDragging = { dragging = it },
                    ) {
                        val sel = selection
                        if (sel != null && layout != null) {
                            val items = buildList {
                                add(MenuItem("Copier") { copy(sel) })
                                // La traduction se pose tout de suite sur la photo ; la feuille (texte, choix
                                // Gemma / Bergamot) s'ouvre depuis la barre du bas.
                                add(MenuItem("Traduire") { tr.translateImage(sel); selection = null; menu = false })
                                if (sel != layout.all) add(MenuItem("Tout sélectionner", Ic.SelectAll) { selection = layout.all; menu = true })
                                add(MenuItem("Partager", Ic.Share) { actions.share(layout.text(sel, joinLines)); menu = false })
                                if (sel.count <= 12) add(MenuItem("Rechercher", Ic.Search) { actions.search(layout.text(sel, true)); menu = false })
                            }
                            FloatingMenu(items)
                        }
                    }
                    val hint = when {
                        doc.error != null -> "La lecture a échoué. Essayez un autre moteur."
                        layout == null -> null
                        wordCount == 0 -> "Aucun texte trouvé dans cette image"
                        imageTr != null -> null
                        !everSelected -> "Appui long sur un mot pour sélectionner"
                        else -> null
                    }
                    androidx.compose.animation.AnimatedVisibility(
                        hint != null, enter = fadeIn(), exit = fadeOut(),
                        modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 12.dp),
                    ) {
                        Text(
                            hint.orEmpty(), style = T.Small.copy(color = Color(0xFFD8D3C8), fontSize = 13.sp),
                            modifier = Modifier.clip(RoundedCornerShape(16.dp)).background(Color(0xB80C0C0B))
                                .padding(horizontal = 14.dp, vertical = 8.dp),
                        )
                    }
                }
            }

            val bottom: Bottom = when {
                dragging && selection != null -> Bottom.Dragging(selection!!.count)
                copied != null -> copied!!
                else -> Bottom.Actions
            }
            Box(
                Modifier.navigationBarsPadding().padding(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 12.dp)
                    .fillMaxWidth().height(if (imageTr != null) 176.dp else 116.dp).clip(RoundedCornerShape(28.dp)).background(G.Surf),
            ) {
              if (imageTr != null) {
                TranslateBar(
                    tr = imageTr, showTranslation = tr.showTranslation, actions = tr.imageActions,
                    onLanguages = { trLangs = true }, onToggle = tr.toggleOriginal,
                    onText = { (imageTr.sel ?: layout?.all)?.let(tr.translateSelection) },
                    onCopy = { actions.copy(imageTr.text); actions.say("Traduction copiée") },
                    onClose = tr.closeImage,
                )
              } else {
                AnimatedContent(bottom, transitionSpec = { fadeIn() togetherWith fadeOut() }, label = "bottom",
                    contentKey = { it::class }) { b ->
                    when (b) {
                        Bottom.Actions -> Row(
                            Modifier.fillMaxSize().padding(12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            val has = wordCount > 0
                            ActionTile(Ic.SelectAll, "Tout sélectionner", {
                                selection = layout?.all; menu = true; everSelected = true
                            }, enabled = has)
                            ActionTile(Ic.Text, "Texte brut", { sheet = true }, enabled = has)
                            ActionTile(Ic.Translate, "Traduire", { selection = null; menu = false; tr.translateImage(null) }, enabled = has)
                            ActionTile(Ic.Copy, "Copier tout", { layout?.all?.let { copy(it) } }, primary = true, enabled = has)
                        }
                        is Bottom.Dragging -> Column(
                            Modifier.fillMaxSize().padding(horizontal = 20.dp), verticalArrangement = Arrangement.Center,
                        ) {
                            Row(verticalAlignment = Alignment.Bottom) {
                                Text("${(bottom as? Bottom.Dragging)?.count ?: b.count}", style = T.Num.copy(fontFamily = Mono, fontSize = 28.sp, color = G.Accent))
                                Spacer(Modifier.size(10.dp))
                                Text(
                                    if (((bottom as? Bottom.Dragging)?.count ?: b.count) == 1) "mot sélectionné" else "mots sélectionnés",
                                    style = T.Strong.copy(fontSize = 17.sp), modifier = Modifier.padding(bottom = 3.dp),
                                )
                            }
                            Spacer(Modifier.height(6.dp))
                            Text("Relâchez : le menu Copier apparaît au-dessus de la sélection.", style = T.Small)
                        }
                        is Bottom.Copied -> Row(
                            Modifier.fillMaxSize().padding(horizontal = 20.dp), verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(Modifier.size(48.dp).background(G.Accent, CircleShape), contentAlignment = Alignment.Center) {
                                Icon(Ic.Check, null, tint = G.OnAccent, modifier = Modifier.size(24.dp))
                            }
                            Spacer(Modifier.size(16.dp))
                            Column {
                                Text("Texte copié", style = T.Strong)
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    plural(b.words, "mot") + if (b.joined) ", lignes coupées fusionnées." else ", retours à la ligne conservés.",
                                    style = T.Small,
                                )
                            }
                        }
                    }
                }
              }
            }
        }

        if (sheet && layout != null) {
            TextSheet(
                layout = layout,
                joinLines = joinLines,
                onJoinLines = onJoinLines,
                onCopy = { copy(layout.all!!); sheet = false },
                onShare = { actions.share(layout.text(joinLines)) },
                onDismiss = { sheet = false },
            )
        }

        tr.sheet?.let { t ->
            TranslateSheet(
                tr = t, actions = tr.sheetActions,
                onCopy = { actions.copy(it); actions.say("Traduction copiée") },
                onShare = actions.share,
                // Ouverte depuis la traduction sur l'image : celle-ci est déjà en dessous.
                onOnImage = {
                    if (imageTr != null && imageTr.sel == t.sel) tr.closeSheet()
                    else { tr.translateImage(t.sel); selection = null; menu = false }
                },
                onDismiss = tr.closeSheet,
            )
        }
        if (trLangs && imageTr != null) LanguageSheet(imageTr, tr.imageActions) { trLangs = false }
    }
}

fun plural(n: Int, word: String) = if (n == 1) "1 $word" else "$n ${word}s"
