package com.didyme.glyphe.ui

import com.didyme.glyphe.L
import com.didyme.glyphe.Lang
import com.didyme.glyphe.plural
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.TextButton
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.didyme.glyphe.Doc
import com.didyme.glyphe.Bench
import com.didyme.glyphe.models.Catalog
import com.didyme.glyphe.models.Download
import com.didyme.glyphe.models.ModelSpec
import androidx.compose.ui.platform.LocalContext
import com.didyme.glyphe.ocr.OcrEngine
import com.didyme.glyphe.translate.GemmaTranslator
import com.didyme.glyphe.ui.theme.G
import com.didyme.glyphe.ui.theme.T

@Composable
fun EngineScreen(
    engines: List<OcrEngine>,
    selectedId: String,
    doc: Doc?,
    bench: List<Bench>,
    benching: Boolean,
    internetDeclared: Boolean,
    onSelect: (String) -> Unit,
    uiLang: Lang.Choice,
    onUiLang: (Lang.Choice) -> Unit,
    gemmaFirst: Boolean,
    onGemmaFirst: (Boolean) -> Unit,
    onBench: () -> Unit,
    onCopyReport: () -> Unit,
    /** Version autonome : les modèles téléchargés par Glyphe (`null` dans la version « reserve »). */
    models: List<ModelSpec>?,
    downloading: Map<String, Download>,
    onDeleteModel: (String) -> Unit,
    onCancelDownload: (String) -> Unit,
    onDownload: (String) -> Unit,
    onBack: () -> Unit,
) {
    Column(
        Modifier.fillMaxSize().background(G.Bg).verticalScroll(rememberScrollState())
            .statusBarsPadding().navigationBarsPadding().padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.offset(x = (-8).dp)) {
            RoundIconButton(Ic.Back, L("Retour", "Back"), onBack)
            Spacer(Modifier.size(4.dp))
            Text(L("Réglages", "Settings"), style = T.Title.copy(fontSize = 34.sp))
        }

        SectionLabel(L("Langue de l’interface", "App language"))
        Column(Modifier.clip(RoundedCornerShape(20.dp)).background(G.Surf)) {
            listOf(
                Lang.Choice.AUTO to L("Celle du téléphone", "Same as phone"),
                Lang.Choice.FR to "Français",
                Lang.Choice.EN to "English",
            ).forEachIndexed { i, (c, label) ->
                if (i > 0) Hairline()
                Radio(
                    on = c == uiLang, title = label,
                    // « Celle du téléphone » dit ce qu'elle donne ici : français ou anglais.
                    note = if (c == Lang.Choice.AUTO) (if (Lang.system() == "fr") "Français" else "English") else null,
                ) { onUiLang(c) }
            }
        }

        SectionLabel(L("Traduction", "Translation"))
        Column(Modifier.clip(RoundedCornerShape(20.dp)).background(G.Surf)) {
            // Sur un Tensor G6 seulement : le catalogue ne contient ce modèle que là.
            val chip = GemmaTranslator.CHIP in Catalog.get(LocalContext.current)
            Radio(
                on = gemmaFirst, title = L("Gemma d’abord", "Gemma first"),
                note = L("Bergamot tout de suite, puis Gemma reprend.", "Bergamot at once, then Gemma takes over.") +
                    (if (chip) L(" Tensor G6 si possible, sinon Gemma ordinaire.", " Tensor G6 when possible, otherwise the ordinary Gemma.") else "") +
                    L(" Tchèque, slovaque et vers l’ukrainien : Bergamot, meilleur.", " Czech, Slovak and into Ukrainian: Bergamot, which does better."),
            ) { onGemmaFirst(true) }
            Hairline()
            Radio(
                on = !gemmaFirst, title = L("Bergamot seul", "Bergamot only"),
                note = L("Le plus rapide. Gemma reste à un appui, dans chaque traduction.", "The fastest. Gemma is still one tap away in every translation."),
            ) { onGemmaFirst(false) }
        }

        SectionLabel(L("Moteur de lecture", "Reading engine"))
        Column(Modifier.clip(RoundedCornerShape(20.dp)).background(G.Surf)) {
            engines.forEachIndexed { i, e ->
                if (i > 0) Hairline()
                Radio(on = e.id == selectedId, title = e.name, note = e.description) { onSelect(e.id) }
            }
        }

        if (models != null) {
            var deleting by remember { mutableStateOf<ModelSpec?>(null) }
            SectionLabel(L("Modèles de traduction", "Translation models"))
            val catalog = Catalog.get(LocalContext.current)
            Column(Modifier.clip(RoundedCornerShape(20.dp)).background(G.Surf)) {
                val pending = downloading.keys.mapNotNull { catalog[it] }
                if (models.isEmpty() && pending.isEmpty()) Text(
                    L("Aucun pour l’instant. Chaque langue se télécharge la première fois que vous traduisez avec elle.",
                        "None yet. Each language downloads the first time you translate with it."),
                    style = T.Small, modifier = Modifier.padding(16.dp),
                )
                pending.forEachIndexed { i, m ->
                    if (i > 0) Hairline()
                    val d = downloading.getValue(m.id)
                    ModelRow(
                        m.name,
                        d.error ?: if (d.waitingNetwork) L("En attente du réseau", "Waiting for the network") else mo(d.done) + L(" sur ", " of ") + mo(m.sizeBytes),
                        L("Annuler", "Cancel"),
                    ) { onCancelDownload(m.id) }
                }
                models.forEachIndexed { i, m ->
                    if (i > 0 || pending.isNotEmpty()) Hairline()
                    ModelRow(m.name, mo(m.sizeBytes), L("Supprimer", "Delete")) { deleting = m }
                }
                // Sur un Tensor G6 seulement : le catalogue ne contient ce modèle que là.
                catalog[GemmaTranslator.CHIP]?.takeIf { it !in models && it.id !in downloading }?.let { m ->
                    Hairline()
                    ModelRow(m.name, L("Presque deux fois plus rapide · ", "Almost twice as fast · ") + mo(m.sizeBytes), L("Télécharger", "Download")) { onDownload(m.id) }
                }
            }
            deleting?.let { m ->
                AlertDialog(
                    onDismissRequest = { deleting = null },
                    containerColor = G.Surf,
                    title = { Text(L("Supprimer ${m.name} ?", "Delete ${m.name}?"), style = T.Title.copy(fontSize = 20.sp)) },
                    text = { Text(L("${mo(m.sizeBytes)} libérés. Il se retéléchargera si vous en avez besoin.", "Frees ${mo(m.sizeBytes)}. It will download again if you need it."), style = T.Small) },
                    confirmButton = { TextButton({ onDeleteModel(m.id); deleting = null }) { Text(L("Supprimer", "Delete"), color = G.Accent) } },
                    dismissButton = { TextButton({ deleting = null }) { Text(L("Garder", "Keep"), color = G.Ink2) } },
                )
            }
        }

        SectionLabel(L("Dernière analyse", "Last scan"), Modifier.padding(top = 4.dp))
        Column(
            Modifier.clip(RoundedCornerShape(20.dp)).background(G.Surf).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            val run = doc?.run
            if (doc?.error != null) {
                Measure(L("Résultat", "Result"), L("échec", "failed"), accent = true)
                Text(doc.error, style = T.Meta.copy(fontSize = 11.5.sp, lineHeight = 16.sp))
            } else if (doc == null || run == null) {
                Text(
                    if (doc == null) L("Ouvrez une image : chaque lecture est chronométrée ici.", "Open an image: every scan is timed here.") else L("Lecture en cours…", "Reading…"),
                    style = T.Small,
                )
            } else {
                Measure(L("Exécuté sur", "Ran on"), run.backend, accent = true)
                Hairline()
                Measure("Image", "${doc.bitmap.width} × ${doc.bitmap.height} px")
                Measure(L("Décodage", "Decoding"), "${doc.decodeMs} ms")
                run.stages.forEach { (k, v) -> Measure(k, "$v ms") }
                Measure(L("Trouvé", "Found"), "${plural(run.layout.words.size, "mot", "word")} · ${plural(run.layout.lines.size, "ligne", "line")}")
            }
            if (bench.isNotEmpty()) {
                Hairline()
                bench.forEach {
                    if (it.error != null) Measure(it.engineName, L("échec", "failed"))
                    else Measure("${it.engineName} · ${plural(it.words, "mot", "word")}", "${it.medianMs} ms")
                }
            }
            if (doc != null && (doc.run != null || doc.error != null)) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(top = 4.dp)) {
                    SecondaryButton(if (benching) L("Mesure…", "Measuring…") else L("Comparer ×5", "Compare ×5"), { if (!benching) onBench() }, Modifier.weight(1f), height = 46.dp)
                    SecondaryButton(L("Copier le rapport", "Copy report"), onCopyReport, Modifier.weight(1f), height = 46.dp)
                }
            }
        }

        Spacer(Modifier.weight(1f))
        Row(
            Modifier.fillMaxWidth().border(1.dp, G.Rule, RoundedCornerShape(16.dp)).padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Ic.Shield, null, tint = G.Accent, modifier = Modifier.size(22.dp))
            Spacer(Modifier.size(12.dp))
            Text(
                if (models != null) L("Glyphe ne se connecte qu’à Hugging Face, pour télécharger les modèles de traduction. Les images et leur texte ne quittent jamais le téléphone.",
                    "Glyphe only connects to Hugging Face, to download translation models. Your images and their text never leave the phone.")
                else if (internetDeclared) L("Attention : cette version déclare la permission Internet.", "Warning: this build declares the Internet permission.")
                else L("Glyphe ne demande pas la permission Internet : les images ne peuvent pas quitter le téléphone.", "Glyphe does not ask for the Internet permission: your images cannot leave the phone."),
                style = T.Small,
            )
        }
    }
}

