package com.nowtuneup.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nowtuneup.app.domain.model.DashboardWidgetConfig
import com.nowtuneup.app.domain.model.DashboardWidgetType
import com.nowtuneup.app.domain.model.DataFreshness
import com.nowtuneup.app.domain.model.DisplayUnit
import com.nowtuneup.app.domain.model.GaugeAppearanceConfig
import com.nowtuneup.app.domain.model.GaugeAppearanceResolver
import com.nowtuneup.app.domain.model.GaugeColorScheme
import com.nowtuneup.app.domain.model.GaugeNumberFont
import com.nowtuneup.app.domain.model.GaugeNumberWeight
import com.nowtuneup.app.domain.model.GaugePalette
import com.nowtuneup.app.domain.model.ResolvedGaugeAppearance
import com.nowtuneup.app.domain.model.ThemeConfig
import com.nowtuneup.app.domain.model.VehicleReading
import com.nowtuneup.app.presentation.theme.LocalGaugeAppearance
import com.nowtuneup.app.presentation.theme.effectiveAppTheme
import com.nowtuneup.app.ui.components.NtuPanel
import com.nowtuneup.app.ui.components.NtuScreenHeader
import com.nowtuneup.app.ui.dashboard.components.DashboardWidgetView
import com.nowtuneup.app.ui.dashboard.components.gaugeNumberTextStyle
import com.nowtuneup.app.ui.dashboard.components.label
import java.util.Locale
import kotlin.math.roundToInt

