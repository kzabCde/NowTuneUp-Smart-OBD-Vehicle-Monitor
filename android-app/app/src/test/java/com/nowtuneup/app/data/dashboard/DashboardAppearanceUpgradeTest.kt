package com.nowtuneup.app.data.dashboard

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import com.google.gson.JsonParser
import com.nowtuneup.app.data.local.entity.DashboardProfileEntity
import com.nowtuneup.app.data.obd.pid.DerivedPids
import com.nowtuneup.app.data.obd.pid.StandardPids
import com.nowtuneup.app.data.preferences.decodeDashboardPreferences
import com.nowtuneup.app.data.preferences.updateDashboardPreferencesJson
import com.nowtuneup.app.domain.model.GaugeAppearanceConfig
import com.nowtuneup.app.domain.model.GaugeNumberFont
import com.nowtuneup.app.domain.model.GaugeNumberWeight
import com.nowtuneup.app.domain.model.GaugePalette
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class DashboardAppearanceUpgradeTest {
    @get:Rule val directory = TemporaryFolder()

    @Test
    fun v195ProfilesKeepBothLayoutsAndTelemetryDemandAfterExportAndReimport() {
        val fixtures = mapOf(
            "mixed-v195" to fixture("/dashboards/mixed-gauges-v1.19.5.json"),
            "night-v195" to fixture("/dashboards/night-gauges-v1.19.5.json"),
        )
        val rows = fixtures.map { (id, json) -> DashboardProfileEntity(name = id, widgetsJson = json) }
        val workspace = decodeDashboardWorkspace(rows)
        assertTrue(workspace.issues.isEmpty())
        assertEquals(fixtures.keys.toList(), workspace.dashboards.map { it.id })

        val rpm = StandardPids.ENGINE_RPM
        val boost = DerivedPids.TURBO_PRESSURE
        val nightAlertPids = setOf(0x04, 0x42, 0x0F, boost)
        val demandByProfile = mapOf(
            "mixed-v195" to (setOf(rpm, 0x0D, 0x05) to setOf(rpm, 0x05, boost)),
            "night-v195" to ((nightAlertPids + rpm) to nightAlertPids),
        )
        for (dashboard in workspace.dashboards) {
            val exported = DashboardCodec.export(dashboard)
            // Compare the full v1.19.5 payload, including both canvases and every technical and legacy field.
            assertEquals(dashboard.id, JsonParser.parseString(fixtures.getValue(dashboard.id)), JsonParser.parseString(exported))
            val reopened = DashboardCodec.import(exported).getOrThrow()
            assertEquals(dashboard, reopened)

            val (portraitDemand, landscapeDemand) = demandByProfile.getValue(dashboard.id)
            for (profile in listOf(dashboard, reopened)) {
                assertEquals(portraitDemand, dashboardPollingDemand(profile, true, false, false, false))
                assertEquals(landscapeDemand, dashboardPollingDemand(profile, true, true, false, false))
            }
        }
    }

    @Test
    fun v195PreferencesAndWorkspaceMetadataSurviveAppearanceSaveResetAndReopen() = runTest {
        val legacyJson = fixture("/preferences/dashboard-preferences-v1.19.5.json")
        val legacyPreferences = decodeDashboardPreferences(legacyJson)
        assertEquals("night-v195", legacyPreferences.selectedDashboardId)
        assertEquals(GaugeAppearanceConfig(), legacyPreferences.gaugeAppearance)

        val seeded = withStore { store ->
            store.edit { values ->
                values[dashboardKey] = legacyJson
                values[stringPreferencesKey("dashboard_workspace_order_v1")] = """["night-v195","mixed-v195"]"""
                values[stringPreferencesKey("dashboard_workspace_landing_v1")] = "mixed-v195"
                values[booleanPreferencesKey("imperial")] = true
                values[booleanPreferencesKey("awake")] = false
                values[intPreferencesKey("recording_seconds")] = 5
            }
        }

        val selectedAppearance = GaugeAppearanceConfig(
            palette = GaugePalette.EMERALD,
            numberFont = GaugeNumberFont.SEGMENTED,
            numberScalePercent = 135,
            numberWeight = GaugeNumberWeight.MEDIUM,
        )
        withStore { it.saveAppearance(selectedAppearance) }
        val saved = withStore { it.data.first() }
        assertEquals(legacyPreferences.copy(gaugeAppearance = selectedAppearance), decodeDashboardPreferences(saved[dashboardKey]))

        withStore { it.saveAppearance(GaugeAppearanceConfig()) }
        val reset = withStore { it.data.first() }
        assertEquals(legacyPreferences, decodeDashboardPreferences(reset[dashboardKey]))

        val expectedLegacyJson = JsonParser.parseString(legacyJson)
        val expectedAppAndWorkspace = seeded.asMap().filterKeys { it != dashboardKey }
        for (reopened in listOf(saved, reset)) {
            // Compare all legacy preference fields directly against the original serializer output.
            val legacyFields = JsonParser.parseString(checkNotNull(reopened[dashboardKey])).asJsonObject
            legacyFields.remove("gaugeAppearance")
            assertEquals(expectedLegacyJson, legacyFields)
            assertEquals(expectedAppAndWorkspace, reopened.asMap().filterKeys { it != dashboardKey })
        }
    }

    private suspend fun DataStore<Preferences>.saveAppearance(appearance: GaugeAppearanceConfig) = edit { values ->
        values[dashboardKey] = updateDashboardPreferencesJson(values[dashboardKey], preserveFutureAppearance = false) {
            it.copy(gaugeAppearance = appearance)
        }
    }

    private suspend fun <T> withStore(action: suspend (DataStore<Preferences>) -> T): T {
        val job = Job()
        val scope = CoroutineScope(Dispatchers.IO + job)
        val file = File(directory.root, "ntu_settings.preferences_pb")
        return try {
            action(PreferenceDataStoreFactory.create(scope = scope) { file })
        } finally {
            job.cancelAndJoin()
        }
    }

    private fun fixture(path: String): String = checkNotNull(javaClass.getResource(path)).readText()

    private val dashboardKey = stringPreferencesKey("dashboard_preferences")
}
