package com.nowtuneup.app.ui.dashboard.components

import com.nowtuneup.app.domain.model.GaugeAppearanceConfig
import java.util.Locale
import kotlin.math.ceil
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GaugeNumberFitTest {
    @Test
    fun readoutPreservesSensorPrecisionSignAndTheExistingUngroupedFormat() {
        val samples = listOf(
            Triple(0.0, 0, "0"),
            Triple(9.0, 0, "9"),
            Triple(88.0, 0, "88"),
            Triple(128.0, 0, "128"),
            Triple(999.0, 0, "999"),
            Triple(1_250.0, 0, "1250"),
            Triple(8_500.0, 0, "8500"),
            Triple(12.5, 2, "12.50"),
            Triple(-12.5, 2, "-12.50"),
            Triple(100.0, 2, "100.00"),
            Triple(9_999.99, 2, "9999.99"),
            Triple(-0.0, 2, "-0.00"),
        )

        for ((value, decimals, expected) in samples) {
            assertEquals(expected, formatGaugeNumber(value, decimals, Locale.US))
        }

        assertEquals("-12,50", formatGaugeNumber(-12.5, 2, Locale.FRANCE))
    }

    @Test
    fun invalidPrecisionUsesTheSupportedDashboardLimits() {
        assertEquals("12", formatGaugeNumber(12.4, -4, Locale.US))
        assertEquals("12.500", formatGaugeNumber(12.5, 12, Locale.US))
    }

    @Test
    fun missingAndNonFiniteReadingsShareOnePlaceholder() {
        for (value in listOf(null, Double.NaN, Double.NEGATIVE_INFINITY, Double.POSITIVE_INFINITY)) {
            assertEquals("—", formatGaugeNumber(value, 2, Locale.US))
        }
    }

    @Test
    fun numberShapesPreserveSignsPunctuationAndLocalizedDigitPositions() {
        val shapes = mapOf(
            "0" to "0",
            "9" to "0",
            "88" to "00",
            "128" to "000",
            "999" to "000",
            "1,250" to "0,000",
            "8,500" to "0,000",
            "12.50" to "00.00",
            "-12.50" to "-00.00",
            "100.00" to "000.00",
            "9999.99" to "0000.00",
            "-١٢٫٥٠" to "-00٫00",
            "—" to "—",
        )

        for ((readout, expected) in shapes) {
            assertEquals(readout, expected, gaugeNumberShape(readout))
        }
    }

    @Test
    fun rangeSamplesCoverWideDigitsRoundingAndMissingDataBeforeReadingsArrive() {
        val samples = gaugeNumberSamples(-12.5, 999.999, 2, Locale.US)
        assertTrue("—" in samples)
        assertTrue("-0.00" in samples)
        assertTrue("-88.88" in samples)
        assertTrue("8888.88" in samples)

        val grouped = gaugeShapeSamples(gaugeNumberShape("8,500"), Locale.US)
        assertTrue("8,888" in grouped)

        val french = gaugeNumberSamples(-12.5, 99.5, 2, Locale.FRANCE)
        assertTrue("-88,88" in french)

        val arabic = gaugeNumberSamples(0.0, 99.5, 2, Locale.forLanguageTag("ar-EG-u-nu-arab"))
        assertTrue("٨٨٫٨٨" in arabic)
    }

    @Test
    fun allReferenceReadoutsFitSmallMediumAndLargeReadoutBounds() {
        val samples = listOf(
            "0", "9", "88", "128", "999", "1,250", "8,500", "12.50", "-12.50", "100.00", "9999.99", "—",
        )
        val sizeByBounds = listOf(48 to 21, 128 to 38, 400 to 90).map { (width, height) ->
            val size = fitGaugeNumberSize(48f, width, height, samples, ::proportionalMetrics)
            assertTrue("$width × $height leaves room for a readout", size > 0f)
            assertFits(size, width, height, samples)
            size
        }

        assertTrue(sizeByBounds[0] < sizeByBounds[1])
        assertTrue(sizeByBounds[1] < sizeByBounds[2])
        assertEquals(48f, sizeByBounds[2], 0.01f)
    }

    @Test
    fun heightAndWidthCanIndependentlyLimitTheResponsiveSize() {
        val samples = gaugeNumberSamples(-120.0, 120.0, 2, Locale.US)
        val heightLimited = fitGaugeNumberSize(40f, 600, 24, samples, ::proportionalMetrics)
        val widthLimited = fitGaugeNumberSize(40f, 48, 120, samples, ::proportionalMetrics)

        assertFits(heightLimited, 600, 24, samples)
        assertFits(widthLimited, 48, 120, samples)
        assertTrue(heightLimited in 1f..20f)
        assertTrue(widthLimited in 1f..15f)
    }

    @Test
    fun fittingReturnsZeroBeforeMeasuringIfItsInputsHaveNoDrawableReadout() {
        val samples = listOf("—")
        val measure: (String, Float) -> GaugeTextMetrics = { _, _ ->
            error("Text measurement requires a drawable readout")
        }

        assertEquals(0f, fitGaugeNumberSize(40f, 0, 120, samples, measure), 0f)
        assertEquals(0f, fitGaugeNumberSize(40f, 80, 0, samples, measure), 0f)
        assertEquals(0f, fitGaugeNumberSize(40f, 80, 120, emptyList(), measure), 0f)
        assertEquals(0f, fitGaugeNumberSize(Float.NaN, 80, 120, samples, measure), 0f)
    }

    @Test
    fun globalScaleIsProportionalWhenRoomyAndConstrainedWhenNarrow() {
        val samples = gaugeNumberSamples(0.0, 8_500.0, 0, Locale.US)
        val baseline = 30f
        for ((storedPercent, expectedSize) in listOf(0 to 24f, 100 to 30f, 103 to 31.5f, 999 to 42f)) {
            val normalized = GaugeAppearanceConfig(numberScalePercent = storedPercent).normalized().numberScalePercent
            val preferred = baseline * normalized / 100f
            val size = fitGaugeNumberSize(preferred, 600, 120, samples, ::proportionalMetrics)
            assertEquals(expectedSize, size, 0.01f)
        }

        val narrow = fitGaugeNumberSize(42f, 40, 120, samples, ::proportionalMetrics)
        assertTrue(narrow in 1f..20f)
        assertFits(narrow, 40, 120, samples)
    }

    @Test
    fun increasingGlobalScaleKeepsRoundedReadoutFitNonDecreasing() {
        val samples = listOf("8", "—")
        val caps = (90..140 step 5).map { percent -> 22f * percent / 100f }
        val sizes = caps.map { preferred ->
            val fitted = fitGaugeNumberSize(preferred, 24, 24, samples, ::proportionalMetrics)
            assertTrue(fitted <= preferred)
            assertFits(fitted, 24, 24, samples)
            fitted
        }

        val nonDecreasing = sizes.zipWithNext().all { (previous, next) -> next >= previous }
        assertTrue("Increasing the size caps $caps produced $sizes", nonDecreasing)
        assertTrue(sizes.first() >= caps.first() - 0.25f)
        assertEquals(20f, sizes.last(), 0.001f)
    }

    @Test
    fun fittingUsesTheWidestExpectedShapeAndCanShrinkForAnOutOfRangeReading() {
        val samples = gaugeNumberSamples(-120.0, 120.0, 2, Locale.US)
        val readings = listOf("0.00", "9.00", "88.00", "-12.50", "100.00", "—")
        val size = fitGaugeNumberSize(32f, 86, 60, samples, ::proportionalMetrics)
        assertFits(size, 86, 60, readings)

        val outlier = formatGaugeNumber(-9_999.99, 2, Locale.US)
        assertEquals("-9999.99", outlier)
        val outlierShape = gaugeNumberShape(outlier)
        assertTrue(samples.none { gaugeNumberShape(it) == outlierShape })
        val outlierSamples = samples + gaugeShapeSamples(outlierShape, Locale.US)
        val outlierSize = fitGaugeNumberSize(32f, 86, 60, outlierSamples, ::proportionalMetrics)
        assertTrue(outlierSize >= 1f && outlierSize < size)
        assertFits(outlierSize, 86, 60, outlierSamples + outlier)
    }

    private fun assertFits(size: Float, width: Int, height: Int, samples: List<String>) {
        for (sample in samples) {
            val measured = proportionalMetrics(sample, size)
            assertTrue(
                "$sample at $size sp exceeds ${width}px × ${height}px",
                measured.width <= width && measured.height <= height,
            )
        }
    }

    private fun proportionalMetrics(text: String, size: Float): GaugeTextMetrics {
        val widthInEms = text.sumOf { character ->
            when (character) {
                '1' -> 0.42
                '8' -> 0.77
                '.', ',' -> 0.32
                '-' -> 0.46
                '—' -> 0.95
                else -> 0.70
            }
        }
        return GaugeTextMetrics(ceil(size * widthInEms).toInt(), ceil(size * 1.20).toInt())
    }
}
