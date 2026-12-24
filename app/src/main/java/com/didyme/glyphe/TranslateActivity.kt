package com.didyme.glyphe

import android.content.Intent
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.didyme.glyphe.ui.LocalDownloads
import com.didyme.glyphe.ui.QuickSheet
import com.didyme.glyphe.ui.theme.GlypheTheme

/**
 * « Traduire » dans le menu de sélection des autres applis (et dans leur partage de texte) : une
 * feuille par-dessus la page, qui reste visible derrière. Dans un champ modifiable, « Remplacer »
 * rend la traduction à l'appli, qui la met à la place du texte sélectionné.
 */
class TranslateActivity : ComponentActivity() {
    private val vm: TextViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
        )
        super.onCreate(savedInstanceState)
        val process = intent.action == Intent.ACTION_PROCESS_TEXT
        val text = intent.getCharSequenceExtra(if (process) Intent.EXTRA_PROCESS_TEXT else Intent.EXTRA_TEXT)?.toString().orEmpty()
        if (text.isBlank()) { finish(); return }
        val editable = process && !intent.getBooleanExtra(Intent.EXTRA_PROCESS_TEXT_READONLY, false)
        if (vm.state.value.input.isEmpty()) vm.setInput(text)

        setContent {
            GlypheTheme {
                val s by vm.state.collectAsStateWithLifecycle()
                val actions = textTrActions(vm)
                CompositionLocalProvider(LocalDownloads provides s.downloads.takeIf { vm.downloads != null }) {
                    QuickSheet(
                        tr = s.tr, source = text.trim(), actions = actions,
                        onCopy = { copyText(it.trim()); close() },
                        onShare = { shareText(it.trim()) },
                        onReplace = if (!editable) null else { out ->
                            setResult(RESULT_OK, Intent().putExtra(Intent.EXTRA_PROCESS_TEXT, out))
                            close()
                        },
                        onDismiss = ::close,
                    )
                }
            }
        }
    }

    /** Un autre texte partagé alors qu'une feuille était restée ouverte : elle repart de zéro. */
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        vm.reset()
        recreate()
    }

    override fun onResume() {
        super.onResume()
        vm.retryMissing()
    }

    private fun close() {
        finish()
        if (Build.VERSION.SDK_INT >= 34) overrideActivityTransition(OVERRIDE_TRANSITION_CLOSE, 0, 0)
        else @Suppress("DEPRECATION") overridePendingTransition(0, 0)
    }
}
