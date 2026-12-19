package com.didyme.glyphe.ui

import com.didyme.glyphe.L
import com.didyme.glyphe.plural
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.didyme.glyphe.text.TextLayout
import com.didyme.glyphe.ui.theme.G
import com.didyme.glyphe.ui.theme.T
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TextSheet(
    layout: TextLayout,
    joinLines: Boolean,
    onJoinLines: (Boolean) -> Unit,
    onCopy: () -> Unit,
    onShare: () -> Unit,
    onDismiss: () -> Unit,
) {
    val text = remember(layout, joinLines) { layout.text(joinLines) }
    val language = remember(layout, com.didyme.glyphe.Lang.current) {
        layout.blockLanguages.filterNotNull().groupingBy { it }.eachCount().maxByOrNull { it.value }?.key
            ?.let { Locale.forLanguageTag(it).getDisplayLanguage(com.didyme.glyphe.Lang.locale) }
    }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = G.Surf,
        scrimColor = G.Bg.copy(alpha = 0.55f),
        shape = RoundedCornerShape(topStart = 30.dp, topEnd = 30.dp),
        dragHandle = { Box(Modifier.padding(top = 10.dp).width(40.dp).height(5.dp).clip(RoundedCornerShape(3.dp)).background(Color3A)) },
    ) {
        Column(
            Modifier.fillMaxWidth().fillMaxHeight(0.82f).navigationBarsPadding().padding(start = 22.dp, end = 22.dp, top = 16.dp, bottom = 22.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Row(verticalAlignment = Alignment.Bottom) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(L("Texte extrait", "Extracted text"), style = T.Title)
                    Text(
                        listOfNotNull(plural(layout.words.size, "mot", "word"), plural(layout.blockCount, "bloc", "block"), language).joinToString(" · "),
                        style = T.Meta,
                    )
                }
                RoundIconButton(Ic.Close, L("Fermer", "Close"), onDismiss, bg = G.Surf2)
            }
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(G.Surf2)
                    .tap(role = Role.Switch) { onJoinLines(!joinLines) }.padding(horizontal = 14.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(L("Fusionner les lignes coupées", "Join broken lines"), style = T.Label, modifier = Modifier.weight(1f))
                Switch(
                    checked = joinLines, onCheckedChange = onJoinLines,
                    colors = SwitchDefaults.colors(
                        checkedTrackColor = G.Accent, checkedThumbColor = G.OnAccent,
                        uncheckedTrackColor = G.Surf, uncheckedThumbColor = G.Ink2, uncheckedBorderColor = G.Rule,
                    ),
                )
            }
            SelectionContainer(Modifier.weight(1f)) {
                Text(text, style = T.Body.copy(color = G.Ink.copy(alpha = 0.94f)), modifier = Modifier.verticalScroll(rememberScrollState()))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                SecondaryButton(L("Partager", "Share"), onShare, Modifier.weight(1f), height = 54.dp)
                PrimaryButton(L("Copier", "Copy"), onCopy, Modifier.weight(1f), height = 54.dp)
            }
        }
    }
}

private val Color3A = androidx.compose.ui.graphics.Color(0xFF3A3934)
