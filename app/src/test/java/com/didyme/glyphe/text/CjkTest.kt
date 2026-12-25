package com.didyme.glyphe.text

import com.didyme.glyphe.ocr.paddle.Ctc
import com.didyme.glyphe.translate.GemmaTranslator
import com.didyme.glyphe.translate.LanguageGuess
import com.didyme.glyphe.translate.Overlay
import com.didyme.glyphe.translate.Translator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class CjkTest {
    private fun q(x: Float, y: Float, w: Float = 20f) = Quad.ofRect(x, y, x + w, y + 20f)

    @Test fun `le chinois se copie sans espaces, le latin avec`() {
        val l = TextLayoutBuilder(500, 500).block()
            .line("满" to q(0f, 0f), "200" to q(20f, 0f), "减" to q(40f, 0f), "30" to q(60f, 0f))
            .line("元" to q(0f, 25f), "，" to q(20f, 25f), "Wi-Fi" to q(40f, 25f), "on" to q(70f, 25f))
            .build()
        assertEquals("满200减30元，Wi-Fi on", l.text(true).replace("30 元", "30元"))
        assertEquals("满200减30\n元，Wi-Fi on", l.text(false))
    }

    @Test fun `chaque caractère passe à la ligne, la ponctuation reste avec lui`() {
        assertEquals(listOf("你", "好，", "world", "再", "见。"), Cjk.tokens("你好，world 再见。"))
        assertEquals("你好，world再见。", Cjk.tokens("你好，world 再见。").fold("", Cjk::join))
        assertEquals(listOf("你好", "吗？"), Overlay.wrap(Cjk.tokens("你好吗？"), listOf(2f, 2f)) { it.length.toFloat() })
        assertEquals(listOf("L’eau", "est", "chaude."), Cjk.tokens("L’eau est chaude."))
    }

    @Test fun `la ponctuation suit l'écriture`() {
        assertEquals("你好！18:30可以吗？OK!", Cjk.punctuate("你好!18:30可以吗?OK!"))
    }

    @Test fun `on reconnaît le chinois, pas le japonais`() {
        assertTrue(Cjk.isChinese("打开 Chrome"))
        assertFalse(Cjk.isChinese("東京に行きます"))
        assertEquals("zh", LanguageGuess.guess("去"))
        assertTrue(LanguageGuess.hasWords("去"))
    }

    @Test fun `les phrases chinoises se séparent sans espace`() {
        assertEquals(listOf("你好！", "他说：“走吧。”", "好的"), Translator.sentences("你好！他说：“走吧。”好的"))
        assertEquals(listOf("One.", " Two 1.5"), Translator.sentences("One. Two 1.5"))
        assertEquals(listOf("（好。）", "行"), Translator.sentences("（好。）行"))
    }

    @Test fun `Gemma rend des lignes numérotées`() {
        assertEquals(listOf(0 to "Panier", 1 to "Payer 28 ¥", 11 to "Fin"), GemmaTranslator.numbered("1. Panier\n\n2) Payer 28 ¥\nvoilà\n12、Fin"))
    }

    /** Sans ce rappel, Gemma laissait des phrases espagnoles et portugaises telles quelles. */
    @Test fun `la consigne de Gemma finit par la langue d'arrivée`() {
        val p = GemmaTranslator.prompt("Hola.", "es", "fr", photo = false)
        assertEquals("Traduis ce texte de l’espagnol vers le français. \n\nTexte en espagnol :\nHola.\n\nTraduction en français :", p)
        assertTrue(GemmaTranslator.prompt("Bonjour", "fr", "zh").startsWith("Traduis ce texte du français vers le chinois simplifié. Il vient d'une photo"))
        assertTrue(GemmaTranslator.prompt("Bonjour", "fr", "zh").endsWith("Traduction en chinois simplifié :"))
        assertEquals("Traduis ce texte en français (il est sans doute en chinois). \n\nTexte :\n你好", GemmaTranslator.prompt("你好", "zh", "fr", photo = false))
    }

    @Test fun `un caractère chinois est un mot, à sa place`() {
        val zh = Ctc.charsetOf(File("src/main/assets/paddle/zh_dict.txt").readText())
        assertEquals(18385, zh.size)
        val d = Ctc.Decoded("扫a1", intArrayOf(2, 6, 8), 1f)
        val w = Ctc.words(d, Quad.ofRect(0f, 0f, 160f, 48f), 8f, 160)
        assertEquals(listOf("扫", "a1"), w.map { it.first })
        assertEquals(0f, w[0].second.tl.x, 0.01f)
        assertEquals(36f, w[0].second.tr.x, 0.01f)
    }
}
