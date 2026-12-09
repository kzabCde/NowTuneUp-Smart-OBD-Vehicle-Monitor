package com.nowtuneup.app.ui.dashboard.components

import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontSynthesis
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextGeometricTransform
import com.nowtuneup.app.R
import com.nowtuneup.app.domain.model.GaugeNumberFont
import com.nowtuneup.app.domain.model.GaugeNumberWeight

private val segmentedNumbers = FontFamily(
    Font(R.font.dseg7_classic_regular, FontWeight.Normal),
    Font(R.font.dseg7_classic_bold, FontWeight.Bold),
)

private val numberTextStyles = GaugeNumberWeight.entries.associateWith { weight ->
    val fontWeight = when (weight) {
        GaugeNumberWeight.REGULAR -> FontWeight.Normal
        GaugeNumberWeight.MEDIUM -> FontWeight.Medium
        GaugeNumberWeight.BOLD -> FontWeight.Bold
    }

    mapOf(
        GaugeNumberFont.TECHNICAL to TextStyle(fontFamily = FontFamily.Monospace, fontWeight = fontWeight),
        GaugeNumberFont.MODERN to TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = fontWeight),
        GaugeNumberFont.MOTORSPORT to TextStyle(
            fontFamily = FontFamily.SansSerif,
            fontWeight = fontWeight,
            fontStyle = FontStyle.Italic,
            textGeometricTransform = TextGeometricTransform(scaleX = 0.84f),
        ),
        GaugeNumberFont.CLASSIC to TextStyle(fontFamily = FontFamily.Serif, fontWeight = fontWeight),
        GaugeNumberFont.SEGMENTED to TextStyle(
            fontFamily = segmentedNumbers,
            fontWeight = if (weight == GaugeNumberWeight.BOLD) FontWeight.Bold else FontWeight.Normal,
            fontSynthesis = FontSynthesis.None,
        ),
    )
}

/** Supplies the same typography for measurement, gauge readouts, and font previews. */
internal fun gaugeNumberTextStyle(font: GaugeNumberFont, weight: GaugeNumberWeight, text: String): TextStyle {
    // DSEG7 Classic covers ASCII digits, the decimal point, and minus. Keep the entire
    // reading in Technical when a locale separator or placeholder needs other glyphs.
    val resolvedFont = if (font == GaugeNumberFont.SEGMENTED &&
        (text.isEmpty() || text.any { it !in '0'..'9' && it != '.' && it != '-' })
    ) GaugeNumberFont.TECHNICAL else font
    return numberTextStyles.getValue(weight).getValue(resolvedFont)
}
