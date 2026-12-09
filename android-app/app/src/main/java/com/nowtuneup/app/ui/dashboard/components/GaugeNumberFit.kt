package com.nowtuneup.app.ui.dashboard.components

import java.text.DecimalFormatSymbols
import java.util.Locale

internal const val MISSING_GAUGE_NUMBER = "—"

internal fun formatGaugeNumber(
    value: Double?,
    decimals: Int,
    locale: Locale = Locale.getDefault(),
): String {
    if (value == null || !value.isFinite()) return MISSING_GAUGE_NUMBER
    return String.format(locale, "%.${decimals.coerceIn(0, 3)}f", value)
}

internal fun gaugeNumberShape(text: String): String = buildString(text.length) {
    text.forEach { append(if (it.isDigit()) '0' else it) }
}

internal fun gaugeNumberSamples(
    minimum: Double,
    maximum: Double,
    decimals: Int,
    locale: Locale,
): List<String> {
    val magnitudes = if (minimum <= 0.0 && maximum >= 0.0) listOf(minimum, -0.0, maximum) else listOf(minimum, maximum)
    val endpoints = magnitudes.map { value ->
        gaugeNumberShape(formatGaugeNumber(value, decimals, locale))
    }
    return (endpoints.distinct().flatMap { gaugeShapeSamples(it, locale) } + MISSING_GAUGE_NUMBER).distinct()
}

/** Conservatively accounts for proportional digits wherever a format places a digit. */
internal fun gaugeShapeSamples(shape: String, locale: Locale): List<String> {
    if ('0' !in shape) return listOf(shape)
    val zero = DecimalFormatSymbols.getInstance(locale).zeroDigit
    return List(10) { digit -> shape.replace('0', zero + digit) }
}

internal data class GaugeTextMetrics(val width: Int, val height: Int)

private const val FIT_STEP_SP = 0.25f

/** Measures a full line with identical typography and shrinks only when its drawing area requires it. */
internal fun fitGaugeNumberSize(
    preferredSizeSp: Float,
    widthPx: Int,
    heightPx: Int,
    samples: List<String>,
    measure: (String, Float) -> GaugeTextMetrics,
): Float {
    if (!preferredSizeSp.isFinite() || preferredSizeSp <= 0f || widthPx <= 0 || heightPx <= 0 || samples.isEmpty()) return 0f

    fun fits(steps: Int): Boolean = samples.all { text ->
        val measured = measure(text, steps * FIT_STEP_SP)
        measured.width <= widthPx && measured.height <= heightPx
    }

    val upperBound = (preferredSizeSp / FIT_STEP_SP).toInt()
    if (upperBound == 0) return 0f
    if (fits(upperBound)) return upperBound * FIT_STEP_SP

    // Search the same size grid for each preference so rounding cannot change the fitted cap.
    var low = 0
    var high = upperBound - 1
    while (low < high) {
        val candidate = low + (high - low + 1) / 2
        if (fits(candidate)) low = candidate else high = candidate - 1
    }
    return low * FIT_STEP_SP
}
