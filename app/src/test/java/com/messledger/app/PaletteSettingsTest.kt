package com.messledger.app

import androidx.compose.ui.graphics.Color
import com.messledger.app.data.PaletteSettings
import com.messledger.app.ui.theme.LightMessColors
import com.messledger.app.ui.theme.Palettes
import com.messledger.app.ui.theme.canonicalHex
import com.messledger.app.ui.theme.parseHex
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** One tap must resolve to a complete palette, including typed hex colours. */
class PaletteSettingsTest {

    @Test
    fun hexInputsAreNormalisedForStorage() {
        assertEquals("#F4F1EA", canonicalHex("f4f1ea"))
        assertEquals("#F4F1EA", canonicalHex("#F4F1EA"))
        assertEquals("#FFFFFF", canonicalHex("fff"))
        assertEquals("#00FF00", canonicalHex("#FF00FF00"))
        assertNull(canonicalHex("not-a-colour"))
        assertNull(canonicalHex("#12345"))
    }

    @Test
    fun parsingAcceptsTheStoredForm() {
        assertEquals(Color(0xFFF4F1EA), parseHex("#F4F1EA"))
        assertNull(parseHex("#GGGGGG"))
    }

    @Test
    fun unknownPaletteFallsBackToTheDefault() {
        val resolved = Palettes.resolve(PaletteSettings(id = "missing"))

        assertEquals(PaletteSettings.DEFAULT_ID, resolved.id)
        assertEquals(LightMessColors, resolved.light)
    }

    @Test
    fun customColoursDriveTheWholeLightPalette() {
        val settings = PaletteSettings(
            id = PaletteSettings.CUSTOM_ID,
            backgroundHex = "#102030",
            accentHex = "#00A0FF"
        )
        val resolved = Palettes.resolve(settings)
        val light = resolved.light

        assertEquals(Color(0xFF102030), light.background)
        assertEquals(Color(0xFF00A0FF), light.tangerine)
        assertEquals(Color(0xFFF5F3EF), light.textPrimary)
        assertEquals(light.tangerine, resolved.swatch)
        assertEquals(PaletteSettings.CUSTOM_ID, resolved.id)
    }

    @Test
    fun badCustomHexesStillProduceAReadablePalette() {
        val resolved = Palettes.resolve(
            PaletteSettings(id = PaletteSettings.CUSTOM_ID, backgroundHex = "nope", accentHex = "??")
        )

        assertEquals(Color(0xFFF4F1EA), resolved.light.background)
        assertEquals(Color(0xFF212121), resolved.light.textPrimary)
    }
}
