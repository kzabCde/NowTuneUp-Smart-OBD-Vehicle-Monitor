package com.nowtuneup.app.presentation

import android.content.res.Configuration
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material3.Surface
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import com.nowtuneup.app.data.dashboard.DashboardDefaults
import com.nowtuneup.app.domain.model.ColorConfig
import com.nowtuneup.app.domain.model.DashboardConfig
import com.nowtuneup.app.domain.model.DashboardLayout
import com.nowtuneup.app.domain.model.DashboardPreferences
import com.nowtuneup.app.domain.model.DashboardWidgetType
import com.nowtuneup.app.domain.model.ConnectionState
import com.nowtuneup.app.domain.model.DataFreshness
import com.nowtuneup.app.domain.model.DigitalRingConfig
import com.nowtuneup.app.domain.model.GaugeAppearanceConfig
import com.nowtuneup.app.domain.model.GaugeAppearanceResolver
import com.nowtuneup.app.domain.model.GaugeNumberFont
import com.nowtuneup.app.domain.model.GaugeNumberWeight
import com.nowtuneup.app.domain.model.GaugePalette
import com.nowtuneup.app.domain.model.GaugeStyle
import com.nowtuneup.app.domain.model.HUD_CANVAS_COLUMNS
import com.nowtuneup.app.domain.model.HUD_CANVAS_ROWS
import com.nowtuneup.app.domain.model.ShiftLightConfig
import com.nowtuneup.app.domain.model.VehicleReading
import com.nowtuneup.app.domain.model.WarningThreshold
import com.nowtuneup.app.presentation.theme.DaylightTheme
import com.nowtuneup.app.presentation.theme.GraphiteTheme
import com.nowtuneup.app.presentation.theme.NtuTheme
import com.nowtuneup.app.ui.components.NtuEmptyState
import com.nowtuneup.app.ui.components.NtuPanel
import com.nowtuneup.app.ui.components.NtuScreenHeader
import com.nowtuneup.app.ui.dashboard.components.DrivingDashboardWidget
import com.nowtuneup.app.ui.dashboard.editor.DashboardEditor
import com.nowtuneup.app.ui.dashboard.DashboardScreen
import androidx.compose.material3.Text
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.assertFalse
import org.junit.Assert.fail
import org.junit.Rule
import org.junit.Test

class DashboardUiTest {
    @get:Rule val compose = createComposeRule()

    @Test fun firstRunActionIsExplicitAndOnlyRunsWhenTapped() {
        var creations = 0
        compose.setContent {
            NtuTheme(GraphiteTheme, reduceMotion = true) {
                Surface(Modifier.fillMaxSize()) {
                    Box(contentAlignment = Alignment.Center) {
                        NtuEmptyState("รถของฉัน", "เพิ่มรถเพื่อเริ่มต้น", Icons.Default.DirectionsCar,
                            "เพิ่มรถคันแรก", { creations++ })
                    }
                }
            }
        }
        assertEquals(0, creations)
        compose.onNodeWithText("เพิ่มรถคันแรก").assertIsDisplayed().performClick()
        assertEquals(1, creations)
    }


    @Test fun customHudStudioAddsAndSavesAFreeformWidget() {
        var saved: DashboardConfig? = null
        val empty = DashboardDefaults.newProfile(id = "ui-custom-hud", name = "Custom HUD Test")

        compose.setContent {
            NtuTheme(GraphiteTheme, reduceMotion = true) {
                DashboardEditor(
                    config = empty,
                    drivingMode = false,
                    onSave = { saved = it },
                    onCancel = {},
                )
            }
        }

        compose.onNodeWithText("Custom HUD Studio").assertIsDisplayed()
        compose.onNodeWithTag("hud-editor-list").performScrollToNode(hasText("+ เพิ่ม Widget"))
        compose.onNodeWithText("+ เพิ่ม Widget").performClick()
        compose.onNodeWithText("Widget Library").assertIsDisplayed()
        compose.onNodeWithText("กราฟสด").assertDoesNotExist()
        compose.onNodeWithText("Analog / Digital").assertIsDisplayed()
        compose.onNodeWithText("รอบเครื่อง").performScrollTo().performClick()
        compose.onNodeWithText("Widget Properties").assertIsDisplayed()
        compose.onNodeWithTag("gauge-editor-type-LINE_CHART").assertDoesNotExist()
        compose.onNodeWithText("ใช้การตั้งค่า").assertIsDisplayed().performClick()
        compose.onNodeWithText("บันทึก").performClick()
        compose.waitForIdle()

        val result = checkNotNull(saved)
        val widget = result.portrait.widgets.single()
        assertEquals(0x0C, widget.pid)
        assertTrue(widget.canvasWidth > 0)
        assertTrue(widget.canvasHeight > 0)
        assertTrue(widget.canvasX + widget.canvasWidth <= result.portrait.columns)
        assertTrue(widget.canvasY + widget.canvasHeight <= result.portrait.rows)
    }

