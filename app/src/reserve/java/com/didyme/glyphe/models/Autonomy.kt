package com.didyme.glyphe.models

import android.content.Context

/** Version « reserve » : pas de téléchargement, les modèles viennent de Réserve. */
object Autonomy {
    fun downloads(ctx: Context): DownloadQueue? = null
}
