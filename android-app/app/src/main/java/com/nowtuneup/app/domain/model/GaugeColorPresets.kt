package com.nowtuneup.app.domain.model

import com.nowtuneup.app.util.Contrast

private const val BLUE = 0xFF4F8EF7L
private const val RED = 0xFFFF4545L
private const val AMBER = 0xFFFFC400L
private const val CYAN = 0xFF00C8FFL
private const val EMERALD = 0xFF37D67AL
private const val MONOCHROME = 0xFFD0D0D0L

internal fun gaugePresetColors(palette: GaugePalette, theme: ThemeConfig): GaugeColorScheme {
    val daylight = theme.background.isOpaqueArgb() && Contrast.luminance(theme.background) > 0.5
    val colors = (if (daylight) daylightPalettes else darkPalettes).getValue(palette)
    if (palette != GaugePalette.GRAPHITE_BLUE) return colors

    // Keep the theme-derived Graphite Blue face from M01, with legible inks on that face.
    val face = theme.card.opaqueOr(colors.background)
    return colors.copy(
        numericValue = Contrast.readableColor(theme.text.opaqueOr(colors.numericValue), face, colors.numericValue),
        needle = Contrast.readableColor(theme.gaugeNeedle.opaqueOr(colors.needle), face, colors.needle),
        scale = Contrast.readableColor(theme.gaugeTick.opaqueOr(colors.scale), face, colors.scale),
        label = Contrast.readableColor(theme.secondary.opaqueOr(colors.label), face, colors.label),
        background = face,
        bezel = theme.border.opaqueOr(colors.bezel),
    )
}

private val darkPalettes = mapOf(
    GaugePalette.GRAPHITE_BLUE to PaletteSurface.DARK.scheme(
        BLUE, value = 0xFFF3F5F7, needle = BLUE,
        active = BLUE, inactive = 0xFF2B3749, face = 0xFF171A20, bezel = 0xFF343B47,
    ),
    GaugePalette.MOTORSPORT_RED to PaletteSurface.DARK.scheme(
        RED, value = 0xFFFFE9E9, needle = 0xFFFF6B65,
        active = 0xFFFF706A, inactive = 0xFF462D32, face = 0xFF201517, bezel = 0xFF6C4048,
    ),
    GaugePalette.AMBER to PaletteSurface.DARK.scheme(
        AMBER, value = 0xFFFFF3D4, needle = 0xFFFFD46B,
        active = 0xFFFFC84D, inactive = 0xFF42371E, face = 0xFF201B12, bezel = 0xFF655336,
    ),
    GaugePalette.CYAN to PaletteSurface.DARK.scheme(
        CYAN, value = 0xFFE7FAFF, needle = 0xFF47D7FF,
        active = 0xFF42D8FF, inactive = 0xFF203D4B, face = 0xFF102029, bezel = 0xFF315A69,
    ),
    GaugePalette.EMERALD to PaletteSurface.DARK.scheme(
        EMERALD, value = 0xFFE5FFEF, needle = 0xFF62EBA0,
        active = 0xFF57DF93, inactive = 0xFF203F34, face = 0xFF122019, bezel = 0xFF34614E,
    ),
    GaugePalette.MONOCHROME to PaletteSurface.DARK.scheme(
        MONOCHROME, value = 0xFFF5F5F5, needle = 0xFFE1E1E1,
        active = 0xFFD2D2D2, inactive = 0xFF383838, face = 0xFF1B1B1B, bezel = 0xFF545454,
    ),
)

private val daylightPalettes = mapOf(
    GaugePalette.GRAPHITE_BLUE to PaletteSurface.DAYLIGHT.scheme(
        BLUE, value = 0xFF17202D, needle = 0xFF245FBA,
        active = 0xFF245FBA, inactive = 0xFFC8D5E8, face = 0xFFFFFFFF, bezel = 0xFF7B8490,
    ),
    GaugePalette.MOTORSPORT_RED to PaletteSurface.DAYLIGHT.scheme(
        RED, value = 0xFF441719, needle = 0xFFB8212D,
        active = 0xFFA92834, inactive = 0xFFEAD0D2, face = 0xFFFFF5F4, bezel = 0xFFB87E83,
    ),
    GaugePalette.AMBER to PaletteSurface.DAYLIGHT.scheme(
        AMBER, value = 0xFF462D0D, needle = 0xFF916000,
        active = 0xFF875400, inactive = 0xFFE9D8AF, face = 0xFFFFF9E9, bezel = 0xFFAF8E55,
    ),
    GaugePalette.CYAN to PaletteSurface.DAYLIGHT.scheme(
        CYAN, value = 0xFF113442, needle = 0xFF0B6987,
        active = 0xFF126681, inactive = 0xFFC8E2E9, face = 0xFFEFFBFF, bezel = 0xFF6995A5,
    ),
    GaugePalette.EMERALD to PaletteSurface.DAYLIGHT.scheme(
        EMERALD, value = 0xFF123926, needle = 0xFF167047,
        active = 0xFF1C6C47, inactive = 0xFFC7E3D2, face = 0xFFF1FCF5, bezel = 0xFF72A58C,
    ),
    GaugePalette.MONOCHROME to PaletteSurface.DAYLIGHT.scheme(
        MONOCHROME, value = 0xFF252525, needle = 0xFF414141,
        active = 0xFF505050, inactive = 0xFFD4D4D4, face = 0xFFF8F8F8, bezel = 0xFF858585,
    ),
)

private enum class PaletteSurface(
    val scale: Long,
    val label: Long,
    val warning: Long,
    val critical: Long,
) {
    DARK(scale = 0xFFA4B0BE, label = 0xFFB9C1CB, warning = 0xFFFFCC79, critical = 0xFFFF8992),
    DAYLIGHT(scale = 0xFF4D5E71, label = 0xFF536173, warning = 0xFF845000, critical = 0xFFAD2336);

    fun scheme(accent: Long, value: Long, needle: Long, active: Long, inactive: Long, face: Long, bezel: Long) =
        GaugeColorScheme(accent, value, needle, active, inactive, scale, label, face, bezel, warning, critical)
}

private fun Long.opaqueOr(fallback: Long): Long = if (isOpaqueArgb()) this else fallback
