package com.nowtuneup.app.data.preferences

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import com.google.gson.JsonParser
import com.nowtuneup.app.domain.model.DashboardPreferences
import com.nowtuneup.app.domain.model.GaugeAppearanceConfig
import com.nowtuneup.app.domain.model.GaugeColorScheme
import com.nowtuneup.app.domain.model.GaugeNumberFont
import com.nowtuneup.app.domain.model.GaugeNumberWeight
import com.nowtuneup.app.domain.model.GaugePalette
import com.nowtuneup.app.domain.model.ObdTransportType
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

class DashboardAppearancePersistenceTest {
    @get:Rule val directory = TemporaryFolder()

    @Test
    fun appearanceAndSiblingPreferencesSurviveReopeningDataStore() = runTest {
        val key = stringPreferencesKey("dashboard_preferences")
        val appearance = GaugeAppearanceConfig(
            numberFont = GaugeNumberFont.MOTORSPORT,
            numberScalePercent = 130,
            numberWeight = GaugeNumberWeight.REGULAR,
        )

        useStore { store ->
            store.edit { it[key] = """{"hudBrightnessPercent":65}""" }
            store.edit { values ->
                values[key] = updateDashboardPreferencesJson(values[key]) { it.copy(gaugeAppearance = appearance) }
            }
        }
        val reopened = useStore { store -> decodeDashboardPreferences(store.data.first()[key]) }

        assertEquals(appearance, reopened.gaugeAppearance)
        assertEquals(65, reopened.hudBrightnessPercent)
    }

    @Test
    fun resettingAppearancePreservesAppAndDashboardPreferencesAfterReopen() = runTest {
        val dashboardKey = stringPreferencesKey("dashboard_preferences")
        val original = DashboardPreferences(
            selectedDashboardId = "night",
            hudMode = true,
            hudMirror = false,
            hudBrightnessPercent = 65,
            preferredTransport = ObdTransportType.BLUETOOTH_CLASSIC,
            lastBluetoothAddress = "02:00:00:00:00:01",
            autoConnectLastAdapter = true,
            reconnectIntervalSeconds = 7,
            gaugeAppearance = GaugeAppearanceConfig(
                palette = GaugePalette.CUSTOM,
                customColors = customColors,
                numberFont = GaugeNumberFont.SEGMENTED,
                numberScalePercent = 140,
                numberWeight = GaugeNumberWeight.REGULAR,
            ),
        )
        val saved = useStore { store ->
            store.edit { values ->
                values[dashboardKey] = encodeDashboardPreferences(original)
                values[stringPreferencesKey("dashboard_workspace_order_v1")] = """["night","daily"]"""
                values[stringPreferencesKey("dashboard_workspace_landing_v1")] = "daily"
                values[booleanPreferencesKey("imperial")] = true
                values[booleanPreferencesKey("awake")] = false
                values[booleanPreferencesKey("reconnect")] = false
                values[intPreferencesKey("recording_seconds")] = 5
            }
        }

        useStore { store ->
            store.edit { values ->
                assertEquals(original, decodeDashboardPreferences(values[dashboardKey]))
                values[dashboardKey] = updateDashboardPreferencesJson(values[dashboardKey], preserveFutureAppearance = false) {
                    it.copy(gaugeAppearance = GaugeAppearanceConfig())
                }
            }
        }
        val reopened = useStore { store -> store.data.first() }

        assertEquals(
            original.copy(gaugeAppearance = GaugeAppearanceConfig()),
            decodeDashboardPreferences(reopened[dashboardKey]),
        )
        assertEquals(
            saved.asMap().filterKeys { it != dashboardKey },
            reopened.asMap().filterKeys { it != dashboardKey },
        )
    }

    @Test
    fun legacyPreferencesUseDefaultAppearanceAndRemainIdempotent() {
        val legacy = """{"selectedDashboardId":"night","hudBrightnessPercent":65,"autoReconnect":false}"""
        val migrated = decodeDashboardPreferences(legacy)
        assertEquals(GaugeAppearanceConfig(), migrated.gaugeAppearance)
        assertEquals("night", migrated.selectedDashboardId)
        assertEquals(65, migrated.hudBrightnessPercent)
        assertEquals(false, migrated.autoReconnect)
        assertTrue(migrated.keepScreenOn)

        val serialized = encodeDashboardPreferences(migrated)
        assertEquals(migrated, decodeDashboardPreferences(serialized))
        assertEquals(serialized, encodeDashboardPreferences(decodeDashboardPreferences(serialized)))
    }

    @Test
    fun appearanceRoundTripsThroughTheSameUpdateAsDataStore() {
        val before = DashboardPreferences(selectedDashboardId = "custom-dash", touchLock = true)
        val appearance = GaugeAppearanceConfig(
            palette = GaugePalette.CUSTOM,
            customColors = customColors,
            numberFont = GaugeNumberFont.CLASSIC,
            numberScalePercent = 125,
            numberWeight = GaugeNumberWeight.MEDIUM,
        )
        val updated = updateDashboardPreferencesJson(encodeDashboardPreferences(before)) {
            it.copy(gaugeAppearance = appearance)
        }

        assertEquals(before.copy(gaugeAppearance = appearance), decodeDashboardPreferences(updated))
        val updatedSibling = updateDashboardPreferencesJson(updated) { it.copy(hudMirror = false) }
        assertEquals(appearance, decodeDashboardPreferences(updatedSibling).gaugeAppearance)
    }

