package com.nowtuneup.app.presentation

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import com.nowtuneup.app.data.dashboard.DashboardDefaults
import com.nowtuneup.app.domain.model.ColorConfig
import com.nowtuneup.app.domain.model.DashboardConfig
import com.nowtuneup.app.domain.model.DigitalRingColorPreset
import com.nowtuneup.app.domain.model.DigitalRingConfig
import com.nowtuneup.app.domain.model.GaugeAppearanceConfig
import com.nowtuneup.app.domain.model.GaugePalette
import com.nowtuneup.app.domain.model.GaugeStyle
import com.nowtuneup.app.domain.model.ShiftLightConfig
import com.nowtuneup.app.domain.model.WarningThreshold
import com.nowtuneup.app.presentation.theme.GraphiteTheme
import com.nowtuneup.app.presentation.theme.NtuTheme
import com.nowtuneup.app.ui.dashboard.editor.DashboardEditor
import com.nowtuneup.app.ui.screens.GaugeAppearanceScreen
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class GaugeEditorAppearanceNavigationUiTest {
    @get:Rule val compose = createComposeRule()

    @Test fun unappliedTechnicalEditsSurviveTheGlobalAppearanceRoundTrip() {
        val original = DashboardDefaults.newProfile(id = "appearance-navigation", name = "Track dashboard")
        val ring = DigitalRingConfig(
            preset = DigitalRingColorPreset.CUSTOM,
            segmentCount = 36,
            digitColor = 0xFFACD36A,
            activeSegmentColor = 0xFF6337E0,
            showScaleLabels = false,
        )
        val shiftLight = ShiftLightConfig(
            enabled = true, thresholdsRpm = listOf(3_500.0, 4_500.0), redlineRpm = 6_500.0, intensity = 0.55f,
        )
        val widget = DashboardDefaults.widgetCatalog.first { it.pid == 0x0D }.copy(
            id = "track-speed",
            title = "Editor target",
            gaugeStyle = GaugeStyle.CUSTOM,
            colors = ColorConfig(value = 0xFFF077CD, label = 0xFF9DE07A, needle = 0xFF8E66F0),
            valueSize = 73,
            decimals = 2,
            canvasX = 2,
            canvasY = 3,
            canvasWidth = 6,
            canvasHeight = 8,
            zIndex = 12,
            showPeakMarker = false,
            threshold = WarningThreshold(warningHigh = 185.0, criticalHigh = 220.0),
            digitalRing = ring,
            shiftLight = shiftLight,
        )
        val profile = original.copy(
            portrait = original.portrait.copy(widgets = listOf(widget)),
            landscape = original.landscape.copy(widgets = listOf(widget.copy(title = "Landscape speed"))),
        )
        val appearanceOpen = mutableStateOf(false)
        val appearance = mutableStateOf(GaugeAppearanceConfig())
        var saved: DashboardConfig? = null
        compose.setContent {
            NtuTheme(GraphiteTheme, reduceMotion = true, gaugeAppearance = appearance.value) {
                Box(Modifier.fillMaxSize()) {
                    DashboardEditor(
                        config = profile,
                        drivingMode = false,
                        onSave = { saved = it },
                        onCancel = {},
                        appearanceOpen = appearanceOpen.value,
                        onOpenGaugeAppearance = { appearanceOpen.value = true },
                    )
                    if (appearanceOpen.value) {
                        Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
                            TextButton(
                                onClick = { appearanceOpen.value = false },
                                modifier = Modifier.testTag("test-return-to-gauge-editor"),
                            ) { Text("กลับไปตั้งค่าเกจ") }
                            GaugeAppearanceScreen(
                                appearance = appearance.value,
                                theme = GraphiteTheme,
                                onCommit = { appearance.value = it },
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }
            }
        }

        val widgetRow = hasText(widget.title) and hasClickAction() and hasAnySibling(hasText("ขึ้น"))
        compose.onNodeWithTag("hud-editor-list").performScrollToNode(widgetRow)
        compose.onNode(widgetRow).performClick()
        compose.onNodeWithText("Widget Properties").assertIsDisplayed()
        assertLegacyControlsAreAbsent()
        compose.onNodeWithText("เกจเข็ม").assertIsDisplayed().performClick()
        compose.onNodeWithText("เกจเข็ม").assertIsSelected()
        assertLegacyControlsAreAbsent()
        compose.onNodeWithText("เกจตัวเลข").assertIsDisplayed().performClick()
        compose.onNodeWithText("เกจตัวเลข").assertIsSelected()

        val title = "Track speed"
        val minimum = "ค่าต่ำสุด (ว่าง = Auto)"
        val maximum = "ค่าสูงสุด (ว่าง = Auto)"
        val redline = "รอบไฟแดง (RPM) · ไม่บังคับ"
        val stages = compose.onNodeWithTag("gauge-shift-light-stages")
        editorField("ชื่อ Widget").performTextReplacement(title)
        editorField(minimum).performTextReplacement("-")
        editorField(maximum).performTextReplacement("240")
        stages.performScrollTo().performTextReplacement("4200,5000,6000")
        editorField(redline).performTextReplacement("7250")
        compose.onNodeWithText("แสดงตัวเลขสเกล").performScrollTo().performClick().assertIsSelected()
        compose.onNodeWithTag("gauge-editor-segment-count").performScrollTo()
            .performSemanticsAction(SemanticsActions.SetProgress) { change ->
                assertTrue("Digital segment count is editable", change(48f))
            }
        val apply = compose.onNodeWithText("ใช้การตั้งค่า").assertIsNotEnabled()

        compose.onNodeWithTag("gauge-editor-appearance").performScrollTo().performClick()
        compose.onNodeWithText("Widget Properties").assertDoesNotExist()
        compose.onNodeWithTag("gauge-appearance-settings").assertIsDisplayed()
        val cyan = "gauge-appearance-font-CLASSIC"
        compose.onNodeWithTag("gauge-appearance-list", useUnmergedTree = true)
            .performScrollToNode(hasTestTag(cyan))
        compose.onNodeWithTag(cyan, useUnmergedTree = true).performClick().assertIsSelected()
        compose.onNodeWithTag("test-return-to-gauge-editor").performClick()
        compose.onNodeWithTag("gauge-appearance-settings").assertDoesNotExist()
        compose.onNodeWithText("Widget Properties").assertExists()
        compose.runOnIdle {
            assertNull("Changing global appearance must not save dashboard edits", saved)
            assertEquals(com.nowtuneup.app.domain.model.GaugeNumberFont.CLASSIC, appearance.value.numberFont)
            assertEquals(GaugePalette.GRAPHITE_BLUE, appearance.value.palette)
        }

        editorField("ชื่อ Widget").assertTextContains(title)
        editorField(minimum).assertTextContains("-")
        editorField(maximum).assertTextContains("240")
        compose.onNodeWithTag("gauge-shift-light-toggle").performScrollTo().assertIsOn()
        stages.performScrollTo().assertTextContains("4200,5000,6000")
        editorField(redline).assertTextContains("7250")
        compose.onNodeWithText("แสดงตัวเลขสเกล").performScrollTo().assertIsSelected()
        compose.onNodeWithText("จำนวนแถบ 48").performScrollTo().assertIsDisplayed()
        apply.assertIsNotEnabled()

        editorField(minimum).performTextReplacement("10")
        apply.assertIsEnabled().performClick()
        compose.onNodeWithText("บันทึก").performClick()
        val expected = widget.copy(
            title = title,
            scaleMinimum = 10.0,
            scaleMaximum = 240.0,
            digitalRing = ring.copy(segmentCount = 48, showScaleLabels = true),
            shiftLight = shiftLight.copy(thresholdsRpm = listOf(4_200.0, 5_000.0, 6_000.0), redlineRpm = 7_250.0),
        )
        compose.runOnIdle {
            val result = checkNotNull(saved)
            assertEquals("Save keeps geometry, thresholds and legacy appearance fields", expected, result.portrait.widgets.single())
            assertEquals("Save leaves the other orientation intact", profile.landscape, result.landscape)
        }
    }

    @Test fun switchingTypeUpdatesNameAndPreviewWithoutRenamingSensorOrChangingGeometry() {
        val original = DashboardDefaults.newProfile(id = "type-switch", name = "Type switch")
        val gauge = DashboardDefaults.widgetCatalog.first { it.pid == 0x0C }.copy(
            id = "switch-rpm", title = "My RPM", digitalRing = null, canvasX = 2, canvasY = 3,
        )
        val profile = original.copy(portrait = original.portrait.copy(widgets = listOf(gauge)))
        var saved: DashboardConfig? = null
        compose.setContent {
            NtuTheme(GraphiteTheme, reduceMotion = true) {
                DashboardEditor(profile, false, { saved = it }, {})
            }
        }
        val widgetRow = hasText(gauge.title) and hasClickAction() and hasAnySibling(hasText("ขึ้น"))
        compose.onNodeWithTag("hud-editor-list").performScrollToNode(widgetRow)
        compose.onNode(widgetRow).performClick()
        compose.onNodeWithTag("gauge-editor-current-type").assertTextEquals("Analog Gauge")
        compose.onNodeWithTag("gauge-editor-preview-DIAL").assertExists()
        compose.onNodeWithTag("gauge-editor-type-DIGITAL").assertIsDisplayed().performClick()
        compose.onNodeWithTag("gauge-editor-type-DIGITAL").assertIsSelected()
        compose.onNodeWithTag("gauge-editor-current-type").assertTextEquals("Digital Gauge")
        compose.onNodeWithTag("gauge-editor-preview-DIGITAL").assertExists()
        compose.onNodeWithTag("gauge-editor-preview-DIAL").assertDoesNotExist()
        editorField("ชื่อ Widget").assertTextContains(gauge.title)
        compose.onNodeWithTag("gauge-editor-segment-count").performScrollTo()
            .performSemanticsAction(SemanticsActions.SetProgress) { change -> assertTrue(change(48f)) }
        compose.onNodeWithTag("gauge-editor-type-ANALOG").assertIsDisplayed().performClick()
        compose.onNodeWithTag("gauge-editor-type-ANALOG").assertIsSelected()
        compose.onNodeWithTag("gauge-editor-current-type").assertTextEquals("Analog Gauge")
        compose.onNodeWithTag("gauge-editor-preview-DIGITAL").assertDoesNotExist()
        compose.onNodeWithTag("gauge-editor-type-DIGITAL").assertIsDisplayed().performClick()
        compose.onNodeWithText("จำนวนแถบ 48").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("ใช้การตั้งค่า").performClick()
        compose.onNodeWithText("บันทึก").performClick()
        compose.runOnIdle {
            assertEquals(gauge.copy(
                type = com.nowtuneup.app.domain.model.DashboardWidgetType.DIGITAL,
                digitalRing = DigitalRingConfig(segmentCount = 48),
            ), checkNotNull(saved).portrait.widgets.single())
            assertEquals(profile.landscape, checkNotNull(saved).landscape)
        }
    }

    @Test fun legacyChartCanBeKeptOrExplicitlyConvertedWithoutChangingItsGeometry() {
        val original = DashboardDefaults.newProfile(id = "legacy-chart", name = "Legacy chart")
        val chart = DashboardDefaults.widgetCatalog.first { it.pid == 0x0C }.copy(
            id = "legacy-rpm-chart", title = "RPM chart",
            type = com.nowtuneup.app.domain.model.DashboardWidgetType.LINE_CHART,
            canvasX = 1, canvasY = 2, canvasWidth = 8, canvasHeight = 5,
        )
        val profile = original.copy(portrait = original.portrait.copy(widgets = listOf(chart)),
            landscape = original.landscape.copy(widgets = listOf(chart)))
        var saved: DashboardConfig? = null
        compose.setContent {
            NtuTheme(GraphiteTheme, reduceMotion = true) {
                DashboardEditor(profile, false, { saved = it }, {})
            }
        }
        val widgetRow = hasText(chart.title) and hasClickAction() and hasAnySibling(hasText("ขึ้น"))
        fun openChart() {
            compose.onNodeWithTag("hud-editor-list").performScrollToNode(widgetRow)
            compose.onNode(widgetRow).performClick()
        }
        openChart()
        compose.onNodeWithTag("gauge-editor-current-type").assertTextEquals("Legacy Live Chart")
        compose.onNodeWithTag("legacy-chart-notice").assertExists()
        compose.onNodeWithTag("gauge-editor-type-LINE_CHART").assertDoesNotExist()
        compose.onNodeWithText("ทำสำเนา Widget").assertDoesNotExist()
        compose.onNodeWithText("ใช้การตั้งค่า").performClick()
        openChart()
        compose.onNodeWithTag("gauge-editor-current-type").assertTextEquals("Legacy Live Chart")
        compose.onNodeWithTag("gauge-editor-type-DIGITAL").assertIsDisplayed().performClick()
        compose.onNodeWithTag("gauge-editor-current-type").assertTextEquals("Digital Gauge")
        compose.onNodeWithText("แปลงเป็นเกจ").performClick()
        compose.onNodeWithText("บันทึก").performClick()
        compose.runOnIdle {
            assertEquals(chart.copy(type = com.nowtuneup.app.domain.model.DashboardWidgetType.DIGITAL,
                digitalRing = DigitalRingConfig()), checkNotNull(saved).portrait.widgets.single())
            assertEquals(profile.landscape, checkNotNull(saved).landscape)
        }
    }

    @Test fun colorsAreLocalToOneWidgetAndCancelDoesNotChangeOtherWidgets() {
        val original = DashboardDefaults.newProfile(id = "local-colors", name = "Local colors")
        val rpm = DashboardDefaults.widgetCatalog.first { it.pid == 0x0C }.copy(id = "color-rpm", title = "Color RPM")
        val speed = DashboardDefaults.widgetCatalog.first { it.pid == 0x0D }.copy(id = "color-speed", title = "Color Speed",
            canvasX = 6)
        val profile = original.copy(portrait = original.portrait.copy(widgets = listOf(rpm, speed)))
        val global = GaugeAppearanceConfig(palette = GaugePalette.AMBER)
        val fallback = com.nowtuneup.app.domain.model.GaugeAppearanceResolver.resolve(global, GraphiteTheme).colors
        var saved: DashboardConfig? = null
        compose.setContent {
            NtuTheme(GraphiteTheme, reduceMotion = true, gaugeAppearance = global) {
                DashboardEditor(profile, false, { saved = it }, {})
            }
        }
        val row = hasText(rpm.title) and hasClickAction() and hasAnySibling(hasText("ขึ้น"))
        compose.onNodeWithTag("hud-editor-list").performScrollToNode(row)
        compose.onNode(row).performClick()
        compose.onNodeWithTag("widget-color-custom").performScrollTo().performClick()
        compose.onNodeWithTag("widget-color-custom-bezel").performScrollTo().performClick()
        compose.onNodeWithTag("rgb-preset-4").performScrollTo().performClick()
        compose.onNodeWithTag("rgb-picker-cancel").performClick()
        compose.onNodeWithTag("widget-color-custom-background").performScrollTo().performClick()
        compose.onNodeWithTag("rgb-preset-0").performScrollTo().performClick()
        compose.onNodeWithTag("rgb-picker-confirm").performClick()
        compose.onNodeWithTag("widget-color-custom-bezel").performScrollTo().performClick()
        compose.onNodeWithTag("rgb-preset-5").performScrollTo().performClick()
        compose.onNodeWithTag("rgb-picker-confirm").performClick()
        compose.onNodeWithText("ใช้การตั้งค่า").performClick()
        compose.onNodeWithText("บันทึก").performClick()
        compose.runOnIdle {
            val result = checkNotNull(saved)
            assertEquals(rpm.copy(gaugeColors = fallback.copy(background = 0xFF000000L, bezel = 0xFFFF8A00L)),
                result.portrait.widgets.first { it.id == rpm.id })
            assertEquals(speed, result.portrait.widgets.first { it.id == speed.id })
            assertEquals(profile.landscape, result.landscape)
        }
    }

    private fun editorField(label: String): SemanticsNodeInteraction =
        compose.onNode(hasText(label) and hasSetTextAction()).performScrollTo()

    private fun assertLegacyControlsAreAbsent() {
        compose.onNodeWithText("สไตล์เกจ", useUnmergedTree = true).assertDoesNotExist()
        compose.onNodeWithText("ขนาดตัวเลข 73", useUnmergedTree = true).assertDoesNotExist()
    }
}
