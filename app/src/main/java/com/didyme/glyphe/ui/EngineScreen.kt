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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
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
import com.didyme.glyphe.ocr.OcrEngine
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
    onBench: () -> Unit,
    onCopyReport: () -> Unit,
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

        SectionLabel(L("Moteur de lecture", "Reading engine"))
        Column(Modifier.clip(RoundedCornerShape(20.dp)).background(G.Surf)) {
            engines.forEachIndexed { i, e ->
                if (i > 0) Hairline()
                Radio(on = e.id == selectedId, title = e.name, note = e.description) { onSelect(e.id) }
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
                if (internetDeclared) L("Attention : cette version déclare la permission Internet.", "Warning: this build declares the Internet permission.")
                else L("Glyphe ne demande pas la permission Internet : les images ne peuvent pas quitter le téléphone.", "Glyphe does not ask for the Internet permission: your images cannot leave the phone."),
                style = T.Small,
            )
        }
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
            if (note != null) Text(note, style = T.Meta.copy(fontSize = 11.5.sp))
        }
    }
}