    @Test fun disconnectedCachedReadingIsUnavailableInTheInstrumentCluster() {
        val widget = DashboardDefaults.widgetCatalog.first { it.pid == 0x0D }
        compose.setContent {
            NtuTheme(GraphiteTheme, reduceMotion = true) {
                com.nowtuneup.app.ui.dashboard.components.DrivingDashboardWidget(
                    config = widget,
                    reading = com.nowtuneup.app.domain.model.VehicleReading(0x0D, "Speed", 123.4, "km/h"),
                    stats = null,
                    freshness = com.nowtuneup.app.domain.model.DataFreshness.NO_DATA,
                    reduceMotion = true, dtcCount = null, showPeakHold = false, showMinMax = false,
                )
            }
        }
        compose.onNodeWithText("123.4").assertDoesNotExist()
        compose.onNodeWithText("Unavailable").assertIsDisplayed()
    }

    @Test fun incomingValuesRenderImmediatelyAndExpireWhenTheSourceStops() {
        val speed = DashboardDefaults.widgetCatalog.first { it.pid == 0x0D }
            .copy(title = "Speed", decimals = 0, canvasX = 0, canvasY = 0, canvasWidth = 3, canvasHeight = 24)
        val layout = DashboardLayout(widgets = listOf(speed))
        val profile = DashboardDefaults.newProfile().copy(portrait = layout, landscape = layout)
        val readings = mutableStateOf(emptyList<VehicleReading>())
        compose.setContent {
            NtuTheme(GraphiteTheme) {
                DashboardScreen(
                    config = profile, readings = readings.value, readingStats = emptyMap(),
                    preferences = DashboardPreferences(delayedAfterMillis = 2_000L, staleAfterMillis = 4_000L),
                    connectionState = ConnectionState.CONNECTED, dtcCount = null, activeAlerts = emptyList(),
                    pageIndex = 0, pageCount = 1, controlsVisible = false, onConnectionAction = {},
                    onEdit = {}, onEnterFocus = {}, onExitFocus = {}, onExitHud = {}, onToggleHudMirror = {},
                    onToggleControls = {}, onToggleTouchLock = {}, onResetStats = {},
                )
            }
        }

        compose.onNodeWithText("รอข้อมูล ECU").assertIsDisplayed()
        compose.mainClock.autoAdvance = false
        for (value in listOf(62, 74)) {
            compose.runOnIdle { readings.value = listOf(VehicleReading(0x0D, "Speed", value.toDouble(), "km/h")) }
            compose.mainClock.advanceTimeBy(48L)
            compose.onNodeWithText(value.toString()).assertIsDisplayed()
        }
        compose.mainClock.autoAdvance = true
        compose.waitUntil(timeoutMillis = 5_000L) { compose.onAllNodesWithText("74").fetchSemanticsNodes().isEmpty() }
        compose.onNodeWithText("74").assertDoesNotExist()
    }

    @Test fun compactDialAndDigitalGaugesKeepLabelsWithoutShowingCachedValues() {
        val speed = DashboardDefaults.widgetCatalog.first { it.pid == 0x0D }.copy(title = "Speed", decimals = 0)
        val rpm = DashboardDefaults.widgetCatalog.first { it.pid == 0x0C }.copy(title = "RPM", decimals = 0)
        compose.setContent {
            NtuTheme(GraphiteTheme, reduceMotion = true) {
                Surface {
                    Column(Modifier.width(150.dp)) {
                        listOf(speed to 12345.0, rpm to 6789.0).forEach { (config, cached) ->
                            Box(Modifier.height(72.dp)) {
                                com.nowtuneup.app.ui.dashboard.components.DrivingDashboardWidget(
                                    config, com.nowtuneup.app.domain.model.VehicleReading(config.pid, config.title, cached, ""),
                                    stats = null, freshness = com.nowtuneup.app.domain.model.DataFreshness.NO_DATA,
                                    reduceMotion = true, dtcCount = null, showPeakHold = false, showMinMax = false,
                                )
                            }
                        }
                    }
                }
            }
        }
        compose.onNodeWithText("Speed").assertIsDisplayed()
        compose.onNodeWithText("RPM").assertIsDisplayed()
        compose.onNodeWithText("12345").assertDoesNotExist()
        compose.onNodeWithText("6789").assertDoesNotExist()
    }

