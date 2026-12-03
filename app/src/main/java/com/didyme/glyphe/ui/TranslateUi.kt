package com.didyme.glyphe.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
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
import com.didyme.glyphe.Tr
import com.didyme.glyphe.TrStatus
import com.didyme.glyphe.translate.Languages
import com.didyme.glyphe.ui.theme.G
import com.didyme.glyphe.ui.theme.T
import java.util.Locale

/** Ce que les écrans de traduction demandent à l'appelant. */
class TrActions(
    /** Ouvre la feuille de Réserve qui propose les modèles manquants. */
    val install: (List<String>, String) -> Unit,
    val retry: () -> Unit,
    /** Langues choisies : départ (`null` = deviner), arrivée. */
    val languages: (String?, String) -> Unit,
    /** Poids et état des modèles pour une paire : « prêt » ou « 73 Mo ». */
    val pairState: (String, String) -> String,
    /** Feuille de la sélection : Gemma (vrai) ou Bergamot. */
    val setGemma: (Boolean) -> Unit = {},
)

/** Le moteur de la sélection : « Gemma | Bergamot », l'actif en surbrillance. */
@Composable
fun EngineChip(gemma: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.clip(RoundedCornerShape(20.dp)).background(G.Surf2).padding(3.dp)) {
        listOf("Gemma" to true, "Bergamot" to false).forEach { (name, isGemma) ->
            val on = gemma == isGemma
            Text(
                name,
                style = T.Label.copy(fontSize = 13.sp, color = if (on) G.Bg else G.Ink2),
                modifier = Modifier.clip(RoundedCornerShape(17.dp)).background(if (on) G.Accent else Color.Transparent)
                    .tap { if (!on) onChange(isGemma) }.padding(horizontal = 12.dp, vertical = 6.dp),
            )
        }
    }
}

/** « Anglais → Français », cliquable : ouvre le choix des langues. */
@Composable
fun PairChip(tr: Tr, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier.clip(RoundedCornerShape(20.dp)).background(G.Surf2).tap(onClick = onClick)
            .padding(start = 14.dp, end = 10.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            (if (tr.srcAuto) "${Languages.name(tr.src)} (auto)" else Languages.name(tr.src)) + "  →  " + Languages.name(tr.tgt),
            style = T.Label.copy(fontSize = 14.sp), maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.width(4.dp))
        Icon(Ic.Chevron, null, tint = G.Ink2, modifier = Modifier.size(18.dp))
    }
}

/** L'état d'une traduction qui n'a pas abouti : modèles à installer, Réserve absente, échec, en cours. */
@Composable
fun TrNotice(tr: Tr, actions: TrActions, compact: Boolean = false) {
    when (tr.status) {
        TrStatus.Working -> Row(verticalAlignment = Alignment.CenterVertically) {
            CircularProgressIndicator(Modifier.size(18.dp), color = G.Accent, strokeWidth = 2.dp)
            Spacer(Modifier.width(12.dp))
            Text(if (tr.engine == "Gemma") "Gemma se prépare… quelques secondes" else "Traduction ${Languages.pair(tr.src, tr.tgt)}…", style = T.Small, maxLines = 2)
        }
        TrStatus.Missing -> Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                if (tr.engine == "Gemma") "Gemma 4 E2B s’installe dans Réserve · ${mo(tr.missingBytes)} (ou choisissez Bergamot)"
                else "La traduction ${Languages.pair(tr.src, tr.tgt)} s’installe dans Réserve · ${mo(tr.missingBytes)}",
                style = T.Small, modifier = Modifier.weight(1f), maxLines = if (compact) 3 else 4,
            )
            Spacer(Modifier.width(12.dp))
            PrimaryButton("Installer", { actions.install(tr.missing, "Pour traduire ${Languages.pair(tr.src, tr.tgt)} le texte des images") }, Modifier.width(124.dp), height = 44.dp)
        }
        TrStatus.NoReserve -> Text(
            "Installez Réserve pour traduire : c’est elle qui télécharge les modèles. Glyphe reste sans accès à Internet.",
            style = T.Small,
        )
        TrStatus.Failed -> Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Échec de la traduction · ${tr.error}", style = T.Small, modifier = Modifier.weight(1f), maxLines = 3, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.width(12.dp))
            SecondaryButton("Réessayer", actions.retry, Modifier.width(124.dp), height = 44.dp)
        }
        TrStatus.Done -> Unit
    }
}

