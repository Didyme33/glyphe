package com.didyme.glyphe.ui

import android.Manifest
import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.pm.PackageManager
import android.media.projection.MediaProjectionConfig
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.RequiresApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.didyme.glyphe.L
import com.didyme.glyphe.LivePrep
import com.didyme.glyphe.LiveViewModel
import com.didyme.glyphe.Tr
import com.didyme.glyphe.TrStatus
import com.didyme.glyphe.live.LiveService
import com.didyme.glyphe.live.LiveState
import com.didyme.glyphe.live.LiveWindows
import com.didyme.glyphe.translate.Languages
import com.didyme.glyphe.ui.theme.G
import com.didyme.glyphe.ui.theme.Serif
import com.didyme.glyphe.ui.theme.T
import com.didyme.reserve.client.Reserve

/** « Traduire un écran », branché sur Android : accord de capture, permission, modèles. */
@RequiresApi(34)
@Composable
fun LiveRoute(vm: LiveViewModel, onBack: () -> Unit) {
    val ctx = LocalContext.current
    val s by vm.state.collectAsStateWithLifecycle()
    val running by LiveService.running.collectAsStateWithLifecycle()
    val capture = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        val grant = r.data
        if (r.resultCode == Activity.RESULT_OK && grant != null) LiveService.start(ctx, grant, s.whole)
    }
    val reserve = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { vm.refresh() }
    val overlay = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { vm.refresh() }
    val notifications = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
    val actions = remember(vm) {
        TrActions(
            install = { ids, purpose ->
                if (vm.downloads != null) {
                    if (ctx.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) notifications.launch(Manifest.permission.POST_NOTIFICATIONS)
                    vm.download(ids)
                } else try { reserve.launch(Reserve.requestIntent(ids, purpose)) } catch (e: ActivityNotFoundException) {
                    Toast.makeText(ctx, L("Réserve est introuvable", "Réserve is not installed"), Toast.LENGTH_SHORT).show()
                }
            },
            cancel = vm::cancelDownload,
            retry = vm::refresh,
            languages = vm::setLanguages,
            pairState = { src, tgt -> vm.translator.missing(src, tgt).let { if (it.isEmpty()) L("prêt", "ready") else mo(vm.translator.sizeOf(it)) } },
            detect = false,
            purpose = { L("Pour traduire un écran ${Languages.pair(it.src, it.tgt)}", "To translate a screen ${Languages.pair(it.src, it.tgt)}") },
            hint = { L("Choisissez la langue de l’appli à traduire, puis la vôtre.", "Pick the language of the app to translate, then yours.") },
        )
    }
    CompositionLocalProvider(LocalDownloads provides s.downloads.takeIf { vm.downloads != null }) {
        LiveScreen(
            s, running, actions, canSwap = vm.canSwap, onSwap = vm::swap,
            onAllow = {
                try { overlay.launch(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${ctx.packageName}"))) }
                catch (e: ActivityNotFoundException) { Toast.makeText(ctx, L("Réglage introuvable", "Setting not found"), Toast.LENGTH_SHORT).show() }
            },
            onWhole = vm::setWhole,
            onStart = {
                capture.launch(ctx.getSystemService(MediaProjectionManager::class.java).createScreenCaptureIntent(
                    if (s.whole) MediaProjectionConfig.createConfigForDefaultDisplay() else MediaProjectionConfig.createConfigForUserChoice(),
                ))
            },
            onStop = { LiveService.stop(ctx) },
            onBack = onBack,
        )
    }
}

@Composable
fun LiveScreen(
    s: LivePrep, running: Boolean, actions: TrActions, canSwap: Boolean,
    onSwap: () -> Unit, onWhole: (Boolean) -> Unit, onAllow: () -> Unit, onStart: () -> Unit, onStop: () -> Unit, onBack: () -> Unit,
) {
    var picking by remember { mutableStateOf(false) }
    Column(
        Modifier.fillMaxSize().background(G.Bg).statusBarsPadding().navigationBarsPadding().padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 20.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            RoundIconButton(Ic.Back, L("Retour", "Back"), onBack, bg = G.Surf2)
            Spacer(Modifier.width(12.dp))
            Text(L("Traduire un écran", "Translate a screen"), style = T.Title)
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f)) { PairChip(s.pair, { picking = true }) }
                if (canSwap) RoundIconButton(Ic.Swap, L("Inverser les langues", "Swap languages"), onSwap, bg = G.Surf2)
            }
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(G.Surf)) {
                Scope(L("Une seule appli", "A single app"), L("Le reste de l’écran n’est pas lu.", "The rest of the screen isn’t read."), Ic.Screen, !s.whole) { onWhole(false) }
                Hairline()
                Scope(L("Tout l’écran", "The whole screen"), L("Suit l’appli du moment, même si vous en changez ou en affichez deux.", "Follows the current app, even when you switch or show two."), Ic.Screens, s.whole) { onWhole(true) }
            }
            Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(G.Surf).padding(horizontal = 18.dp, vertical = 18.dp),
                verticalArrangement = Arrangement.spacedBy(13.dp),
            ) {
                if (s.whole) {
                    Step(1, L("Android demande votre accord : acceptez.", "Android asks for your consent: accept."))
                    Step(2, L("Ouvrez l’appli à traduire. La traduction se pose sur son texte.", "Open the app to translate. The translation is laid over its text."))
                } else {
                    val only = L("Une seule appli", "A single app")
                    Step(1, L("Android demande quoi partager : gardez $only.", "Android asks what to share: keep $only."), only)
                    Step(2, L("Choisissez l’appli. La traduction se pose sur son texte.", "Pick the app. The translation is laid over its text."))
                }
                Step(3, L("Servez-vous de l’appli comme d’habitude. Le bouton Glyphe montre l’original ou arrête.", "Use the app as usual. The Glyphe button shows the original or stops."))
            }
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(G.Surf).padding(horizontal = 18.dp, vertical = 6.dp)) {
                Requirement(L("Afficher par-dessus les applis", "Display over other apps"), L("Pour poser la traduction", "To lay the translation over"), s.overlay) {
                    SecondaryButton(L("Autoriser", "Allow"), onAllow, Modifier.width(112.dp), height = 44.dp)
                }
                Hairline()
                val names = Languages.name(s.pair.src) + L(" et ", " and ") + (if (com.didyme.glyphe.Lang.french) Languages.name(s.pair.tgt).lowercase() else Languages.name(s.pair.tgt))
                when (s.pair.status) {
                    TrStatus.Done -> Requirement(names, L("Modèles présents, hors ligne", "Models ready, offline"), true)
                    TrStatus.Working -> Requirement(names, "…", null)
                    else -> Box(Modifier.padding(vertical = 14.dp)) { TrNotice(s.pair, actions) }
                }
            }
            Text(
                if (s.whole) L("Tout ce qui s’affiche est lu, notifications comprises, sur le téléphone, puis oublié. Une appli qui interdit les captures, comme une banque, ne peut pas être traduite.",
                    "Everything shown is read, notifications included, on the phone, then forgotten. An app that blocks captures, such as a bank, can’t be translated.")
                else L("Les images de l’écran sont lues sur le téléphone puis oubliées. Une appli qui interdit les captures, comme une banque, ne peut pas être traduite.",
                    "Screen images are read on the phone, then forgotten. An app that blocks captures, such as a bank, can’t be translated."),
                style = T.Small,
            )
        }
        if (running) SecondaryButton(L("Arrêter la traduction en cours", "Stop the current translation"), onStop, Modifier.fillMaxWidth(), height = 56.dp)
        else PrimaryButton(if (s.whole) L("Commencer", "Start") else L("Choisir l’appli", "Choose the app"), onStart, Modifier.fillMaxWidth(), enabled = s.overlay && s.pair.status == TrStatus.Done)
    }
    if (picking) LanguageSheet(s.pair, actions) { picking = false }
}

