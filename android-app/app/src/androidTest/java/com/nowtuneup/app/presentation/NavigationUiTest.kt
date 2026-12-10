package com.nowtuneup.app.presentation

import androidx.compose.foundation.layout.width
import androidx.compose.material3.Surface
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.nowtuneup.app.MainActivity
import com.nowtuneup.app.presentation.theme.*
import com.nowtuneup.app.ui.navigation.*
import org.junit.Rule
import org.junit.Test

class NavigationUiTest {
    @get:Rule val compose = createComposeRule()
    @Test fun allFiveDestinationsRemainReachableAt320dpAndLargeType() {
        compose.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, 1.5f)) {
                NtuTheme(DaylightTheme, reduceMotion = true) {
                    var selected by remember { mutableStateOf(AppDestination.HOME) }
                    Surface(Modifier.width(320.dp)) { AppBottomNavigation(selected, { selected = it }) }
                }
            }
        }
        listOf("Home", "Performance", "History", "Garage", "Settings").forEach {
            compose.onNodeWithContentDescription(it).assertIsDisplayed().performClick().assertIsSelected()
        }
    }
    @Test fun activeMeasurementCannotBeNavigatedAwayThroughPrimaryChrome() {
        compose.setContent { NtuTheme(GraphiteTheme, reduceMotion = true) {
            AppBottomNavigation(AppDestination.PERFORMANCE, {}, enabled = false)
        } }
        compose.onNodeWithContentDescription("Home").assertIsNotEnabled()
        compose.onNodeWithContentDescription("Performance").assertIsSelected()
    }
}

class DashboardNavigationUiTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    @Test fun connectionFromLiveDataReturnsToLiveDataThenHome() {
        compose.onNodeWithText("ข้อมูลสด").performClick()
        compose.onNodeWithText("ตั้งค่าการเชื่อมต่อ").performClick()
        compose.onNodeWithText("เชื่อมต่อรถของคุณ").assertIsDisplayed()

        compose.onNodeWithContentDescription("กลับ").performClick()
        compose.onNodeWithText("ตั้งค่าการเชื่อมต่อ").assertIsDisplayed()

        compose.runOnIdle { compose.activity.onBackPressedDispatcher.onBackPressed() }
        compose.onNodeWithText("ข้อมูลสด").assertIsDisplayed()
        compose.onNodeWithContentDescription("Home").assertIsSelected()
        compose.onNodeWithContentDescription("กลับ").assertDoesNotExist()
    }

    @Test fun telemetryIsSeparateFromLiveDataAndCanOpenSavedRecordingsOffline() {
        compose.onNodeWithText("ข้อมูลสด").performClick()
        compose.onNodeWithTag("telemetry-live-tab").assertDoesNotExist()
        compose.onNodeWithText("เปิด Driving Telemetry").performClick()
        compose.onNodeWithTag("driving-telemetry-workspace").assertIsDisplayed()
        compose.onNodeWithTag("telemetry-recordings-tab").assertDoesNotExist()
        compose.onNodeWithTag("recording-start-stop").assertIsNotEnabled()
        compose.onNodeWithText("Recording history").assertExists()
        compose.onNodeWithContentDescription("กลับ").performClick()
        compose.onNodeWithText("เปิด Driving Telemetry").assertIsDisplayed()
        compose.onNodeWithTag("driving-telemetry-workspace").assertDoesNotExist()
    }

    @Test fun historyOffersDrivingSessionsWithoutOpeningLiveTelemetry() {
        compose.onNodeWithContentDescription("History").performClick()
        compose.onNodeWithTag("history-performance-tab").assertIsSelected()
        compose.onNodeWithTag("history-driving-tab").performClick()
        compose.onNodeWithTag("historical-sessions").assertDoesNotExist()
        compose.onNodeWithTag("history-open-recordings").performClick()
        compose.onNodeWithTag("driving-telemetry-workspace").assertIsDisplayed()
        compose.onNodeWithTag("historical-sessions").assertExists()
        compose.onNodeWithContentDescription("กลับ").performClick()
        compose.onNodeWithTag("history-performance-tab").performClick()
        compose.onNodeWithTag("history-performance-tab").assertIsSelected()
        compose.onNodeWithTag("historical-sessions").assertDoesNotExist()
    }

    @Test fun gaugeAppearanceIsASettingsPageAndSurvivesActivityRecreation() {
        compose.onNodeWithContentDescription("Settings").performClick().assertIsSelected()
        compose.onNodeWithText("รูปลักษณ์").performClick()
        compose.onNodeWithText("รูปลักษณ์เกจ").performClick()
        compose.onNodeWithTag("gauge-appearance-settings").assertIsDisplayed()

        compose.activityRule.scenario.recreate()

        compose.onNodeWithTag("gauge-appearance-settings").assertIsDisplayed()
        compose.onNodeWithContentDescription("กลับ").performClick()
        compose.onNodeWithTag("gauge-appearance-settings").assertDoesNotExist()
        compose.onNodeWithText("รูปลักษณ์เกจ").assertIsDisplayed()
        compose.onNodeWithContentDescription("Settings").assertIsSelected()
    }
}
