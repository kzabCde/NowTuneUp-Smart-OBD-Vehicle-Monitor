package com.nowtuneup.app.ui.dashboard.editor

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.nowtuneup.app.data.dashboard.DashboardCodec
import com.nowtuneup.app.data.dashboard.DashboardDefaults
import com.nowtuneup.app.data.dashboard.changeGaugePresentation
import com.nowtuneup.app.data.dashboard.libraryGaugeType
import com.nowtuneup.app.data.dashboard.canDuplicateInEditor
import com.nowtuneup.app.data.dashboard.presentationLabel
import com.nowtuneup.app.domain.model.DigitalRingConfig
import com.nowtuneup.app.data.dashboard.removeWidget
import com.nowtuneup.app.data.dashboard.moveWidget
import com.nowtuneup.app.data.dashboard.resizeWidget
import com.nowtuneup.app.domain.model.DashboardConfig
import com.nowtuneup.app.domain.model.DashboardLayout
import com.nowtuneup.app.domain.model.DashboardWidgetConfig
import com.nowtuneup.app.domain.model.DashboardWidgetType
import com.nowtuneup.app.domain.model.DisplayUnit
import com.nowtuneup.app.domain.model.HUD_CANVAS_COLUMNS
import com.nowtuneup.app.domain.model.HUD_CANVAS_ROWS
import com.nowtuneup.app.domain.model.PrimaryGaugePresentation
import com.nowtuneup.app.domain.model.ShiftLightConfig
import com.nowtuneup.app.domain.model.VehicleReading
import com.nowtuneup.app.domain.model.WarningThreshold
import com.nowtuneup.app.domain.model.primaryGaugePresentation
import com.nowtuneup.app.domain.model.primaryGaugeTypes
import com.nowtuneup.app.presentation.theme.LocalGaugeAppearance
import com.nowtuneup.app.ui.dashboard.components.DashboardWidgetView
import com.nowtuneup.app.ui.screens.WidgetGaugeColorsPanel
import com.nowtuneup.app.util.UnitConverter
import kotlin.math.roundToInt