    @Test
    fun builtInPalettesSurviveTransactionsWithOrWithoutRememberedColors() {
        val builtIns = listOf(
            GaugePalette.GRAPHITE_BLUE,
            GaugePalette.MOTORSPORT_RED,
            GaugePalette.AMBER,
            GaugePalette.CYAN,
            GaugePalette.EMERALD,
            GaugePalette.MONOCHROME,
        )
        for (rememberedColors in listOf(null, customColors)) {
            val initial = DashboardPreferences(
                selectedDashboardId = "night",
                gaugeAppearance = GaugeAppearanceConfig(
                    palette = if (rememberedColors != null) GaugePalette.CUSTOM else GaugePalette.GRAPHITE_BLUE,
                    customColors = rememberedColors,
                    numberFont = GaugeNumberFont.MODERN,
                ),
            )
            var json = encodeDashboardPreferences(initial)
            for (palette in builtIns) {
                json = updateDashboardPreferencesJson(json) {
                    it.copy(gaugeAppearance = it.gaugeAppearance.copy(palette = palette))
                }
                val savedPalette = JsonParser.parseString(json).asJsonObject
                    .getAsJsonObject("gaugeAppearance").get("palette").asString
                val expected = initial.copy(gaugeAppearance = initial.gaugeAppearance.copy(palette = palette))
                assertEquals(palette.name, savedPalette)
                assertEquals(expected, decodeDashboardPreferences(json))
            }
            if (rememberedColors != null) {
                val restored = updateDashboardPreferencesJson(json) {
                    it.copy(gaugeAppearance = it.gaugeAppearance.copy(palette = GaugePalette.CUSTOM))
                }
                assertEquals(initial, decodeDashboardPreferences(restored))
            }
        }
    }

    @Test
    fun malformedAppearanceDoesNotResetSiblingPreferences() {
        for (appearanceJson in listOf("null", "false", "[]", "\"invalid\"")) {
            val json = """{"muteAlerts":true,"selectedDashboardId":"night","gaugeAppearance":$appearanceJson}"""
            val settings = decodeDashboardPreferences(json)
            assertEquals(GaugeAppearanceConfig(), settings.gaugeAppearance)
            assertEquals("night", settings.selectedDashboardId)
            assertTrue(settings.muteAlerts)
        }
    }

    @Test
    fun invalidFieldsRecoverIndependently() {
        val json = """
            {
                "gaugeAppearance": {
                    "schemaVersion": 1,
                    "palette": "CUSTOM",
                    "customColors": {"accent": 4283408130},
                    "numberFont": "UNKNOWN",
                    "numberScalePercent": 117,
                    "numberWeight": "REGULAR"
                }
            }
        """.trimIndent()
        assertEquals(
            GaugeAppearanceConfig(numberScalePercent = 115, numberWeight = GaugeNumberWeight.REGULAR),
            decodeDashboardPreferences(json).gaugeAppearance,
        )

        val invalidSize = """{"gaugeAppearance":{"numberScalePercent":80.5,"numberFont":"MODERN","numberWeight":null}}"""
        assertEquals(
            GaugeAppearanceConfig(numberFont = GaugeNumberFont.MODERN),
            decodeDashboardPreferences(invalidSize).gaugeAppearance,
        )
    }

    @Test
    fun futureAppearanceIsPreservedDuringAnUnrelatedTransaction() {
        val json = """{"hudMode":true,"gaugeAppearance":{"schemaVersion":42,"palette":"FUTURE","extra":{"seed":10}}}"""
        assertEquals(GaugeAppearanceConfig(), decodeDashboardPreferences(json).gaugeAppearance)
        val updated = updateDashboardPreferencesJson(json) { it.copy(hudBrightnessPercent = 80) }
        fun appearanceIn(value: String) = JsonParser.parseString(value).asJsonObject.get("gaugeAppearance")

        assertEquals(appearanceIn(json), appearanceIn(updated))
        assertEquals(80, decodeDashboardPreferences(updated).hudBrightnessPercent)
        assertTrue(decodeDashboardPreferences(updated).hudMode)

        val reset = updateDashboardPreferencesJson(updated, preserveFutureAppearance = false) {
            it.copy(gaugeAppearance = GaugeAppearanceConfig())
        }
        val defaults = appearanceIn(encodeDashboardPreferences(DashboardPreferences()))
        assertEquals(defaults, appearanceIn(reset))
        assertEquals(decodeDashboardPreferences(updated), decodeDashboardPreferences(reset))
    }

    private suspend fun <T> useStore(action: suspend (DataStore<Preferences>) -> T): T {
        val file = File(directory.root, "ntu_settings.preferences_pb")
        val job = Job()
        val scope = CoroutineScope(Dispatchers.IO + job)
        return try {
            action(PreferenceDataStoreFactory.create(scope = scope) { file })
        } finally {
            job.cancelAndJoin()
        }
    }

    private val customColors = GaugeColorScheme(
        accent = 0xFF37D67A,
        numericValue = 0xFFF0F3FF,
        needle = 0xFF00C8FF,
        activeSegment = 0xFF37D67A,
        inactiveSegment = 0xFF242830,
        scale = 0xFF91A2BC,
        label = 0xFFAFBCCF,
        background = 0xFF151922,
        bezel = 0xFF343B47,
        warning = 0xFFFFB300,
        critical = 0xFFFF5252,
    )
}
