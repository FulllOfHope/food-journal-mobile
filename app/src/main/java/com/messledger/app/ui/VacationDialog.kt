package com.messledger.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.messledger.app.data.VacationRange
import com.messledger.app.ui.theme.LocalMessColors
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit

private val vacationFormatter = DateTimeFormatter.ofPattern("d MMM yyyy")

/**
 * The leave pop-up. During these spans the mess is closed: no meal can be
 * logged, no rebate is spent and those days are absent from the bill.
 */
@Composable
fun VacationDialog(
    ranges: List<VacationRange>,
    initialStart: LocalDate,
    onDismiss: () -> Unit,
    onAdd: (LocalDate, LocalDate) -> Unit,
    onRemove: (VacationRange) -> Unit
) {
    var start by remember(initialStart) { mutableStateOf(initialStart) }
    var end by remember(initialStart) { mutableStateOf(initialStart) }
    var picking by remember { mutableStateOf<RangePicker?>(null) }

    val colors = LocalMessColors.current
    val dayCount = ChronoUnit.DAYS.between(start, end) + 1

    GrooveBottomSheet(
        title = "Add vacation",
        copy = "The mess is off on these dates: nothing can be logged, no rebates are used, and the days are excluded from your bill.",
        onDismiss = onDismiss,
        primaryLabel = "Close these days",
        onPrimary = {
            onAdd(start, end)
            onDismiss()
        },
        secondaryLabel = "Cancel",
        onSecondary = onDismiss
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            RangeDateField(
                label = "Leave from",
                date = start,
                onClick = { picking = RangePicker.START }
            )
            RangeDateField(
                label = "Leave until",
                date = end,
                onClick = { picking = RangePicker.END }
            )
            Text(
                text = if (dayCount == 1L) "1 day closed" else "$dayCount days closed",
                style = MaterialTheme.typography.labelMedium,
                color = colors.textSecondary
            )

            if (ranges.isNotEmpty()) {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Saved vacations",
                    style = MaterialTheme.typography.labelLarge,
                    color = colors.textPrimary
                )
                ranges.forEach { range ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = androidx.compose.ui.Alignment.CenterVertically
                    ) {
                        Text(
                            text = "${range.first.format(vacationFormatter)} – ${range.last.format(vacationFormatter)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textSecondary,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(
                            onClick = { onRemove(range) },
                            colors = ButtonDefaults.textButtonColors(contentColor = colors.accentRed)
                        ) {
                            Text("Remove")
                        }
                    }
                }
            }
        }
    }

    picking?.let { target ->
        GrooveDatePickerDialog(
            initialDate = if (target == RangePicker.START) start else end,
            onDismiss = { picking = null },
            onDateSelected = { picked ->
                when (target) {
                    RangePicker.START -> {
                        start = picked
                        if (picked.isAfter(end)) end = picked
                    }
                    RangePicker.END -> {
                        end = picked
                        if (picked.isBefore(start)) start = picked
                    }
                }
            }
        )
    }
}
