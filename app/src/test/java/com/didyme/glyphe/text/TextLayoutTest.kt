package com.didyme.glyphe.text

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TextLayoutTest {

    /** Un mot à la position (x, y), 10 px par caractère, 20 px de haut. */
    private fun w(text: String, x: Float, y: Float) = text to Quad.ofRect(x, y, x + 10f * text.length, y + 20f)

    /**
     * Deux blocs :
     *  0 « Longtemps, je me »       ligne 0, y = 0
     *  1 « suis cou- »              ligne 1, y = 30
     *  2 « ché tôt. »               ligne 2, y = 60
     *  -- bloc 2 --
     *  3 « Fin »                    ligne 3, y = 200
     */
    private val page = TextLayoutBuilder(400, 300)
        .block("fr")
        .line(w("Longtemps,", 0f, 0f), w("je", 110f, 0f), w("me", 140f, 0f))
        .line(w("suis", 0f, 30f), w("cou-", 50f, 30f))
        .line(w("ché", 0f, 60f), w("tôt.", 40f, 60f))
        .block()
        .line(w("Fin", 0f, 200f))
        .build()

    @Test fun `le texte brut garde les retours à la ligne`() {
        assertEquals("Longtemps, je me\nsuis cou-\nché tôt.\nFin", page.text(joinLines = false))
    }

    @Test fun `fusionner recolle les lignes et la césure, et sépare les blocs par une ligne vide`() {
        assertEquals("Longtemps, je me suis couché tôt.\n\nFin", page.text(joinLines = true))
    }

    @Test fun `une sélection partielle ne prend que ses mots`() {
        assertEquals("me suis", page.text(Selection(2, 3), joinLines = true))
        assertEquals("me\nsuis", page.text(Selection(2, 3), joinLines = false))
    }

    @Test fun `césure seulement devant une minuscule`() {
        assertTrue(TextLayout.isHyphenBreak("cou-", "ché"))
        assertFalse(TextLayout.isHyphenBreak("Jean-", "Paul"))
        assertFalse(TextLayout.isHyphenBreak("-", "tiret"))
        assertFalse(TextLayout.isHyphenBreak("10-", "12"))
    }

    @Test fun `le mot sous le doigt, ou rien hors du texte`() {
        assertEquals("je", page.wordAt(Pt(115f, 10f), slop = 4f)?.text)
        // Dans l'espace entre « Longtemps, » et « je », à 5 px de chacun : trop loin pour un slop de 4.
        assertNull(page.wordAt(Pt(105f, 10f), slop = 4f))
        assertNull(page.wordAt(Pt(300f, 150f), slop = 20f))
    }

    @Test fun `une poignée choisit la ligne avant le mot`() {
        // Ligne A : « un » … grand blanc … « deux » (y 0–20). Ligne B : « trois », en
        // dessous du blanc (y 24–44). Le doigt descend dans le blanc de la ligne A, à
        // 1 px sous elle : le mot le plus proche est « trois » (3 px), mais la poignée
        // doit rester sur la ligne où est le doigt.
        val gap = TextLayoutBuilder(200, 50)
            .line("un" to Quad.ofRect(0f, 0f, 10f, 20f), "deux" to Quad.ofRect(100f, 0f, 110f, 20f))
            .line("trois" to Quad.ofRect(50f, 24f, 60f, 44f))
            .build()
        val p = Pt(52f, 21f)
        assertEquals("trois", gap.words.minBy { it.quad.distanceTo(p) }.text)
        assertEquals("un", gap.nearestWord(p)?.text)
    }

    @Test fun `une poignée tirée au-delà de la ligne s'arrête au dernier mot`() {
        assertEquals("tôt.", page.nearestWord(Pt(390f, 70f))?.text)
        assertEquals("Fin", page.nearestWord(Pt(0f, 299f))?.text)
    }

    @Test fun `un aplat par ligne touchée, borné à la sélection`() {
        val quads = page.highlight(Selection(1, 3))
        assertEquals(2, quads.size)
        assertEquals(Quad.ofRect(110f, 0f, 160f, 20f), quads[0]) // « je me »
        assertEquals(Quad.ofRect(0f, 30f, 40f, 50f), quads[1]) // « suis »
    }

    @Test fun `ligne et bloc autour d'un mot`() {
        assertEquals(Selection(3, 4), page.lineSelection(4))
        assertEquals(Selection(0, 6), page.blockSelection(4))
        assertEquals(Selection(7, 7), page.blockSelection(7))
        assertEquals(2, page.blockCount)
    }

    @Test fun `deux poignées croisées donnent une sélection à l'endroit`() {
        assertEquals(Selection(2, 5), Selection.between(5, 2))
    }

    @Test fun `un quadrilatère incliné ne contient pas son rectangle englobant`() {
        // Losange centré en (10, 10) : le coin (1, 1) du rectangle englobant est dehors.
        val q = Quad(Pt(10f, 0f), Pt(20f, 10f), Pt(10f, 20f), Pt(0f, 10f))
        assertTrue(q.contains(Pt(10f, 10f)))
        assertFalse(q.contains(Pt(1f, 1f)))
        assertEquals(0f, q.distanceTo(Pt(10f, 10f)))
        assertTrue(q.distanceTo(Pt(1f, 1f)) > 0f)
    }

    @Test fun `une image sans texte`() {
        val empty = TextLayoutBuilder(10, 10).build()
        assertTrue(empty.isEmpty)
        assertNull(empty.all)
        assertNull(empty.nearestWord(Pt(1f, 1f)))
        assertEquals("", empty.text(joinLines = true))
    }

    @Test fun `une ligne justifiée rendue en fragments désordonnés est remise dans l'ordre`() {
        // Ce qu'a rendu ML Kit sur « qu'il / était temps de chercher le sommeil / m'éveillait » :
        // la ligne du milieu éclatée en trois fragments, dans le désordre.
        val fragments = listOf(
            listOf(w("qu’il", 0f, 0f)),
            listOf(w("sommeil", 300f, 31f)),
            listOf(w("chercher", 150f, 29f), w("le", 240f, 30f)),
            listOf(w("de", 100f, 30f)),
            listOf(w("était", 0f, 30f), w("temps", 50f, 30f)),
            listOf(w("m’éveillait", 0f, 60f)),
        )
        val l = TextLayoutBuilder(400, 100).reflowedBlock(fragments).build()
        assertEquals("qu’il\nétait temps de chercher le sommeil\nm’éveillait", l.text(joinLines = false))
        assertEquals(3, l.lines.size)
    }

    @Test fun `le réordonnancement suit une page penchée`() {
        // Deux lignes inclinées de 10 % vers le bas : le second mot de la première ligne
        // est plus bas que le premier mot de la seconde ne l'est du haut… mais reste sur sa ligne.
        fun tilted(t: String, x: Float, y: Float) = t to Quad(Pt(x, y), Pt(x + 40f, y + 4f), Pt(x + 40f, y + 24f), Pt(x, y + 20f))
        val fragments = listOf(
            listOf(tilted("C", 0f, 30f)),
            listOf(tilted("B", 200f, 20f)),
            listOf(tilted("A", 0f, 0f)),
            listOf(tilted("D", 200f, 50f)),
        )
        val l = TextLayoutBuilder(300, 100).reflowedBlock(fragments).build()
        assertEquals("A B\nC D", l.text(joinLines = false))
    }
}
