package com.nowtuneup.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

/** Opaque ARGB remains the persisted format. RGB is only the editing representation. */
internal data class PickerRgb(val red: Int, val green: Int, val blue: Int) {
    fun toArgb(): Long = 0xFF000000L or
        (red.coerceIn(0, 255).toLong() shl 16) or
        (green.coerceIn(0, 255).toLong() shl 8) or blue.coerceIn(0, 255).toLong()

    companion object {
        fun fromArgb(color: Long) = PickerRgb(
            ((color shr 16) and 0xFF).toInt(),
            ((color shr 8) and 0xFF).toInt(),
            (color and 0xFF).toInt(),
        )
    }
}

private val pickerPresets = listOf(
    "ดำ" to 0xFF000000L, "Graphite" to 0xFF171A20L, "เทา" to 0xFF808080L, "ขาว" to 0xFFFFFFFFL,
    "แดง" to 0xFFE53935L, "ส้ม" to 0xFFFF8A00L, "เหลือง" to 0xFFFFD54FL, "เขียว" to 0xFF22C55EL,
    "Teal" to 0xFF14B8A6L, "Cyan" to 0xFF00BCD4L, "ฟ้า" to 0xFF4F8EF7L, "น้ำเงิน" to 0xFF2563EBL,
    "ม่วง" to 0xFF8B5CF6L, "ชมพู" to 0xFFEC4899L, "ครีม" to 0xFFF5E6CBL, "น้ำตาล" to 0xFF795548L,
)

@Composable
internal fun ColorPickerSwatch(color: Long, modifier: Modifier = Modifier) {
    Surface(modifier = modifier.size(28.dp), color = Color(color),
        shape = MaterialTheme.shapes.small, border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)) {}
}

/** Reusable dialog: draft survives recreation, no write until explicit confirmation. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun RgbColorPickerDialog(
    title: String,
    initialColor: Long,
    onDismiss: () -> Unit,
    onConfirm: (Long) -> Unit,
) {
    var color by rememberSaveable(initialColor) { mutableLongStateOf(initialColor) }
    val rgb = PickerRgb.fromArgb(color)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(Modifier.fillMaxWidth().heightIn(max = 460.dp).verticalScroll(rememberScrollState())
                .testTag("rgb-picker-content"), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Column(Modifier.weight(1f)) {
                        Text("สีเดิม", style = MaterialTheme.typography.labelMedium)
                        Surface(Modifier.fillMaxWidth().height(42.dp), color = Color(initialColor),
                            shape = MaterialTheme.shapes.small, border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)) {}
                    }
                    Column(Modifier.weight(1f)) {
                        Text("สีที่เลือก", style = MaterialTheme.typography.labelMedium)
                        Surface(Modifier.fillMaxWidth().height(42.dp).testTag("rgb-picker-preview"), color = Color(color),
                            shape = MaterialTheme.shapes.small, border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)) {}
                    }
                }
                Text("สีสำเร็จรูป", style = MaterialTheme.typography.titleSmall)
                FlowRow(Modifier.selectableGroup(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    pickerPresets.forEachIndexed { index, (name, argb) ->
                        FilterChip(selected = color == argb, onClick = { color = argb },
                            label = { ColorPickerSwatch(argb) },
                            modifier = Modifier.testTag("rgb-preset-$index").semantics { contentDescription = name })
                    }
                }
                HorizontalDivider()
                Text("ปรับสี RGB", style = MaterialTheme.typography.titleSmall)
                RgbChannel("Red", "red", rgb.red) { color = rgb.copy(red = it).toArgb() }
                RgbChannel("Green", "green", rgb.green) { color = rgb.copy(green = it).toArgb() }
                RgbChannel("Blue", "blue", rgb.blue) { color = rgb.copy(blue = it).toArgb() }
                TextButton(onClick = { color = initialColor }, modifier = Modifier.testTag("rgb-picker-reset")) { Text("กลับไปสีเดิม") }
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(color) }, modifier = Modifier.testTag("rgb-picker-confirm")) { Text("ใช้สีนี้") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.testTag("rgb-picker-cancel")) { Text("ยกเลิก") }
        },
    )
}

@Composable
private fun RgbChannel(label: String, key: String, value: Int, onChange: (Int) -> Unit) {
    Column {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(label, Modifier.weight(1f))
            Text(value.toString(), style = MaterialTheme.typography.titleSmall,
                modifier = Modifier.testTag("rgb-picker-$key-value"))
        }
        Slider(value = value.toFloat(), onValueChange = { onChange(it.roundToInt().coerceIn(0, 255)) },
            valueRange = 0f..255f,
            modifier = Modifier.testTag("rgb-picker-$key").semantics { contentDescription = "$label channel 0 to 255" })
    }
}
