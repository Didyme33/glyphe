package com.didyme.glyphe.translate

import com.didyme.glyphe.models.Catalog
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class ChipTest {
    @Test fun chipModelIsOnlyForItsChip() {
        val all = Catalog.parse(File("src/main/assets/catalog.json").readText())
        assertEquals("Tensor G6", all.getValue(GemmaTranslator.CHIP).soc)
        assertTrue(GemmaTranslator.CHIP in Catalog.forDevice(all, "Tensor G6"))
        assertFalse(GemmaTranslator.CHIP in Catalog.forDevice(all, "Tensor G5"))
        assertTrue(GemmaTranslator.MODEL in Catalog.forDevice(all, ""))
    }

    @Test fun twoCrashesSetTheChipAsideForADay() {
        val f = File.createTempFile("puce", ""); var t = 1_000_000L
        fun guard(version: Int = 20) = ChipGuard(f, version) { t }
        f.delete()
        assertFalse(guard().blocked())
        guard().starting(); assertFalse(guard().blocked())
        // Une traduction rendue efface l'ardoise.
        guard().passed(); guard().starting(); assertFalse(guard().blocked())
        guard().starting(); assertTrue(guard().blocked())
        assertFalse(guard(21).blocked())
        t += 25 * 3600 * 1000L; assertFalse(guard().blocked())
        f.writeText("illisible"); assertFalse(guard().blocked())
        f.delete()
    }
}
