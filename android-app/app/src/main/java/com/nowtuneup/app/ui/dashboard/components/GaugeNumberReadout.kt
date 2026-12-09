package com.nowtuneup.app.ui.dashboard.components

import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.sp
import com.nowtuneup.app.domain.model.GaugeNumberFont
import com.nowtuneup.app.domain.model.GaugeNumberWeight
import java.util.Locale

@Composable
internal fun GaugeNumberReadout(
    text: String,
    color: Color,
    font: GaugeNumberFont,
    weight: GaugeNumberWeight,
    preferredSizeSp: Float,
    widthPx: Int,
    heightPx: Int,
    minimum: Double,
    maximum: Double,
    decimals: Int,
    outOfRange: Boolean,
) {
    val locale = Locale.getDefault()
    val measurer = rememberTextMeasurer(cacheSize = 0)
    val fitting = remember(measurer, font, weight, preferredSizeSp, widthPx, heightPx, minimum, maximum, decimals, locale) {
        val samples = gaugeNumberSamples(minimum, maximum, decimals, locale)
        GaugeFitCache(preferredSizeSp, widthPx, heightPx, samples, locale) { sample, size ->
            val layout = measurer.measure(sample, numberTextStyle(font, weight, sample, size), softWrap = false, maxLines = 1)
            GaugeTextMetrics(layout.size.width, layout.size.height)
        }
    }
    val size = fitting.sizeFor(text, outOfRange)
    // The complete reading remains in the instrument's accessibility description at zero available space.
    if (size > 0f) {
        BasicText(
            // Keep drawing and accessibility on the same paragraph layout path as the fitter.
            remember(text) { AnnotatedString(text) },
            style = numberTextStyle(font, weight, text, size).copy(color = color),
            modifier = Modifier.testTag("gauge-number"),
            softWrap = false,
            maxLines = 1,
        )
    }
}

private fun numberTextStyle(font: GaugeNumberFont, weight: GaugeNumberWeight, text: String, sizeSp: Float): TextStyle =
    gaugeNumberTextStyle(font, weight, text).copy(fontSize = sizeSp.sp, lineHeight = sizeSp.sp)

private class GaugeFitCache(
    preferredSizeSp: Float,
    private val widthPx: Int,
    private val heightPx: Int,
    samples: List<String>,
    private val locale: Locale,
    private val measure: (String, Float) -> GaugeTextMetrics,
) {
    private val expectedSize = fitGaugeNumberSize(preferredSizeSp, widthPx, heightPx, samples, measure)
    private val expectedShapes = samples.mapTo(mutableSetOf(), ::gaugeNumberShape)
    private val outlierSizes = LinkedHashMap<String, Float>()

    fun sizeFor(text: String, outOfRange: Boolean): Float {
        if (!outOfRange) return expectedSize
        val shape = gaugeNumberShape(text)
        if (shape in expectedShapes) return expectedSize
        outlierSizes[shape]?.let { return it }
        val size = fitGaugeNumberSize(expectedSize, widthPx, heightPx, gaugeShapeSamples(shape, locale), measure)
        if (outlierSizes.size == 8) outlierSizes.remove(outlierSizes.keys.first())
        outlierSizes[shape] = size
        return size
    }
}
