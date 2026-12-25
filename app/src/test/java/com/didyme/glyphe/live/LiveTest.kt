package com.didyme.glyphe.live

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MotionTest {
    private fun screen(vararg at: Pair<Int, Int>, v: Int = 200) = ByteArray(Motion.COLS * Motion.ROWS).also { a -> for ((x, y) in at) a[y * Motion.COLS + x] = v.toByte() }
    private val word = arrayOf(10 to 10, 11 to 10, 12 to 10)

    @Test fun `on lit quand l'écran s'arrête`() {
        val m = Motion()
        assertEquals(Motion.TILES, m.feed(screen(), 1000)!!.count { it })
        assertFalse(m.ready(1100))
        assertTrue(m.ready(1400))
        m.read(1400); m.done(false)
        assertFalse(m.ready(5000))
        assertNull(m.feed(screen(), 5000))
        // Un mot change : sa case seulement.
        val c = m.feed(screen(*word), 5100)!!
        assertEquals(1, c.count { it })
        assertTrue(Motion.touches(c, 100f, 100f, 200f, 200f, 1080, 2400))
        assertFalse(Motion.touches(c, 100f, 1500f, 200f, 1600f, 1080, 2400))
        assertTrue(m.ready(5500))
    }

    @Test fun `une vidéo n'empêche pas de lire le reste`() {
        val m = Motion()
        m.feed(screen(), 0); m.read(400); m.done(false)
        var t = 1000L
        var reads = 0
        while (t < 6000) {
            // Une case bouge sans arrêt ; ailleurs, un mot est apparu une fois.
            val film = (0..5).map { it to 200 + (t / 100 % 5).toInt() }.toTypedArray()
            m.feed(screen(*word, *film), t)
            if (m.ready(t)) { reads++; m.read(t); m.done(false); assertTrue(m.unsettled().any { it }) }
            t += 100
        }
        assertEquals(1, reads)
    }

    @Test fun `un curseur qui clignote ne fait pas relire sans fin`() {
        val m = Motion()
        m.feed(screen(), 0); m.read(400); m.done(false)
        var reads = 0
        for (t in 1000L..20000L step 100) {
            m.feed(if (t / 500 % 2 == 0L) screen(*word) else screen(), t)
            if (m.ready(t)) { reads++; m.read(t); m.done(true) }
        }
        assertEquals(2, reads)
    }

    private fun at(vararg p: Pair<Int, Int>) = p.map { (x, y) -> y * Motion.COLS + x }.toIntArray()

    @Test fun `ce que Glyphe pose ne se relit pas`() {
        val m = Motion()
        m.feed(screen(), 0); m.read(400); m.done(false)
        m.own(at(*word), ByteArray(3) { 200.toByte() }, 1000, false)
        // Pas encore posé, puis posé.
        assertNull(m.feed(screen(), 1050))
        assertNull(m.feed(screen(*word), 1200))
        assertFalse(m.settled(1200))
        assertNull(m.feed(screen(*word), 1400))
        assertTrue(m.settled(1400))
        assertFalse(m.ready(9000))
    }

    @Test fun `un changement survenu sous une plaque se voit une fois la plaque posée`() {
        val m = Motion()
        m.feed(screen(), 0); m.read(400); m.done(false)
        m.own(at(*word), ByteArray(3) { 200.toByte() }, 1000, false)
        assertNull(m.feed(screen(*word, v = 90), 1200))
        assertEquals(1, m.feed(screen(*word, v = 90), 1400)!!.count { it })
    }

    @Test fun `une plaque retirée fait relire sa place`() {
        val m = Motion()
        m.feed(screen(*word), 0); m.read(400); m.done(false)
        m.own(at(*word), ByteArray(3), 1000, true)
        assertNull(m.feed(screen(), 1400))
        assertTrue(m.ready(1400))
        m.read(1400); m.done(false)
        assertFalse(m.ready(9000))
    }
}

class CompensateTest {
    @Test fun `le calque mélangé à l'original donne la couleur voulue`() {
        val lo = intArrayOf(0, 20, 60); val hi = intArrayOf(255, 230, 255)
        for (a in listOf(0.8f, 0.6f)) for (wanted in listOf(0xFFFFFF, 0x000000, 0x337A4A, 0xC83333)) {
            val c = Layer.reachable((255 shl 24) or wanted, lo, hi, a)
            for (under in listOf(0xFF143C, 0x00E6FF, 0x80803C)) {
                val d = Layer.compensate(c, (255 shl 24) or under, a)
                for (s in listOf(16, 8, 0)) {
                    val seen = a * (d shr s and 255) + (1 - a) * (under shr s and 255)
                    assertEquals((c shr s and 255).toFloat(), seen, 1.5f)
                }
            }
        }
        assertEquals(0, Layer.compensate(0, -1, 0.8f))
    }
}

class AddressTest {
    @Test fun `une adresse ne se traduit pas`() {
        for (a in listOf("localhost:8799/en.html", "example.com", "me@example.com", "https://a.b/c", "t localhost:8799/en.html +")) assertTrue(a, LiveService.ADDRESS.matches(a))
        for (t in listOf("Pay now", "Done.", "Hello", "See example.com for help", "Go to example.com")) assertFalse(t, LiveService.ADDRESS.matches(t))
    }

    @Test fun `ce que l'écran montre d'une plaque est la couleur voulue`() {
        val under = 0xFFF0F0F0.toInt()
        for (wanted in listOf(0xFFE8E8E8.toInt(), 0xFF404040.toInt())) {
            val c = Layer.shown(Layer.compensate(wanted, under, 0.8f), under, 0.8f)
            for (s in listOf(0, 8, 16)) assertTrue(kotlin.math.abs((c shr s and 255) - (wanted shr s and 255)) <= 1)
        }
        assertEquals(under, Layer.shown(0, under, 0.8f))
    }
}
