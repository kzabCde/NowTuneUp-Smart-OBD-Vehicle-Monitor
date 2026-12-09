package com.nowtuneup.app.data.dashboard

import com.google.gson.Gson
import com.google.gson.JsonObject
import com.google.gson.JsonParseException
import com.google.gson.JsonParser
import com.nowtuneup.app.data.obd.pid.StandardPids
import com.nowtuneup.app.domain.model.DashboardConfig
import com.nowtuneup.app.domain.model.DashboardLayout
import com.nowtuneup.app.domain.model.DashboardWidgetType
import com.nowtuneup.app.domain.model.DigitalRingColorPreset
import com.nowtuneup.app.domain.model.DisplayUnit
import com.nowtuneup.app.domain.model.GaugeStyle
import com.nowtuneup.app.domain.model.HUD_CANVAS_COLUMNS
import com.nowtuneup.app.domain.model.HUD_CANVAS_ROWS
import com.nowtuneup.app.domain.model.HUD_SCHEMA_VERSION
import com.nowtuneup.app.domain.model.ShiftLightConfig
import com.nowtuneup.app.domain.model.primaryGaugePresentation
import kotlin.math.roundToInt

object DashboardCodec {
    private const val MAX_JSON_BYTES = 1_000_000
    private const val MAX_WIDGETS_PER_LAYOUT = 64
    private val gson = Gson()

    fun export(config: DashboardConfig): String = gson.toJson(
        config.withIntegratedShiftLights().copy(schemaVersion = HUD_SCHEMA_VERSION, isDefault = false),
    )

    fun import(json: String): Result<DashboardConfig> = runCatching {
        require(json.toByteArray().size <= MAX_JSON_BYTES) { "Configuration is too large" }
        val root = JsonParser.parseString(json).asJsonObject
        require((root.intOrNull("schemaVersion") ?: 1) in 1..HUD_SCHEMA_VERSION) { "Unsupported HUD schema version" }
        validateTelemetryKinds(root)
        migrateLegacyValues(root)
        migrateCanvas(root)

        val config = gson.fromJson(root, DashboardConfig::class.java)
            ?: throw JsonParseException("Empty configuration")

        require(config.id.isNotBlank() && config.name.isNotBlank()) {
            "Dashboard id and name are required"
        }
        require(config.schemaVersion == HUD_SCHEMA_VERSION) {
            "Unsupported HUD schema version"
        }
        validateLayout(config.portrait)
        validateLayout(config.landscape)
        config.withIntegratedShiftLights()
    }

    private fun validateLayout(layout: DashboardLayout) {
        require(layout.columns in 4..24 && layout.rows in 8..48) {
            "HUD canvas dimensions are invalid"
        }
        require(layout.widgets.size <= MAX_WIDGETS_PER_LAYOUT) {
            "Dashboard contains too many widgets"
        }
        require(layout.widgets.map { it.id }.all { it.isNotBlank() }) {
            "Widget ids are required"
        }
        require(layout.widgets.map { it.id }.distinct().size == layout.widgets.size) {
            "Widget ids must be unique inside a layout"
        }

        require(layout.widgets.all { widget ->
            val ringIsValid = widget.digitalRing?.let { ring -> ring.segmentCount in 12..72 } ?: true
            val scaleMinimum = widget.scaleMinimum
            val scaleMaximum = widget.scaleMaximum
            val scaleIsValid = when {
                scaleMinimum == null && scaleMaximum == null -> true
                scaleMinimum == null || scaleMaximum == null -> false
                !scaleMinimum.isFinite() || !scaleMaximum.isFinite() -> false
                else -> scaleMaximum > scaleMinimum
            }
            val geometryIsValid =
                widget.canvasWidth in 1..layout.columns &&
                    widget.canvasHeight in 1..layout.rows &&
                    widget.canvasX in 0 until layout.columns &&
                    widget.canvasY in 0 until layout.rows &&
                    widget.canvasX + widget.canvasWidth <= layout.columns &&
                    widget.canvasY + widget.canvasHeight <= layout.rows

            val legacyShiftLight = widget.type == DashboardWidgetType.SHIFT_LIGHT
            val canConfigureShiftLight = legacyShiftLight || widget.type.primaryGaugePresentation() != null
            widget.title.isNotBlank() &&
                widget.decimals in 0..3 &&
                widget.valueSize in 16..96 &&
                widget.opacity.isFinite() &&
                widget.opacity in 0.20f..1f &&
                widget.zIndex in 0..10_000 &&
                listOf(widget.threshold.warningLow, widget.threshold.warningHigh, widget.threshold.criticalLow, widget.threshold.criticalHigh).all { it == null || it.isFinite() } &&
                geometryIsValid &&
                (widget.shiftLight?.let { canConfigureShiftLight && it.valid() } ?: true) &&
                (!legacyShiftLight || widget.pid == StandardPids.ENGINE_RPM) &&
                ringIsValid &&
                (widget.gaugeColors?.isValid() ?: true) &&
                scaleIsValid
        }) { "Invalid widget configuration" }
    }

