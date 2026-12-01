package com.messledger.app.data

/**
 * The saved appearance choice. [id] names a built-in palette, or "custom" when
 * the reader supplied their own background and accent hex values. The hex
 * fields are kept even for presets so switching back to custom restores the
 * last typed colours instead of starting over.
 */
data class PaletteSettings(
    val id: String = DEFAULT_ID,
    val backgroundHex: String = "#F4F1EA",
    val accentHex: String = "#C96A24"
) {
    companion object {
        const val DEFAULT_ID = "sunlit"
        const val CUSTOM_ID = "custom"
    }
}
