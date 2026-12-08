package com.nowtuneup.app.domain.model

enum class GaugePalette { GRAPHITE_BLUE, CUSTOM }

enum class GaugeNumberFont { TECHNICAL, MODERN, MOTORSPORT, CLASSIC, SEGMENTED }

enum class GaugeNumberWeight { REGULAR, MEDIUM, BOLD }

data class GaugeColorScheme(
    val accent: Long,
    val numericValue: Long,
    val needle: Long,
    val activeSegment: Long,
    val inactiveSegment: Long,
    val scale: Long,
    val label: Long,
    val background: Long,
    val bezel: Long,
    val warning: Long,
    val critical: Long,
) {
    fun isValid(): Boolean = listOf(
        accent, numericValue, needle, activeSegment, inactiveSegment, scale,
        label, background, bezel, warning, critical,
    ).all { it.isOpaqueArgb() }
}

data class GaugeAppearanceConfig(
    val schemaVersion: Int = SCHEMA_VERSION,
    val palette: GaugePalette = GaugePalette.GRAPHITE_BLUE,
    val customColors: GaugeColorScheme? = null,
    val numberFont: GaugeNumberFont = GaugeNumberFont.TECHNICAL,
    val numberScalePercent: Int = 100,
    val numberWeight: GaugeNumberWeight = GaugeNumberWeight.BOLD,
) {
    fun normalized(): GaugeAppearanceConfig {
        if (schemaVersion != SCHEMA_VERSION) return GaugeAppearanceConfig()
        val validColors = customColors?.takeIf { it.isValid() }
        val boundedSize = numberScalePercent.coerceIn(80, 140)
        return copy(
            palette = if (validColors == null) GaugePalette.GRAPHITE_BLUE else palette,
            customColors = validColors,
            numberScalePercent = (boundedSize + 2) / 5 * 5,
        )
    }

    companion object {
        const val SCHEMA_VERSION = 1
    }
}

data class ResolvedGaugeAppearance(
    val colors: GaugeColorScheme,
    val numberFont: GaugeNumberFont,
    val numberScalePercent: Int,
    val numberWeight: GaugeNumberWeight,
)

/** Resolves gauge appearance without consulting a saved widget or a telemetry source. */
object GaugeAppearanceResolver {
    fun resolve(appearance: GaugeAppearanceConfig, theme: ThemeConfig): ResolvedGaugeAppearance {
        val config = appearance.normalized()
        val colors = config.customColors
            ?.takeIf { config.palette == GaugePalette.CUSTOM }
            ?: graphiteBlue(theme)
        return ResolvedGaugeAppearance(colors, config.numberFont, config.numberScalePercent, config.numberWeight)
    }

    private fun graphiteBlue(theme: ThemeConfig): GaugeColorScheme {
        val defaults = ThemeConfig()
        val bezel = theme.border.opaqueOr(defaults.border)
        val accent = defaults.accent
        return GaugeColorScheme(
            accent = accent,
            numericValue = theme.text.opaqueOr(defaults.text),
            needle = theme.gaugeNeedle.opaqueOr(defaults.gaugeNeedle),
            activeSegment = accent,
            inactiveSegment = bezel,
            scale = theme.gaugeTick.opaqueOr(defaults.gaugeTick),
            label = theme.secondary.opaqueOr(defaults.secondary),
            background = theme.card.opaqueOr(defaults.card),
            bezel = bezel,
            warning = theme.warning.opaqueOr(defaults.warning),
            critical = theme.critical.opaqueOr(defaults.critical),
        )
    }
}

private fun Long.isOpaqueArgb(): Boolean = this in 0xFF000000L..0xFFFFFFFFL

private fun Long.opaqueOr(default: Long): Long = if (isOpaqueArgb()) this else default