/** La traduction de la sélection, dans une feuille comme « Texte brut ». */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TranslateSheet(
    tr: Tr,
    actions: TrActions,
    onCopy: (String) -> Unit,
    onShare: (String) -> Unit,
    onOnImage: () -> Unit,
    onDismiss: () -> Unit,
) {
    var picking by remember { mutableStateOf(false) }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = G.Surf,
        scrimColor = G.Bg.copy(alpha = 0.55f),
        shape = RoundedCornerShape(topStart = 30.dp, topEnd = 30.dp),
        dragHandle = { Box(Modifier.padding(top = 10.dp).width(40.dp).height(5.dp).clip(RoundedCornerShape(3.dp)).background(Color(0xFF3A3934))) },
    ) {
        Column(
            Modifier.fillMaxWidth().fillMaxHeight(0.82f).navigationBarsPadding().padding(start = 22.dp, end = 22.dp, top = 16.dp, bottom = 22.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Traduction", style = T.Title)
                    Text(meta(tr), style = T.Meta, maxLines = 1)
                }
                RoundIconButton(Ic.Close, "Fermer", onDismiss, bg = G.Surf2)
            }
            if (picking) {
                LanguagePicker(tr, actions, Modifier.weight(1f)) { picking = false }
                return@Column
            }
            if (tr.canGemma) Row(verticalAlignment = Alignment.CenterVertically) {
                PairChip(tr, { picking = true }, Modifier.weight(1f, fill = false))
                Spacer(Modifier.width(8.dp))
                EngineChip(tr.gemma, actions.setGemma)
            } else PairChip(tr, { picking = true })
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Text(tr.source, style = T.Small.copy(color = G.Ink3), maxLines = 6, overflow = TextOverflow.Ellipsis)
                Hairline()
                when {
                    // Gemma écrit : le texte arrive au fil de l'eau.
                    tr.status == TrStatus.Working && tr.text.isNotEmpty() -> Text(tr.text, style = T.Body.copy(color = G.Ink.copy(alpha = 0.7f)))
                    tr.status != TrStatus.Done -> TrNotice(tr, actions)
                    tr.translated == 0 -> Text("Ce texte est déjà en ${Languages.name(tr.tgt).lowercase()}.", style = T.Small)
                    else -> SelectionContainer { Text(tr.text, style = T.Body.copy(color = G.Ink.copy(alpha = 0.94f))) }
                }
            }
            val ready = tr.status == TrStatus.Done && tr.translated > 0
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                SecondaryButton("Partager", { if (ready) onShare(tr.text) }, Modifier.weight(1f), height = 54.dp)
                SecondaryButton("Sur l’image", onOnImage, Modifier.weight(1f), height = 54.dp)
                PrimaryButton("Copier", { onCopy(tr.text) }, Modifier.weight(1f), height = 54.dp, enabled = ready)
            }
        }
    }
}

/** Choix des langues, dans la feuille ou dans un panneau : départ (ou deviner) puis arrivée. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LanguagePicker(tr: Tr, actions: TrActions, modifier: Modifier = Modifier, onDone: () -> Unit) {
    Column(modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        SectionLabel("Depuis")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Pill("Deviner", null, tr.srcAuto) { actions.languages(null, tr.tgt); onDone() }
            for (c in Languages.READABLE) Pill(Languages.name(c), null, !tr.srcAuto && tr.src == c) {
                actions.languages(c, if (c == tr.tgt) (if (c == "fr") "en" else "fr") else tr.tgt); onDone()
            }
        }
        Spacer(Modifier.height(4.dp))
        SectionLabel("Vers")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            for (c in Languages.ALL) {
                if (c == tr.src) continue
                Pill(Languages.name(c), actions.pairState(tr.src, c).takeIf { c != tr.src }, tr.tgt == c) {
                    actions.languages(tr.src.takeUnless { tr.srcAuto }, c); onDone()
                }
            }
        }
        Text("La langue d’arrivée est retenue. « Deviner » reconnaît la langue de chaque bloc de texte.", style = T.Small)
    }
}

@Composable
private fun Pill(label: String, note: String?, selected: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.heightIn(min = 40.dp).clip(RoundedCornerShape(20.dp))
            .background(if (selected) G.Accent else G.Surf2)
            .then(if (selected) Modifier else Modifier.border(1.dp, G.Rule, RoundedCornerShape(20.dp)))
            .tap(onClick = onClick).padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, style = T.Label.copy(fontSize = 14.sp, color = if (selected) G.OnAccent else G.Ink))
        if (note != null) {
            Spacer(Modifier.width(8.dp))
            Text(note, style = T.Meta.copy(fontSize = 11.sp, color = if (selected) G.OnAccent.copy(alpha = 0.7f) else G.Ink3))
        }
    }
}

/**
 * La barre du bas en mode « Traduire » : la paire de langues, puis Original / Texte / Copier.
 * Tant que la traduction n'est pas prête, l'état (modèles à installer…) prend la place des cases.
 */
