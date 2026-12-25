package com.didyme.glyphe.ui

import com.didyme.glyphe.L
import com.didyme.glyphe.plural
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
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.didyme.glyphe.Tr
import com.didyme.glyphe.TrStatus
import com.didyme.glyphe.models.Download
import com.didyme.glyphe.translate.Languages
import com.didyme.glyphe.ui.theme.G
import com.didyme.glyphe.ui.theme.T
import java.util.Locale

/**
 * Version autonome : les téléchargements en cours, par modèle. `null` dans la version « reserve »
 * (les modèles s'installent alors dans Réserve).
 */
val LocalDownloads = compositionLocalOf<Map<String, Download>?> { null }

/** Ce que les écrans de traduction demandent à l'appelant. */
class TrActions(
    /** Installe les modèles manquants : feuille de Réserve, ou téléchargement (version autonome). */
    val install: (List<String>, String) -> Unit,
    /** Version autonome : arrête le téléchargement de ces modèles. */
    val cancel: (List<String>) -> Unit = {},
    val retry: () -> Unit,
    /** Langues choisies : départ (`null` = deviner), arrivée. */
    val languages: (String?, String) -> Unit,
    /** Poids et état des modèles pour une paire : « prêt » ou « 73 Mo ». */
    val pairState: (String, String) -> String,
    /** Feuille de la sélection : Gemma (vrai) ou Bergamot. */
    val setGemma: (Boolean) -> Unit = {},
    /** Les langues de départ proposées : celles qu'on sait lire sur une image, ou toutes pour un texte. */
    val sources: List<String> = Languages.READABLE,
    /** « Deviner » est-il proposé ? */
    val detect: Boolean = true,
    /** Pourquoi Glyphe demande un modèle (montré par Réserve). */
    val purpose: (Tr) -> String = { L("Pour traduire ${Languages.pair(it.src, it.tgt)} le texte des images", "To translate image text ${Languages.pair(it.src, it.tgt)}") },
    /** Sous le choix des langues. */
    val hint: () -> String = { L("La langue d’arrivée est retenue. « Deviner » reconnaît la langue de chaque bloc de texte.", "The target language is remembered. “Detect” recognizes the language of each text block.") },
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
            (if (tr.src.isEmpty()) L("Deviner", "Detect") else if (tr.srcAuto) "${Languages.name(tr.src)} (auto)" else Languages.name(tr.src)) + "  →  " + Languages.name(tr.tgt),
            style = T.Label.copy(fontSize = 14.sp), maxLines = if (LocalDensity.current.fontScale > 1.3f) 2 else 1, overflow = TextOverflow.Ellipsis,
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
            Text(if (tr.engine == "Gemma") L("Gemma se prépare… quelques secondes", "Gemma is getting ready… a few seconds") else L("Traduction", "Translating") + " ${Languages.pair(tr.src, tr.tgt)}…", style = T.Small, maxLines = 2)
        }
        TrStatus.Missing -> LocalDownloads.current?.let { dl -> MissingDownload(tr, actions, dl, compact) } ?: Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                if (tr.engine == "Gemma") L("Gemma 4 E2B s’installe dans Réserve · ${mo(tr.missingBytes)} (ou choisissez Bergamot)", "Gemma 4 E2B installs through Réserve · ${mo(tr.missingBytes)} (or pick Bergamot)")
                else L("La traduction ${Languages.pair(tr.src, tr.tgt)} s’installe dans Réserve · ${mo(tr.missingBytes)}", "${Languages.pair(tr.src, tr.tgt)} translation installs through Réserve · ${mo(tr.missingBytes)}"),
                style = T.Small, modifier = Modifier.weight(1f), maxLines = if (compact) 3 else 4,
            )
            Spacer(Modifier.width(12.dp))
            PrimaryButton(L("Installer", "Install"), { actions.install(tr.missing, actions.purpose(tr)) }, Modifier.width(124.dp), height = 44.dp)
        }
        TrStatus.NoReserve -> Text(
            L("Installez Réserve pour traduire : c’est elle qui télécharge les modèles. Glyphe reste sans accès à Internet.", "Install Réserve to translate: it downloads the models. Glyphe itself stays offline."),
            style = T.Small,
        )
        TrStatus.Unknown -> Text(
            L("Glyphe ne sait pas encore traduire cette écriture : seulement les alphabets latin et cyrillique, et le chinois.", "Glyphe can’t translate this script yet: only the Latin and Cyrillic alphabets, and Chinese."),
            style = T.Small,
        )
        TrStatus.Failed -> Row(verticalAlignment = Alignment.CenterVertically) {
            Text(L("Échec de la traduction", "Translation failed") + " · ${tr.error}", style = T.Small, modifier = Modifier.weight(1f), maxLines = 3, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.width(12.dp))
            SecondaryButton(L("Réessayer", "Retry"), actions.retry, Modifier.width(124.dp), height = 44.dp)
        }
        TrStatus.Done -> Unit
    }
}

