package com.didyme.glyphe.text

import org.junit.Assert.assertEquals
import org.junit.Test

class BlocksTest {
    /** Une ligne d'un seul mot, 20 px de haut, 10 px par caractère. */
    private fun l(text: String, x: Float, y: Float) = listOf(text to Quad.ofRect(x, y, x + 10f * text.length, y + 20f))

    private fun read(lines: List<List<Pair<String, Quad>>>) =
        Blocks.group(lines).joinToString(" | ") { b -> b.joinToString(" / ") { r -> r.joinToString(" ") { it.first } } }

    @Test fun `un en-tête au-dessus d'un paragraphe plus à gauche se lit en premier`() {
        val lines = listOf(
            l("paragraphe", 0f, 60f), l("suite", 0f, 85f), l("fin", 0f, 110f),
            l("EN-TÊTE", 30f, 20f),
        )
        assertEquals("EN-TÊTE | paragraphe / suite / fin", read(lines))
    }

    @Test fun `deux colonnes se lisent l'une après l'autre, même si la droite commence plus haut`() {
        val lines = listOf(
            l("droite1", 300f, 0f), l("droite2", 300f, 25f),
            l("gauche1", 0f, 3f), l("gauche2", 0f, 28f),
        )
        assertEquals("gauche1 / gauche2 | droite1 / droite2", read(lines))
    }

    @Test fun `un titre et son numéro de page, sur la même ligne mais loin, sont deux blocs lus de gauche à droite`() {
        val lines = listOf(l("3", 380f, 0f), l("TITRE", 0f, 2f), l("texte", 0f, 40f))
        assertEquals("TITRE | 3 | texte", read(lines))
    }

    @Test fun `deux fragments proches sur une même ligne restent ensemble`() {
        // Blanc de 20 px = une hauteur de ligne : sous MAX_WORD_GAP.
        val lines = listOf(l("sommeil", 90f, 0f), l("chercher", 0f, 0f))
        assertEquals("chercher sommeil", read(lines))
    }

    @Test fun `un espace entre paragraphes sépare deux blocs`() {
        // Lignes de 20 px au pas de 21 px (cadres dilatés, presque jointifs), puis 10 px de plus.
        val lines = listOf(l("un", 0f, 0f), l("deux", 0f, 21f), l("trois", 0f, 52f), l("quatre", 0f, 73f))
        assertEquals("un / deux | trois / quatre", read(lines))
    }

    /** Cadres relevés sur un écran de Chrome en chinois : un paragraphe aéré, puis un titre et sa légende. */
    @Test fun `sur un écran, un paragraphe se tient et une légende se détache`() {
        fun l(t: String, x1: Float, y0: Float, y1: Float) = listOf(t to Quad.ofRect(40f, y0, x1, y1))
        val p = listOf(l("广告主题有助于网站向您展示相关广告，同时保护您的浏览", 1010f, 792f, 837f), l("记录和身份信息。Chrome会根据您近期的浏览活动来记录您", 1035f, 854f, 900f),
            l("感兴趣的主题。之后，您访问的网站可请求Chrome提供相", 1005f, 915f, 967f), l("关主题，以便向您展示个性化广告。", 635f, 976f, 1033f))
        assertEquals(1, Blocks.group(p, screen = true).size)
        val row = listOf(l("已保存的网络", 310f, 100f, 160f), l("自动连接已停用", 295f, 166f, 212f))
        assertEquals(2, Blocks.group(row, screen = true).size)
        val price = listOf(l("个人吃。", 180f, 1330f, 1380f), l("¥28", 160f, 1405f, 1460f))
        assertEquals(2, Blocks.group(price, screen = true).size)
    }
}
