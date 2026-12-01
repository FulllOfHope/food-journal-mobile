package com.messledger.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.messledger.app.data.PaletteSettings
import com.messledger.app.ui.theme.LocalMessColors
import com.messledger.app.ui.theme.Palettes
import com.messledger.app.ui.theme.canonicalHex
import com.messledger.app.ui.theme.parseHex

/**
 * The appearance pop-up. Presets are one tap and change every colour at once;
 * custom values accept any hex string for the page and the accent ink.
 */
@Composable
fun ThemePaletteDialog(
    current: PaletteSettings,
    onDismiss: () -> Unit,
    onSelectPreset: (String) -> Unit,
    onApplyCustom: (String, String) -> Unit
) {
    val colors = LocalMessColors.current
    var backgroundText by remember { mutableStateOf(current.backgroundHex) }
    var accentText by remember { mutableStateOf(current.accentHex) }

    val backgroundValid = parseHex(backgroundText) != null
    val accentValid = parseHex(accentText) != null

    GrooveBottomSheet(
        title = "Journal colours",
        copy = "Tap a preset to recolour the whole journal, or enter any hex value for the page and the accent ink.",
        onDismiss = onDismiss,
        primaryLabel = "Use custom colours",
        onPrimary = {
            if (backgroundValid && accentValid) {
                onApplyCustom(
                    canonicalHex(backgroundText)!!,
                    canonicalHex(accentText)!!
                )
            }
        },
        secondaryLabel = "Close",
        onSecondary = onDismiss
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Palettes.all.forEach { choice ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(colors.surface)
                        .clickable {
                            onSelectPreset(choice.id)
                            onDismiss()
                        }
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(30.dp)
                            .clip(CircleShape)
                            .background(choice.light.background)
                    ) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .size(14.dp)
                                .clip(CircleShape)
                                .background(choice.swatch)
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Text(
                        text = choice.label,
                        style = MaterialTheme.typography.titleSmall,
                        color = colors.textPrimary,
                        modifier = Modifier.weight(1f)
                    )
                    if (choice.id == current.id) {
                        Text(
                            text = "Active",
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.tangerine
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "Custom hex",
                style = MaterialTheme.typography.labelLarge,
                color = colors.textPrimary
            )
            val fieldColors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = colors.borderStrong,
                unfocusedBorderColor = colors.border,
                focusedTextColor = colors.textPrimary,
                unfocusedTextColor = colors.textPrimary,
                focusedLabelColor = colors.textSecondary,
                unfocusedLabelColor = colors.textTertiary,
                focusedContainerColor = colors.surface,
                unfocusedContainerColor = colors.surface
            )
            OutlinedTextField(
                value = backgroundText,
                onValueChange = { backgroundText = it },
                label = { Text("Page colour") },
                placeholder = { Text("#F4F1EA") },
                singleLine = true,
                isError = !backgroundValid,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text),
                colors = fieldColors,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = accentText,
                onValueChange = { accentText = it },
                label = { Text("Accent colour") },
                placeholder = { Text("#C96A24") },
                singleLine = true,
                isError = !accentValid,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text),
                colors = fieldColors,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}
