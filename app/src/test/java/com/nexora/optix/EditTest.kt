package com.nexora.optix

import org.junit.Assert.*
import org.junit.Test

class EditTest {
    private val colour = 0xFF406080.toInt()

    @Test fun noEditKeepsPixel() = assertEquals(colour, tone(colour, Edit(), 1f))

    @Test fun monoMakesGrey() {
        val out = tone(colour, Edit(saturation = -1f), 0f)
        assertEquals(out and 255, out shr 16 and 255)
    }

    @Test fun exposureBrightens() =
        assertTrue((tone(colour, Edit(exposure = 0.5f), 0f) and 255) > (colour and 255))
}
