package com.didyme.glyphe.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.didyme.glyphe.ui.theme.G
import com.didyme.glyphe.ui.theme.Sans
import com.didyme.glyphe.ui.theme.T
import androidx.compose.foundation.interaction.MutableInteractionSource

/** Icônes au trait, reprises telles quelles des SVG de la maquette (grille 24, trait 2). */
object Ic {
    private fun stroke(vararg d: String, width: Float = 2f) = ImageVector.Builder(
        defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f,
    ).apply {
        for (p in d) addPath(
            PathParser().parsePathString(p).toNodes(),
            stroke = SolidColor(Color.White), strokeLineWidth = width,
            strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round,
        )
    }.build()

    private fun fill(vararg d: String) = ImageVector.Builder(
        defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f,
    ).apply { for (p in d) addPath(PathParser().parsePathString(p).toNodes(), fill = SolidColor(Color.White)) }.build()

    val Back = stroke("M15 5l-7 7 7 7")
    val Image = stroke(
        "M6 3h12a3 3 0 0 1 3 3v12a3 3 0 0 1-3 3H6a3 3 0 0 1-3-3V6a3 3 0 0 1 3-3z",
        "M7 9a2 2 0 1 0 4 0a2 2 0 1 0-4 0", "M21 15l-5-5L5 21",
    )
    val Camera = stroke("M4 8h3l2-3h6l2 3h3v11H4z", "M8.5 13a3.5 3.5 0 1 0 7 0a3.5 3.5 0 1 0-7 0")
    val Paste = stroke("M8 4h8a2 2 0 0 1 2 2v13a2 2 0 0 1-2 2H8a2 2 0 0 1-2-2V6a2 2 0 0 1 2-2z", "M9 4V3h6v1")
    val Share = stroke(
        "M15.5 5a2.5 2.5 0 1 0 5 0a2.5 2.5 0 1 0-5 0", "M3.5 12a2.5 2.5 0 1 0 5 0a2.5 2.5 0 1 0-5 0",
        "M15.5 19a2.5 2.5 0 1 0 5 0a2.5 2.5 0 1 0-5 0", "M8.2 10.9l7.6-4.4M8.2 13.1l7.6 4.4",
    )
    val SelectAll = stroke(
        "M4 7V5a1 1 0 0 1 1-1h2M17 4h2a1 1 0 0 1 1 1v2M20 17v2a1 1 0 0 1-1 1h-2M7 20H5a1 1 0 0 1-1-1v-2",
        "M8 9h8M8 12h8M8 15h5",
    )
    val Text = stroke("M5 5h14M12 5v14M9 19h6")
    val Copy = stroke(
        "M10 8h8a2 2 0 0 1 2 2v8a2 2 0 0 1-2 2h-8a2 2 0 0 1-2-2v-8a2 2 0 0 1 2-2z",
        "M16 8V6a2 2 0 0 0-2-2H6a2 2 0 0 0-2 2v8a2 2 0 0 0 2 2h2",
    )
    val Check = stroke("M5 12.5l4.5 4.5L19 7.5", width = 2.4f)
    val Close = stroke("M6 6l12 12M18 6L6 18")
    val Shield = stroke("M12 3l7 3v5c0 5-3.2 8.5-7 10-3.8-1.5-7-5-7-10V6z", "M9 12l2 2 4-4")
    val Search = stroke("M5 11a6 6 0 1 0 12 0a6 6 0 1 0-12 0", "M20 20l-4.5-4.5")
    val More = fill(
        "M10.2 5a1.8 1.8 0 1 0 3.6 0a1.8 1.8 0 1 0-3.6 0",
        "M10.2 12a1.8 1.8 0 1 0 3.6 0a1.8 1.8 0 1 0-3.6 0",
        "M10.2 19a1.8 1.8 0 1 0 3.6 0a1.8 1.8 0 1 0-3.6 0",
    )
    /** Compteur aux trois quarts : l'arc ne touche pas les bords de la grille, rien n'est rogné. */
    val Translate = stroke("M4 5h9", "M8.5 3v2", "M11 5c-.8 3.6-3.3 6.6-6.5 8", "M6.5 8.5c1.2 2 3 3.6 5 4.5", "M13 21l4-10 4 10", "M14.4 17.5h5.2")
    val Screen = stroke("M8 3h8a2 2 0 0 1 2 2v14a2 2 0 0 1-2 2H8a2 2 0 0 1-2-2V5a2 2 0 0 1 2-2z", "M9.5 8h5M9.5 11.5h5M9.5 15h3")
    val Screens = stroke("M6 3h12a2 2 0 0 1 2 2v14a2 2 0 0 1-2 2H6a2 2 0 0 1-2-2V5a2 2 0 0 1 2-2z", "M4 12h16M8 7.5h8M8 16.5h8")
    val Eye = stroke("M2 12s3.5-7 10-7 10 7 10 7-3.5 7-10 7S2 12 2 12z", "M9 12a3 3 0 1 0 6 0a3 3 0 1 0-6 0")
    val Chevron = stroke("M7 10l5 5 5-5")
    val Forward = stroke("M10 7l5 5-5 5")
    val Swap = stroke("M7 7h11l-3-3", "M17 17H6l3 3")
    val Gauge = stroke("M6.34 18.66A8 8 0 1 1 17.66 18.66", "M12 13l3.2-3.2", "M11 13a1 1 0 1 0 2 0a1 1 0 1 0-2 0")
}

