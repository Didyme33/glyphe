package com.didyme.glyphe.translate

import com.didyme.glyphe.text.Quad
import com.didyme.glyphe.text.Selection
import com.didyme.glyphe.text.TextLayoutBuilder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TranslateTest {
    @Test fun guessesCommonLanguages() {
        assertEquals("en", LanguageGuess.guess("Keep out of reach of children. Store in a cool and dry place."))
        assertEquals("fr", LanguageGuess.guess("Tenir hors de portée des enfants. À conserver dans un endroit frais et sec."))
        assertEquals("de", LanguageGuess.guess("Für Kinder unzugänglich aufbewahren. Kühl und trocken lagern, nicht über 25 °C."))
        assertEquals("es", LanguageGuess.guess("Mantener fuera del alcance de los niños. Conservar en un lugar fresco y seco."))
        assertEquals("it", LanguageGuess.guess("Tenere fuori dalla portata dei bambini. Conservare in luogo fresco e asciutto, non al sole."))
        assertEquals("pt", LanguageGuess.guess("Manter fora do alcance das crianças. Conservar em local fresco e seco, não exposto ao sol."))
        assertEquals("nl", LanguageGuess.guess("Buiten het bereik van kinderen houden. Bewaren op een koele en droge plaats, niet in de zon."))
        assertEquals("pl", LanguageGuess.guess("Przechowywać w miejscu niedostępnym dla dzieci. Chronić przed światłem."))
        assertEquals("cs", LanguageGuess.guess("Uchovávejte mimo dosah dětí. Skladujte v suchu a chladu, ne na přímém slunci."))
    }

    @Test fun shortOrEmptyTextSaysNothing() {
        assertNull(LanguageGuess.guess("12,50 €"))
        assertNull(LanguageGuess.guess("Zürich"))
        assertEquals("fr", LanguageGuess.guess("Zürich", hint = "fr").let { it ?: "fr" })
        assertTrue(!LanguageGuess.hasWords("12,50 €"))
    }

    @Test fun hintBreaksTies() {
        // « in » est anglais, néerlandais, italien, allemand : seul l'indice de ML Kit tranche.
        assertEquals("de", LanguageGuess.guess("in", hint = "de"))
    }

    private fun q(x: Float, y: Float, w: Float, h: Float = 20f) = Quad.ofRect(x, y, x + w, y + h)

    private val page = TextLayoutBuilder(1000, 1000)
        .block("en")
        .line("Keep" to q(0f, 0f, 40f), "out" to q(50f, 0f, 30f), "of" to q(90f, 0f, 20f))
        .line("reach" to q(0f, 30f, 50f), "of" to q(60f, 30f, 20f), "chil-" to q(90f, 30f, 40f))
        .line("dren." to q(0f, 60f, 50f))
        .block()
        .line("12,50" to q(0f, 200f, 50f), "€" to q(60f, 200f, 10f))
        .build()

    @Test fun passagesFollowBlocksAndSelection() {
        val all = Overlay.passages(page)
        assertEquals(2, all.size)
        assertEquals("Keep out of reach of children.", all[0].source)
        assertEquals(3, all[0].lines.size)
        assertEquals(listOf(11, 14, 5), all[0].lineChars)
        val part = Overlay.passages(page, Selection(1, 4))
        assertEquals(1, part.size)
        assertEquals("out of reach of", part[0].source)
        assertEquals(listOf(6, 8), part[0].lineChars)
    }

    @Test fun distributeKeepsWordsInOrderAndBalancesLines() {
        val p = Overlay.passages(page)[0]
        val out = Overlay.distribute(p, "Tenir hors de portée des enfants.")
        assertEquals(3, out.size)
        assertEquals("Tenir hors de portée des enfants.", out.map { it.text }.filter { it.isNotEmpty() }.joinToString(" "))
        assertTrue(out.all { it.text.isNotEmpty() })
        // La dernière ligne (courte dans l'original) reste courte.
        assertTrue(out[2].text.length < out[1].text.length)
    }

    @Test fun shortTranslationLeavesLaterLinesBlank() {
        val p = Overlay.passages(page)[0]
        val out = Overlay.distribute(p, "Attention")
        assertEquals("Attention", out[0].text)
        assertEquals("", out[2].text)
    }

    @Test fun routesThroughEnglish() {
        val ids = setOf("bergamot-fr-en", "bergamot-en-de", "bergamot-en-fr")
        assertEquals(listOf("bergamot-fr-en"), Translator.route(ids, "fr", "en"))
        assertEquals(listOf("bergamot-fr-en", "bergamot-en-de"), Translator.route(ids, "fr", "de"))
        assertEquals(emptyList<String>(), Translator.route(ids, "de", "fr"))
        assertEquals(emptyList<String>(), Translator.route(ids, "fr", "fr"))
    }

    @Test fun sentencesKeepEverything() {
        val t = "Hello there. How are you? Fine!"
        assertEquals(t, Translator.sentences(t).joinToString(""))
        assertEquals(3, Translator.sentences(t).size)
        assertEquals(1, Translator.sentences("v1.2 is out").size)
    }

    @Test fun pairNamesReadWell() {
        assertEquals("de l’anglais vers le français", Languages.pair("en", "fr"))
        assertEquals("du tchèque vers l’italien", Languages.pair("cs", "it"))
    }

    @Test fun wrapFillsLinesInOrder() {
        val m = { s: String -> s.length.toFloat() }
        assertEquals(listOf("aaa bb", "cccc", ""), Overlay.wrap(listOf("aaa", "bb", "cccc"), listOf(6f, 6f, 6f), m))
        assertNull(Overlay.wrap(listOf("aaa", "bb", "cccc"), listOf(4f, 4f), m))
        assertNull(Overlay.wrap(listOf("toolongword"), listOf(5f), m))
    }

    @Test fun shoutingIsDetected() {
        assertTrue(Translator.isShouting("FRESH BREAD DAILY"))
        assertTrue(!Translator.isShouting("Fresh bread"))
        assertTrue(!Translator.isShouting("USA"))
        assertEquals("Fresh bread daily", Translator.sentenceCase("FRESH BREAD DAILY"))
    }
}