    @Test fun bothGaugeStylesUseGlobalAppearanceWithLegacyAppearanceInTheLayout() {
        val defaults = GaugeAppearanceResolver.resolve(GaugeAppearanceConfig(), GraphiteTheme).colors
        val colors = defaults.copy(numericValue = 0xFFF0FAFF, background = 0xFF0A1018)
        val appearance = GaugeAppearanceConfig(
            palette = GaugePalette.CUSTOM, customColors = colors, numberWeight = GaugeNumberWeight.MEDIUM,
        )
        val speed = DashboardDefaults.widgetCatalog.first { it.pid == 0x0D }.copy(
            decimals = 0,
            gaugeStyle = GaugeStyle.CUSTOM,
            colors = ColorConfig(value = 0xFFFF6680),
            digitalRing = DigitalRingConfig(digitColor = 0xFF80FF70),
            valueSize = 16,
        )
        compose.setContent {
            NtuTheme(GraphiteTheme, reduceMotion = true, gaugeAppearance = appearance) {
                Column(Modifier.width(180.dp)) {
                    listOf(DashboardWidgetType.ANALOG, DashboardWidgetType.DIGITAL).forEach { type ->
                        Box(Modifier.height(168.dp)) {
                            DrivingDashboardWidget(
                                config = speed.copy(type = type), reading = VehicleReading(0x0D, "Speed", 73.0, "km/h"),
                                stats = null, freshness = DataFreshness.LIVE, reduceMotion = true,
                                dtcCount = null, showPeakHold = false, showMinMax = false,
                            )
                        }
                    }
                }
            }
        }

        val readouts = compose.onAllNodesWithText("73", useUnmergedTree = true).assertCountEquals(2)
        repeat(2) { index ->
            readouts[index].assertIsDisplayed().performSemanticsAction(SemanticsActions.GetTextLayoutResult) { action ->
                val layouts = mutableListOf<TextLayoutResult>()
                assertTrue(action(layouts))
                val style = layouts.single().layoutInput.style
                assertEquals(Color(colors.numericValue), style.color)
                assertEquals(FontWeight.Medium, style.fontWeight)
                assertTrue(style.fontSize.value > speed.valueSize)
            }
        }
    }

