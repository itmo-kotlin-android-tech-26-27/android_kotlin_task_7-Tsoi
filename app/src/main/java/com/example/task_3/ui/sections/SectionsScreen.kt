package com.example.task_3.ui.sections

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.example.task_3.R
import com.example.task_3.domain.calculateAttendance
import com.example.task_3.ui.ActionState
import com.example.task_3.ui.SportsUiState
import com.example.task_3.ui.components.AppButton
import com.example.task_3.ui.components.AppHeader
import com.example.task_3.ui.components.AttendanceCard
import com.example.task_3.ui.components.NameEditor
import com.example.task_3.ui.components.SelectableCard
import com.example.task_3.ui.theme.AppDimens

@Composable
fun SectionsScreen(
    state: SportsUiState,
    action: ActionState,
    onQueryChange: (String) -> Unit,
    onSectionClick: (String) -> Unit,
    onAddSection: (String, String) -> Unit,
    onCoaches: () -> Unit,
    onSwitchUser: () -> Unit,
    onProfile: () -> Unit,
) {
    val user = state.user ?: return
    var adding by rememberSaveable { mutableStateOf(false) }
    val sections =
        state.sections.filter {
            it.name.contains(state.query, ignoreCase = true) ||
                it.location.contains(state.query, ignoreCase = true)
        }
    Scaffold(
        topBar = {
            Column {
                AppHeader(stringResource(R.string.sections_title), user.name, showBrand = true)
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = AppDimens.screenPadding),
                    horizontalArrangement = Arrangement.spacedBy(AppDimens.spaceSmall),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    OutlinedButton(
                        onClick = if (user.isAdmin) onSwitchUser else onProfile,
                        enabled = !action.busy,
                        modifier = Modifier.weight(1f),
                    ) {
                        Text(
                            stringResource(
                                if (user.isAdmin) R.string.switch_user else R.string.coach_profile
                            )
                        )
                    }
                    if (!user.isAdmin) {
                        TextButton(onClick = onSwitchUser, enabled = !action.busy) {
                            Text(stringResource(R.string.log_out))
                        }
                    }
                }
            }
        }
    ) { padding ->
        LazyColumn(
            Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(AppDimens.screenPadding),
            verticalArrangement = Arrangement.spacedBy(AppDimens.spaceNormal),
        ) {
            item {
                Text(
                    stringResource(if (user.isAdmin) R.string.admin_scope else R.string.coach_scope)
                )
            }
            if (user.isAdmin) {
                item {
                    AttendanceCard(
                        stringResource(R.string.total_attendance),
                        calculateAttendance(state.sections.flatMap { it.groups }),
                    )
                }
                item { AppButton(stringResource(R.string.add_section), { adding = true }) }
                item {
                    OutlinedButton(
                        onClick = onCoaches,
                        enabled = !action.busy,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(stringResource(R.string.manage_coaches))
                    }
                }
            }
            item {
                OutlinedTextField(
                    state.query,
                    onQueryChange,
                    label = { Text(stringResource(R.string.search_hint)) },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                )
            }
            items(sections, key = { it.id }) { section ->
                SelectableCard({ onSectionClick(section.id) }, false) {
                    Column(
                        Modifier.padding(AppDimens.screenPadding),
                        verticalArrangement = Arrangement.spacedBy(AppDimens.spaceSmall),
                    ) {
                        Text(section.name, style = MaterialTheme.typography.titleLarge)
                        Text(section.location)
                        Text(
                            stringResource(
                                R.string.section_counts,
                                section.groups.size,
                                section.groups.sumOf { it.athleteCount },
                            ),
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }
            }
            if (sections.isEmpty())
                item {
                    Text(
                        stringResource(
                            if (state.sections.isEmpty()) R.string.sections_empty_title
                            else R.string.search_empty_title
                        )
                    )
                    if (state.query.isNotEmpty())
                        TextButton(onClick = { onQueryChange("") }) {
                            Text(stringResource(R.string.search_clear))
                        }
                    if (!user.isAdmin && state.sections.isEmpty())
                        Text(stringResource(R.string.ask_admin_section))
                }
        }
    }
    if (adding)
        NameEditor(
            stringResource(R.string.add_section),
            action,
            { adding = false },
            onAddSection,
            includeLocation = true,
        )
}
