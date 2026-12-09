package com.nowtuneup.app.presentation

import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import com.nowtuneup.app.domain.model.GaugeAppearanceConfig
import com.nowtuneup.app.domain.model.GaugeAppearanceResolver
import com.nowtuneup.app.domain.model.GaugeNumberFont
import com.nowtuneup.app.domain.model.GaugeNumberWeight
import com.nowtuneup.app.domain.model.GaugePalette
import com.nowtuneup.app.presentation.theme.GraphiteTheme
import com.nowtuneup.app.presentation.theme.NtuTheme
import com.nowtuneup.app.ui.screens.GaugeAppearanceScreen
import java.util.Locale
import kotlin.math.roundToInt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class GaugeAppearanceSettingsUiTest {
    @get:Rule val compose = createComposeRule()

    @Test fun bothOfflinePreviewsUpdateBeforePersistenceEchoAndReopenWithSavedSelections() {
        val persisted = mutableStateOf(GaugeAppearanceConfig())
        val showing = mutableStateOf(true)
        val commits = mutableListOf<GaugeAppearanceConfig>()
        compose.setContent {
            NtuTheme(GraphiteTheme, reduceMotion = true) {
                if (showing.value) GaugeAppearanceScreen(persisted.value, GraphiteTheme, onCommit = { commits += it })
            }
        }

        assertPreviews(persisted.value, FontFamily.Monospace, FontWeight.Bold)
        control("gauge-appearance-palette-CYAN").performClick().assertIsSelected()
        val cyan = GaugeAppearanceConfig(palette = GaugePalette.CYAN)
        assertPreviews(cyan, FontFamily.Monospace, FontWeight.Bold)

        val classicTag = "gauge-appearance-font-CLASSIC"
        control(classicTag)
        val sample = compose.onNode(
            hasText("128.50") and hasAnyAncestor(hasTestTag(classicTag)), useUnmergedTree = true,
        ).textLayout()
        assertEquals(FontFamily.Serif, sample.layoutInput.style.fontFamily)
        assertFalse(sample.hasVisualOverflow)
        control(classicTag).performClick().assertIsSelected()
        val classicCyan = cyan.copy(numberFont = GaugeNumberFont.CLASSIC)
        assertPreviews(classicCyan, FontFamily.Serif, FontWeight.Bold)

        control("gauge-appearance-weight-MEDIUM").performClick().assertIsSelected()
        val saved = classicCyan.copy(numberWeight = GaugeNumberWeight.MEDIUM)
        assertPreviews(saved, FontFamily.Serif, FontWeight.Medium)

        compose.runOnIdle {
            assertEquals(listOf(cyan, classicCyan, saved), commits)
            assertEquals(GaugeAppearanceConfig(), persisted.value)
            // Simulate the host's persistence echo after the settings destination is closed.
            showing.value = false
            persisted.value = commits.last()
        }
        compose.onNodeWithTag("gauge-appearance-list").assertDoesNotExist()
        compose.runOnIdle { showing.value = true }

        assertPreviews(saved, FontFamily.Serif, FontWeight.Medium)
        control("gauge-appearance-palette-CYAN").assertIsSelected()
        control(classicTag).assertIsSelected()
        control("gauge-appearance-weight-MEDIUM").assertIsSelected()
        compose.runOnIdle { assertEquals(3, commits.size) }
    }

    @Test fun canvasBackgroundIsGlobalAndIndependentFromGaugeFace() {
        val saved = mutableStateOf(GaugeAppearanceConfig())
        val commits = mutableListOf<GaugeAppearanceConfig>()
        compose.setContent {
            NtuTheme(GraphiteTheme, reduceMotion = true) {
                GaugeAppearanceScreen(saved.value, GraphiteTheme, onCommit = {
                    commits += it
                    saved.value = it
                })
            }
        }
        control("dashboard-background-black").performClick().assertIsSelected()
        compose.runOnIdle {
            assertEquals(0xFF000000L, saved.value.dashboardBackground)
            assertEquals(GaugeAppearanceConfig(dashboardBackground = 0xFF000000L), commits.single())
            assertEquals(GaugeAppearanceResolver.resolve(GaugeAppearanceConfig(), GraphiteTheme).colors,
                GaugeAppearanceResolver.resolve(saved.value, GraphiteTheme).colors)
        }
        control("dashboard-background-theme").performClick().assertIsSelected()
        compose.runOnIdle { assertEquals(GaugeAppearanceConfig(), saved.value) }
    }

    @Test fun dashboardPickerUsesPresetsAndRgbWithoutSavingUntilConfirmed() {
        val saved = mutableStateOf(GaugeAppearanceConfig())
        val commits = mutableListOf<GaugeAppearanceConfig>()
        compose.setContent {
            NtuTheme(GraphiteTheme, reduceMotion = true) {
                GaugeAppearanceScreen(saved.value, GraphiteTheme, onCommit = { commits += it; saved.value = it })
            }
        }
        control("dashboard-background-custom").performClick()
        compose.onNodeWithTag("rgb-preset-4").performScrollTo().performClick()
        compose.runOnIdle { assertTrue(commits.isEmpty()) }
        compose.onNodeWithTag("rgb-picker-cancel").performClick()
        compose.runOnIdle { assertEquals(GaugeAppearanceConfig(), saved.value) }
        control("dashboard-background-custom").performClick()
        compose.onNodeWithTag("rgb-preset-0").performScrollTo().performClick()
        setRgb("red", 34f)
        setRgb("green", 123f)
        setRgb("blue", 210f)
        compose.runOnIdle { assertTrue(commits.isEmpty()) }
        compose.onNodeWithTag("rgb-picker-confirm").performClick()
        compose.runOnIdle {
            assertEquals(listOf(GaugeAppearanceConfig(dashboardBackground = 0xFF227BD2L)), commits)
        }
        control("dashboard-background-custom").performClick()
        compose.onNodeWithTag("rgb-picker-red-value").performScrollTo().assertTextEquals("34")
        compose.onNodeWithTag("rgb-picker-green-value").performScrollTo().assertTextEquals("123")
        compose.onNodeWithTag("rgb-picker-blue-value").performScrollTo().assertTextEquals("210")
        compose.onNodeWithTag("rgb-picker-cancel").performClick()
    }

    @Test fun gaugeColorPickerPreservesOtherFieldsAndCanvas() {
        val base = GaugeAppearanceResolver.resolve(GaugeAppearanceConfig(), GraphiteTheme).colors
        val initial = GaugeAppearanceConfig(palette = GaugePalette.CUSTOM, customColors = base,
            dashboardBackground = 0xFF123456L, numberScalePercent = 125)
        val saved = mutableStateOf(initial)
        val commits = mutableListOf<GaugeAppearanceConfig>()
        compose.setContent {
            NtuTheme(GraphiteTheme, reduceMotion = true) {
                GaugeAppearanceScreen(saved.value, GraphiteTheme, onCommit = { commits += it; saved.value = it })
            }
        }
        control("gauge-appearance-custom").performClick()
        control("gauge-appearance-custom-numeric_value").performClick()
        compose.onNodeWithTag("rgb-preset-3").performScrollTo().performClick()
        compose.onNodeWithTag("rgb-picker-confirm").performClick()
        compose.runOnIdle {
            assertEquals(listOf(initial.copy(customColors = base.copy(numericValue = 0xFFFFFFFFL))), commits)
        }
    }

    private fun setRgb(channel: String, value: Float) {
        compose.onNodeWithTag("rgb-picker-$channel").performScrollTo()
            .performSemanticsAction(SemanticsActions.SetProgress) { action -> assertTrue(action(value)) }
        compose.onNodeWithTag("rgb-picker-$channel-value").performScrollTo().assertTextEquals(value.toInt().toString())
    }

    @Test fun sizeDragUpdatesLocallyAndCommitsOnlyOnRelease() {
        val initial = GaugeAppearanceConfig(
            palette = GaugePalette.AMBER,
            numberFont = GaugeNumberFont.CLASSIC,
            numberWeight = GaugeNumberWeight.MEDIUM,
        )
        val appearance = mutableStateOf(initial)
        val commits = mutableListOf<GaugeAppearanceConfig>()
        compose.setContent {
            NtuTheme(GraphiteTheme, reduceMotion = true) {
                GaugeAppearanceScreen(appearance.value, GraphiteTheme, onCommit = {
                    commits += it
                    appearance.value = it
                })
            }
        }

        val slider = control("gauge-appearance-size")
        assertEquals(100, slider.sliderPercent())
        slider.performTouchInput {
            down(center)
            moveTo(Offset(center.x * 1.45f, center.y))
        }
        val intermediate = slider.sliderPercent()
        assertTrue(intermediate > 100)
        compose.runOnIdle { assertTrue(commits.isEmpty()) }

        slider.performTouchInput {
            moveTo(Offset(center.x * 1.8f, center.y))
            up()
        }
        val finalSize = slider.sliderPercent()
        assertTrue(finalSize > intermediate)
        assertEquals(0, finalSize % 5)
        compose.runOnIdle {
            assertEquals(listOf(initial.copy(numberScalePercent = finalSize)), commits)
        }

        control("gauge-appearance-size-reset").performClick()
        assertEquals(100, control("gauge-appearance-size").sliderPercent())
        compose.runOnIdle {
            assertEquals(2, commits.size)
            assertEquals(initial, commits.last())
        }
    }

    @Test fun resettingAppearanceRequiresConfirmationWhenCustomColorsAreSaved() {
        val custom = GaugeAppearanceResolver.resolve(GaugeAppearanceConfig(), GraphiteTheme)
            .colors.copy(accent = 0xFFCA63EC)
        val saved = GaugeAppearanceConfig(
            palette = GaugePalette.CYAN,
            customColors = custom,
            numberFont = GaugeNumberFont.CLASSIC,
            numberScalePercent = 130,
            numberWeight = GaugeNumberWeight.REGULAR,
        )
        val appearance = mutableStateOf(saved)
        val commits = mutableListOf<GaugeAppearanceConfig>()
        compose.setContent {
            NtuTheme(GraphiteTheme, reduceMotion = true) {
                GaugeAppearanceScreen(appearance.value, GraphiteTheme, onCommit = {
                    commits += it
                    appearance.value = it
                })
            }
        }

        control("gauge-appearance-reset").performClick()
        val confirm = compose.onNodeWithTag("gauge-appearance-reset-confirm", useUnmergedTree = true).assertIsDisplayed()
        compose.runOnIdle {
            assertTrue(commits.isEmpty())
            assertEquals(saved, appearance.value)
        }
        confirm.performClick().assertDoesNotExist()
        compose.runOnIdle {
            assertEquals(listOf(GaugeAppearanceConfig()), commits)
            assertNull(appearance.value.customColors)
        }
        assertPreviews(GaugeAppearanceConfig(), FontFamily.Monospace, FontWeight.Bold)
    }

    private fun control(tag: String): SemanticsNodeInteraction {
        compose.onNodeWithTag("gauge-appearance-list", useUnmergedTree = true).performScrollToNode(hasTestTag(tag))
        return compose.onNodeWithTag(tag, useUnmergedTree = true).assertIsDisplayed()
    }

    private fun assertPreviews(appearance: GaugeAppearanceConfig, family: FontFamily, weight: FontWeight) {
        val colors = GaugeAppearanceResolver.resolve(appearance, GraphiteTheme).colors
        for ((style, value) in listOf("analog" to 3_200.0, "digital" to 82.0)) {
            val preview = "gauge-appearance-$style-preview"
            control(preview)
            val readout = compose.onNode(
                hasTestTag("gauge-number") and hasAnyAncestor(hasTestTag(preview)), useUnmergedTree = true,
            ).textLayout()
            assertEquals(String.format(Locale.getDefault(), "%.0f", value), readout.layoutInput.text.text)
            assertEquals(Color(colors.numericValue), readout.layoutInput.style.color)
            assertEquals(family, readout.layoutInput.style.fontFamily)
            assertEquals(weight, readout.layoutInput.style.fontWeight)
            assertFalse(readout.hasVisualOverflow)
        }
    }

    private fun SemanticsNodeInteraction.sliderPercent(): Int =
        fetchSemanticsNode().config[SemanticsProperties.ProgressBarRangeInfo].current.roundToInt()

    private fun SemanticsNodeInteraction.textLayout(): TextLayoutResult {
        val layouts = mutableListOf<TextLayoutResult>()
        assertIsDisplayed().performSemanticsAction(SemanticsActions.GetTextLayoutResult) { action ->
            assertTrue(action(layouts))
        }
        return layouts.single()
    }
}