@Composable
internal fun GaugeAppearanceScreen(
    appearance: GaugeAppearanceConfig,
    theme: ThemeConfig,
    onCommit: (GaugeAppearanceConfig) -> Unit,
    modifier: Modifier = Modifier,
) {
    var draft by rememberSaveable(stateSaver = appearanceSaver) { mutableStateOf(appearance.normalized()) }
    var submitted by rememberSaveable(stateSaver = appearanceSaver) { mutableStateOf(draft) }
    var hasLocalEdits by rememberSaveable { mutableStateOf(false) }
    var showAdvanced by rememberSaveable { mutableStateOf(false) }
    var confirmReset by rememberSaveable { mutableStateOf(false) }
    var hexEdits by rememberSaveable { mutableStateOf(arrayListOf<String>()) }
    var canvasHex by rememberSaveable { mutableStateOf("") }
    var showCanvasCustom by rememberSaveable { mutableStateOf(false) }
    val commit by rememberUpdatedState(onCommit)

    fun submit(next: GaugeAppearanceConfig) {
        hasLocalEdits = true
        draft = next
        if (next != submitted) {
            submitted = next
            commit(next)
        }
    }

    LaunchedEffect(appearance) {
        val saved = appearance.normalized()
        // The screen can open before preferences load. Once editing starts, disk echoes can lag behind.
        if (!hasLocalEdits) draft = saved
        if (!hasLocalEdits || saved == draft) submitted = saved
    }
    DisposableEffect(Unit) {
        onDispose {
            // Navigation or rotation can end a slider gesture before its finish callback.
            if (draft != submitted) submit(draft)
        }
    }

    val chrome = effectiveAppTheme(theme)
    val customValues = remember(draft.customColors, hexEdits) {
        draft.customColors?.let { saved -> hexEdits.applyValidColors(saved) }
    }
    val preview = remember(draft, chrome, customValues) {
        GaugeAppearanceResolver.resolve(draft.copy(customColors = customValues), chrome)
    }
    val swatches = remember(chrome, customValues, preview.colors) {
        GaugePalette.entries.associateWith { palette ->
            if (palette == GaugePalette.CUSTOM) customValues ?: preview.colors
            else GaugeAppearanceResolver.resolve(GaugeAppearanceConfig(palette = palette), chrome).colors
        }
    }

    fun resetAppearance() {
        confirmReset = false
        showAdvanced = false
        hexEdits = arrayListOf()
        canvasHex = ""
        showCanvasCustom = false
        submit(GaugeAppearanceConfig())
    }

    if (confirmReset) {
        AlertDialog(
            onDismissRequest = { confirmReset = false },
            title = { Text("รีเซ็ตรูปลักษณ์เกจ?") },
            text = { Text("สีที่กำหนดเองและพื้นหลังหน้าปัดจะกลับไปใช้รูปลักษณ์เริ่มต้น โดยไม่เปลี่ยนโปรไฟล์หรือขนาดเกจ") },
            confirmButton = {
                TextButton(::resetAppearance, Modifier.testTag("gauge-appearance-reset-confirm")) { Text("รีเซ็ต") }
            },
            dismissButton = { TextButton({ confirmReset = false }) { Text("ยกเลิก") } },
        )
    }

    Box(modifier.fillMaxSize().testTag("gauge-appearance-settings")) {
        LazyColumn(
            Modifier.fillMaxSize().testTag("gauge-appearance-list"),
            contentPadding = PaddingValues(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                NtuScreenHeader(
                    "Gauge Appearance", "ตั้งค่าพื้นหลังหน้าปัด สีเกจ และตัวเลขร่วมกันทุกโปรไฟล์",
                    Modifier.widthIn(max = 680.dp),
                )
            }
            item { GaugePreviewPanel(preview) }
            item {
                DashboardBackgroundPanel(
                    draft.dashboardBackground, preview.dashboardBackground,
                    showCanvasCustom, canvasHex,
                    onSelect = { color -> submit(draft.copy(dashboardBackground = color)); showCanvasCustom = false; canvasHex = "" },
                    onToggleCustom = { showCanvasCustom = !showCanvasCustom; canvasHex = "#%06X".format(Locale.ROOT, preview.dashboardBackground and 0xFFFFFFL) },
                    onHexChange = { canvasHex = it.take(7) },
                    onApplyCustom = { canvasHex.parseHexColor()?.let { submit(draft.copy(dashboardBackground = it)); showCanvasCustom = false } },
                )
            }
            item {
                AppearancePanel("Color Theme") {
                    PaletteChoices(draft.palette, swatches) { palette ->
                        if (palette == GaugePalette.CUSTOM) {
                            showAdvanced = true
                            submit(draft.copy(palette = palette, customColors = draft.customColors ?: preview.colors))
                        } else submit(draft.copy(palette = palette))
                    }
                }
            }
            item {
                AppearancePanel("Number Font") {
                    FontChoices(draft.numberFont, draft.numberWeight) { font -> submit(draft.copy(numberFont = font)) }
                }
            }
            item {
                AppearancePanel("Number Size") {
                    val percent = draft.numberScalePercent
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text("$percent%", Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
                        TextButton(
                            onClick = { submit(draft.copy(numberScalePercent = 100)) },
                            modifier = Modifier.testTag("gauge-appearance-size-reset"),
                            enabled = percent != 100,
                        ) { Text("กลับไป 100%") }
                    }
                    Slider(
                        value = percent.toFloat(),
                        onValueChange = { value ->
                            hasLocalEdits = true
                            draft = draft.copy(numberScalePercent = (value / 5).roundToInt() * 5)
                        },
                        onValueChangeFinished = { submit(draft) },
                        valueRange = 80f..140f,
                        steps = 11,
                        modifier = Modifier.testTag("gauge-appearance-size")
                            .semantics { contentDescription = "Number Size" },
                    )
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("80%", style = MaterialTheme.typography.labelSmall)
                        Text("140%", style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
            item {
                AppearancePanel("Number Weight") {
                    WeightChoices(draft.numberWeight) { weight -> submit(draft.copy(numberWeight = weight)) }
                }
            }
            if (draft.palette == GaugePalette.CUSTOM && draft.customColors != null) {
                item {
                    val saved = checkNotNull(draft.customColors)
                    val fields = hexEdits.ifEmpty { saved.hexFields() }
                    CustomColorsPanel(
                        fields = fields,
                        expanded = showAdvanced,
                        onToggle = { showAdvanced = !showAdvanced },
                        onFieldChange = { index, value ->
                            hexEdits = ArrayList(fields).apply { set(index, value) }
                        },
                        onRestoreDefaults = {
                            hexEdits = GaugeAppearanceResolver.resolve(GaugeAppearanceConfig(), chrome).colors.hexFields()
                        },
                        onApply = {
                            submit(draft.copy(customColors = customValues ?: saved))
                            hexEdits = arrayListOf()
                        },
                        canApply = customValues != saved && fields.all { it.parseHexColor() != null },
                    )
                }
            }
            item {
                OutlinedButton(
                    onClick = { if (draft.customColors != null || draft.dashboardBackground != null) confirmReset = true else resetAppearance() },
                    modifier = Modifier.widthIn(max = 680.dp).fillMaxWidth().heightIn(min = 48.dp)
                        .testTag("gauge-appearance-reset"),
                ) { Text("Reset Gauge Appearance") }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DashboardBackgroundPanel(
    selection: Long?,
    resolved: Long,
    customOpen: Boolean,
    hex: String,
    onSelect: (Long?) -> Unit,
    onToggleCustom: () -> Unit,
    onHexChange: (String) -> Unit,
    onApplyCustom: () -> Unit,
) {
    AppearancePanel("พื้นหลังหน้าปัด · Dashboard Background") {
        Text("พื้นที่ระหว่างเกจทุกโปรไฟล์ ไม่ใช่พื้นหลังตัวเกจ • HUD Projection ใช้สีดำ",
            style = MaterialTheme.typography.bodySmall)
        val choices = listOf(
            Triple("theme", "ตามธีม", null),
            Triple("black", "ดำ", 0xFF000000L),
            Triple("graphite", "Graphite", 0xFF171A20L),
            Triple("light", "สว่าง", 0xFFF5F6F8L),
        )
        FlowRow(Modifier.selectableGroup(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            choices.forEach { (key, label, color) ->
                FilterChip(
                    selected = selection == color,
                    onClick = { onSelect(color) },
                    label = { Text(label) },
                    modifier = Modifier.testTag("dashboard-background-$key"),
                )
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(24.dp).background(Color(resolved), MaterialTheme.shapes.small))
            Text("  #%06X".format(Locale.ROOT, resolved and 0xFFFFFFL), Modifier.weight(1f))
            TextButton(onClick = onToggleCustom, modifier = Modifier.testTag("dashboard-background-custom")) {
                Text(if (customOpen) "ปิด" else "กำหนดสีเอง")
            }
        }
        if (customOpen) {
            OutlinedTextField(value = hex, onValueChange = onHexChange,
                label = { Text("Hex #RRGGBB") }, singleLine = true,
                isError = hex.parseHexColor() == null,
                modifier = Modifier.fillMaxWidth().testTag("dashboard-background-hex"))
            Button(onClick = onApplyCustom, enabled = hex.parseHexColor() != null,
                modifier = Modifier.testTag("dashboard-background-apply")) { Text("ใช้สีพื้นหลัง") }
        }
    }
}

@Composable
private fun AppearancePanel(title: String, content: @Composable ColumnScope.() -> Unit) {
    NtuPanel(Modifier.widthIn(max = 680.dp).fillMaxWidth()) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(title, Modifier.semantics { heading() }, style = MaterialTheme.typography.titleMedium)
            content()
        }
    }
}

private val analogPreview = DashboardWidgetConfig(
    id = "appearance-preview-analog", pid = 0x0C, type = DashboardWidgetType.ANALOG,
    title = "Analog RPM", unit = DisplayUnit.RPM, decimals = 0, scaleMinimum = 0.0, scaleMaximum = 8000.0,
)
private val digitalPreview = DashboardWidgetConfig(
    id = "appearance-preview-digital", pid = 0x0D, type = DashboardWidgetType.DIGITAL,
    title = "Digital Speed", unit = DisplayUnit.KMH, decimals = 0, scaleMinimum = 0.0, scaleMaximum = 220.0,
)

@Composable
private fun GaugePreviewPanel(appearance: ResolvedGaugeAppearance) {
    AppearancePanel("Live Preview") {
        Text("ค่าตัวอย่างสำหรับดูรูปแบบเกจ", style = MaterialTheme.typography.bodySmall)
        CompositionLocalProvider(LocalGaugeAppearance provides appearance) {
            BoxWithConstraints(Modifier.fillMaxWidth().background(Color(appearance.canvasBackground())).padding(6.dp)
                .testTag("gauge-appearance-canvas-preview")) {
                if (maxWidth >= 234.dp) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        GaugePreview(analogPreview, 3200.0, "analog", Modifier.weight(1f))
                        GaugePreview(digitalPreview, 82.0, "digital", Modifier.weight(1f))
                    }
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        GaugePreview(analogPreview, 3200.0, "analog", Modifier.fillMaxWidth())
                        GaugePreview(digitalPreview, 82.0, "digital", Modifier.fillMaxWidth())
                    }
                }
            }
        }
    }
}

@Composable
private fun GaugePreview(config: DashboardWidgetConfig, value: Double, name: String, modifier: Modifier) {
    val sample = remember(config, value) { VehicleReading(config.pid, config.title, value, config.unit.label()) }
    Box(modifier.height(136.dp).testTag("gauge-appearance-$name-preview")) {
        DashboardWidgetView(config, sample, reduceMotion = true, dtcCount = null, freshness = DataFreshness.LIVE)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PaletteChoices(
    selection: GaugePalette,
    swatches: Map<GaugePalette, GaugeColorScheme>,
    onSelect: (GaugePalette) -> Unit,
) {
    FlowRow(Modifier.selectableGroup(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        GaugePalette.entries.forEach { palette ->
            val selected = palette == selection
            FilterChip(
                selected = selected,
                onClick = { onSelect(palette) },
                label = { Text(palette.title) },
                modifier = Modifier.testTag("gauge-appearance-palette-${palette.name}"),
                leadingIcon = { ColorSwatch(swatches.getValue(palette)) },
                trailingIcon = if (selected) ({ Icon(Icons.Filled.Check, null, Modifier.size(FilterChipDefaults.IconSize)) }) else null,
            )
        }
    }
}

@Composable
private fun ColorSwatch(scheme: GaugeColorScheme) {
    Surface(
        modifier = Modifier.size(width = 19.dp, height = 15.dp),
        shape = MaterialTheme.shapes.extraSmall,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        color = Color(scheme.background),
    ) {
        Row(Modifier.padding(2.dp)) {
            Box(Modifier.weight(2f).fillMaxSize().background(Color(scheme.accent)))
            Box(Modifier.weight(1f).fillMaxSize().background(Color(scheme.numericValue)))
        }
    }
}

private val fontSample = AnnotatedString("128.50")

@Composable
private fun FontChoices(selection: GaugeNumberFont, weight: GaugeNumberWeight, onSelect: (GaugeNumberFont) -> Unit) {
    Column(Modifier.selectableGroup()) {
        GaugeNumberFont.entries.forEach { font ->
            val selected = font == selection
            if (font != GaugeNumberFont.entries.first()) HorizontalDivider()
            Row(
                Modifier.fillMaxWidth().heightIn(min = 50.dp).testTag("gauge-appearance-font-${font.name}")
                    .selectable(selected, role = Role.RadioButton, onClick = { onSelect(font) })
                    .padding(vertical = 5.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                RadioButton(selected, onClick = null)
                Column(Modifier.weight(1f)) {
                    Text(font.title, style = MaterialTheme.typography.bodyMedium)
                    Text(font.detail, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Text(
                    fontSample, style = gaugeNumberTextStyle(font, weight, fontSample.text),
                    fontSize = 24.sp, maxLines = 1, softWrap = false,
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun WeightChoices(selection: GaugeNumberWeight, onSelect: (GaugeNumberWeight) -> Unit) {
    FlowRow(Modifier.selectableGroup(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        GaugeNumberWeight.entries.forEach { weight ->
            FilterChip(
                selected = weight == selection, onClick = { onSelect(weight) },
                label = { Text(weight.title) }, modifier = Modifier.testTag("gauge-appearance-weight-${weight.name}"),
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CustomColorsPanel(
    fields: List<String>,
    expanded: Boolean,
    onToggle: () -> Unit,
    onFieldChange: (Int, String) -> Unit,
    onRestoreDefaults: () -> Unit,
    onApply: () -> Unit,
    canApply: Boolean,
) {
    NtuPanel(Modifier.widthIn(max = 680.dp).fillMaxWidth()) {
        TextButton(onClick = onToggle, modifier = Modifier.fillMaxWidth().testTag("gauge-appearance-custom")) {
            Text("Advanced Custom Colors", Modifier.weight(1f))
            Icon(if (expanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore, contentDescription = null)
        }
        if (expanded) {
            Column(Modifier.padding(start = 12.dp, end = 12.dp, bottom = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("ใส่รหัสสี #RRGGBB แล้วกดบันทึกสี", style = MaterialTheme.typography.bodySmall)
                GaugeColorField.entries.forEachIndexed { index, field ->
                    val value = fields[index]
                    val color = value.parseHexColor()
                    OutlinedTextField(
                        value = value,
                        onValueChange = { onFieldChange(index, it) },
                        label = { Text(field.title) },
                        modifier = Modifier.fillMaxWidth().testTag("gauge-appearance-custom-${field.name.lowercase(Locale.ROOT)}"),
                        singleLine = true,
                        isError = color == null,
                        supportingText = if (color == null) ({ Text("ใช้ตัวเลขหรือตัวอักษร A–F จำนวน 6 หลัก") }) else null,
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters, autoCorrectEnabled = false),
                        trailingIcon = {
                            if (color != null) Surface(
                                modifier = Modifier.size(18.dp), shape = MaterialTheme.shapes.extraSmall, color = Color(color),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                            ) {}
                        },
                    )
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(onRestoreDefaults, Modifier.testTag("gauge-appearance-custom-restore")) { Text("ใช้สีเริ่มต้น") }
                    Button(onApply, Modifier.testTag("gauge-appearance-custom-save"), enabled = canApply) { Text("บันทึกสี") }
                }
            }
        }
    }
}

private val GaugePalette.title: String get() = when (this) {
    GaugePalette.GRAPHITE_BLUE -> "Graphite Blue"
    GaugePalette.MOTORSPORT_RED -> "Motorsport Red"
    GaugePalette.AMBER -> "Amber"
    GaugePalette.CYAN -> "Cyan"
    GaugePalette.EMERALD -> "Emerald"
    GaugePalette.MONOCHROME -> "Monochrome"
    GaugePalette.CUSTOM -> "Custom Theme"
}

private val GaugeNumberFont.title: String get() = name.lowercase(Locale.ROOT).replaceFirstChar { it.uppercaseChar() }
private val GaugeNumberFont.detail: String get() = when (this) {
    GaugeNumberFont.TECHNICAL -> "ตัวเลขกว้างเท่ากัน"
    GaugeNumberFont.MODERN -> "เรียบง่าย อ่านสบาย"
    GaugeNumberFont.MOTORSPORT -> "ตัวแคบเอียงแบบมาตรวัดรถแข่ง"
    GaugeNumberFont.CLASSIC -> "ตัวเลขแบบหน้าปัดคลาสสิก"
    GaugeNumberFont.SEGMENTED -> "ตัวเลขแบบเจ็ดเซกเมนต์"
}
private val GaugeNumberWeight.title: String get() = name.lowercase(Locale.ROOT).replaceFirstChar { it.uppercaseChar() }

private enum class GaugeColorField(
    val title: String,
    val read: (GaugeColorScheme) -> Long,
    val write: (GaugeColorScheme, Long) -> GaugeColorScheme,
) {
    ACCENT("Accent", GaugeColorScheme::accent, { scheme, color -> scheme.copy(accent = color) }),
    NUMERIC_VALUE("Numeric Value", GaugeColorScheme::numericValue, { scheme, color -> scheme.copy(numericValue = color) }),
    NEEDLE("Needle", GaugeColorScheme::needle, { scheme, color -> scheme.copy(needle = color) }),
    ACTIVE_SEGMENT("Active Segments", GaugeColorScheme::activeSegment, { scheme, color -> scheme.copy(activeSegment = color) }),
    INACTIVE_SEGMENT("Inactive Segments", GaugeColorScheme::inactiveSegment, { scheme, color -> scheme.copy(inactiveSegment = color) }),
    SCALE("Scale", GaugeColorScheme::scale, { scheme, color -> scheme.copy(scale = color) }),
    LABEL("Labels", GaugeColorScheme::label, { scheme, color -> scheme.copy(label = color) }),
    BACKGROUND("Gauge face / พื้นหลังตัวเกจ", GaugeColorScheme::background, { scheme, color -> scheme.copy(background = color) }),
    BEZEL("Bezel", GaugeColorScheme::bezel, { scheme, color -> scheme.copy(bezel = color) }),
    WARNING("Warning", GaugeColorScheme::warning, { scheme, color -> scheme.copy(warning = color) }),
    CRITICAL("Critical", GaugeColorScheme::critical, { scheme, color -> scheme.copy(critical = color) }),
}

private fun GaugeColorScheme.hexFields(): ArrayList<String> = GaugeColorField.entries.mapTo(arrayListOf()) { field ->
    "#%06X".format(Locale.ROOT, field.read(this) and 0xFFFFFFL)
}

private fun String.parseHexColor(): Long? {
    val digits = trim().removePrefix("#")
    if (digits.length != 6 || !digits.all { it in '0'..'9' || it in 'a'..'f' || it in 'A'..'F' }) return null
    return 0xFF000000L or digits.toLong(16)
}

private fun List<String>.applyValidColors(saved: GaugeColorScheme): GaugeColorScheme =
    GaugeColorField.entries.foldIndexed(saved) { index, scheme, field ->
        getOrNull(index)?.parseHexColor()?.let { field.write(scheme, it) } ?: scheme
    }

private val appearanceSaver = listSaver<GaugeAppearanceConfig, Any>(
    save = { appearance ->
        listOf(appearance.palette.name, appearance.numberFont.name, appearance.numberScalePercent, appearance.numberWeight.name) +
            (appearance.customColors?.hexFields() ?: emptyList()) +
            ("canvas:" + (appearance.dashboardBackground?.toString() ?: "theme"))
    },
    restore = { values ->
        val canvas = (values.lastOrNull() as? String)?.takeIf { it.startsWith("canvas:") }
        val fields = if (canvas != null) values.dropLast(1) else values
        val customColors = if (fields.size > 4) {
            val defaults = GaugeAppearanceResolver.resolve(GaugeAppearanceConfig(), ThemeConfig()).colors
            fields.drop(4).map { it as String }.applyValidColors(defaults)
        } else null
        GaugeAppearanceConfig(
            palette = GaugePalette.valueOf(values[0] as String),
            numberFont = GaugeNumberFont.valueOf(values[1] as String),
            numberScalePercent = values[2] as Int,
            numberWeight = GaugeNumberWeight.valueOf(values[3] as String),
            customColors = customColors,
            dashboardBackground = canvas?.removePrefix("canvas:")?.toLongOrNull(),
        ).normalized()
    },
)
