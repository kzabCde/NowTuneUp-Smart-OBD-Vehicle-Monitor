package com.nowtuneup.app.domain.model

enum class GaugePalette { GRAPHITE_BLUE, MOTORSPORT_RED, AMBER, CYAN, EMERALD, MONOCHROME, CUSTOM }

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
    // Null follows app theme. Legacy per-layout backgrounds are retained but not rendered.
    val dashboardBackground: Long? = null,
) {
    /** Reset shared typography and canvas only. Never change the legacy gauge-color fallback. */
    fun resetSharedAppearance(): GaugeAppearanceConfig = copy(
        numberFont = GaugeNumberFont.TECHNICAL,
        numberScalePercent = 100,
        numberWeight = GaugeNumberWeight.BOLD,
        dashboardBackground = null,
    )

    fun normalized(): GaugeAppearanceConfig {
        if (schemaVersion != SCHEMA_VERSION) return GaugeAppearanceConfig()
        val validColors = customColors?.takeIf { it.isValid() }
        val boundedSize = numberScalePercent.coerceIn(80, 140)
        return copy(
            palette = if (palette == GaugePalette.CUSTOM && validColors == null) GaugePalette.GRAPHITE_BLUE else palette,
            customColors = validColors,
            numberScalePercent = (boundedSize + 2) / 5 * 5,
            dashboardBackground = dashboardBackground?.takeIf { it.isOpaqueArgb() },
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
    val dashboardBackground: Long = 0xFF0B0D10,
) {
    /** A widget's colors override only colors, never shared typography or canvas. */
    fun forWidget(widget: DashboardWidgetConfig): ResolvedGaugeAppearance =
        widget.gaugeColors?.takeIf { it.isValid() }?.let { copy(colors = it) } ?: this

    /** Mirrored projection needs a black canvas; regular dashboards and editor share global color. */
    fun canvasBackground(hudProjection: Boolean = false): Long =
        if (hudProjection) 0xFF000000 else dashboardBackground
}

/** Resolves gauge appearance without consulting a saved widget or a telemetry source. */
object GaugeAppearanceResolver {
    fun resolve(appearance: GaugeAppearanceConfig, theme: ThemeConfig): ResolvedGaugeAppearance {
        val config = appearance.normalized()
        val colors = if (config.palette == GaugePalette.CUSTOM) {
            checkNotNull(config.customColors)
        } else {
            gaugePresetColors(config.palette, theme)
        }
        return ResolvedGaugeAppearance(colors, config.numberFont, config.numberScalePercent, config.numberWeight,
            config.dashboardBackground ?: theme.background)
    }
}

internal fun Long.isOpaqueArgb(): Boolean = this in 0xFF000000L..0xFFFFFFFFL
