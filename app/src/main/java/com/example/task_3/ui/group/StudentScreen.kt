package com.example.task_3.ui.group

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.example.task_3.R
import com.example.task_3.domain.SportsGroup
import com.example.task_3.domain.SportsStudent
import com.example.task_3.domain.historyFor
import com.example.task_3.ui.components.AppHeader
import com.example.task_3.ui.components.attendanceText
import com.example.task_3.ui.theme.AppDimens

@Composable
internal fun StudentScreen(
    student: SportsStudent,
    group: SportsGroup,
    sectionName: String,
    onBack: () -> Unit,
) {
    val history = remember(group, student.id) { group.historyFor(student.id) }
    Scaffold(
        topBar = { AppHeader(student.name, "$sectionName · ${group.name}", onBack = onBack) }
    ) { padding ->
        LazyColumn(
            Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(AppDimens.screenPadding),
            verticalArrangement = Arrangement.spacedBy(AppDimens.spaceMedium),
        ) {
            item {
                Card(
                    Modifier.fillMaxWidth(),
                    colors =
                        CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.primaryContainer
                        ),
                ) {
                    Column(Modifier.padding(AppDimens.spaceNormal)) {
                        Text(stringResource(R.string.student_attendance))
                        Text(
                            attendanceText(history.percent),
                            style = MaterialTheme.typography.displayMedium,
                        )
                        Text(
                            stringResource(
                                R.string.student_visits,
                                history.attended,
                                history.visits.size,
                                history.missed,
                            )
                        )
                    }
                }
            }
            item {
                Text(
                    stringResource(R.string.student_history),
                    style = MaterialTheme.typography.titleLarge,
                )
            }
            if (history.visits.isEmpty()) item { Text(stringResource(R.string.no_trainings)) }
            items(history.visits, key = { it.trainingId }) { visit ->
                OutlinedCard(Modifier.fillMaxWidth()) {
                    Column(
                        Modifier.padding(AppDimens.spaceNormal),
                        verticalArrangement = Arrangement.spacedBy(AppDimens.spaceSmall),
                    ) {
                        Text(visit.date.displayDate(), style = MaterialTheme.typography.titleMedium)
                        Text(
                            stringResource(
                                if (visit.present) R.string.present else R.string.absent
                            ),
                            color =
                                if (visit.present) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.error,
                        )
                        if (visit.feedback.isNotBlank()) Text(visit.feedback)
                    }
                }
            }
        }
    }
}
