package com.didyme.glyphe

import android.Manifest
import android.app.SearchManager
import android.content.ActivityNotFoundException
import android.content.ClipboardManager
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.toArgb
import androidx.core.content.FileProvider
import androidx.core.content.IntentCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.didyme.glyphe.data.RecentsStore
import com.didyme.glyphe.live.LiveService
import com.didyme.glyphe.ui.EngineScreen
import com.didyme.glyphe.ui.LiveRoute
import com.didyme.glyphe.ui.LocalDownloads
import com.didyme.glyphe.ui.HomeScreen
import com.didyme.glyphe.ui.ReaderScreen
import com.didyme.glyphe.ui.TextActions
import com.didyme.glyphe.ui.TextScreen
import com.didyme.glyphe.ui.TrActions
import com.didyme.glyphe.ui.TrState
import com.didyme.glyphe.ui.mo
import com.didyme.reserve.client.Reserve
import com.didyme.glyphe.ui.theme.G
import com.didyme.glyphe.ui.theme.GlypheTheme
import java.io.File

class MainActivity : ComponentActivity() {
    private val vm: GlypheViewModel by viewModels()
    private val text: TextViewModel by viewModels()
    private val live: LiveViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
        )
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) handleShare(intent)

        val store = RecentsStore(this)
        val internetDeclared = packageManager.getPackageInfo(packageName, PackageManager.GET_PERMISSIONS)
            .requestedPermissions.orEmpty().contains(Manifest.permission.INTERNET)

        setContent {
            GlypheTheme {
                val s by vm.state.collectAsStateWithLifecycle()

                val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
                    uri?.let(vm::open)
                }
                val shot = remember { cameraUri() }
                val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
                    if (ok) vm.open(shot)
                }

                LaunchedEffect(s.message) {
                    s.message?.let {
                        Toast.makeText(this@MainActivity, it, Toast.LENGTH_SHORT).show()
                        vm.consumeMessage()
                    }
                }

                fun back() { if (s.screen == Screen.Text) text.reset(); vm.back() }
                BackHandler(enabled = s.screen != Screen.Home) { back() }

                val engineName = vm.engines.first { it.id == s.engineId }.name
                val actions = remember {
                    TextActions(copy = ::copyText, share = ::shareText, search = ::search, say = vm::say)
                }
                // La feuille de Réserve : au retour, ce qui attendait un modèle repart.
                val reserve = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { vm.retryMissing() }
                // Version autonome : la notification de progression (Android 13 et plus la fait autoriser).
                val notifications = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
                fun trActions(sheet: Boolean) = TrActions(
                    install = { ids, purpose ->
                        if (vm.downloads != null) {
                            if (android.os.Build.VERSION.SDK_INT >= 33 &&
                                checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
                            ) notifications.launch(Manifest.permission.POST_NOTIFICATIONS)
                            vm.download(ids)
                        } else try { reserve.launch(Reserve.requestIntent(ids, purpose)) } catch (e: ActivityNotFoundException) { vm.say(L("Réserve est introuvable", "Réserve is not installed")) }
                    },
                    cancel = vm::cancelDownload,
                    retry = { vm.retryTr(sheet) },
                    languages = { src, tgt -> vm.setLanguages(sheet, src, tgt) },
                    pairState = { src, tgt -> vm.translator.missing(src, tgt).let { if (it.isEmpty()) L("prêt", "ready") else mo(vm.translator.sizeOf(it)) } },
                    setGemma = { vm.setGemma(sheet, it) },
                )
                val sheetActions = remember { trActions(true) }
                val imageActions = remember { trActions(false) }

                CompositionLocalProvider(LocalDownloads provides s.downloads.takeIf { vm.downloads != null }) {
                AnimatedContent(s.screen, transitionSpec = { fadeIn() togetherWith fadeOut() }, label = "screen") { screen ->
                    when (screen) {
                        Screen.Home -> HomeScreen(
                            engineName = engineName,
                            recents = s.recents,
                            thumbnail = store::thumbnail,
                            onPick = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                            onCamera = {
                                try { camera.launch(shot) } catch (e: ActivityNotFoundException) { vm.say(L("Aucune application photo", "No camera app")) }
                            },
                            onPaste = ::paste,
                            onRecent = vm::openRecent,
                            onDeleteRecent = vm::deleteRecent,
                            onEngine = { vm.go(Screen.Engine) },
                            onText = { vm.go(Screen.Text) },
                            onLive = { live.refresh(); vm.go(Screen.Live) }.takeIf { LiveService.supported },
                        )
                        Screen.Live -> if (android.os.Build.VERSION.SDK_INT >= 34) LiveRoute(live, ::back)
                        Screen.Text -> {
                            val t by text.state.collectAsStateWithLifecycle()
                            TextScreen(
                                input = t.input, tr = t.tr, idle = t.idle, actions = textTrActions(text),
                                onInput = { text.setInput(it, typing = true) }, onPaste = ::pasteText,
                                onClear = text::clear, onSwap = text::swap,
                                onCopy = ::copyText, onShare = ::shareText, onBack = ::back,
                            )
                        }
                        Screen.Reader -> ReaderScreen(
                            doc = s.doc,
                            // Le chinois est lu par son moteur, quel que soit celui des réglages.
                            engineName = s.doc?.run?.let { r -> vm.engines.firstOrNull { it.id == r.engineId }?.name } ?: engineName,
                            joinLines = s.joinLines,
                            onJoinLines = vm::setJoinLines,
                            actions = actions,
                            tr = TrState(
                                sheet = s.sheetTr, image = s.imageTr, showTranslation = s.showTranslation,
                                sheetActions = sheetActions, imageActions = imageActions,
                                translateSelection = vm::translateSelection, translateImage = vm::translateImage,
                                closeSheet = vm::closeSheetTr, closeImage = vm::closeImageTr, toggleOriginal = vm::toggleOriginal,
                            ),
                            onBack = vm::back,
                            onEngine = { vm.go(Screen.Engine) },
                        )
                        Screen.Engine -> EngineScreen(
                            engines = vm.engines,
                            selectedId = s.engineId,
                            doc = s.doc,
                            bench = s.bench,
                            benching = s.benching,
                            internetDeclared = internetDeclared,
                            onSelect = vm::selectEngine,
                            uiLang = com.didyme.glyphe.Lang.choice,
                            onUiLang = vm::setUiLang,
                            gemmaFirst = s.gemmaFirst,
                            onGemmaFirst = vm::setGemmaFirst,
                            onBench = { vm.benchmark() },
                            onCopyReport = { copyText(vm.report()); vm.say(L("Rapport copié", "Report copied")) },
                            models = if (vm.downloads != null) s.localModels else null,
                            downloading = s.downloads,
                            onDeleteModel = vm::deleteModel,
                            onCancelDownload = { vm.cancelDownload(listOf(it)) },
                            onDownload = { vm.download(listOf(it)) },
                            onBack = vm::back,
                        )
                    }
                }
                }
            }
        }
        window.decorView.setBackgroundColor(G.Bg.toArgb())
    }

    /** Réserve a pu être installée ou remplie pendant que Glyphe était en arrière-plan. */
    override fun onResume() {
        super.onResume()
        vm.retryMissing()
        text.retryMissing()
        live.refresh()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleShare(intent)
    }

    /** Une image partagée depuis une autre application (Photos, capture d'écran…). */
    private fun handleShare(intent: Intent?) {
        if (intent?.action == LIVE) { if (LiveService.supported) vm.go(Screen.Live); return }
        if (intent?.action != Intent.ACTION_SEND) return
        if (intent.type?.startsWith("image/") != true) return
        IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java)?.let(vm::open)
    }

    private fun cameraUri(): Uri {
        val f = File(cacheDir, "camera").apply { mkdirs() }.resolve("photo.jpg")
        return FileProvider.getUriForFile(this, "$packageName.files", f)
    }

    private fun paste() {
        val cm = getSystemService(ClipboardManager::class.java)
        val clip = cm.primaryClip
        val uri = clip?.takeIf { c -> (0 until c.description.mimeTypeCount).any { c.description.getMimeType(it).startsWith("image/") } }
            ?.let { c -> (0 until c.itemCount).firstNotNullOfOrNull { c.getItemAt(it).uri } }
        if (uri != null) vm.open(uri) else vm.say(L("Le presse-papiers ne contient pas d’image", "The clipboard holds no image"))
    }

    private fun pasteText() {
        val clip = getSystemService(ClipboardManager::class.java).primaryClip
        val t = clip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.takeIf { it.uri == null }?.coerceToText(this)?.toString()
        if (t.isNullOrBlank()) vm.say(L("Le presse-papiers ne contient pas de texte", "The clipboard holds no text")) else text.setInput(t)
    }

    /** Confie la recherche à une autre application : Glyphe n'a pas accès à Internet. */
    private fun search(text: String) {
        try {
            startActivity(Intent(Intent.ACTION_WEB_SEARCH).putExtra(SearchManager.QUERY, text))
        } catch (e: ActivityNotFoundException) {
            try {
                startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com/search?q=" + Uri.encode(text))))
            } catch (e: ActivityNotFoundException) {
                vm.say(L("Aucune application pour rechercher", "No app to search with"))
            }
        }
    }

    companion object {
        /** Ouvre l'écran « Traduire un écran » (notification et bouton flottant). */
        const val LIVE = "com.didyme.glyphe.LIVE"
    }
}
