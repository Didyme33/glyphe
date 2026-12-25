package com.didyme.glyphe.translate

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Ce qu'on donne à Gemma en une fois : les blocs d'une image, les paragraphes d'un long texte. */
class PacksTest {
    @Test fun shortBlocksGoTogetherInReadingOrder() {
        assertEquals(listOf(listOf(0, 1, 2)), GemmaTranslator.packs(listOf("Open", "Closed", "Bread")))
        assertEquals(listOf(12, 3), GemmaTranslator.packs(List(15) { "Bread $it" }).map { it.size })
        assertEquals(emptyList<List<Int>>(), GemmaTranslator.packs(emptyList()))
    }

    @Test fun longBlockGoesAloneAndTooLongOneIsLeft() {
        val long = "word ".repeat(200)
        assertEquals(listOf(listOf(0), listOf(1), listOf(2)), GemmaTranslator.packs(listOf("Open", long, "Bread")))
        assertEquals(listOf(listOf(0, 2)), GemmaTranslator.packs(listOf("Open", "x".repeat(GemmaTranslator.MAX_CHARS + 1), "Bread")))
    }

    @Test fun longTextIsCutBetweenParagraphsOnly() {
        assertEquals(listOf("a\nb"), GemmaTranslator.pieces("a\nb"))
        val p = List(5) { i -> "$i" + "x".repeat(999) }
        val pieces = GemmaTranslator.pieces(p.joinToString("\n\n"))
        assertEquals(3, pieces.size)
        assertEquals(p, pieces.flatMap { it.split("\n\n") })
        assertTrue(GemmaTranslator.fits(p.joinToString("\n")))
        assertFalse(GemmaTranslator.fits("x".repeat(3000)))
        assertFalse(GemmaTranslator.fits(List(20) { "x".repeat(2000) }.joinToString("\n")))
    }

    @Test fun bergamotKeepsWhatItDoesBetter() {
        for ((a, b) in listOf("fr" to "cs", "cs" to "fr", "sk" to "en", "en" to "sk", "fr" to "uk")) assertFalse("$a → $b", GemmaTranslator.suits(a, b))
        // Langue de départ inconnue : comme si Gemma lui allait.
        for ((a, b) in listOf("uk" to "fr", "fr" to "en", "zh" to "fr", "" to "fr")) assertTrue("$a → $b", GemmaTranslator.suits(a, b))
    }
}