    @Test fun changingGlobalPresetAndThemeUpdatesGaugesAcrossProfilesAndOrientations() {
        val speed = DashboardDefaults.widgetCatalog.first { it.pid == 0x0D }.copy(
            decimals = 0,
            canvasWidth = HUD_CANVAS_COLUMNS,
            canvasHeight = HUD_CANVAS_ROWS,
            gaugeStyle = GaugeStyle.CUSTOM,
            colors = ColorConfig(value = 0xFFF04AFF, label = 0xFFFFD139),
            digitalRing = DigitalRingConfig(digitColor = 0xFF80FF70, titleColor = 0xFFFF7833),
        )
        val portraitProfile = DashboardDefaults.newProfile(name = "Road").copy(
            portrait = DashboardLayout(widgets = listOf(speed.copy(type = DashboardWidgetType.ANALOG, title = "Analog speed"))),
        )
        val hudProfile = DashboardDefaults.newProfile(name = "HUD").copy(
            landscape = DashboardLayout(widgets = listOf(speed.copy(type = DashboardWidgetType.DIGITAL, title = "Digital speed"))),
        )
        val theme = mutableStateOf(GraphiteTheme)
        val appearance = mutableStateOf(GaugeAppearanceConfig(palette = GaugePalette.MOTORSPORT_RED))
        val readings = listOf(VehicleReading(0x0D, "Speed", 73.0, "km/h"))
        val preferences = DashboardPreferences(delayedAfterMillis = 60_000L, staleAfterMillis = 120_000L)
        compose.setContent {
            NtuTheme(theme.value, reduceMotion = true, gaugeAppearance = appearance.value) {
                val device = LocalConfiguration.current
                Column(Modifier.fillMaxSize()) {
                    listOf(portraitProfile to false, hudProfile to true).forEach { (profile, landscape) ->
                        val configuration = remember(device, landscape) {
                            Configuration(device).apply {
                                orientation = if (landscape) Configuration.ORIENTATION_LANDSCAPE else Configuration.ORIENTATION_PORTRAIT
                                screenWidthDp = if (landscape) 640 else 360
                                screenHeightDp = if (landscape) 360 else 640
                            }
                        }
                        Box(Modifier.weight(1f)) {
                            CompositionLocalProvider(LocalConfiguration provides configuration) {
                                DashboardScreen(
                                    config = profile, readings = readings, readingStats = emptyMap(),
                                    preferences = preferences.copy(hudMode = landscape, hudMirror = false),
                                    connectionState = ConnectionState.CONNECTED, dtcCount = null, activeAlerts = emptyList(),
                                    pageIndex = 0, pageCount = 1, controlsVisible = false, onConnectionAction = {},
                                    onEdit = {}, onEnterFocus = {}, onExitFocus = {}, onExitHud = {}, onToggleHudMirror = {},
                                    onToggleControls = {}, onToggleTouchLock = {}, onResetStats = {},
                                )
                            }
                        }
                    }
                }
            }
        }

        fun assertGlobalColors(): Long {
            val colors = GaugeAppearanceResolver.resolve(appearance.value, theme.value).colors
            val readouts = compose.onAllNodesWithText("73", useUnmergedTree = true).assertCountEquals(2)
            repeat(2) { index -> readouts[index].assertTextColor(Color(colors.numericValue)) }
            for (title in listOf("Analog speed", "Digital speed")) {
                compose.onNodeWithText(title, useUnmergedTree = true).assertTextColor(Color(colors.label))
            }
            return colors.numericValue
        }

        val red = assertGlobalColors()
        compose.runOnIdle { appearance.value = appearance.value.copy(palette = GaugePalette.CYAN) }
        val cyan = assertGlobalColors()
        compose.runOnIdle { theme.value = DaylightTheme }
        val daylightCyan = assertGlobalColors()
        assertTrue(red != cyan)
        assertTrue(cyan != daylightCyan)
    }

    @Test fun monochromeGaugesRenderDistinctWarningAndCriticalMarkers() {
        val speed = DashboardDefaults.widgetCatalog.first { it.pid == 0x0D }.copy(
            decimals = 0, threshold = WarningThreshold(warningHigh = 100.0, criticalHigh = 140.0),
        )
        val value = mutableStateOf(73.0)
        val appearance = GaugeAppearanceConfig(palette = GaugePalette.MONOCHROME)
        compose.setContent {
            NtuTheme(GraphiteTheme, reduceMotion = true, gaugeAppearance = appearance) {
                Column(Modifier.width(180.dp)) {
                    listOf(DashboardWidgetType.ANALOG, DashboardWidgetType.DIGITAL).forEach { type ->
                        Box(Modifier.height(168.dp)) {
                            DrivingDashboardWidget(
                                config = speed.copy(type = type), reading = VehicleReading(0x0D, "Speed", value.value, "km/h"),
                                stats = null, freshness = DataFreshness.LIVE, reduceMotion = true,
                                dtcCount = null, showPeakHold = false, showMinMax = false,
                            )
                        }
                    }
                }
            }
        }

        val warning = compose.onAllNodesWithTag("gauge-warning-indicator", useUnmergedTree = true)
        val critical = compose.onAllNodesWithTag("gauge-critical-indicator", useUnmergedTree = true)
        warning.assertCountEquals(0)
        critical.assertCountEquals(0)

        compose.runOnIdle { value.value = 113.0 }
        warning.assertCountEquals(2)
        critical.assertCountEquals(0)
        repeat(2) { index -> warning[index].assertIsDisplayed() }
        compose.onAllNodesWithContentDescription(", warning", substring = true, useUnmergedTree = true).assertCountEquals(2)

        compose.runOnIdle { value.value = 147.0 }
        warning.assertCountEquals(0)
        critical.assertCountEquals(2)
        repeat(2) { index -> critical[index].assertIsDisplayed() }
        compose.onAllNodesWithContentDescription(", critical", substring = true, useUnmergedTree = true).assertCountEquals(2)
    }

