package com.didyme.glyphe.ui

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
            RoundIconButton(Ic.Back, "Retour", onBack)
            Spacer(Modifier.size(4.dp))
            Text("Moteur", style = T.Title.copy(fontSize = 34.sp))
        }

        SectionLabel("Moteur de lecture")
        Column(Modifier.clip(RoundedCornerShape(20.dp)).background(G.Surf)) {
            engines.forEachIndexed { i, e ->
                if (i > 0) Hairline()
                val on = e.id == selectedId
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 64.dp).tap(role = Role.RadioButton) { onSelect(e.id) }
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        Modifier.size(22.dp).border(2.dp, if (on) G.Accent else G.Ink3, CircleShape),
                        contentAlignment = Alignment.Center,
                    ) { if (on) Box(Modifier.size(10.dp).background(G.Accent, CircleShape)) }
                    Spacer(Modifier.size(14.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text(e.name, style = T.Label.copy(fontSize = 16.sp))
                        Text(e.description, style = T.Meta.copy(fontSize = 11.5.sp))
                    }
                }
            }
        }

        SectionLabel("Dernière analyse", Modifier.padding(top = 4.dp))
        Column(
            Modifier.clip(RoundedCornerShape(20.dp)).background(G.Surf).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            val run = doc?.run
            if (doc?.error != null) {
                Measure("Résultat", "échec", accent = true)
                Text(doc.error, style = T.Meta.copy(fontSize = 11.5.sp, lineHeight = 16.sp))
            } else if (doc == null || run == null) {
                Text(
                    if (doc == null) "Ouvrez une image : chaque lecture est chronométrée ici." else "Lecture en cours…",
                    style = T.Small,
                )
            } else {
                Measure("Exécuté sur", run.backend, accent = true)
                Hairline()
                Measure("Image", "${doc.bitmap.width} × ${doc.bitmap.height} px")
                Measure("Décodage", "${doc.decodeMs} ms")
                run.stages.forEach { (k, v) -> Measure(k, "$v ms") }
                Measure("Trouvé", "${plural(run.layout.words.size, "mot")} · ${plural(run.layout.lines.size, "ligne")}")
            }
            if (bench.isNotEmpty()) {
                Hairline()
                bench.forEach {
                    if (it.error != null) Measure(it.engineName, "échec")
                    else Measure("${it.engineName} · ${plural(it.words, "mot")}", "${it.medianMs} ms")
                }
            }
            if (doc != null && (doc.run != null || doc.error != null)) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(top = 4.dp)) {
                    SecondaryButton(if (benching) "Mesure…" else "Comparer ×5", { if (!benching) onBench() }, Modifier.weight(1f), height = 46.dp)
                    SecondaryButton("Copier le rapport", onCopyReport, Modifier.weight(1f), height = 46.dp)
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
                if (internetDeclared) "Attention : cette version déclare la permission Internet."
                else "Glyphe ne demande pas la permission Internet : les images ne peuvent pas quitter le téléphone.",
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