@Composable
fun TranslateBar(
    tr: Tr,
    showTranslation: Boolean,
    actions: TrActions,
    onLanguages: () -> Unit,
    onToggle: () -> Unit,
    onText: () -> Unit,
    onCopy: () -> Unit,
    onClose: () -> Unit,
) {
    Column(Modifier.fillMaxSize().padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            PairChip(tr, onLanguages)
            Text(
                if (tr.status != TrStatus.Done) "" else if (tr.translated == 0) "rien à traduire" else plural(tr.translated, "bloc") + " · " + seconds(tr.ms),
                style = T.Meta, modifier = Modifier.weight(1f).padding(horizontal = 8.dp), maxLines = 1,
                overflow = TextOverflow.Ellipsis, textAlign = androidx.compose.ui.text.style.TextAlign.End,
            )
            RoundIconButton(Ic.Close, "Quitter la traduction", onClose, bg = G.Surf2)
        }
        if (tr.status != TrStatus.Done) {
            Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.CenterStart) { TrNotice(tr, actions, compact = true) }
        } else Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val has = tr.translated > 0
            ActionTile(Ic.Eye, if (showTranslation) "Original" else "Traduction", onToggle, enabled = has)
            ActionTile(Ic.Text, "Texte traduit", onText, enabled = has)
            ActionTile(Ic.Copy, "Copier", onCopy, primary = true, enabled = has)
        }
    }
}

private fun meta(tr: Tr) = when (tr.status) {
    TrStatus.Done -> listOf(seconds(tr.ms), tr.engine, "hors ligne").joinToString(" · ")
    TrStatus.Working -> if (tr.engine == "Gemma" && tr.text.isNotEmpty()) "Gemma écrit… · hors ligne" else "${tr.engine} · hors ligne"
    else -> "${tr.engine} · hors ligne"
}

fun mo(bytes: Long) = if (bytes >= 1_000_000_000) "%.1f Go".format(Locale.FRANCE, bytes / 1e9) else "${(bytes + 500_000) / 1_000_000} Mo"
private fun seconds(ms: Long) = if (ms < 1000) "$ms ms" else "%.1f s".format(Locale.FRANCE, ms / 1000.0)

/** Le choix des langues du mode « Traduire », dans sa propre feuille. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LanguageSheet(tr: Tr, actions: TrActions, onDismiss: () -> Unit) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = G.Surf,
        scrimColor = G.Bg.copy(alpha = 0.55f),
        shape = RoundedCornerShape(topStart = 30.dp, topEnd = 30.dp),
        dragHandle = { Box(Modifier.padding(top = 10.dp).width(40.dp).height(5.dp).clip(RoundedCornerShape(3.dp)).background(Color(0xFF3A3934))) },
    ) {
        Column(
            Modifier.fillMaxWidth().navigationBarsPadding().padding(start = 22.dp, end = 22.dp, top = 16.dp, bottom = 22.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Langues", style = T.Title, modifier = Modifier.weight(1f))
                RoundIconButton(Ic.Close, "Fermer", onDismiss, bg = G.Surf2)
            }
            LanguagePicker(tr, actions, onDone = onDismiss)
        }
    }
}
