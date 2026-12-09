package com.nowtuneup.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.nowtuneup.app.domain.model.*
import com.nowtuneup.app.presentation.theme.LocalEffectiveTheme
import com.nowtuneup.app.presentation.theme.LocalGaugeAppearance

/** Edits one widget draft. The enclosing dashboard editor owns apply, undo and persistence. */
@Composable
internal fun WidgetGaugeColorsPanel(
    colors: GaugeColorScheme?,
    onChange: (GaugeColorScheme?) -> Unit,
) {
    val fallback = LocalGaugeAppearance.current.colors
    val theme = LocalEffectiveTheme.current
    val effective = colors ?: fallback
    var expanded by remember { mutableStateOf(false) }
    var target by remember { mutableStateOf<GaugeColorField?>(null) }
    var restore by remember { mutableStateOf(false) }
    val presets = remember(theme, effective) {
        GaugePalette.entries.associateWith { palette ->
            if (palette == GaugePalette.CUSTOM) effective
            else GaugeAppearanceResolver.resolve(GaugeAppearanceConfig(palette = palette), theme).colors
        }
    }
    val selected = if (colors == null) null else GaugePalette.entries
        .firstOrNull { it != GaugePalette.CUSTOM && presets[it] == colors } ?: GaugePalette.CUSTOM
    target?.let { field ->
        key(field) {
            RgbColorPickerDialog(field.title, field.read(effective),
                onDismiss = { target = null },
                onConfirm = { argb ->
                    onChange(field.write(effective, argb))
                    target = null
                })
        }
    }
    if (restore) AlertDialog(
        onDismissRequest = { restore = false },
        title = { Text("คืนค่าสีเกจนี้?") },
        text = { Text("กลับไปใช้สีเดิมก่อนกำหนดสีเฉพาะ เกจอื่นจะไม่เปลี่ยน") },
        confirmButton = { TextButton(onClick = { onChange(null); restore = false },
            modifier = Modifier.testTag("widget-color-restore-confirm")) { Text("คืนค่าสี") } },
        dismissButton = { TextButton(onClick = { restore = false }) { Text("ยกเลิก") } },
    )
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text("สีเฉพาะเกจนี้")
        PaletteChoices(selected, presets) { palette ->
            if (palette == GaugePalette.CUSTOM) expanded = true
            else onChange(presets.getValue(palette))
        }
        CustomColorsPanel(effective, expanded, { expanded = !expanded }, { target = it }, { restore = true })
    }
}