/** Quoi traduire : une appli ou tout l'écran. */
@Composable
private fun Scope(title: String, note: String, icon: ImageVector, on: Boolean, onClick: () -> Unit) = Row(
    Modifier.fillMaxWidth().heightIn(min = 72.dp).tap(role = Role.RadioButton, onClick = onClick).semantics { selected = on }.padding(horizontal = 16.dp, vertical = 12.dp),
    verticalAlignment = Alignment.CenterVertically,
) {
    Icon(icon, null, tint = if (on) G.Accent else G.Ink2, modifier = Modifier.size(24.dp))
    Spacer(Modifier.width(14.dp))
    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Text(title, style = T.Label.copy(fontSize = 16.sp))
        Text(note, style = T.Small)
    }
    Spacer(Modifier.width(14.dp))
    Box(Modifier.size(22.dp).border(2.dp, if (on) G.Accent else G.Ink3, CircleShape), contentAlignment = Alignment.Center) {
        if (on) Box(Modifier.size(10.dp).background(G.Accent, CircleShape))
    }
}

@Composable
private fun Step(n: Int, text: String, strong: String? = null) = Row {
    Text("$n", style = T.Title.copy(fontFamily = Serif, fontSize = 26.sp, lineHeight = 26.sp, color = G.Accent), modifier = Modifier.width(30.dp))
    Text(
        buildAnnotatedString {
            append(text)
            strong?.let { val at = text.indexOf(it); addStyle(SpanStyle(fontWeight = FontWeight.SemiBold), at, at + it.length) }
        },
        style = T.Body.copy(fontSize = 16.sp, lineHeight = 23.sp), modifier = Modifier.weight(1f),
    )
}

