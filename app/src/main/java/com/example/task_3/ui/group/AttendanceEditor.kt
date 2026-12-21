package com.example.task_3.ui.group

import android.app.DatePickerDialog
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import com.example.task_3.R
import com.example.task_3.domain.AttendanceEntry
import com.example.task_3.domain.MAX_FEEDBACK_LENGTH
import com.example.task_3.domain.SportsGroup
import com.example.task_3.ui.ActionState
import com.example.task_3.ui.components.ActionError
import com.example.task_3.ui.theme.AppDimens
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

internal fun LocalDate.displayDate(): String =
    format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM))

@Composable
fun AttendanceEditor(
    group: SportsGroup,
    date: LocalDate,
    canEdit: Boolean,
    action: ActionState,
    onDateChange: (LocalDate) -> Unit,
    onSave: (Set<String>, Map<String, String>) -> Unit,
    onDelete: (String) -> Unit,
) {
    val context = LocalContext.current
    val training = group.trainings.firstOrNull { it.date == date }
    val roster =
        training?.entries
            ?: group.students
                .filter { it.enrolledOn(date) }
                .map { AttendanceEntry(it.id, it.name, false) }
    val savedNotes = roster.associate { it.studentId to it.feedback }
    var notes by
        rememberSaveable(group.id, date.toEpochDay(), roster) { mutableStateOf(savedNotes) }
    val savedPresent = roster.filter { it.present }.map { it.studentId }
    var present by
        rememberSaveable(group.id, date.toEpochDay(), roster) { mutableStateOf(savedPresent) }
    Column(verticalArrangement = Arrangement.spacedBy(AppDimens.spaceSmall)) {
        Text(stringResource(R.string.journal_title), style = MaterialTheme.typography.titleLarge)
        OutlinedButton(
            onClick = {
                DatePickerDialog(
                        context,
                        { _, year, month, day ->
                            onDateChange(LocalDate.of(year, month + MONTH_INDEX_OFFSET, day))
                        },
                        date.year,
                        date.monthValue - MONTH_INDEX_OFFSET,
                        date.dayOfMonth,
                    )
                    .apply { datePicker.maxDate = System.currentTimeMillis() }
                    .show()
            },
            enabled = !action.busy,
        ) {
            Text(stringResource(R.string.date_format, date.displayDate()))
        }
        Text(
            stringResource(
                if (training == null) R.string.training_not_saved else R.string.training_saved
            )
        )
        if (roster.isEmpty()) Text(stringResource(R.string.empty_roster))
        roster.forEach { entry ->
            val checked = if (canEdit) entry.studentId in present else entry.present
            Row(
                Modifier.fillMaxWidth()
                    .toggleable(
                        value = checked,
                        enabled = canEdit && !action.busy,
                        role = Role.Checkbox,
                        onValueChange = { selected ->
                            present =
                                if (selected) present + entry.studentId
                                else present - entry.studentId
                        },
                    ),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Checkbox(checked, onCheckedChange = null, enabled = canEdit && !action.busy)
                Text(entry.studentName, Modifier.weight(1f))
                Text(
                    stringResource(if (checked) R.string.present else R.string.absent),
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            OutlinedTextField(
                value = notes[entry.studentId].orEmpty(),
                onValueChange = {
                    notes = notes + (entry.studentId to it.take(MAX_FEEDBACK_LENGTH))
                },
                modifier = Modifier.fillMaxWidth(),
                enabled = canEdit && !action.busy,
                label = { Text(stringResource(R.string.feedback)) },
                maxLines = 4,
            )
        }
        if (canEdit) {
            if (present.toSet() != savedPresent.toSet() || notes != savedNotes)
                Text(stringResource(R.string.unsaved_changes))
            ActionError(action)
            Button(
                onClick = { onSave(present.toSet(), notes) },
                enabled = roster.isNotEmpty() && !action.busy,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(stringResource(if (action.busy) R.string.saving else R.string.save_attendance))
            }
            if (training != null)
                TextButton(onClick = { onDelete(training.id) }, enabled = !action.busy) {
                    Text(stringResource(R.string.delete_training))
                }
        }
    }
}

private const val MONTH_INDEX_OFFSET = 1