private enum class EditorOrientation { PORTRAIT, LANDSCAPE }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DashboardEditor(
    config: DashboardConfig,
    drivingMode: Boolean,
    onSave: (DashboardConfig) -> Unit,
    onCancel: () -> Unit,
    appearanceOpen: Boolean = false,
    onOpenGaugeAppearance: (() -> Unit)? = null,
) {
    BackHandler(enabled = !appearanceOpen, onBack = onCancel)
    val context = LocalContext.current
    var draft by remember(config) { mutableStateOf(config.copy(isDefault = false)) }
    var orientation by remember { mutableStateOf(EditorOrientation.PORTRAIT) }
    var selectedWidgetId by remember { mutableStateOf<String?>(null) }
    var propertiesWidgetId by remember { mutableStateOf<String?>(null) }
    var showLibrary by remember { mutableStateOf(false) }
    var clearCanvas by remember { mutableStateOf(false) }
    var pendingPreset by remember { mutableStateOf<DashboardConfig?>(null) }
    var transferMessage by remember { mutableStateOf<String?>(null) }
    var undoStack by remember(config) { mutableStateOf(emptyList<DashboardConfig>()) }
    var redoStack by remember(config) { mutableStateOf(emptyList<DashboardConfig>()) }
    val canvasScroll = rememberLazyListState()

    fun commit(next: DashboardConfig) {
        if (next == draft) return
        undoStack = (undoStack + draft).takeLast(40)
        redoStack = emptyList()
        draft = next
    }

    fun undo() {
        val previous = undoStack.lastOrNull() ?: return
        redoStack = (redoStack + draft).takeLast(40)
        undoStack = undoStack.dropLast(1)
        draft = previous
        selectedWidgetId = null
    }

    fun redo() {
        val next = redoStack.lastOrNull() ?: return
        undoStack = (undoStack + draft).takeLast(40)
        redoStack = redoStack.dropLast(1)
        draft = next
        selectedWidgetId = null
    }

    fun editWidget(id: String) {
        selectedWidgetId = id
        propertiesWidgetId = id
    }

    val activeLayout = draft.layout(orientation)

    if (clearCanvas && !appearanceOpen) AlertDialog(
        onDismissRequest = { clearCanvas = false }, title = { Text("ล้าง Widget ในหน้านี้?") },
        text = { Text("ลบเฉพาะ Widget ในแนวที่เลือก ข้อมูลรถและประวัติยังอยู่ และย้อนกลับได้ก่อนบันทึก") },
        confirmButton = { TextButton(onClick = { commit(draft.withLayout(orientation, activeLayout.copy(widgets = emptyList()))); selectedWidgetId = null; clearCanvas = false }) { Text("ล้าง Widget") } },
        dismissButton = { TextButton(onClick = { clearCanvas = false }) { Text("ยกเลิก") } })
    if (!appearanceOpen) pendingPreset?.let { preset -> AlertDialog(
        onDismissRequest = { pendingPreset = null }, title = { Text("รีเซ็ตเป็น ${preset.name}?") },
        text = { Text("แทนเลย์เอาต์ทั้งสองแนว ชื่อและรหัสหน้าปัดเดิมยังอยู่ และย้อนกลับได้ก่อนบันทึก") },
        confirmButton = { TextButton(onClick = { commit(preset.copy(id = draft.id, name = draft.name, isDefault = false)); selectedWidgetId = null; pendingPreset = null }) { Text("ใช้แม่แบบ") } },
        dismissButton = { TextButton(onClick = { pendingPreset = null }) { Text("ยกเลิก") } }) }

    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json"),
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.openOutputStream(uri)?.bufferedWriter()?.use {
                    it.write(DashboardCodec.export(draft))
                } ?: error("เปิดไฟล์ไม่ได้")
            }.onSuccess {
                transferMessage = "ส่งออก Custom HUD เรียบร้อยแล้ว"
            }.onFailure {
                transferMessage = "ส่งออกไม่สำเร็จ: ${it.message ?: "ไม่ทราบสาเหตุ"}"
            }
        }
    }

    val importLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            runCatching {
                val json = context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                    ?: error("อ่านไฟล์ไม่ได้")
                DashboardCodec.import(json).getOrThrow()
            }.onSuccess {
                commit(it.copy(id = config.id, isDefault = false))
                selectedWidgetId = null
                transferMessage = "นำเข้า Custom HUD แล้ว ตรวจทั้งแนวตั้งและแนวนอนก่อนบันทึก"
            }.onFailure {
                transferMessage = "นำเข้าไม่สำเร็จ: ${it.message ?: "ไฟล์ไม่ถูกต้อง"}"
            }
        }
    }

    if (drivingMode && !appearanceOpen) {
        AlertDialog(
            onDismissRequest = onCancel,
            confirmButton = { TextButton(onClick = onCancel) { Text("ตกลง") } },
            title = { Text("จอดรถก่อนแก้ไข HUD") },
            text = { Text("Custom HUD ลากและปรับขนาดได้เฉพาะเมื่อปิดโหมดขับรถ") },
        )
        return
    }

    if (showLibrary && !appearanceOpen) {
        WidgetLibrarySheet(
            onDismiss = { showLibrary = false },
            onAdd = { source, type ->
                val placed = createWidgetFromSource(source, type, activeLayout)
                commit(draft.withLayout(orientation, activeLayout.copy(widgets = activeLayout.widgets + placed)))
                showLibrary = false
                editWidget(placed.id)
            },
        )
    }

    propertiesWidgetId?.let { id ->
        activeLayout.widgets.firstOrNull { it.id == id }?.let { widget ->
            key(widget.id) {
                WidgetPropertiesSheet(
                    widget = widget,
                    layout = activeLayout,
                    visible = !appearanceOpen,
                    onOpenGaugeAppearance = onOpenGaugeAppearance,
                    onDismiss = { propertiesWidgetId = null },
                    onApply = { changed ->
                        commit(draft.updateWidget(orientation, changed))
                        propertiesWidgetId = null
                    },
                    onDelete = {
                        commit(draft.withLayout(
                            orientation,
                            activeLayout.removeWidget(widget.id),
                        ))
                        selectedWidgetId = null
                        propertiesWidgetId = null
                    },
                    onDuplicate = duplicate@{
                        if (!widget.canDuplicateInEditor()) return@duplicate
                        val duplicate = widget.copy(
                            id = "${widget.id}-copy-${java.util.UUID.randomUUID()}",
                            canvasX = (widget.canvasX + 1).coerceAtMost((activeLayout.columns - widget.canvasWidth).coerceAtLeast(0)),
                            canvasY = (widget.canvasY + 1).coerceAtMost((activeLayout.rows - widget.canvasHeight).coerceAtLeast(0)),
                            zIndex = ((activeLayout.widgets.maxOfOrNull { it.zIndex } ?: 0) + 1).coerceAtMost(10_000),
                            locked = false,
                        )
                        commit(draft.withLayout(orientation, activeLayout.copy(widgets = activeLayout.widgets + duplicate)))
                        editWidget(duplicate.id)
                    },
                )
            }
        }
    }

    if (appearanceOpen) return

    transferMessage?.let { message ->
        AlertDialog(
            onDismissRequest = { transferMessage = null },
            confirmButton = { TextButton(onClick = { transferMessage = null }) { Text("ตกลง") } },
            title = { Text("Custom HUD profile") },
            text = { Text(message) },
        )
    }

    Scaffold(
        topBar = {
            Column {
                TopAppBar(
                    title = { Text("Custom HUD Studio", style = MaterialTheme.typography.titleMedium,
                        maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    navigationIcon = { TextButton(onClick = onCancel) { Text("ยกเลิก") } },
                    windowInsets = WindowInsets(0, 0, 0, 0),
                    actions = {
                        TextButton(
                            onClick = {
                                runCatching { DashboardCodec.import(DashboardCodec.export(draft)).getOrThrow() }
                                    .onSuccess { onSave(it.copy(isDefault = false)) }
                                    .onFailure { transferMessage = "Invalid HUD: ${it.message}" }
                            },
                            enabled = draft.name.isNotBlank(),
                        ) { Text("บันทึก") }
                    },
                )
                Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = ::undo, enabled = undoStack.isNotEmpty()) { Text("ย้อนกลับ") }
                    TextButton(onClick = ::redo, enabled = redoStack.isNotEmpty()) { Text("ทำซ้ำ") }
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            }
        },
    ) { padding ->
        LazyColumn(
            modifier = Modifier.padding(padding).fillMaxSize().testTag("hud-editor-list"),
            state = canvasScroll,
            contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item {
                ScrollableChips {
                    EditorOrientation.entries.forEach { item ->
                        FilterChip(
                            selected = orientation == item,
                            onClick = {
                                orientation = item
                                selectedWidgetId = null
                            },
                            label = { Text(item.label()) },
                        )
                    }
                    OutlinedButton(
                        onClick = {
                            commit(draft.copyOtherLayoutTo(orientation))
                            selectedWidgetId = null
                        },
                    ) { Text("คัดลอกจากอีกแนว") }
                }
            }

            item {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(onClick = { showLibrary = true }, enabled = activeLayout.widgets.size < 64, modifier = Modifier.weight(1f)) {
                        Text("+ เพิ่ม Widget")
                    }
                    OutlinedButton(
                        onClick = { clearCanvas = true },
                        enabled = activeLayout.widgets.isNotEmpty(),
                        modifier = Modifier.weight(1f),
                    ) { Text("ล้าง Canvas") }
                }
            }

            item {
                SectionTitle(
                    "ตัวอย่างหน้าปัด · ค่าสาธิต",
                    "แตะเกจเพื่อแก้ไข หรือลากเกจเพื่อจัดตำแหน่ง จับมุมขวาล่างของเกจที่เลือกเพื่อปรับขนาด",
                )
                HudCanvasEditor(
                    layout = activeLayout,
                    orientation = orientation,
                    selectedWidgetId = selectedWidgetId,
                    onSelect = { selectedWidgetId = it },
                    onEdit = ::editWidget,
                    onMove = { id, dx, dy ->
                        val widget = activeLayout.widgets.firstOrNull { it.id == id } ?: return@HudCanvasEditor
                        if (!widget.locked) {
                            val changed = widget.copy(
                                canvasX = (widget.canvasX + dx).coerceIn(0, (activeLayout.columns - widget.canvasWidth).coerceAtLeast(0)),
                                canvasY = (widget.canvasY + dy).coerceIn(0, (activeLayout.rows - widget.canvasHeight).coerceAtLeast(0)),
                            )
                            commit(draft.updateWidget(orientation, changed))
                        }
                    },
                    onResize = { id, dw, dh ->
                        val widget = activeLayout.widgets.firstOrNull { it.id == id } ?: return@HudCanvasEditor
                        if (!widget.locked) {
                            commit(draft.withLayout(orientation, activeLayout.resizeWidget(id, widget.canvasWidth + dw, widget.canvasHeight + dh)))
                        }
                    },
                )
            }

            if (activeLayout.widgets.isNotEmpty()) item {
                SectionTitle("Widget ในหน้านี้", "เลือกแก้ไขหรือจัดลำดับชั้นโดยไม่ต้องแตะ Widget ที่ซ้อนกัน")
                activeLayout.widgets.sortedBy { it.zIndex }.forEach { widget ->
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        TextButton(onClick = { editWidget(widget.id) }, modifier = Modifier.weight(1f)) {
                            Column(Modifier.fillMaxWidth()) {
                                Text(widget.title, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(widget.type.presentationLabel(), style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.testTag("widget-type-${widget.id}"))
                            }
                        }
                        TextButton(onClick = { commit(draft.withLayout(orientation, activeLayout.moveWidget(widget.id, -1))) }) { Text("ขึ้น") }
                        TextButton(onClick = { commit(draft.withLayout(orientation, activeLayout.moveWidget(widget.id, 1))) }) { Text("ลง") }
                    }
                }
            }

            item {
                OutlinedTextField(
                    value = draft.name,
                    onValueChange = { commit(draft.copy(name = it.take(40))) },
                    label = { Text("ชื่อโปรไฟล์") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                )
            }

            item {
                SheetTitle("แม่แบบหน้าปัด")
                ScrollableChips {
                    DashboardDefaults.presets().forEach { preset ->
                        OutlinedButton(onClick = {
                            if (draft.portrait.widgets.isEmpty() && draft.landscape.widgets.isEmpty()) commit(preset.copy(id = draft.id, name = draft.name, isDefault = false))
                            else pendingPreset = preset
                        }) { Text(preset.name) }
                    }
                }
            }

            if (onOpenGaugeAppearance != null) item {
                OutlinedButton(onClick = onOpenGaugeAppearance, modifier = Modifier.fillMaxWidth()
                    .testTag("dashboard-editor-global-appearance")) {
                    Text("รูปลักษณ์หน้าปัดและเกจ")
                }
            }

            item {
                SectionTitle("จัดการโปรไฟล์", "ส่งออกหรือนำเข้า Custom HUD เพื่อย้ายระหว่างเครื่อง")
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedButton(
                        onClick = {
                            val safeName = draft.name.ifBlank { "NowTuneUp-HUD" }
                                .replace(Regex("[^A-Za-z0-9._-]"), "-")
                            exportLauncher.launch("$safeName.json")
                        },
                        modifier = Modifier.weight(1f),
                    ) { Text("ส่งออก") }
                    OutlinedButton(
                        onClick = { importLauncher.launch(arrayOf("application/json", "text/plain")) },
                        modifier = Modifier.weight(1f),
                    ) { Text("นำเข้า") }
                }
            }
        }
    }
}