/** Zone cliquable avec l'ondulation Material, sans rien d'autre de Material. */
fun Modifier.tap(enabled: Boolean = true, role: Role = Role.Button, onClick: () -> Unit) = this.then(
    Modifier.clickable(enabled = enabled, role = role, onClick = onClick)
)

@Composable
fun RoundIconButton(icon: ImageVector, label: String, onClick: () -> Unit, modifier: Modifier = Modifier, bg: Color = Color.Transparent) {
    Box(
        modifier.size(44.dp).clip(CircleShape).background(bg).tap(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Icon(icon, contentDescription = label, tint = G.Ink, modifier = Modifier.size(22.dp)) }
}

@Composable
fun PrimaryButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, icon: ImageVector? = null, height: Dp = 56.dp, enabled: Boolean = true) {
    Row(
        modifier.height(height).alpha(if (enabled) 1f else 0.4f)
            .clip(RoundedCornerShape(18.dp)).background(G.Accent).tap(enabled, onClick = onClick),
        horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Icon(icon, null, tint = G.OnAccent, modifier = Modifier.size(22.dp))
            Box(Modifier.width(10.dp))
        }
        Text(text, style = T.Strong.copy(color = G.OnAccent))
    }
}

@Composable
fun SecondaryButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, icon: ImageVector? = null, height: Dp = 50.dp) {
    Row(
        modifier.height(height).clip(RoundedCornerShape(16.dp)).background(G.Surf2).tap(onClick = onClick),
        horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Icon(icon, null, tint = G.Ink, modifier = Modifier.size(20.dp))
            Box(Modifier.width(8.dp))
        }
        Text(text, style = T.Label)
    }
}

/** Une case de la barre du bas : icône au-dessus, libellé en dessous. */
@Composable
fun RowScope.ActionTile(icon: ImageVector, label: String, onClick: () -> Unit, primary: Boolean = false, enabled: Boolean = true) {
    Column(
        Modifier.weight(1f).fillMaxHeight()
            .alpha(if (enabled) 1f else 0.4f)
            .clip(RoundedCornerShape(18.dp))
            .background(if (primary) G.Accent else G.Surf2)
            .tap(enabled, onClick = onClick),
        verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(icon, null, tint = if (primary) G.OnAccent else G.Ink, modifier = Modifier.size(24.dp))
        Box(Modifier.height(8.dp))
        Text(
            label, textAlign = TextAlign.Center,
            style = T.Label.copy(
                fontSize = 13.5.sp, color = if (primary) G.OnAccent else G.Ink,
                fontWeight = if (primary) FontWeight.SemiBold else FontWeight.Medium,
            ),
        )
    }
}

/** Une entrée du menu flottant : un libellé, ou une icône quand la place manque (le libellé sert alors à l'accessibilité). */
class MenuItem(val label: String, val icon: ImageVector? = null, val action: () -> Unit)

/** Le menu flottant au-dessus d'une sélection : pastille claire sur l'image sombre. */
@Composable
fun FloatingMenu(items: List<MenuItem>) {
    val ink = Color(0xFF16140F)
    Row(
        Modifier.height(46.dp).shadow(18.dp, RoundedCornerShape(14.dp)).clip(RoundedCornerShape(14.dp))
            .background(G.Ink),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        items.forEachIndexed { i, item ->
            if (i > 0) Box(Modifier.width(1.dp).fillMaxHeight().background(Color(0xFFD3CEC2)))
            Box(
                Modifier.fillMaxHeight().clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = ripple(color = G.Bg), onClick = item.action,
                ).padding(horizontal = if (item.icon != null) 13.dp else 15.dp),
                contentAlignment = Alignment.Center,
            ) {
                if (item.icon != null) Icon(item.icon, item.label, tint = ink, modifier = Modifier.size(20.dp))
                else Text(item.label, style = T.Label.copy(color = ink, fontFamily = Sans), maxLines = 1, softWrap = false)
            }
        }
    }
}

@Composable
fun SectionLabel(text: String, modifier: Modifier = Modifier) {
    Text(text.uppercase(), style = T.Section, modifier = modifier)
}

@Composable
fun Hairline(modifier: Modifier = Modifier) {
    Box(modifier.fillMaxWidth().height(1.dp).background(G.Rule))
}
