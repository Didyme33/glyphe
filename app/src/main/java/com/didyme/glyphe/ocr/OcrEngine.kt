package com.didyme.glyphe.ocr

import android.graphics.Bitmap
import com.didyme.glyphe.text.TextLayout

/**
 * Un moteur de reconnaissance : une image en entrée, le texte mis à plat avec ses cadres
 * en sortie. L'interface ne sait rien de la sélection ni de l'affichage, si bien qu'on
 * change de moteur sans toucher au reste de l'application.
 */
interface OcrEngine {
    val id: String
    val name: String
    /** Une ligne pour l'écran Moteur : le modèle, où il vit, ce qu'il sait faire. */
    val description: String

    suspend fun recognize(bitmap: Bitmap): OcrRun

    fun close() {}
}

/**
 * Le résultat d'une analyse **et ce qu'elle a réellement coûté**.
 *
 * [backend] dit où le calcul a tourné quand le moteur le sait (« google-edgetpu »,
 * « GPU »…), et « non exposé » quand il ne le dit pas : ML Kit, par exemple, choisit
 * seul son accélérateur sans le révéler. On ne l'invente jamais.
 */
data class OcrRun(
    val layout: TextLayout,
    val engineId: String,
    val backend: String,
    /** Étapes mesurées, dans l'ordre, en millisecondes. */
    val stages: List<Pair<String, Long>>,
    /** Ce que le moteur a dit de lui-même (délégués, nœuds, avertissements), pour le rapport. */
    val notes: List<String> = emptyList(),
) {
    val totalMs get() = stages.sumOf { it.second }
}