/** Un modèle : nom, poids ou progression, et un bouton (Supprimer, Annuler). */
@Composable
private fun ModelRow(name: String, note: String, action: String, onAction: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 64.dp).padding(start = 16.dp, end = 12.dp, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(name, style = T.Label.copy(fontSize = 16.sp))
            Text(note, style = T.Meta.copy(fontSize = 11.5.sp), maxLines = 2)
        }
        Spacer(Modifier.size(12.dp))
        SecondaryButton(action, onAction, height = 40.dp, modifier = Modifier.padding(0.dp).widthIn(min = 104.dp))
    }
}

@Composable
private fun Measure(label: String, value: String, accent: Boolean = false) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = T.Small.copy(fontSize = 15.sp), modifier = Modifier.weight(1f))
        Text(value, style = T.Num.copy(color = if (accent) G.Accent else G.Ink, fontSize = 13.5.sp))
    }
}

/** Une ligne à cocher : un rond, un titre, une note facultative. */
@Composable
private fun Radio(on: Boolean, title: String, note: String?, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 64.dp).tap(role = Role.RadioButton, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(22.dp).border(2.dp, if (on) G.Accent else G.Ink3, CircleShape),
            contentAlignment = Alignment.Center,
        ) { if (on) Box(Modifier.size(10.dp).background(G.Accent, CircleShape)) }
        Spacer(Modifier.size(14.dp))
        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(title, style = T.Label.copy(fontSize = 16.sp))
            if (note != null) Text(note, style = T.Meta.copy(fontSize = 11.5.sp, lineHeight = 16.sp))
        }
    }
}
