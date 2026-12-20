package com.didyme.glyphe.models

import android.content.Context

/** Version autonome : Glyphe télécharge ses modèles de traduction. */
object Autonomy {
    fun downloads(ctx: Context): DownloadQueue = ModelDownloads.get(ctx)
}
