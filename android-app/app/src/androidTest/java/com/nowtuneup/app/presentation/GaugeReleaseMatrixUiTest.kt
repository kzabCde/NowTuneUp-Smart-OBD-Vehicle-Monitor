package com.nowtuneup.app.presentation

import android.graphics.Paint
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.res.ResourcesCompat
import androidx.test.platform.app.InstrumentationRegistry
import com.nowtuneup.app.R
import com.nowtuneup.app.data.obd.pid.DerivedPids
import com.nowtuneup.app.domain.model.DashboardWidgetConfig
import com.nowtuneup.app.domain.model.DashboardWidgetType
import com.nowtuneup.app.domain.model.DataFreshness
import com.nowtuneup.app.domain.model.DisplayUnit
import com.nowtuneup.app.domain.model.GaugeAppearanceConfig
import com.nowtuneup.app.domain.model.GaugeAppearanceResolver
import com.nowtuneup.app.domain.model.GaugeNumberFont
import com.nowtuneup.app.domain.model.GaugeNumberWeight
import com.nowtuneup.app.domain.model.GaugePalette
import com.nowtuneup.app.domain.model.VehicleReading
import com.nowtuneup.app.presentation.theme.DaylightTheme
import com.nowtuneup.app.presentation.theme.NtuTheme
import com.nowtuneup.app.ui.dashboard.components.DashboardWidgetView
import com.nowtuneup.app.util.Contrast
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class GaugeReleaseMatrixUiTest {
    @get:Rule val compose = createComposeRule()

    @Test fun daylightGaugesRenderEveryBundledFontAndHideExpiredReadings() {
        val previousLocale = Locale.getDefault()
        // The bundled Segmented face covers ASCII numerals, minus, and decimal point.
        Locale.setDefault(Locale.US)
        try {
            verifyDaylightReadouts()
        } finally {
            Locale.setDefault(previousLocale)
        }
    }

    private fun verifyDaylightReadouts() {
        val base = GaugeAppearanceConfig(palette = GaugePalette.CYAN)
        val appearance = mutableStateOf(base)
        val boostPid = DerivedPids.TURBO_PRESSURE
        val reading = mutableStateOf<VehicleReading?>(VehicleReading(boostPid, "Boost", -12.50, "psi"))
        val freshness = mutableStateOf(DataFreshness.LIVE)
        val gauge = DashboardWidgetConfig(
            id = "boost", pid = boostPid, type = DashboardWidgetType.ANALOG, title = "Boost",
            unit = DisplayUnit.PSI, decimals = 2, scaleMinimum = -25.0, scaleMaximum = 25.0,
        )
        compose.setContent {
            NtuTheme(DaylightTheme, reduceMotion = true, gaugeAppearance = appearance.value) {
                Column(Modifier.width(300.dp)) {
                    for (type in listOf(DashboardWidgetType.ANALOG, DashboardWidgetType.DIGITAL)) {
                        Box(Modifier.height(235.dp)) {
                            DashboardWidgetView(
                                gauge.copy(id = type.name, type = type), reading.value,
                                reduceMotion = true, dtcCount = null, freshness = freshness.value,
                            )
                        }
                    }
                }
            }
        }

        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val segmentedFonts = listOf(R.font.dseg7_classic_regular, R.font.dseg7_classic_bold)
        for (fontId in segmentedFonts) {
            val paint = Paint().apply { typeface = checkNotNull(ResourcesCompat.getFont(context, fontId)) }
            for (glyph in "-12.50") assertTrue("The bundled face lacks $glyph", paint.hasGlyph(glyph.toString()))
        }
        val segmented = FontFamily(
            Font(segmentedFonts[0], FontWeight.Normal), Font(segmentedFonts[1], FontWeight.Bold),
        )
        val technical = NumberSample(GaugeNumberFont.TECHNICAL, GaugeNumberWeight.REGULAR, FontFamily.Monospace, FontWeight.Normal)
        val samples = listOf(
            NumberSample(GaugeNumberFont.MODERN, GaugeNumberWeight.MEDIUM, FontFamily.SansSerif, FontWeight.Medium),
            NumberSample(GaugeNumberFont.MOTORSPORT, GaugeNumberWeight.BOLD, FontFamily.SansSerif, FontWeight.Bold),
            NumberSample(GaugeNumberFont.CLASSIC, GaugeNumberWeight.REGULAR, FontFamily.Serif, FontWeight.Normal),
            NumberSample(GaugeNumberFont.SEGMENTED, GaugeNumberWeight.MEDIUM, segmented, FontWeight.Normal),
            NumberSample(GaugeNumberFont.SEGMENTED, GaugeNumberWeight.BOLD, segmented, FontWeight.Bold),
        )
        val background = GaugeAppearanceResolver.resolve(base, DaylightTheme).colors.background
        val numbers = compose.onAllNodesWithTag("gauge-number", useUnmergedTree = true).assertCountEquals(2)

        fun assertReadouts(expected: String, sample: NumberSample): List<Float> = List(2) { index ->
            val layouts = mutableListOf<TextLayoutResult>()
            numbers[index].assertIsDisplayed().performSemanticsAction(SemanticsActions.GetTextLayoutResult) { action ->
                assertTrue("Gauge $index did not expose a fitted text layout", action(layouts))
            }
            val layout = layouts.single()
            val style = layout.layoutInput.style
            val label = "${sample.font} gauge $index"
            assertEquals("$label changed the reading", expected, layout.layoutInput.text.text)
            assertFalse("$label overflows at ${style.fontSize} with ${layout.layoutInput.constraints}", layout.hasVisualOverflow)
            assertEquals("$label used the wrong family", sample.family, style.fontFamily)
            assertEquals("$label used the wrong weight", sample.effectiveWeight, style.fontWeight)
            if (sample.font == GaugeNumberFont.MOTORSPORT) {
                assertEquals("$label must be italic", FontStyle.Italic, style.fontStyle)
                assertTrue("$label must be condensed", checkNotNull(style.textGeometricTransform).scaleX < 1f)
            }
            assertTrue("$label has inadequate daylight contrast", Contrast.isReadable(style.color.toArgb().toLong(), background))
            style.fontSize.value
        }

        fun applyAndCheck(sample: NumberSample, size: Int = 100): List<Float> {
            compose.runOnIdle {
                appearance.value = base.copy(numberFont = sample.font, numberWeight = sample.weight, numberScalePercent = size)
            }
            return assertReadouts("-12.50", sample)
        }

        val sizes = listOf(80, 100, 140).map { applyAndCheck(technical, it) }
        for (index in 0..1) {
            assertTrue("Gauge $index shrank at a larger size setting", sizes.map { it[index] }.zipWithNext().all { (a, b) -> b >= a })
        }
        val digitalSizes = sizes.map { it[1] }
        assertTrue("The roomy Digital readout should grow at both size steps", digitalSizes.zipWithNext().all { (a, b) -> b > a })
        samples.forEach { applyAndCheck(it) }

        // A missing glyph does not stop either renderer from showing the unavailable placeholder.
        val placeholder = technical.copy(effectiveWeight = FontWeight.Bold)
        compose.runOnIdle { freshness.value = DataFreshness.STALE }
        assertReadouts("—", placeholder)
        compose.onAllNodesWithText("-12.50", useUnmergedTree = true).assertCountEquals(0)
        compose.onAllNodesWithContentDescription("Unavailable", substring = true, useUnmergedTree = true).assertCountEquals(2)
        compose.runOnIdle {
            freshness.value = DataFreshness.NO_DATA
            reading.value = null
        }
        assertReadouts("—", placeholder)
        compose.onAllNodesWithContentDescription("Unavailable", substring = true, useUnmergedTree = true).assertCountEquals(2)
    }

    private data class NumberSample(
        val font: GaugeNumberFont,
        val weight: GaugeNumberWeight,
        val family: FontFamily,
        val effectiveWeight: FontWeight,
    )
}