/**
 * Version autonome : les modèles manquants se téléchargent une fois, puis la traduction repart
 * seule. Avant : leur poids et « Télécharger » ; pendant : la progression et « Annuler » ;
 * en échec : la raison et « Réessayer ».
 */
@Composable
private fun MissingDownload(tr: Tr, actions: TrActions, dl: Map<String, Download>, compact: Boolean) {
    val states = tr.missing.mapNotNull { dl[it] }
    val error = states.firstNotNullOfOrNull { it.error }
    val purpose = actions.purpose(tr)
    val gemma = tr.engine == "Gemma"
    when {
        error != null -> Row(verticalAlignment = Alignment.CenterVertically) {
            Text(L("Échec du téléchargement", "Download failed") + " · $error", style = T.Small, modifier = Modifier.weight(1f), maxLines = 3, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.width(12.dp))
            SecondaryButton(L("Réessayer", "Retry"), { actions.install(tr.missing, purpose) }, Modifier.width(124.dp), height = 44.dp)
        }
        states.isNotEmpty() -> {
            val done = tr.missing.sumOf { dl[it]?.done ?: 0L }
            val total = tr.missingBytes.coerceAtLeast(1)
            val waiting = states.all { it.waitingNetwork }
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text(
                            if (gemma) L("Téléchargement de Gemma 4 E2B", "Downloading Gemma 4 E2B")
                            else L("Téléchargement de la traduction ${Languages.pair(tr.src, tr.tgt)}", "Downloading ${Languages.pair(tr.src, tr.tgt)} translation"),
                            style = T.Small, maxLines = 2,
                        )
                        Text(
                            if (waiting) L("En attente du réseau · ", "Waiting for the network · ") + mo(done) + L(" sur ", " of ") + mo(total)
                            else mo(done) + L(" sur ", " of ") + mo(total),
                            style = T.Meta,
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    SecondaryButton(L("Annuler", "Cancel"), { actions.cancel(tr.missing) }, Modifier.width(if (compact) 104.dp else 124.dp), height = 44.dp)
                }
                LinearProgressIndicator(
                    progress = { (done.toFloat() / total).coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp)),
                    color = G.Accent, trackColor = G.Surf2,
                )
            }
        }
        else -> Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                if (gemma) L("Gemma 4 E2B se télécharge une fois · ${mo(tr.missingBytes)}, en Wi-Fi de préférence (ou choisissez Bergamot)", "Gemma 4 E2B downloads once · ${mo(tr.missingBytes)}, preferably on Wi-Fi (or pick Bergamot)")
                else L("La traduction ${Languages.pair(tr.src, tr.tgt)} se télécharge une fois · ${mo(tr.missingBytes)}, puis marche hors ligne", "${Languages.pair(tr.src, tr.tgt)} translation downloads once · ${mo(tr.missingBytes)}, then works offline"),
                style = T.Small, modifier = Modifier.weight(1f), maxLines = if (compact) 3 else 4,
            )
            Spacer(Modifier.width(12.dp))
            PrimaryButton(L("Télécharger", "Download"), { actions.install(tr.missing, purpose) }, Modifier.width(132.dp), height = 44.dp)
        }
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
                    Text(L("Traduction", "Translation"), style = T.Title)
                    Text(meta(tr), style = T.Meta, maxLines = 1)
                }
                RoundIconButton(Ic.Close, L("Fermer", "Close"), onDismiss, bg = G.Surf2)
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
                    tr.translated == 0 -> Text(L("Ce texte est déjà en ${Languages.name(tr.tgt).lowercase()}.", "This text is already in ${Languages.name(tr.tgt)}."), style = T.Small)
                    else -> SelectionContainer { Text(tr.text, style = T.Body.copy(color = G.Ink.copy(alpha = 0.94f))) }
                }
            }
            val ready = tr.status == TrStatus.Done && tr.translated > 0
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                SecondaryButton(L("Partager", "Share"), { if (ready) onShare(tr.text) }, Modifier.weight(1f), height = 54.dp)
                SecondaryButton(L("Sur l’image", "On image"), onOnImage, Modifier.weight(1f), height = 54.dp)
                PrimaryButton(L("Copier", "Copy"), { onCopy(tr.text) }, Modifier.weight(1f), height = 54.dp, enabled = ready)
            }
        }
    }
}

