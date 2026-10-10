package com.didyme.glyphe.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.didyme.glyphe.R

/** Palette de la maquette. Sombre uniquement : l'image est la seule chose claire à l'écran. */
object G {
    val Bg = Color(0xFF0C0C0B)
    val Surf = Color(0xFF161614)
    val Surf2 = Color(0xFF1F1E1B)
    val Rule = Color(0xFF2A2926)
    val Ink = Color(0xFFF3F0E8)
    val Ink2 = Color(0xFFA09C92)
    val Ink3 = Color(0xFF5A5750)

    /** L'unique accent : sélection, action principale, témoin du moteur. Rien d'autre. */
    val Accent = Color(0xFFFFC21A)
    val OnAccent = Color(0xFF1A1400)
    val Handle = Color(0xFFD99A00)
    val HandleRing = Color(0xFFFFF8E1)
    val Highlight = Color(0x75FFC21A) // 46 %
    val Lift = Color(0x21FFC21A) // 13 %
}

val Serif = FontFamily(Font(R.font.instrument_serif_regular))
val Sans = FontFamily(
    Font(R.font.instrument_sans_regular, FontWeight.Normal),
    Font(R.font.instrument_sans_medium, FontWeight.Medium),
    Font(R.font.instrument_sans_semibold, FontWeight.SemiBold),
)
val Mono = FontFamily(
    Font(R.font.jetbrains_mono_regular, FontWeight.Normal),
    Font(R.font.jetbrains_mono_medium, FontWeight.Medium),
)

object T {
    val Wordmark = TextStyle(fontFamily = Serif, fontSize = 46.sp, lineHeight = 46.sp, letterSpacing = (-0.01).em, color = G.Ink)
    val Title = TextStyle(fontFamily = Serif, fontSize = 32.sp, lineHeight = 34.sp, color = G.Ink)
    val Lead = TextStyle(fontFamily = Sans, fontSize = 17.sp, lineHeight = 24.sp, color = G.Ink2)
    val Body = TextStyle(fontFamily = Sans, fontSize = 17.sp, lineHeight = 27.sp, color = G.Ink)
    val Label = TextStyle(fontFamily = Sans, fontSize = 15.sp, fontWeight = FontWeight.Medium, color = G.Ink)
    val Strong = TextStyle(fontFamily = Sans, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = G.Ink)
    val Small = TextStyle(fontFamily = Sans, fontSize = 14.sp, lineHeight = 20.sp, color = G.Ink2)
    val Section = TextStyle(fontFamily = Sans, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.12.em, color = G.Ink2)
    val Meta = TextStyle(fontFamily = Mono, fontSize = 12.sp, color = G.Ink2)
    val Num = TextStyle(fontFamily = Mono, fontSize = 15.sp, color = G.Ink)
}

@Composable
fun GlypheTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = G.Accent, onPrimary = G.OnAccent,
            background = G.Bg, onBackground = G.Ink,
            surface = G.Surf, onSurface = G.Ink,
            surfaceVariant = G.Surf2, onSurfaceVariant = G.Ink2,
            surfaceContainerLow = G.Surf, surfaceContainer = G.Surf, surfaceContainerHigh = G.Surf2,
            outline = G.Rule, outlineVariant = G.Rule,
            secondary = G.Accent, onSecondary = G.OnAccent,
        ),
        typography = Typography(bodyLarge = T.Body, bodyMedium = T.Small, labelLarge = T.Label),
        content = content,
    )
}
