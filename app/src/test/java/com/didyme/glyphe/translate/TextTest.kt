package com.didyme.glyphe.translate

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File

/** La traduction d'un texte (sélection d'une autre appli, texte écrit ou collé). */
class TextTest {
    private val id = TextLanguage(File("src/main/assets/langid.txt").readText())

    @Test fun recognizesTheLanguages() {
        // Le chinois se reconnaît à son écriture : il n'a pas de profil.
        assertEquals(Languages.ALL.toSet() - "zh", id.langs)
        assertEquals("sk", id.guess("Zemiaky ošúpte a nastrúhajte nadrobno. Pridajte múku, vajce a soľ a vypracujte hladké cesto."))
        assertEquals("cs", id.guess("Brambory oloupejte a nastrouhejte najemno. Přidejte mouku, vejce a sůl a vypracujte hladké těsto."))
        assertEquals("ru", id.guess("Очистите картофель и натрите его на мелкой тёрке."))
        assertEquals("uk", id.guess("Очистіть картоплю та натріть її на дрібній тертці."))
        assertEquals("fr", id.guess("On arrive vers 19 h. Je prends du pain en passant ?"))
        assertEquals("en", id.guess("What time will you be here?"))
        assertNull(id.guess("12,50 €"))
    }

    /** Un mot ou deux : les mots outils passent avant les lettres. */
    @Test fun shortTexts() {
        assertEquals("fr", id.guess("très bien"))
        assertEquals("de", id.guess("nicht für mich"))
        assertEquals("en", id.guess("the end"))
    }

    @Test fun otherScriptsAreNotGuessed() {
        assertTrue(TextLanguage.readable("今天天气很好"))
        assertEquals("zh", id.guess("打开 WLAN 设置"))
        assertEquals("fr", id.guess("Le mot 你好 veut dire bonjour en chinois."))
        assertFalse(TextLanguage.readable("こんにちは、元気ですか"))
        assertFalse(TextLanguage.readable("Καλημέρα σας"))
        assertTrue(TextLanguage.readable("Добрый день"))
        assertTrue(TextLanguage.readable("Bonjour 今"))
        assertTrue(TextLanguage.readable("12 €"))
    }

    @Test fun shapeIsKept() {
        val t = "  Bonjour,\n\n\tMerci !\r\n- un\n- deux "
        val p = TextParts.of(t)
        assertEquals(listOf("Bonjour,", "", "Merci !", "- un", "- deux"), p.sources)
        assertEquals(t.replace("\r", ""), p.join(p.sources))
        assertEquals("  Hello,\n\n\tThanks!\n", p.join(listOf("Hello,", "", "Thanks!")))
        for (s in listOf("", " ", "\n", "a", "\na\n")) assertEquals(s, TextParts.of(s).let { it.join(it.sources) })
    }

    @Test fun wrappedLinesAreJoined() {
        val p = TextParts.of("This is a long line of an email that was wrapped at a fixed\nwidth by the sender.\nRegards")
        assertEquals(listOf("This is a long line of an email that was wrapped at a fixed width by the sender.", "Regards"), p.sources)
    }

    @Test fun directionFollowsTheReader() {
        val d = Direction("fr", "en")
        assertEquals("fr", d.target("sk"))
        assertEquals("en", d.target("fr"))
        // Répondre en slovaque ne change pas la langue dans laquelle on lit.
        val e = d.chosen("fr", "sk")
        assertEquals(Direction("fr", "sk"), e)
        assertEquals("sk", e.target("fr"))
        assertEquals("fr", e.target("sk"))
        assertEquals(Direction("de", "en"), d.chosen("sk", "de"))
        assertEquals("fr", Direction("en", "en").target("en"))
    }

    /** Mesure sur les textes de FLEURS : `FLEURS=<dossier> ./gradlew :app:testReserveDebugUnitTest --info`. */
    @Test fun measureOnFleurs() {
        val dir = System.getenv("FLEURS")?.let(::File)
        assumeTrue(dir != null && dir.isDirectory)
        for (words in listOf(2, 4, 8, 100)) {
            var ok = 0; var n = 0; val wrong = HashMap<String, Int>()
            for (l in dir!!.listFiles()!!.filter { it.isDirectory && it.name.contains('_') }) {
                val lang = l.name.substringBefore('_')
                for (f in l.listFiles()!!.filter { it.name.endsWith(".txt") }.sortedBy { it.name }.take(30)) {
                    val t = f.readText().split(' ').take(words).joinToString(" ")
                    val g = id.guess(t); n++
                    if (g == lang) ok++ else wrong.merge("$lang→$g", 1, Int::plus)
                }
            }
            println("FLEURS $words mots : $ok/$n ; ${wrong.entries.sortedByDescending { it.value }.take(8)}")
        }
    }
}
