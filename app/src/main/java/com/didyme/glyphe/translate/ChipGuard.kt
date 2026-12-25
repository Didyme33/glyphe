package com.didyme.glyphe.translate

import java.io.File

/**
 * Garde-fou de la puce d'IA : un plantage de son pilote arrête Glyphe sans prévenir. On note chaque
 * mise en route dans [file], et on efface la note une fois la première traduction rendue. Deux mises en
 * route de suite sans traduction : la puce est laissée de côté une journée, ou jusqu'à la version suivante.
 */
class ChipGuard(private val file: File, private val version: Int, private val now: () -> Long = System::currentTimeMillis) {
    /** « version nombre date » de la dernière mise en route restée sans traduction. */
    private fun read(): Pair<Int, Long> {
        val p = runCatching { file.readText().split(' ') }.getOrNull() ?: return 0 to 0L
        val at = p.getOrNull(2)?.toLongOrNull() ?: return 0 to 0L
        if (p[0].toIntOrNull() != version || now() - at !in 0..DAY) return 0 to 0L
        return (p[1].toIntOrNull() ?: 0) to at
    }

    fun blocked() = read().first >= 2

    fun starting() { runCatching { file.writeText("$version ${read().first + 1} ${now()}") } }

    fun passed() { file.delete() }

    private companion object { const val DAY = 24 * 3600 * 1000L }
}
