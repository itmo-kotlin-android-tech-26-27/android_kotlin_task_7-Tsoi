package com.example.task_3.ui.group

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.example.task_3.R
import com.example.task_3.domain.SportsGroup
import com.example.task_3.domain.SportsUser
import com.example.task_3.domain.calculateAttendance
import com.example.task_3.ui.ActionState
import com.example.task_3.ui.components.AppButton
import com.example.task_3.ui.components.AppHeader
import com.example.task_3.ui.components.AttendanceCard
import com.example.task_3.ui.components.DeleteConfirmation
import com.example.task_3.ui.components.MetricTile
import com.example.task_3.ui.components.NameEditor
import com.example.task_3.ui.theme.AppDimens
import com.example.task_3.ui.users.CoachSelectionDialog
import java.time.LocalDate
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.first

@Composable
fun GroupScreen(
    group: SportsGroup,
    sectionName: String,
    canEdit: Boolean,
    canAssignCoach: Boolean,
    coaches: List<SportsUser>,
    action: ActionState,
    onBack: () -> Unit,
    onHome: () -> Unit,
    onAddStudent: (String) -> Unit,
    onRemoveStudent: (String) -> Unit,
    onDeleteGroup: () -> Unit,
    onSaveAttendance: (LocalDate, Set<String>, Map<String, String>) -> Unit,
    onDeleteTraining: (String) -> Unit,
    onChangeCoach: (Long) -> Unit,
    onAddSchedule: (LocalDate, Int, Int) -> Unit,
    onUpdateSchedule: (String, LocalDate, Int, Int) -> Unit,
    onDeleteSchedule: (String) -> Unit,
    onLocation: (() -> Unit)? = null,
    focusSchedule: String? = null,
) {
    var studentId by rememberSaveable(group.id) { mutableStateOf<String?>(null) }
    group.students.firstOrNull { it.id == studentId }?.let { student ->
        androidx.activity.compose.BackHandler { studentId = null }
        StudentScreen(student, group, sectionName) { studentId = null }
        return
    }
    var adding by rememberSaveable { mutableStateOf(false) }
    var deleting by rememberSaveable { mutableStateOf(false) }
    var assigning by rememberSaveable { mutableStateOf(false) }
    var removingStudent by rememberSaveable { mutableStateOf<String?>(null) }
    var removingTraining by rememberSaveable { mutableStateOf<String?>(null) }
    var addingSchedule by rememberSaveable { mutableStateOf(false) }
    var editingSchedule by rememberSaveable { mutableStateOf<String?>(null) }
    var removingSchedule by rememberSaveable { mutableStateOf<String?>(null) }
    var selectedDay by rememberSaveable { mutableLongStateOf(LocalDate.now().toEpochDay()) }
    val selectedDate = LocalDate.ofEpochDay(selectedDay)
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    var journalItemIndex = 0
    var firstPlanIndex = 0
    androidx.compose.runtime.LaunchedEffect(focusSchedule) {
        val index = group.schedule.indexOfFirst { it.id == focusSchedule }
        if (index >= 0) {
            androidx.compose.runtime.snapshotFlow { listState.layoutInfo.totalItemsCount }
                .first { it > 0 }
            listState.scrollToItem(firstPlanIndex + index)
        }
    }
    Scaffold(topBar = { AppHeader(group.name, sectionName, onBack = onBack) }) { padding ->
        LazyColumn(
            Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(AppDimens.screenPadding),
            verticalArrangement = Arrangement.spacedBy(AppDimens.spaceNormal),
            state = listState,
        ) {
            val countedItems = CountingListScope(this)
            with(countedItems) {
                item { Text(stringResource(R.string.coach_format, group.coachName)) }
                if (canAssignCoach)
                    item {
                        OutlinedButton(onClick = { assigning = true }, enabled = !action.busy) {
                            Text(stringResource(R.string.change_coach))
                        }
                    }
                item {
                    AttendanceCard(
                        stringResource(R.string.group_attendance),
                        calculateAttendance(group),
                    )
                }
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(AppDimens.spaceMedium)) {
                        MetricTile(
                            group.athleteCount,
                            stringResource(R.string.athletes_label),
                            Modifier.weight(1f),
                        )
                        MetricTile(
                            group.trainingCount,
                            stringResource(R.string.trainings_label),
                            Modifier.weight(1f),
                        )
                    }
                }
                item {
                    Text(
                        stringResource(R.string.attendance_explanation),
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
                item {
                    Text(
                        stringResource(R.string.schedule_title),
                        style = MaterialTheme.typography.titleLarge,
                    )
                }
                item {
                    Text(
                        stringResource(R.string.schedule_description),
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
                if (canEdit) {
                    item {
                        OutlinedButton(
                            onClick = { addingSchedule = true },
                            enabled = !action.busy,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(stringResource(R.string.add_schedule))
                        }
                    }
                }
                if (onLocation != null) {
                    item {
                        OutlinedButton(onClick = onLocation, modifier = Modifier.fillMaxWidth()) {
                            Text(stringResource(R.string.location_button))
                        }
                    }
                }
                firstPlanIndex = itemCount
                items(group.schedule, key = { "schedule:${it.id}" }) { schedule ->
                    ScheduleCard(
                        schedule,
                        canEdit,
                        action,
                        { editingSchedule = schedule.id },
                        { removingSchedule = schedule.id },
                        {
                            selectedDay = schedule.date.toEpochDay()
                            scope.launch { listState.animateScrollToItem(journalItemIndex) }
                        },
                    )
                }
                if (group.schedule.isEmpty()) item { Text(stringResource(R.string.schedule_empty)) }
                item {
                    Text(
                        stringResource(R.string.students_title),
                        style = MaterialTheme.typography.titleLarge,
                    )
                }
                if (canEdit)
                    item { AppButton(stringResource(R.string.add_student), { adding = true }) }
                items(group.activeStudents, key = { it.id }) { student ->
                    Row {
                        TextButton({ studentId = student.id }, Modifier.weight(1f)) {
                            Text(student.name, Modifier.fillMaxWidth())
                        }
                        if (canEdit)
                            TextButton(
                                onClick = { removingStudent = student.id },
                                enabled = !action.busy,
                            ) {
                                Text(stringResource(R.string.remove_student))
                            }
                    }
                }
                if (group.activeStudents.isEmpty())
                    item { Text(stringResource(R.string.students_empty)) }
                journalItemIndex = itemCount
                item(key = JOURNAL_KEY) {
                    AttendanceEditor(
                        group,
                        selectedDate,
                        canEdit,
                        action,
                        { selectedDay = it.toEpochDay() },
                        { present, feedback -> onSaveAttendance(selectedDate, present, feedback) },
                        { removingTraining = it },
                    )
                }
                item {
                    Text(
                        stringResource(R.string.history_title),
                        style = MaterialTheme.typography.titleLarge,
                    )
                }
                items(group.trainings, key = { it.id }) { training ->
                    OutlinedButton(
                        onClick = {
                            selectedDay = training.date.toEpochDay()
                            scope.launch { listState.animateScrollToItem(journalItemIndex) }
                        },
                        enabled = !action.busy,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            stringResource(
                                R.string.training_history_format,
                                training.date.displayDate(),
                                training.entries.count { it.present },
                                training.entries.size,
                            )
                        )
                    }
                }
                if (group.trainings.isEmpty()) item { Text(stringResource(R.string.no_trainings)) }
                if (canEdit)
                    item {
                        TextButton(onClick = { deleting = true }, enabled = !action.busy) {
                            Text(stringResource(R.string.delete_group))
                        }
                    }
                item { AppButton(stringResource(R.string.home), onHome) }
            }
        }
    }
    if (assigning)
        CoachSelectionDialog(
            stringResource(R.string.change_coach),
            coaches,
            action,
            { assigning = false },
            { _, coachId -> onChangeCoach(coachId) },
        )
    if (adding)
        NameEditor(
            stringResource(R.string.add_student),
            action,
            { adding = false },
            { name, _ -> onAddStudent(name) },
        )
    if (deleting)
        DeleteConfirmation(
            stringResource(R.string.delete_group),
            stringResource(R.string.delete_group_warning),
            action,
            { deleting = false },
            onDeleteGroup,
        )
    removingStudent?.let { id ->
        DeleteConfirmation(
            stringResource(R.string.remove_student),
            stringResource(R.string.remove_student_warning),
            action,
            { removingStudent = null },
            { onRemoveStudent(id) },
        )
    }
    removingTraining?.let { id ->
        DeleteConfirmation(
            stringResource(R.string.delete_training),
            stringResource(R.string.delete_training_warning),
            action,
            { removingTraining = null },
            { onDeleteTraining(id) },
        )
    }
    if (addingSchedule) {
        ScheduleEditor(
            null,
            action,
            { addingSchedule = false },
            onAddSchedule,
        )
    }
    editingSchedule?.let { id ->
        group.schedule
            .firstOrNull { it.id == id }
            ?.let { schedule ->
                ScheduleEditor(
                    schedule,
                    action,
                    { editingSchedule = null },
                    { date, start, end -> onUpdateSchedule(id, date, start, end) },
                )
            }
    }
    removingSchedule?.let { id ->
        DeleteConfirmation(
            stringResource(R.string.delete_schedule),
            stringResource(R.string.delete_schedule_warning),
            action,
            { removingSchedule = null },
            { onDeleteSchedule(id) },
        )
    }
}

private const val JOURNAL_KEY = "attendance-journal"

private class CountingListScope(private val delegate: LazyListScope) : LazyListScope by delegate {
    var itemCount = 0
        private set

    override fun item(key: Any?, contentType: Any?, content: @Composable LazyItemScope.() -> Unit) {
        delegate.item(key, contentType, content)
        itemCount++
    }

    override fun items(
        count: Int,
        key: ((Int) -> Any)?,
        contentType: (Int) -> Any?,
        itemContent: @Composable LazyItemScope.(Int) -> Unit,
    ) {
        delegate.items(count, key, contentType, itemContent)
        itemCount += count
    }
}