@Composable
private fun HudCanvasEditor(
    layout: DashboardLayout,
    orientation: EditorOrientation,
    selectedWidgetId: String?,
    onSelect: (String) -> Unit,
    onEdit: (String) -> Unit,
    onMove: (String, Int, Int) -> Unit,
    onResize: (String, Int, Int) -> Unit,
) {
    val currentOnSelect by rememberUpdatedState(onSelect)
    val currentOnEdit by rememberUpdatedState(onEdit)
    val currentOnMove by rememberUpdatedState(onMove)
    val currentOnResize by rememberUpdatedState(onResize)
    val aspect = if (orientation == EditorOrientation.PORTRAIT) 9f / 16f else 16f / 9f
    Surface(
        modifier = Modifier.fillMaxWidth().aspectRatio(aspect),
        color = Color(LocalGaugeAppearance.current.canvasBackground()),
        shape = MaterialTheme.shapes.large,
        tonalElevation = 0.dp,
    ) {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val density = LocalDensity.current
            val cellWidth = maxWidth / layout.columns.toFloat()
            val cellHeight = maxHeight / layout.rows.toFloat()
            val cellWidthPx = with(density) { cellWidth.toPx() }.coerceAtLeast(1f)
            val cellHeightPx = with(density) { cellHeight.toPx() }.coerceAtLeast(1f)

            Canvas(Modifier.fillMaxSize()) {
                val stepX = size.width / layout.columns
                val stepY = size.height / layout.rows
                repeat(layout.columns + 1) { i ->
                    drawLine(
                        Color.White.copy(alpha = if (i % 3 == 0) 0.12f else 0.055f),
                        Offset(stepX * i, 0f),
                        Offset(stepX * i, size.height),
                        1f,
                    )
                }
                repeat(layout.rows + 1) { i ->
                    drawLine(
                        Color.White.copy(alpha = if (i % 3 == 0) 0.12f else 0.055f),
                        Offset(0f, stepY * i),
                        Offset(size.width, stepY * i),
                        1f,
                    )
                }
            }

            layout.widgets.sortedBy { it.zIndex }.forEach { widget ->
                var dragRemainder by remember(widget.id) { mutableStateOf(Offset.Zero) }
                var resizeRemainder by remember(widget.id) { mutableStateOf(Offset.Zero) }
                val selected = selectedWidgetId == widget.id
                val width = widget.canvasWidth.coerceIn(1, layout.columns - widget.canvasX)
                val height = widget.canvasHeight.coerceIn(1, layout.rows - widget.canvasY)

                Box(
                    modifier = Modifier
                        .offset(x = cellWidth * widget.canvasX.toFloat(), y = cellHeight * widget.canvasY.toFloat())
                        .size(width = cellWidth * width.toFloat(), height = cellHeight * height.toFloat())
                        .padding(2.dp)
                        .zIndex(widget.zIndex.toFloat())
                        .border(
                            width = if (selected) 2.dp else 1.dp,
                            color = if (selected) MaterialTheme.colorScheme.primary else Color.White.copy(alpha = 0.18f),
                            shape = MaterialTheme.shapes.medium,
                        )
                        .clickable(role = Role.Button, onClickLabel = "แก้ไข ${widget.title}") { currentOnEdit(widget.id) }
                        .pointerInput(widget.id, widget.locked, cellWidthPx, cellHeightPx) {
                            if (!widget.locked) {
                                detectDragGestures(
                                    onDragStart = {
                                        currentOnSelect(widget.id)
                                        dragRemainder = Offset.Zero
                                    },
                                    onDragEnd = { dragRemainder = Offset.Zero },
                                    onDragCancel = { dragRemainder = Offset.Zero },
                                ) { change, amount ->
                                    change.consume()
                                    dragRemainder += amount
                                    val dx = (dragRemainder.x / cellWidthPx).roundToInt()
                                    val dy = (dragRemainder.y / cellHeightPx).roundToInt()
                                    if (dx != 0 || dy != 0) {
                                        currentOnMove(widget.id, dx, dy)
                                        dragRemainder -= Offset(dx * cellWidthPx, dy * cellHeightPx)
                                    }
                                }
                            }
                        },
                ) {
                    val sampleRpm = previewRpm(widget)
                    DashboardWidgetView(
                        config = widget,
                        reading = previewReading(widget, sampleRpm),
                        reduceMotion = true,
                        dtcCount = if (widget.type == DashboardWidgetType.DTC_CARD) 2 else 0,
                        shiftRpm = sampleRpm,
                    )

                    if (selected) {
                        Surface(
                            modifier = Modifier.align(Alignment.TopStart).padding(5.dp),
                            color = Color.Black.copy(alpha = 0.78f),
                            shape = MaterialTheme.shapes.small,
                        ) {
                            Text(
                                "${widget.canvasX},${widget.canvasY} · ${widget.canvasWidth}×${widget.canvasHeight}",
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp),
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White,
                            )
                        }

                        if (!widget.locked) {
                            Surface(
                                modifier = Modifier
                                    .align(Alignment.BottomEnd)
                                    .size(34.dp)
                                    .pointerInput(widget.id, cellWidthPx, cellHeightPx) {
                                        detectDragGestures(
                                            onDragStart = { resizeRemainder = Offset.Zero },
                                            onDragEnd = { resizeRemainder = Offset.Zero },
                                            onDragCancel = { resizeRemainder = Offset.Zero },
                                        ) { change, amount ->
                                            change.consume()
                                            resizeRemainder += amount
                                            val dw = (resizeRemainder.x / cellWidthPx).roundToInt()
                                            val dh = (resizeRemainder.y / cellHeightPx).roundToInt()
                                            if (dw != 0 || dh != 0) {
                                                currentOnResize(widget.id, dw, dh)
                                                resizeRemainder -= Offset(dw * cellWidthPx, dh * cellHeightPx)
                                            }
                                        }
                                    },
                                color = MaterialTheme.colorScheme.primary,
                                shape = MaterialTheme.shapes.small,
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text("↘", color = MaterialTheme.colorScheme.onPrimary, fontWeight = FontWeight.Black)
                                }
                            }
                        }
                    }
                }
            }

            if (layout.widgets.isEmpty()) {
                Text(
                    "Canvas ว่าง · กด “เพิ่ม Widget”",
                    modifier = Modifier.align(Alignment.Center),
                    color = Color.White.copy(alpha = 0.65f),
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun WidgetLibrarySheet(
    onDismiss: () -> Unit,
    onAdd: (DashboardWidgetConfig, DashboardWidgetType) -> Unit,
) {
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(
            modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("Widget Library", Modifier.weight(1f), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Black)
                TextButton(onClick = onDismiss) { Text("ปิด") }
            }
            Text("เลือกเซ็นเซอร์ แล้วปรับเป็นเกจเข็มหรือเกจตัวเลข", color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text("Analog / Digital", style = MaterialTheme.typography.titleMedium)

            DashboardDefaults.widgetCatalog
                .mapNotNull { source -> source.libraryGaugeType()?.let { source to it } }
                .forEach { (source, type) ->
                    OutlinedButton(
                        onClick = { onAdd(source, type) },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(Modifier.fillMaxWidth()) {
                            Text(source.title, fontWeight = FontWeight.Bold)
                            Text("${source.unit.label()} · ${type.presentationLabel()}", style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }

            DashboardDefaults.widgetCatalog.firstOrNull { it.type == DashboardWidgetType.DTC_CARD }?.let { dtc ->
                HorizontalDivider()
                Text("เครื่องมือวินิจฉัย", style = MaterialTheme.typography.titleMedium)
                OutlinedButton(
                    onClick = { onAdd(dtc, DashboardWidgetType.DTC_CARD) },
                    modifier = Modifier.fillMaxWidth(),
                ) { Text("เพิ่ม DTC Status") }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun WidgetPropertiesSheet(
    widget: DashboardWidgetConfig,
    layout: DashboardLayout,
    visible: Boolean,
    onOpenGaugeAppearance: (() -> Unit)?,
    onDismiss: () -> Unit,
    onApply: (DashboardWidgetConfig) -> Unit,
    onDelete: () -> Unit,
    onDuplicate: () -> Unit,
) {
    var draft by remember(widget) { mutableStateOf(widget) }
    var confirmDelete by remember(widget.id) { mutableStateOf(false) }
    var scaleMin by remember(widget) { mutableStateOf(widget.scaleMinimum?.toString().orEmpty()) }
    var scaleMax by remember(widget) { mutableStateOf(widget.scaleMaximum?.toString().orEmpty()) }
    var warningLow by remember(widget) { mutableStateOf(widget.threshold.warningLow?.toString().orEmpty()) }
    var warningHigh by remember(widget) { mutableStateOf(widget.threshold.warningHigh?.toString().orEmpty()) }
    var criticalLow by remember(widget) { mutableStateOf(widget.threshold.criticalLow?.toString().orEmpty()) }
    var criticalHigh by remember(widget) { mutableStateOf(widget.threshold.criticalHigh?.toString().orEmpty()) }
    val savedShiftLight = widget.shiftLight ?: ShiftLightConfig()
    var shiftEnabled by remember(widget) { mutableStateOf(savedShiftLight.enabled) }
    var shiftStages by remember(widget) { mutableStateOf(savedShiftLight.thresholdsRpm.joinToString(", ")) }
    var shiftRedline by remember(widget) { mutableStateOf(savedShiftLight.redlineRpm?.toString().orEmpty()) }
    var shiftIntensity by remember(widget) { mutableStateOf(savedShiftLight.intensity) }
    val propertiesScroll = rememberScrollState()
    // Keep the draft and raw input strings in composition while the appearance page is visible.
    if (!visible) return

    val presentation = draft.type.primaryGaugePresentation()
    val isGauge = presentation != null
    val rawStages = if (shiftStages.isBlank()) emptyList() else shiftStages.split(",")
    val stages = rawStages.mapNotNull { it.trim().toDoubleOrNull() }
    val shiftLight = ShiftLightConfig(shiftEnabled, stages, shiftRedline.toDoubleOrNull(), shiftIntensity)
    val validShiftLight = shiftLight.valid() && stages.size == rawStages.size &&
        (shiftRedline.isBlank() || shiftLight.redlineRpm != null)
    val configuredShiftLight = when {
        !isGauge -> null
        !validShiftLight -> widget.shiftLight?.copy(enabled = false)
        shiftLight == ShiftLightConfig() && widget.shiftLight == null -> null
        else -> shiftLight
    }
    val minimum = scaleMin.toDoubleOrNull()?.takeIf { it.isFinite() }
    val maximum = scaleMax.toDoubleOrNull()?.takeIf { it.isFinite() }
    val validScale = (scaleMin.isBlank() && scaleMax.isBlank()) ||
        (minimum != null && maximum != null && maximum > minimum)
    val validWarnings = listOf(warningLow, warningHigh, criticalLow, criticalHigh)
        .all { it.isBlank() || it.toDoubleOrNull()?.isFinite() == true }
    val preview = draft.copy(
        scaleMinimum = minimum.takeIf { validScale },
        scaleMaximum = maximum.takeIf { validScale },
        threshold = WarningThreshold(
            warningLow = warningLow.toDoubleOrNull()?.takeIf { it.isFinite() },
            warningHigh = warningHigh.toDoubleOrNull()?.takeIf { it.isFinite() },
            criticalLow = criticalLow.toDoubleOrNull()?.takeIf { it.isFinite() },
            criticalHigh = criticalHigh.toDoubleOrNull()?.takeIf { it.isFinite() },
        ),
        shiftLight = configuredShiftLight,
    )

    if (confirmDelete) AlertDialog(onDismissRequest = { confirmDelete = false },
        title = { Text("ลบ Widget นี้?") }, text = { Text("ลบเฉพาะ Widget นี้ ข้อมูลที่บันทึกไว้ไม่ถูกลบ และย้อนกลับได้ก่อนบันทึก") },
        confirmButton = { TextButton(onClick = { confirmDelete = false; onDelete() }) { Text("ลบ Widget") } },
        dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("ยกเลิก") } })

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.fillMaxWidth().fillMaxHeight(0.92f)) {
            Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("Widget Properties", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Black)
                Text(draft.type.presentationLabel(), style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.testTag("gauge-editor-current-type"))

                if (widget.type == DashboardWidgetType.LINE_CHART) {
                    Text("กราฟเดิมยังใช้งานได้ เลือกเกจใหม่เพื่อแปลงแล้วบันทึก",
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.testTag("legacy-chart-notice"))
                }
                if (draft.pid >= 0) {
                    SheetTitle(if (draft.type == DashboardWidgetType.LINE_CHART) "แปลงกราฟเดิมเป็นเกจ" else "รูปแบบเกจ")
                    ScrollableChips {
                        primaryGaugeTypes.forEach { candidate ->
                            val shownType = candidate in primaryGaugeTypes && presentation == candidate.primaryGaugePresentation()
                            FilterChip(
                                selected = draft.type == candidate || shownType,
                                onClick = { draft = draft.changeGaugePresentation(candidate) },
                                label = { Text(candidate.label()) },
                                modifier = Modifier.testTag("gauge-editor-type-${candidate.name}"),
                            )
                        }
                    }
                }

            }
            HorizontalDivider()
            Column(
                modifier = Modifier.weight(1f).fillMaxWidth().verticalScroll(propertiesScroll).padding(horizontal = 20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {

                if (isGauge) {
                    Text("ตัวอย่างเกจ · ค่าสาธิต", style = MaterialTheme.typography.labelMedium)
                    Box(Modifier.fillMaxWidth().height(192.dp), contentAlignment = Alignment.Center) {
                        val sampleRpm = previewRpm(preview)
                        key(presentation) {
                            Box(Modifier.fillMaxSize().testTag("gauge-editor-preview-${presentation?.name}")) {
                                DashboardWidgetView(
                                    config = preview,
                                    reading = previewReading(preview, sampleRpm),
                                    reduceMotion = true,
                                    dtcCount = null,
                                    shiftRpm = sampleRpm,
                                )
                            }
                        }
                    }
                    SectionTitle("Gauge Colors", "สีของเกจนี้เท่านั้น • เปลี่ยนสีแล้วดูตัวอย่างด้านบนก่อนบันทึก")
                    WidgetGaugeColorsPanel(draft.gaugeColors) { colors -> draft = draft.copy(gaugeColors = colors) }
                    SectionTitle("Number Appearance", "ฟอนต์ ขนาด และน้ำหนักตัวเลขใช้ร่วมกันทุกเกจ")
                    if (onOpenGaugeAppearance != null) {
                        OutlinedButton(
                            onClick = onOpenGaugeAppearance,
                            modifier = Modifier.fillMaxWidth().testTag("gauge-editor-appearance"),
                        ) { Text("จัดการฟอนต์และขนาดตัวเลขรวม") }
                    }
                }

                HorizontalDivider()
                SheetTitle("เซ็นเซอร์")
                if (draft.pid >= 0) {
                    val sourceName = DashboardDefaults.widgetCatalog.firstOrNull { it.pid == draft.pid }?.title
                        ?: "PID %02X".format(draft.pid)
                    Text("ข้อมูล: $sourceName", style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.testTag("gauge-editor-current-sensor"))
                }
                OutlinedTextField(
                    value = draft.title,
                    onValueChange = { draft = draft.copy(title = it.take(40)) },
                    label = { Text("ชื่อ Widget") },
                    supportingText = { Text("ชื่อที่แสดงบนเกจ ไม่เปลี่ยนเมื่อสลับรูปแบบ") },
                    modifier = Modifier.fillMaxWidth().testTag("gauge-editor-widget-name"),
                    singleLine = true,
                )

                if (draft.pid >= 0) {
                    SheetTitle("ข้อมูลที่แสดง")
                    ScrollableChips {
                        val sources = DashboardDefaults.widgetCatalog.filter { it.libraryGaugeType() != null }
                        val currentSource = sources.firstOrNull { it.pid == draft.pid }
                        sources.forEach { source ->
                            FilterChip(selected = source.pid == draft.pid, onClick = {
                                if (source.pid != draft.pid) {
                                    val title = if (draft.title == currentSource?.title) source.title else draft.title
                                    draft = draft.copy(pid = source.pid, unit = source.unit, title = title)
                                    scaleMin = source.scaleMinimum?.toString().orEmpty()
                                    scaleMax = source.scaleMaximum?.toString().orEmpty()
                                    warningLow = source.threshold.warningLow?.toString().orEmpty()
                                    warningHigh = source.threshold.warningHigh?.toString().orEmpty()
                                    criticalLow = source.threshold.criticalLow?.toString().orEmpty()
                                    criticalHigh = source.threshold.criticalHigh?.toString().orEmpty()
                                }
                            }, label = { Text(source.title) })
                        }
                    }
                }

                ScrollableChips {
                    UnitConverter.compatibleUnits(draft.unit).forEach { unit ->
                        FilterChip(
                            selected = draft.unit == unit,
                            onClick = {
                                val from = draft.unit
                                fun converted(text: String) =
                                    text.toDoubleOrNull()?.let { UnitConverter.convert(it, from, unit).toString() }.orEmpty()
                                scaleMin = converted(scaleMin)
                                scaleMax = converted(scaleMax)
                                warningLow = converted(warningLow)
                                warningHigh = converted(warningHigh)
                                criticalLow = converted(criticalLow)
                                criticalHigh = converted(criticalHigh)
                                draft = draft.copy(unit = unit)
                            },
                            label = { Text(unit.label().ifBlank { "ไม่มี" }) },
                        )
                    }
                }
                Text("ทศนิยม ${draft.decimals}")
                Slider(
                    value = draft.decimals.toFloat(),
                    onValueChange = { draft = draft.copy(decimals = it.roundToInt().coerceIn(0, 3)) },
                    valueRange = 0f..3f,
                    steps = 2,
                )

                SheetTitle("ขนาดและตำแหน่ง")
                Text("ตำแหน่ง X ${draft.canvasX} · Y ${draft.canvasY}")
                Text("กว้าง ${draft.canvasWidth} / ${layout.columns}")
                Slider(
                    value = draft.canvasWidth.toFloat(),
                    onValueChange = {
                        val width = it.roundToInt().coerceIn(2, layout.columns)
                        draft = draft.copy(canvasWidth = width, canvasX = draft.canvasX.coerceAtMost(layout.columns - width))
                    },
                    valueRange = 2f..layout.columns.toFloat(),
                )
                Text("สูง ${draft.canvasHeight} / ${layout.rows}")
                Slider(
                    value = draft.canvasHeight.toFloat(),
                    onValueChange = {
                        val height = it.roundToInt().coerceIn(2, layout.rows)
                        draft = draft.copy(canvasHeight = height, canvasY = draft.canvasY.coerceAtMost(layout.rows - height))
                    },
                    valueRange = 2f..layout.rows.toFloat(),
                )

                ScrollableChips {
                    FilterChip(
                        selected = draft.locked,
                        onClick = { draft = draft.copy(locked = !draft.locked) },
                        label = { Text("ล็อกตำแหน่ง") },
                    )
                    FilterChip(
                        selected = draft.showLabel,
                        onClick = { draft = draft.copy(showLabel = !draft.showLabel) },
                        label = { Text("ชื่อ") },
                    )
                    FilterChip(
                        selected = draft.showUnit,
                        onClick = { draft = draft.copy(showUnit = !draft.showUnit) },
                        label = { Text("หน่วย") },
                    )
                }

                Text("ความโปร่งใส ${(draft.opacity * 100).roundToInt()}%")
                Slider(
                    value = draft.opacity,
                    onValueChange = { draft = draft.copy(opacity = it.coerceIn(0.20f, 1f)) },
                    valueRange = 0.20f..1f,
                )

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = { draft = draft.copy(zIndex = (draft.zIndex - 1).coerceAtLeast(0)) },
                        modifier = Modifier.weight(1f),
                    ) { Text("ส่งไปหลัง") }
                    OutlinedButton(
                        onClick = { draft = draft.copy(zIndex = (draft.zIndex + 1).coerceAtMost(10_000)) },
                        modifier = Modifier.weight(1f),
                    ) { Text("นำมาหน้า") }
                }

                SheetTitle("ช่วงสเกล")
                NumberField("ค่าต่ำสุด (ว่าง = Auto)", scaleMin) { scaleMin = it }
                NumberField("ค่าสูงสุด (ว่าง = Auto)", scaleMax) { scaleMax = it }
                if (presentation == PrimaryGaugePresentation.DIGITAL) {
                    val ring = draft.digitalRing
                    if (ring == null) {
                        Text("จำนวนแถบ · อัตโนมัติ", style = MaterialTheme.typography.bodySmall)
                        OutlinedButton(onClick = { draft = draft.copy(digitalRing = DigitalRingConfig()) },
                            modifier = Modifier.testTag("gauge-editor-enable-segments")) { Text("กำหนดจำนวนแถบ") }
                    } else {
                        FilterChip(
                            selected = ring.showScaleLabels,
                            onClick = { draft = draft.copy(digitalRing = ring.copy(showScaleLabels = !ring.showScaleLabels)) },
                            label = { Text("แสดงตัวเลขสเกล") },
                            modifier = Modifier.testTag("gauge-editor-show-scale"),
                        )
                        Text("จำนวนแถบ ${ring.segmentCount}")
                        Slider(
                            value = ring.segmentCount.toFloat(),
                            onValueChange = { draft = draft.copy(digitalRing = ring.copy(segmentCount = it.roundToInt().coerceIn(12, 72))) },
                            valueRange = 12f..72f,
                            steps = 59,
                            modifier = Modifier.testTag("gauge-editor-segment-count"),
                        )
                    }
                }

                SheetTitle("การเตือน")
                NumberField("Warning ต่ำกว่า", warningLow) { warningLow = it }
                NumberField("Warning สูงกว่า", warningHigh) { warningHigh = it }
                NumberField("Critical ต่ำกว่า", criticalLow) { criticalLow = it }
                NumberField("Critical สูงกว่า", criticalHigh) { criticalHigh = it }

                if (isGauge) {
                    Row(
                        Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Column(Modifier.weight(1f)) {
                            SheetTitle("Shift Light")
                            Text("แสดงไฟบนเกจนี้ตามรอบเครื่อง (RPM) ที่ตั้งไว้", style = MaterialTheme.typography.bodySmall)
                        }
                        Switch(
                            checked = shiftEnabled,
                            onCheckedChange = { shiftEnabled = it },
                            modifier = Modifier.testTag("gauge-shift-light-toggle").semantics { contentDescription = "Shift Light" },
                        )
                    }
                    if (shiftEnabled) {
                        OutlinedTextField(
                            value = shiftStages,
                            onValueChange = { shiftStages = it },
                            label = { Text("ลำดับรอบ (RPM)") },
                            supportingText = { Text("ใส่ได้สูงสุด 12 ค่า เรียงจากต่ำไปสูง คั่นด้วยจุลภาค เช่น 4500,5000,5500") },
                            isError = !validShiftLight,
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("gauge-shift-light-stages"),
                        )
                        NumberField(
                            "รอบไฟแดง (RPM) · ไม่บังคับ",
                            shiftRedline,
                            supportingText = "ถ้าระบุ ให้ใช้ค่าเท่ากับหรือสูงกว่ารอบขั้นสุดท้าย",
                        ) { shiftRedline = it }
                        Text("ความสว่าง Shift Light ${(shiftIntensity * 100).roundToInt()}%")
                        Slider(value = shiftIntensity, onValueChange = { shiftIntensity = it })
                    }
                }

                if (widget.canDuplicateInEditor()) {
                    OutlinedButton(onClick = onDuplicate, enabled = layout.widgets.size < 64, modifier = Modifier.fillMaxWidth()) { Text("ทำสำเนา Widget") }
                }
                OutlinedButton(onClick = { confirmDelete = true }, modifier = Modifier.fillMaxWidth()) { Text("ลบ Widget") }
                TextButton(onClick = onDismiss, modifier = Modifier.fillMaxWidth()) { Text("ปิด") }
            }
            HorizontalDivider()
            Button(
                onClick = { onApply(preview) },
                enabled = draft.title.isNotBlank() && validScale && validWarnings && (!isGauge || !shiftEnabled || validShiftLight),
                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp),
            ) { Text(if (widget.type == DashboardWidgetType.LINE_CHART && isGauge) "แปลงเป็นเกจ" else "ใช้การตั้งค่า") }
        }
    }
}

@Composable
private fun SectionTitle(title: String, detail: String) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        Text(detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun SheetTitle(title: String) {
    Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
}

@Composable
private fun NumberField(label: String, value: String, supportingText: String? = null, onValueChange: (String) -> Unit) {
    OutlinedTextField(
        value = value,
        onValueChange = { input ->
            if (input.isBlank() || input.matches(Regex("-?\\d*(\\.\\d*)?"))) onValueChange(input)
        },
        label = { Text(label) },
        supportingText = if (supportingText != null) { { Text(supportingText) } } else null,
        modifier = Modifier.fillMaxWidth(),
        singleLine = true,
    )
}

@Composable
private fun ScrollableChips(content: @Composable RowScope.() -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        content = content,
    )
}

private fun createWidgetFromSource(
    source: DashboardWidgetConfig,
    type: DashboardWidgetType,
    layout: DashboardLayout,
): DashboardWidgetConfig {
    require(type in primaryGaugeTypes || (type == DashboardWidgetType.DTC_CARD && source.type == type))
    val size = when (type) {
        DashboardWidgetType.ANALOG -> 5 to 7
        DashboardWidgetType.MINI_GAUGE -> 4 to 5
        DashboardWidgetType.DIGITAL_RING -> 6 to 7
        DashboardWidgetType.SHIFT_LIGHT -> 12 to 2
        DashboardWidgetType.PROGRESS -> 6 to 3
        DashboardWidgetType.LINE_CHART -> 8 to 5
        DashboardWidgetType.DTC_CARD -> 6 to 4
        DashboardWidgetType.DIGITAL -> 4 to 4
    }
    val width = size.first.coerceAtMost(layout.columns)
    val height = size.second.coerceAtMost(layout.rows)
    val position = findOpenPosition(layout, width, height)
    val topZ = (layout.widgets.maxOfOrNull { it.zIndex } ?: -1) + 1
    return source.changeGaugePresentation(type).copy(
        id = "${source.id}-${java.util.UUID.randomUUID()}",
        canvasX = position.first,
        canvasY = position.second,
        canvasWidth = width,
        canvasHeight = height,
        zIndex = topZ.coerceAtMost(10_000),
        locked = false,
    )
}

private fun findOpenPosition(layout: DashboardLayout, width: Int, height: Int): Pair<Int, Int> {
    for (y in 0..(layout.rows - height).coerceAtLeast(0)) {
        for (x in 0..(layout.columns - width).coerceAtLeast(0)) {
            val overlaps = layout.widgets.any { widget ->
                x < widget.canvasX + widget.canvasWidth &&
                    x + width > widget.canvasX &&
                    y < widget.canvasY + widget.canvasHeight &&
                    y + height > widget.canvasY
            }
            if (!overlaps) return x to y
        }
    }
    return 0 to 0
}

private fun previewRpm(widget: DashboardWidgetConfig): Double? =
    widget.shiftLight?.takeIf { it.enabled && it.valid() }?.thresholdsRpm?.firstOrNull()

private fun previewReading(widget: DashboardWidgetConfig, sampleRpm: Double?): VehicleReading? {
    if (widget.type == DashboardWidgetType.DTC_CARD || widget.pid < 0) return null
    val minimum = widget.scaleMinimum ?: when (widget.unit) {
        DisplayUnit.RPM, DisplayUnit.KMH, DisplayUnit.MPH, DisplayUnit.PERCENT, DisplayUnit.KPA -> 0.0
        DisplayUnit.CELSIUS -> -40.0
        DisplayUnit.FAHRENHEIT -> -40.0
        DisplayUnit.VOLT -> 8.0
        DisplayUnit.BAR -> 0.0
        DisplayUnit.PSI -> -15.0
        DisplayUnit.LITER, DisplayUnit.GALLON -> 0.0
        DisplayUnit.NONE -> 0.0
    }
    val maximum = widget.scaleMaximum ?: when (widget.unit) {
        DisplayUnit.RPM -> 7_000.0
        DisplayUnit.KMH -> 200.0
        DisplayUnit.MPH -> 120.0
        DisplayUnit.CELSIUS -> 130.0
        DisplayUnit.FAHRENHEIT -> 266.0
        DisplayUnit.VOLT -> 18.0
        DisplayUnit.PERCENT -> 100.0
        DisplayUnit.KPA -> 255.0
        DisplayUnit.BAR -> 3.0
        DisplayUnit.PSI -> 30.0
        DisplayUnit.LITER -> 100.0
        DisplayUnit.GALLON -> 30.0
        DisplayUnit.NONE -> 100.0
    }
    return VehicleReading(
        pid = widget.pid,
        name = widget.title,
        value = if (widget.pid == 0x0C && sampleRpm != null) sampleRpm else minimum + (maximum - minimum) * 0.58,
        unit = widget.unit.label(),
        minimum = minimum,
        maximum = maximum,
    )
}

private fun DashboardConfig.layout(orientation: EditorOrientation): DashboardLayout =
    if (orientation == EditorOrientation.PORTRAIT) portrait else landscape

private fun DashboardConfig.withLayout(
    orientation: EditorOrientation,
    layout: DashboardLayout,
): DashboardConfig = if (orientation == EditorOrientation.PORTRAIT) copy(portrait = layout) else copy(landscape = layout)

private fun DashboardConfig.updateWidget(
    orientation: EditorOrientation,
    changed: DashboardWidgetConfig,
): DashboardConfig {
    val layout = layout(orientation)
    return withLayout(
        orientation,
        layout.copy(widgets = layout.widgets.map { if (it.id == changed.id) changed else it }),
    )
}

private fun DashboardConfig.copyOtherLayoutTo(target: EditorOrientation): DashboardConfig {
    val source = if (target == EditorOrientation.PORTRAIT) landscape else portrait
    val copiedWidgets = source.widgets.map { widget ->
        widget.copy(
            canvasX = widget.canvasX.coerceIn(0, (HUD_CANVAS_COLUMNS - widget.canvasWidth).coerceAtLeast(0)),
            canvasY = widget.canvasY.coerceIn(0, (HUD_CANVAS_ROWS - widget.canvasHeight).coerceAtLeast(0)),
        )
    }
    return withLayout(
        target,
        source.copy(
            columns = HUD_CANVAS_COLUMNS,
            rows = HUD_CANVAS_ROWS,
            widgets = copiedWidgets,
        ),
    )
}

private fun EditorOrientation.label(): String = when (this) {
    EditorOrientation.PORTRAIT -> "แนวตั้ง"
    EditorOrientation.LANDSCAPE -> "แนวนอน"
}

private fun DashboardWidgetType.label(): String = when (this) {
    DashboardWidgetType.SHIFT_LIGHT -> "Shift Light"
    DashboardWidgetType.DIGITAL -> "เกจตัวเลข"
    DashboardWidgetType.DIGITAL_RING -> "เกจตัวเลข"
    DashboardWidgetType.ANALOG -> "เกจเข็ม"
    DashboardWidgetType.MINI_GAUGE -> "เกจเข็ม"
    DashboardWidgetType.PROGRESS -> "เกจตัวเลข"
    DashboardWidgetType.LINE_CHART -> "กราฟสดเดิม"
    DashboardWidgetType.DTC_CARD -> "DTC Status"
}

private fun DisplayUnit.label(): String = when (this) {
    DisplayUnit.KMH -> "km/h"
    DisplayUnit.MPH -> "mph"
    DisplayUnit.CELSIUS -> "°C"
    DisplayUnit.FAHRENHEIT -> "°F"
    DisplayUnit.VOLT -> "V"
    DisplayUnit.PERCENT -> "%"
    DisplayUnit.KPA -> "kPa"
    DisplayUnit.BAR -> "bar"
    DisplayUnit.PSI -> "psi"
    DisplayUnit.LITER -> "L"
    DisplayUnit.GALLON -> "gal"
    DisplayUnit.RPM -> "rpm"
    DisplayUnit.NONE -> ""
}