/** Une condition : remplie ([ok]), à remplir ([action]), ou pas encore connue (`null`). */
@Composable
private fun Requirement(title: String, note: String, ok: Boolean?, action: @Composable () -> Unit = {}) = Row(
    Modifier.fillMaxWidth().heightIn(min = 68.dp).padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically,
) {
    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(title, style = T.Label.copy(fontSize = 16.sp))
        Text(note, style = T.Small)
    }
    Spacer(Modifier.width(12.dp))
    if (ok == true) Icon(Ic.Check, L("Prêt", "Ready"), tint = G.Accent, modifier = Modifier.size(22.dp)) else if (ok == false) action()
}

/** Le bouton Glyphe posé sur l'autre appli : il dit qu'il lit, et se déplace au doigt. */
@Composable
fun LiveButton(s: LiveState, onClick: () -> Unit, onDrag: (Float, Float) -> Unit) {
    val text = when {
        s.problem != null -> s.problem
        s.missing -> L("Langue à installer", "Language not installed")
        // Tout l'écran partagé, un bouton qui change de taille se ferait relire sans fin.
        s.reading && !s.original && !s.whole -> L("Lecture…", "Reading…")
        else -> null
    }
    val label = L("Glyphe, traduction de l’écran", "Glyphe, screen translation")
    Row(
        Modifier.height(56.dp).clip(RoundedCornerShape(28.dp)).background(G.Bg)
            .pointerInput(Unit) { detectDragGestures { c, d -> c.consume(); onDrag(d.x, d.y) } }
            .tap(onClick = onClick).semantics { contentDescription = label }
            .padding(start = 15.dp, end = if (text != null) 18.dp else 15.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(if (s.original) Ic.Eye else Ic.Translate, null, tint = G.Accent, modifier = Modifier.size(26.dp))
        if (text != null) {
            Spacer(Modifier.width(10.dp))
            Text(text, style = T.Label.copy(fontSize = 15.sp), maxLines = 1)
        }
    }
}

/** Le bouton Glyphe ouvert : langues, moteur, original, arrêt. */
@Composable
fun LivePanel(s: LiveState, a: LiveWindows.Actions, onClose: () -> Unit) {
    var picking by remember { mutableStateOf(false) }
    val tr = Tr(null, s.src, s.tgt, srcAuto = false)
    Column(
        Modifier.fillMaxWidth().heightIn(max = LocalConfiguration.current.screenHeightDp.dp * 0.7f)
            .clip(RoundedCornerShape(28.dp)).background(G.Surf).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f)) { PairChip(tr, { picking = !picking }) }
            Spacer(Modifier.width(10.dp))
            RoundIconButton(Ic.Close, L("Replier", "Collapse"), onClose, bg = G.Surf2)
        }
        if (picking) {
            LanguagePicker(tr, TrActions(
                install = { _, _ -> }, retry = {}, languages = a.languages, pairState = a.pairState, detect = false,
                hint = { L("Une langue qui n’est pas prête s’installe depuis Glyphe.", "A language that isn’t ready installs from Glyphe.") },
            ), Modifier.weight(1f, fill = false)) { picking = false }
            return@Column
        }
        when {
            s.problem != null -> Text(s.problem, style = T.Small)
            s.missing -> Row(verticalAlignment = Alignment.CenterVertically) {
                Text(L("La traduction ${Languages.pair(s.src, s.tgt)} n’est pas installée.", "${Languages.pair(s.src, s.tgt)} translation isn’t installed."), style = T.Small, modifier = Modifier.weight(1f))
                Spacer(Modifier.width(12.dp))
                SecondaryButton(L("Installer", "Install"), { onClose(); a.open() }, Modifier.width(112.dp), height = 44.dp)
            }
            else -> Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    when {
                        !s.gemmaInstalled -> L("Traduit par Bergamot. Gemma, plus naturel, s’installe depuis « Du texte » dans Glyphe.", "Translated by Bergamot. Gemma, more natural, installs from “Some text” in Glyphe.")
                        !s.gemma -> L("Traduit par Bergamot, plus rapide", "Translated by Bergamot, faster")
                        s.refining -> L("Gemma affine la traduction…", "Gemma is refining the translation…")
                        else -> L("Affiné par Gemma quand l’écran s’arrête", "Refined by Gemma when the screen is still")
                    },
                    style = T.Small, modifier = Modifier.weight(1f),
                )
                if (s.gemmaInstalled) { Spacer(Modifier.width(12.dp)); EngineChip(s.gemma, a.gemma) }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            SecondaryButton(L("Arrêter", "Stop"), a.stop, Modifier.weight(1f), height = 54.dp)
            PrimaryButton(if (s.original) L("La traduction", "Translation") else L("Voir l’original", "See original"), { a.original(); onClose() }, Modifier.weight(1f), height = 54.dp)
        }
    }
}
