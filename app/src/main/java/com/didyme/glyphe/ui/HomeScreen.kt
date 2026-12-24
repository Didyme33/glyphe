package com.didyme.glyphe.ui

import com.didyme.glyphe.L
import com.didyme.glyphe.plural
import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.didyme.glyphe.data.Recent
import com.didyme.glyphe.ui.theme.G
import com.didyme.glyphe.ui.theme.Serif
import com.didyme.glyphe.ui.theme.T
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
fun HomeScreen(
    engineName: String,
    recents: List<Recent>,
    thumbnail: (String, Int) -> Bitmap?,
    onPick: () -> Unit,
    onCamera: () -> Unit,
    onPaste: () -> Unit,
    onRecent: (String) -> Unit,
    onDeleteRecent: (String) -> Unit,
    onEngine: () -> Unit,
    onText: () -> Unit,
    /** `null` : ce téléphone ne sait pas partager une seule appli (avant Android 14). */
    onLive: (() -> Unit)?,
) {
    var confirmDelete by remember { mutableStateOf<Recent?>(null) }

    Column(
        Modifier.fillMaxSize().background(G.Bg).verticalScroll(rememberScrollState())
            .statusBarsPadding().navigationBarsPadding()
            .padding(start = 20.dp, end = 20.dp, top = 28.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(22.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Glyphe", style = T.Wordmark, modifier = Modifier.weight(1f))
            Row(
                Modifier.height(36.dp).clip(RoundedCornerShape(18.dp)).background(G.Surf2)
                    .tap(onClick = onEngine).padding(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.size(8.dp).shadow(6.dp, CircleShape, ambientColor = G.Accent, spotColor = G.Accent).background(G.Accent, CircleShape))
                Spacer(Modifier.size(8.dp))
                Text(engineName, style = T.Meta.copy(color = G.Ink, letterSpacing = 0.5.sp))
            }
        }
        Text(
            L("Lire et traduire, sur le téléphone.\nRien ne part sur Internet.", "Read and translate, on the phone.\nNothing goes to the Internet."),
            style = T.Lead, modifier = Modifier.offset(y = (-8).dp),
        )

        Column(
            Modifier.clip(RoundedCornerShape(28.dp)).background(G.Surf).padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Illustration(Modifier.fillMaxWidth().height(96.dp).clip(RoundedCornerShape(18.dp)))
            PrimaryButton(L("Ouvrir une image", "Open an image"), onPick, Modifier.fillMaxWidth(), icon = Ic.Image)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                SecondaryButton(L("Photo", "Camera"), onCamera, Modifier.weight(1f), icon = Ic.Camera)
                SecondaryButton(L("Coller", "Paste"), onPaste, Modifier.weight(1f), icon = Ic.Paste)
            }
        }

        // En texte agrandi, l'une sous l'autre : côte à côte, les mots seraient coupés.
        val tiles: @Composable (Modifier) -> Unit = { m ->
            EntryTile(L("Du texte", "Some text"), L("Écrire ou coller", "Type or paste"), Ic.Translate, onText, m)
            if (onLive != null) EntryTile(L("Un écran", "A screen"), L("Une autre appli, en direct", "Another app, live"), Ic.Screen, onLive, m)
        }
        if (LocalDensity.current.fontScale > 1.3f) Column(verticalArrangement = Arrangement.spacedBy(10.dp)) { tiles(Modifier.fillMaxWidth()) }
        else Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(10.dp)) { tiles(Modifier.weight(1f).fillMaxHeight()) }

        if (recents.isNotEmpty()) {
            SectionLabel(L("Récents", "Recent"))
            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                recents.chunked(3).forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        row.forEach { r ->
                            RecentTile(r, thumbnail, { onRecent(r.id) }, { confirmDelete = r }, Modifier.weight(1f))
                        }
                        repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }
        }

        Spacer(Modifier.weight(1f))
        Row(
            Modifier.fillMaxWidth().border(1.dp, G.Rule, RoundedCornerShape(16.dp)).padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val word = L("Traduire", "Translate")
            val hint = L("Dans vos autres applis : sélectionnez du texte, puis touchez $word.", "In your other apps: select some text, then tap $word.")
            Text(buildAnnotatedString {
                append(hint)
                addStyle(SpanStyle(color = G.Ink, fontWeight = FontWeight.Medium), hint.lastIndexOf(word), hint.lastIndexOf(word) + word.length)
            }, style = T.Small)
        }
    }

    confirmDelete?.let { r ->
        AlertDialog(
            onDismissRequest = { confirmDelete = null },
            containerColor = G.Surf2,
            title = { Text(L("Retirer « ${r.title} » ?", "Remove “${r.title}”?"), style = T.Strong) },
            text = { Text(L("L’image est supprimée de Glyphe. L’original, lui, ne bouge pas.", "The image is removed from Glyphe. The original stays where it is."), style = T.Small) },
            confirmButton = { TextButton({ onDeleteRecent(r.id); confirmDelete = null }) { Text(L("Retirer", "Remove"), style = T.Label.copy(color = G.Accent)) } },
            dismissButton = { TextButton({ confirmDelete = null }) { Text(L("Annuler", "Cancel"), style = T.Label) } },
        )
    }
}

