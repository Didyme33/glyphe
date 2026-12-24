package com.didyme.glyphe

import android.Manifest
import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.content.pm.PackageManager
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import com.didyme.glyphe.translate.Languages
import com.didyme.glyphe.ui.TrActions
import com.didyme.glyphe.ui.mo
import com.didyme.reserve.client.Reserve

/** Ce que les écrans de traduction de texte demandent à l'activité qui les montre. */

fun Activity.copyText(text: String) {
    getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("Glyphe", text))
}

fun Activity.shareText(text: String) {
    startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text), null))
}

/** Les actions de la traduction d'un texte : installer ou télécharger un modèle, changer de langue ou de moteur. */
@Composable
fun textTrActions(vm: TextViewModel): TrActions {
    val ctx = LocalContext.current
    val reserve = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { vm.retryMissing() }
    val notifications = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
    return remember(vm) {
        TrActions(
            install = { ids, purpose ->
                if (vm.downloads != null) {
                    if (android.os.Build.VERSION.SDK_INT >= 33 &&
                        ctx.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
                    ) notifications.launch(Manifest.permission.POST_NOTIFICATIONS)
                    vm.download(ids)
                } else try { reserve.launch(Reserve.requestIntent(ids, purpose)) } catch (e: ActivityNotFoundException) {
                    Toast.makeText(ctx, L("Réserve est introuvable", "Réserve is not installed"), Toast.LENGTH_SHORT).show()
                }
            },
            cancel = vm::cancelDownload,
            retry = vm::retry,
            languages = vm::setLanguages,
            pairState = { src, tgt -> vm.translator.missing(src, tgt).let { if (it.isEmpty()) L("prêt", "ready") else mo(vm.translator.sizeOf(it)) } },
            setGemma = vm::setGemma,
            sources = Languages.ALL,
            purpose = { L("Pour traduire ${Languages.pair(it.src, it.tgt)}", "To translate ${Languages.pair(it.src, it.tgt)}") },
            hint = {
                L("« Deviner » reconnaît la langue du texte. Le choix est retenu : Glyphe traduit vers votre langue, et ce que vous écrivez dans votre langue part vers l’autre.",
                    "“Detect” recognizes the language of the text. Your choice is remembered: Glyphe translates into your language, and what you write in your language goes to the other one.")
            },
        )
    }
}