    private fun DashboardConfig.withIntegratedShiftLights(): DashboardConfig = copy(
        portrait = portrait.withIntegratedShiftLights(),
        landscape = landscape.withIntegratedShiftLights(),
    )

    private fun DashboardLayout.withIntegratedShiftLights(): DashboardLayout {
        if (widgets.none { it.type == DashboardWidgetType.SHIFT_LIGHT }) return this
        val integrated = widgets.toMutableList()
        val mergedIndices = mutableSetOf<Int>()
        widgets.forEachIndexed { index, legacy ->
            if (legacy.type != DashboardWidgetType.SHIFT_LIGHT || legacy.pid != StandardPids.ENGINE_RPM) return@forEachIndexed
            val settings = legacy.shiftLight ?: ShiftLightConfig()
            if (!settings.valid()) return@forEachIndexed

            val gaugeIndex = integrated.indices.filter { candidate ->
                val gauge = integrated[candidate]
                gauge.type.primaryGaugePresentation() != null && gauge.shiftLight == null
            }.minByOrNull { candidate -> if (integrated[candidate].pid == StandardPids.ENGINE_RPM) 0 else 1 }

            if (gaugeIndex != null) {
                integrated[gaugeIndex] = integrated[gaugeIndex].copy(shiftLight = settings)
                mergedIndices += index
            } else {
                // A layout with only standalone lights still keeps its RPM settings and position.
                integrated[index] = legacy.copy(
                    type = DashboardWidgetType.DIGITAL,
                    title = legacy.title.takeUnless { it.equals("Shift lights", ignoreCase = true) } ?: "รอบเครื่อง",
                    unit = DisplayUnit.RPM,
                    shiftLight = settings,
                )
            }
        }
        return copy(widgets = integrated.filterIndexed { index, _ -> index !in mergedIndices })
    }

    /**
     * Convert the old ordered-grid dashboard into the v2 freeform HUD canvas.
     *
     * We preserve every saved widget and approximate its old span while packing it from top-left.
     * After the first save the profile is permanently stored with explicit canvas geometry.
     */
    private fun migrateCanvas(root: JsonObject) {
        listOf("portrait", "landscape").forEach { layoutName ->
            val layout = root.getAsJsonObject(layoutName) ?: return@forEach
            val oldColumns = layout.intOrNull("columns")?.coerceIn(1, 6) ?: 2
            val widgets = layout.getAsJsonArray("widgets")

            if ((root.intOrNull("schemaVersion") ?: 1) < 2) layout.addProperty("columns", HUD_CANVAS_COLUMNS)
            if (!layout.has("rows")) layout.addProperty("rows", HUD_CANVAS_ROWS)
            if (!layout.has("snapToGrid")) layout.addProperty("snapToGrid", true)

            var cursorX = 0
            var cursorY = 0
            var currentRowHeight = 0

            widgets?.forEachIndexed { index, element ->
                val widget = element.takeIf { it.isJsonObject }?.asJsonObject ?: return@forEachIndexed
                val oldSpan = widget.intOrNull("columnSpan")?.coerceIn(1, oldColumns) ?: 1
                val type = widget.stringOrNull("type")
                val defaultWidth = ((oldSpan.toFloat() / oldColumns) * HUD_CANVAS_COLUMNS)
                    .roundToInt()
                    .coerceIn(3, HUD_CANVAS_COLUMNS)
                val defaultHeight = when (type) {
                    "ANALOG" -> 7
                    "MINI_GAUGE" -> 5
                    "DIGITAL_RING" -> 7
                    "PROGRESS" -> 3
                    "LINE_CHART" -> 5
                    "DTC_CARD" -> 4
                    else -> 4
                }.coerceAtMost(HUD_CANVAS_ROWS)

                val width = widget.intOrNull("canvasWidth")
                    ?.takeIf { it > 0 }
                    ?.coerceIn(1, HUD_CANVAS_COLUMNS)
                    ?: defaultWidth
                val height = widget.intOrNull("canvasHeight")
                    ?.takeIf { it > 0 }
                    ?.coerceIn(1, HUD_CANVAS_ROWS)
                    ?: defaultHeight

                if (cursorX + width > HUD_CANVAS_COLUMNS) {
                    cursorX = 0
                    cursorY += currentRowHeight.coerceAtLeast(1)
                    currentRowHeight = 0
                }
                if (cursorY + height > HUD_CANVAS_ROWS) {
                    cursorY = (HUD_CANVAS_ROWS - height).coerceAtLeast(0)
                }

                if (!widget.has("canvasX")) widget.addProperty("canvasX", cursorX)
                if (!widget.has("canvasY")) widget.addProperty("canvasY", cursorY)
                if (!widget.has("canvasWidth")) widget.addProperty("canvasWidth", width)
                if (!widget.has("canvasHeight")) widget.addProperty("canvasHeight", height)
                if (!widget.has("zIndex")) widget.addProperty("zIndex", index)
                if (!widget.has("locked")) widget.addProperty("locked", false)
                if (!widget.has("showLabel")) widget.addProperty("showLabel", true)
                if (!widget.has("showUnit")) widget.addProperty("showUnit", true)
                if (!widget.has("opacity")) widget.addProperty("opacity", 1f)

                cursorX += width
                currentRowHeight = maxOf(currentRowHeight, height)
            }
        }
        root.addProperty("schemaVersion", HUD_SCHEMA_VERSION)
    }