/** Traduire autre chose qu'une image : du texte, ou l'écran d'une appli. */
@Composable
private fun EntryTile(title: String, note: String, icon: ImageVector, onClick: () -> Unit, modifier: Modifier) {
    Column(
        modifier.clip(RoundedCornerShape(22.dp)).background(G.Surf).tap(onClick = onClick).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(icon, null, tint = G.Accent, modifier = Modifier.size(26.dp))
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = T.Strong)
            Text(note, style = T.Small)
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun RecentTile(r: Recent, thumbnail: (String, Int) -> Bitmap?, onClick: () -> Unit, onLong: () -> Unit, modifier: Modifier) {
    val px = with(LocalDensity.current) { 132.dp.roundToPx() }
    val bmp by produceState<Bitmap?>(null, r.id) { value = withContext(Dispatchers.IO) { thumbnail(r.id, px) } }
    Column(
        modifier.clip(RoundedCornerShape(14.dp)).combinedClickable(onClick = onClick, onLongClick = onLong),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(Modifier.fillMaxWidth().height(104.dp).clip(RoundedCornerShape(14.dp)).background(G.Surf2)) {
            bmp?.let { Image(it.asImageBitmap(), null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize()) }
        }
        Column {
            Text(r.title, style = T.Label.copy(fontSize = 14.sp), maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(if (r.unread) L("à relire", "unread") else plural(r.words, "mot", "word"), style = T.Meta.copy(fontSize = 11.5.sp))
        }
    }
}

/** La page penchée avec une ligne surlignée, et « Aa » : ce que fait l'application, sans un mot. */
@Composable
private fun Illustration(modifier: Modifier) {
    Box(modifier.background(Brush.radialGradient(listOf(Color(0xFF2C241C), Color(0xFF15120F))))) {
        Canvas(Modifier.fillMaxSize()) {
            val w = 180.dp.toPx()
            val h = 150.dp.toPx()
            val left = size.width / 2 - w / 2 - 20.dp.toPx()
            val top = 26.dp.toPx()
            rotate(-5f, pivot = Offset(left + w / 2, top + h / 2)) {
                drawRoundRect(Color(0x80000000), Offset(left, top + 14.dp.toPx()), Size(w, h), CornerRadius(3.dp.toPx()))
                drawRoundRect(Color(0xFFEEE7D7), Offset(left, top), Size(w, h), CornerRadius(3.dp.toPx()))
                val pad = 16.dp.toPx()
                var y = top + pad
                val bars = listOf(0.7f to false, 1f to false, 0.92f to true, 1f to false, 0.6f to false)
                for ((k, hl) in bars) {
                    val bh = if (hl) 10.dp.toPx() else 6.dp.toPx()
                    drawRoundRect(
                        if (hl) G.Accent.copy(alpha = 0.8f) else Color(0xFFCFC6B2),
                        Offset(left + pad, y), Size((w - 2 * pad) * k, bh), CornerRadius(3.dp.toPx()),
                    )
                    y += bh + 9.dp.toPx()
                }
            }
        }
        Text(
            "Aa", style = T.Wordmark.copy(fontFamily = Serif, fontSize = 64.sp, lineHeight = 64.sp, color = G.Accent),
            modifier = Modifier.align(Alignment.BottomEnd).padding(end = 22.dp, bottom = 10.dp),
        )
    }
}