/** Choix des langues, dans la feuille ou dans un panneau : départ (ou deviner) puis arrivée. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LanguagePicker(tr: Tr, actions: TrActions, modifier: Modifier = Modifier, onDone: () -> Unit) {
    Column(modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        SectionLabel(L("Depuis", "From"))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (actions.detect) Pill(L("Deviner", "Detect"), null, tr.srcAuto) { actions.languages(null, tr.tgt); onDone() }
            for (c in actions.sources) Pill(Languages.name(c), null, !tr.srcAuto && tr.src == c) {
                actions.languages(c, if (c == tr.tgt) (if (c == "fr") "en" else "fr") else tr.tgt); onDone()
            }
        }
        Spacer(Modifier.height(4.dp))
        SectionLabel(L("Vers", "To"))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            for (c in Languages.ALL) {
                if (c == tr.src) continue
                Pill(Languages.name(c), if (tr.src.isEmpty()) null else actions.pairState(tr.src, c), tr.tgt == c) {
                    actions.languages(tr.src.takeUnless { tr.srcAuto }, c); onDone()
                }
            }
        }
        Text(actions.hint(), style = T.Small)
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
    Box(Modifier.fillMaxSize()) {
        val done by androidx.compose.animation.core.animateFloatAsState(if (tr.refining) tr.refined.toFloat() / tr.toRefine else 0f, label = "reprise")
        if (tr.refining) Box(Modifier.fillMaxWidth(done).height(3.dp).background(G.Accent))
    Column(Modifier.fillMaxSize().padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f)) { PairChip(tr, onLanguages) }
            Spacer(Modifier.width(8.dp))
            RoundIconButton(Ic.Close, L("Quitter la traduction", "Close translation"), onClose, bg = G.Surf2)
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).padding(start = 4.dp, end = 10.dp)) {
                val (first, second) = barStatus(tr)
                Text(first, style = T.Label.copy(fontSize = 14.sp), maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (second.isNotEmpty()) Text(second, style = T.Meta, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            EngineChip(tr.gemma, actions.setGemma)
        }
        if (tr.status != TrStatus.Done) {
            Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.CenterStart) { TrNotice(tr, actions, compact = true) }
        } else Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val has = tr.translated > 0
            ActionTile(Ic.Eye, if (showTranslation) L("Original", "Original") else L("Traduction", "Translation"), onToggle, enabled = has)
            ActionTile(Ic.Text, L("Texte traduit", "Translated text"), onText, enabled = has)
            ActionTile(Ic.Copy, L("Copier", "Copy"), onCopy, primary = true, enabled = has)
        }
    }
    }
}

/** Sous la paire de langues : qui traduit, et où il en est. */
private fun barStatus(tr: Tr): Pair<String, String> {
    val who = if (tr.chip) "Tensor G6" else "Gemma"
    return when {
        tr.status != TrStatus.Done -> "" to ""
        tr.refining -> L("$who reprend", "$who is refining") to "${tr.refined} / ${tr.toRefine}"
        tr.translated == 0 -> L("Rien à traduire", "Nothing to translate") to ""
        tr.gemmaFailed -> "Bergamot" to L("Gemma a échoué", "Gemma failed")
        tr.engine == "Gemma" -> (if (tr.chip) "Gemma · Tensor G6" else "Gemma") to plural(tr.translated, "bloc", "block")
        else -> "Bergamot" to plural(tr.translated, "bloc", "block") + " · " + seconds(tr.ms)
    }
}

private fun meta(tr: Tr) = if (tr.refining) barStatus(tr).let { (a, b) -> "$a · $b" } else if (tr.gemmaFailed) L("Bergamot · Gemma a échoué", "Bergamot · Gemma failed") else when (tr.status) {
    TrStatus.Done -> listOf(seconds(tr.ms), tr.engine, if (tr.chip) "Tensor G6" else L("hors ligne", "offline")).joinToString(" · ")
    TrStatus.Working -> if (tr.engine == "Gemma" && tr.text.isNotEmpty()) L("Gemma écrit… · hors ligne", "Gemma is writing… · offline") else "${tr.engine} · " + L("hors ligne", "offline")
    else -> "${tr.engine} · " + L("hors ligne", "offline")
}

/** « 37 Mo », « 2,5 Go » : espace insécable, l'unité ne passe jamais seule à la ligne. */
fun mo(bytes: Long) = if (bytes >= 1_000_000_000) "%.1f\u00A0${L("Go", "GB")}".format(com.didyme.glyphe.Lang.locale, bytes / 1e9) else "${(bytes + 500_000) / 1_000_000}\u00A0${L("Mo", "MB")}"
private fun seconds(ms: Long) = if (ms < 1000) "$ms ms" else "%.1f s".format(com.didyme.glyphe.Lang.locale, ms / 1000.0)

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
                Text(L("Langues", "Languages"), style = T.Title, modifier = Modifier.weight(1f))
                RoundIconButton(Ic.Close, L("Fermer", "Close"), onDismiss, bg = G.Surf2)
            }
            LanguagePicker(tr, actions, onDone = onDismiss)
        }
    }
}