    @Test fun gaugeNumbersKeepTheirSizeAndPrecisionAcrossLiveReadings() {
        val speed = DashboardDefaults.widgetCatalog.first { it.pid == 0x0D }.copy(
            title = "Speed",
            scaleMinimum = -100.0,
            scaleMaximum = 9_999.99,
            threshold = WarningThreshold(warningHigh = 100.0, criticalHigh = 1_000.0),
        )
        val value = mutableStateOf<Double?>(0.0)
        val decimals = mutableIntStateOf(0)
        compose.setContent {
            NtuTheme(GraphiteTheme, reduceMotion = true, gaugeAppearance = GaugeAppearanceConfig(numberScalePercent = 140)) {
                Column {
                    for ((width, height) in listOf(96.dp to 68.dp, 138.dp to 116.dp, 166.dp to 182.dp)) {
                        Row(Modifier.width(width * 2)) {
                            for (type in listOf(DashboardWidgetType.ANALOG, DashboardWidgetType.DIGITAL)) {
                                Box(Modifier.weight(1f).height(height)) {
                                    DrivingDashboardWidget(
                                        config = speed.copy(type = type, decimals = decimals.intValue),
                                        reading = VehicleReading(0x0D, "Speed", value.value, "km/h"),
                                        stats = null, freshness = DataFreshness.LIVE, reduceMotion = true,
                                        dtcCount = null, showPeakHold = false, showMinMax = false,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        val readouts = compose.onAllNodesWithTag("gauge-number", useUnmergedTree = true)
        fun assertReading(precision: Int, reading: Double?) = List(6) { index ->
            val expected = reading?.let { String.format(Locale.getDefault(), "%.${precision}f", it) } ?: "—"
            val readout = readouts[index]
            val layout = readout.textLayout()
            val context = "Gauge $index at precision $precision for $reading"
            assertEquals("$context changed the formatted value", expected, layout.layoutInput.text.text)
            assertEquals("$context wrapped the numeric readout", 1, layout.lineCount)
            layout.assertNoVisualOverflow(readout, "$context clips $expected")
            layout.layoutInput.style.fontSize
        }

        fun assertStableSizes(precision: Int, readings: List<Double?>) {
            compose.runOnIdle {
                decimals.intValue = precision
                value.value = readings.first()
            }
            val baseline = assertReading(precision, readings.first())
            for (sample in readings.drop(1)) {
                compose.runOnIdle { value.value = sample }
                assertEquals("The six fitted sizes changed for $sample at precision $precision", baseline, assertReading(precision, sample))
            }
        }

        readouts.assertCountEquals(6)
        assertStableSizes(0, listOf(0.0, 9.0, 88.0, 128.0, 999.0, 1_250.0, 8_500.0))
        assertStableSizes(2, listOf(12.50, -12.50, 100.00, 9_999.99, null))
        compose.runOnIdle { value.value = 123_456.78 }
        assertReading(2, 123_456.78)
    }

    @Test fun globalNumberSettingsChangeBothReadoutsAndKeepGaugeBounds() {
        val speed = DashboardDefaults.widgetCatalog.first { it.pid == 0x0D }.copy(
            title = "Speed", decimals = 0, scaleMinimum = 0.0, scaleMaximum = 200.0, valueSize = 16,
        )
        val types = listOf(DashboardWidgetType.ANALOG, DashboardWidgetType.DIGITAL)
        val appearance = mutableStateOf(GaugeAppearanceConfig(numberScalePercent = 80))
        compose.setContent {
            NtuTheme(GraphiteTheme, reduceMotion = true, gaugeAppearance = appearance.value) {
                Column(Modifier.width(280.dp)) {
                    for (type in types) {
                        Box(Modifier.height(200.dp).testTag("typography-${type.name}")) {
                            DrivingDashboardWidget(
                                config = speed.copy(type = type), reading = VehicleReading(0x0D, "Speed", 73.0, "km/h"),
                                stats = null, freshness = DataFreshness.LIVE, reduceMotion = true,
                                dtcCount = null, showPeakHold = false, showMinMax = false,
                            )
                        }
                    }
                }
            }
        }

        val panels = types.map { compose.onNodeWithTag("typography-${it.name}", useUnmergedTree = true) }
        fun styles(family: FontFamily, weight: FontWeight) = types.map { type ->
            val panel = hasAnyAncestor(hasTestTag("typography-${type.name}"))
            val readout = compose.onNode(hasTestTag("gauge-number") and panel, useUnmergedTree = true)
            val layout = readout.textLayout()
            assertEquals("$type number changed format", String.format(Locale.getDefault(), "%.0f", 73.0), layout.layoutInput.text.text)
            layout.assertNoVisualOverflow(readout, "$type number clips")
            val numericBounds = readout.fetchSemanticsNode().boundsInRoot
            for (label in listOf(speed.title, "km/h")) {
                val labelBounds = compose.onNode(hasText(label) and panel, useUnmergedTree = true)
                    .assertIsDisplayed().fetchSemanticsNode().boundsInRoot
                assertFalse("The $type number overlaps $label", numericBounds.overlaps(labelBounds))
            }
            layout.layoutInput.style.also {
                assertEquals("$type did not apply the global font", family, it.fontFamily)
                assertEquals("$type did not apply the global weight", weight, it.fontWeight)
            }
        }

        val bounds = panels.map { it.fetchSemanticsNode().boundsInRoot }
        val titles = compose.onAllNodesWithText("Speed", useUnmergedTree = true).assertCountEquals(2)
        fun titleSizes() = List(2) { titles[it].textLayout().layoutInput.style.fontSize }
        val labelSizes = titleSizes()
        styles(FontFamily.Monospace, FontWeight.Bold)
        compose.runOnIdle {
            appearance.value = appearance.value.copy(numberFont = GaugeNumberFont.CLASSIC, numberWeight = GaugeNumberWeight.REGULAR)
        }
        val compact = styles(FontFamily.Serif, FontWeight.Normal)
        compose.runOnIdle { appearance.value = appearance.value.copy(numberScalePercent = 140) }
        val enlarged = styles(FontFamily.Serif, FontWeight.Normal)

        assertTrue("The dial number shrank from ${compact[0].fontSize} to ${enlarged[0].fontSize}",
            enlarged[0].fontSize.value >= compact[0].fontSize.value)
        assertTrue("The roomy Digital number did not grow from ${compact[1].fontSize} to ${enlarged[1].fontSize}",
            enlarged[1].fontSize.value > compact[1].fontSize.value)
        assertEquals("Number scale changed gauge titles", labelSizes, titleSizes())
        assertEquals("Number scale changed widget bounds", bounds, panels.map { it.fetchSemanticsNode().boundsInRoot })
    }

    @Test fun bothGaugeStylesUseTheFreshRpmSourceForTheirIntegratedShiftLights() {
        val settings = ShiftLightConfig(true, listOf(3_000.0, 4_000.0, 5_000.0), 6_000.0)
        val dial = DashboardDefaults.widgetCatalog.first { it.pid == 0x0D }.copy(
            type = DashboardWidgetType.ANALOG, decimals = 0, canvasWidth = 12, canvasHeight = 12,
            shiftLight = settings,
        )
        val digital = dial.copy(id = "digital-speed", type = DashboardWidgetType.DIGITAL, canvasY = 12)
        val layout = DashboardLayout(widgets = listOf(dial, digital))
        val profile = DashboardDefaults.newProfile().copy(portrait = layout, landscape = layout)
        val preferences = DashboardPreferences(delayedAfterMillis = 10_000, staleAfterMillis = 20_000)
        val readings = mutableStateOf(listOf(
            VehicleReading(0x0D, "Speed", 73.0, "km/h"),
            VehicleReading(0x0C, "RPM", 4_500.0, "rpm"),
        ))
        compose.setContent {
            NtuTheme(GraphiteTheme) {
                DashboardScreen(
                    config = profile, readings = readings.value, readingStats = emptyMap(),
                    preferences = preferences, connectionState = ConnectionState.CONNECTED,
                    dtcCount = null, activeAlerts = emptyList(), pageIndex = 0, pageCount = 1,
                    controlsVisible = false, onConnectionAction = {}, onEdit = {}, onEnterFocus = {},
                    onExitFocus = {}, onExitHud = {}, onToggleHudMirror = {}, onToggleControls = {},
                    onToggleTouchLock = {}, onResetStats = {},
                )
            }
        }

        val shiftLights = hasTestTag("integrated-shift-light")
        fun assertShiftState(expected: String) {
            val stage = SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, expected)
            compose.onAllNodes(shiftLights and stage, useUnmergedTree = true).assertCountEquals(2)
        }
        assertShiftState("Shift stage 2 of 3")
        compose.onAllNodesWithText("73", useUnmergedTree = true).assertCountEquals(2)

        compose.runOnIdle {
            readings.value = listOf(
                VehicleReading(0x0D, "Speed", 73.0, "km/h"),
                VehicleReading(0x0C, "RPM", 6_500.0, "rpm", updatedAt = System.currentTimeMillis() - 30_000L),
            )
        }
        assertShiftState("RPM unavailable")
        compose.onAllNodesWithText("73", useUnmergedTree = true).assertCountEquals(2)
    }

    @Test fun fullscreenConnectionStatusDoesNotCoverTheFirstGaugeLabel() {
        val speed = DashboardDefaults.widgetCatalog.first { it.pid == 0x0D }
            .copy(title = "Speed", canvasX = 0, canvasY = 0, canvasWidth = 3, canvasHeight = 24)
        val profile = DashboardDefaults.newProfile().copy(
            portrait = com.nowtuneup.app.domain.model.DashboardLayout(widgets = listOf(speed)))
        compose.setContent {
            NtuTheme(GraphiteTheme, reduceMotion = true) {
                Surface(Modifier.fillMaxSize()) {
                    com.nowtuneup.app.ui.dashboard.DashboardScreen(
                        config = profile, readings = emptyList(), readingStats = emptyMap(),
                        preferences = com.nowtuneup.app.domain.model.DashboardPreferences(focusMode = true, reduceMotion = true),
                        connectionState = com.nowtuneup.app.domain.model.ConnectionState.DISCONNECTED,
                        dtcCount = null, activeAlerts = emptyList(), pageIndex = 0, pageCount = 2,
                        controlsVisible = false, onConnectionAction = {}, onEdit = {}, onEnterFocus = {},
                        onExitFocus = {}, onExitHud = {}, onToggleHudMirror = {}, onToggleControls = {},
                        onToggleTouchLock = {}, onResetStats = {},
                    )
                }
            }
        }
        val status = compose.onNodeWithText("ยังไม่เชื่อมต่อ").assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        val label = compose.onNodeWithText("Speed").assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        assertFalse("Fullscreen status must not cover the configured gauge label", status.overlaps(label))
    }

    @Test fun lightThemeHeaderRetainsReadableContent() {
        compose.setContent {
            NtuTheme(DaylightTheme) { NtuScreenHeader("ข้อมูลสด", "เชื่อมต่อรถเพื่อเริ่มต้น") }
        }
        compose.onNodeWithText("ข้อมูลสด").assertIsDisplayed()
        compose.onNodeWithText("เชื่อมต่อรถเพื่อเริ่มต้น").assertIsDisplayed()
    }

    @Test fun panelRetainsClickSemanticsWithReducedMotion() {
        var clicks = 0
        compose.setContent {
            NtuTheme(reduceMotion = true) {
                NtuPanel(onClick = { clicks++ }) { Text("เลือกเกจ") }
            }
        }
        compose.onNodeWithText("เลือกเกจ").assertHasClickAction().performClick()
        assertEquals(1, clicks)
    }

    private fun SemanticsNodeInteraction.textLayout(): TextLayoutResult {
        val layouts = mutableListOf<TextLayoutResult>()
        assertIsDisplayed().performSemanticsAction(SemanticsActions.GetTextLayoutResult) { action ->
            assertTrue("The displayed text did not expose its layout", action(layouts))
        }
        return layouts.single()
    }

    private fun SemanticsNodeInteraction.assertTextColor(expected: Color) =
        assertEquals(expected, textLayout().layoutInput.style.color)

    private fun TextLayoutResult.assertNoVisualOverflow(readout: SemanticsNodeInteraction, context: String) {
        if (!hasVisualOverflow) return
        fail("$context. bounds=${readout.fetchSemanticsNode().boundsInRoot}, fontSize=${layoutInput.style.fontSize}, " +
            "constraints=${layoutInput.constraints}, size=$size, " +
            "paragraph=${multiParagraph.width}×${multiParagraph.height}, " +
            "exceedsMaxLines=${multiParagraph.didExceedMaxLines}, " +
            "overflowWidth=$didOverflowWidth, overflowHeight=$didOverflowHeight")
    }
}