    /** Preserve known legacy gauge names, but do not let unknown enum/null fields reach rendering. */
    private fun validateTelemetryKinds(root: JsonObject) {
        val mode = root.stringOrNull("mode")
        require(mode in com.nowtuneup.app.domain.model.DashboardMode.entries.map { it.name }) { "Unknown dashboard mode" }
        listOf("portrait", "landscape").forEach { name ->
            val widgets = root.getAsJsonObject(name)?.getAsJsonArray("widgets") ?: return@forEach
            widgets.forEach { element ->
                require(element.isJsonObject) { "Invalid widget record" }
                val widget = element.asJsonObject
                require(widget.stringOrNull("type") in com.nowtuneup.app.domain.model.DashboardWidgetType.entries.map { it.name }) { "Unknown widget presentation" }
                require(widget.stringOrNull("unit") in com.nowtuneup.app.domain.model.DisplayUnit.entries.map { it.name }) { "Unknown telemetry unit" }
                if (!widget.has("colors")) widget.add("colors", gson.toJsonTree(com.nowtuneup.app.domain.model.ColorConfig()))
                if (!widget.has("threshold")) widget.add("threshold", gson.toJsonTree(com.nowtuneup.app.domain.model.WarningThreshold()))
                require(widget.get("colors").isJsonObject && widget.get("threshold").isJsonObject) { "Invalid widget appearance or thresholds" }
            }
        }
    }

    private fun migrateLegacyValues(root: JsonObject) {
        listOf("portrait", "landscape").forEach { layoutName ->
            val widgets = root.getAsJsonObject(layoutName)?.getAsJsonArray("widgets") ?: return@forEach
            widgets.forEach { element ->
                val widget = element.takeIf { it.isJsonObject }?.asJsonObject ?: return@forEach
                val rawStyle = widget.get("gaugeStyle")?.takeIf { it.isJsonPrimitive }?.asString
                widget.addProperty("gaugeStyle", migrateGaugeStyle(rawStyle).name)

                widget.getAsJsonObject("digitalRing")?.let { ring ->
                    val rawPreset = ring.get("preset")?.takeIf { it.isJsonPrimitive }?.asString
                    val preset = runCatching { DigitalRingColorPreset.valueOf(rawPreset.orEmpty()) }
                        .getOrDefault(DigitalRingColorPreset.CYAN)
                    ring.addProperty("preset", preset.name)
                }
            }
        }
    }

    private fun migrateGaugeStyle(raw: String?): GaugeStyle = when (raw) {
        "CLASSIC" -> GaugeStyle.CLASSIC_METAL
        "SPORT" -> GaugeStyle.SPORT_RED
        "MINIMAL" -> GaugeStyle.CLASSIC_METAL
        "NEON" -> GaugeStyle.NEO_CYAN
        "OEM" -> GaugeStyle.OEM_BLUE
        else -> runCatching { GaugeStyle.valueOf(raw.orEmpty()) }.getOrDefault(GaugeStyle.CLASSIC_METAL)
    }

    private fun JsonObject.intOrNull(name: String): Int? =
        get(name)?.takeIf { it.isJsonPrimitive }?.let { runCatching { it.asInt }.getOrNull() }

    private fun JsonObject.stringOrNull(name: String): String? =
        get(name)?.takeIf { it.isJsonPrimitive }?.let { runCatching { it.asString }.getOrNull() }
}
