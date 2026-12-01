package com.messledger.app.ui.theme

import androidx.compose.ui.graphics.Color
import com.messledger.app.data.PaletteSettings
import kotlin.math.pow

/**
 * A complete day/night colour set. Presets are hand-tuned so the default
 * journal is byte-for-byte the restored paper palette; custom values are
 * derived from the two fields the reader can edit.
 */
data class PaletteChoice(
    val id: String,
    val label: String,
    val light: MessColors,
    val dark: MessColors,
    val swatch: Color
)

/** Accepts #RGB, #RRGGBB and #AARRGGBB, with or without the leading '#'. */
fun parseHex(raw: String): Color? {
    val hex = canonicalHex(raw) ?: return null
    return Color(0xFF000000L or hex.removePrefix("#").toLong(16))
}

/** Normalises any accepted spelling to opaque #RRGGBB for storage. */
fun canonicalHex(raw: String): String? {
    val value = raw.trim().removePrefix("#")
    if (value.isEmpty() || value.any { it !in '0'..'9' && it !in 'a'..'f' && it !in 'A'..'F' }) {
        return null
    }
    val rgb = when (value.length) {
        3 -> value.map { "$it$it" }.joinToString("")
        6 -> value
        8 -> value.takeLast(6)
        else -> return null
    }
    return "#$rgb".uppercase()
}

private fun blend(a: Color, b: Color, amount: Float): Color {
    val t = amount.coerceIn(0f, 1f)
    fun channel(from: Float, to: Float) = (from + (to - from) * t).coerceIn(0f, 1f)
    return Color(
        red = channel(a.red, b.red),
        green = channel(a.green, b.green),
        blue = channel(a.blue, b.blue),
        alpha = 1f
    )
}

private fun luminance(color: Color): Double {
    fun channel(value: Float): Double {
        val c = value.toDouble().coerceIn(0.0, 1.0)
        return if (c <= 0.03928) c / 12.92 else ((c + 0.055) / 1.055).pow(2.4)
    }
    return 0.2126 * channel(color.red) + 0.7152 * channel(color.green) + 0.0722 * channel(color.blue)
}

private fun readableInk(canvas: Color): Color =
    if (luminance(canvas) > 0.45) Color(0xFF212121) else Color(0xFFF5F3EF)

private fun derivePalette(background: Color, accent: Color, dark: Boolean): MessColors {
    val ink = readableInk(background)
    val lightCanvas = luminance(background) > 0.45
    val surface = blend(background, if (lightCanvas) Color.White else Color(0xFFFFFFFF), if (dark) 0.08f else 0.30f)
    val elevated = blend(background, Color.White, if (dark) 0.15f else 0.45f)
    val border = if (dark) blend(background, Color.White, 0.14f) else blend(background, ink, 0.14f)
    val borderStrong = if (dark) blend(background, Color.White, 0.28f) else blend(background, ink, 0.28f)
    val secondary = blend(ink, background, 0.22f)
    val tertiary = blend(ink, background, 0.46f)
    val warnBase = if (dark) Color(0xFFFF7043) else Color(0xFFB3402E)
    val successBase = if (dark) Color(0xFF93B56D) else Color(0xFF5A7A2A)
    return MessColors(
        background = background,
        surface = surface,
        elevated = elevated,
        border = border,
        borderStrong = borderStrong,
        textPrimary = ink,
        textSecondary = secondary,
        textTertiary = tertiary,
        tangerine = accent,
        onTangerine = readableInk(accent),
        leaf = blend(accent, successBase, 0.45f),
        brass = blend(accent, Color(0xFFC8A46B), 0.50f),
        warning = blend(accent, warnBase, 0.55f),
        success = blend(accent, successBase, 0.55f),
        bark = blend(ink, accent, 0.22f),
        astrolabeRing = borderStrong
    )
}

private fun customColors(settings: PaletteSettings): PaletteChoice {
    val background = parseHex(settings.backgroundHex) ?: Color(0xFFF4F1EA)
    val accent = parseHex(settings.accentHex) ?: Color(0xFFC96A24)
    // Night stays readable: it keeps a trace of the chosen colours without
    // forcing a light hex into a dark canvas.
    val nightBackground = blend(background, Color(0xFF121212), 0.88f)
    val nightAccent = blend(accent, Color(0xFFFF8A3D), 0.35f)
    return PaletteChoice(
        id = PaletteSettings.CUSTOM_ID,
        label = "Custom",
        light = derivePalette(background, accent, dark = false),
        dark = derivePalette(nightBackground, nightAccent, dark = true),
        swatch = accent
    )
}

object Palettes {
    val sunlit = PaletteChoice(
        id = PaletteSettings.DEFAULT_ID,
        label = "Sunlit Scrapbook",
        light = LightMessColors,
        dark = DarkMessColors,
        swatch = Fruit
    )

    val all: List<PaletteChoice> = listOf(
        sunlit,
        PaletteChoice(
            id = "sage",
            label = "Sage Ledger",
            light = derivePalette(Color(0xFFF1F4EC), Color(0xFF4F7A3A), dark = false),
            dark = derivePalette(Color(0xFF16201A), Color(0xFF9CD08A), dark = true),
            swatch = Color(0xFF4F7A3A)
        ),
        PaletteChoice(
            id = "blush",
            label = "Blush Ledger",
            light = derivePalette(Color(0xFFFAF0EF), Color(0xFFB4526A), dark = false),
            dark = derivePalette(Color(0xFF211619), Color(0xFFFF9AB0), dark = true),
            swatch = Color(0xFFB4526A)
        ),
        PaletteChoice(
            id = "slate",
            label = "Slate Ledger",
            light = derivePalette(Color(0xFFEEF1F5), Color(0xFF3B6EA5), dark = false),
            dark = derivePalette(Color(0xFF131922), Color(0xFF8FBFFF), dark = true),
            swatch = Color(0xFF3B6EA5)
        )
    )

    fun resolve(settings: PaletteSettings): PaletteChoice =
        if (settings.id == PaletteSettings.CUSTOM_ID) {
            customColors(settings)
        } else {
            all.firstOrNull { it.id == settings.id } ?: sunlit
        }
}
