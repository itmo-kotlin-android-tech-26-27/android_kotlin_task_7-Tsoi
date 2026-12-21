package com.example.task_3.ui.users

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.example.task_3.R
import com.example.task_3.domain.MAX_ACHIEVEMENTS
import com.example.task_3.domain.SportsSection
import com.example.task_3.domain.SportsUser
import com.example.task_3.ui.ActionState
import com.example.task_3.ui.components.ActionError
import com.example.task_3.ui.components.AppHeader
import com.example.task_3.ui.theme.AppDimens
import java.io.File

@Composable
fun CoachProfileScreen(
    user: SportsUser,
    sections: List<SportsSection>,
    action: ActionState,
    onBack: () -> Unit,
    onPhoto: (Uri?) -> Unit,
    onSave: (String) -> Unit,
    onReminders: () -> Unit,
    onLogout: () -> Unit,
) {
    val picker =
        rememberLauncherForActivityResult(PickVisualMedia()) { uri ->
            if (uri != null) onPhoto(uri)
        }
    var editing by rememberSaveable { mutableStateOf(false) }
    Scaffold(
        topBar = { AppHeader(stringResource(R.string.coach_profile), onBack = onBack) },
        bottomBar = {
            OutlinedButton(
                onClick = onLogout,
                modifier =
                    Modifier.fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(horizontal = AppDimens.screenPadding, vertical = AppDimens.spaceSmall),
                enabled = !action.busy,
            ) {
                Text(stringResource(R.string.switch_user))
            }
        },
    ) { padding ->
        Column(
            Modifier.fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = AppDimens.screenPadding, vertical = AppDimens.spaceSmall),
            verticalArrangement = Arrangement.spacedBy(AppDimens.spaceMedium),
        ) {
            val avatar = Modifier.size(96.dp).clip(CircleShape).align(Alignment.CenterHorizontally)
            if (user.photoName == null) {
                Surface(avatar, color = MaterialTheme.colorScheme.primaryContainer) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            user.name
                                .split(" ")
                                .take(2)
                                .joinToString("") { it.take(1) }
                                .uppercase(),
                            style = MaterialTheme.typography.headlineMedium,
                        )
                    }
                }
            } else {
                AsyncImage(
                    model = File(LocalContext.current.filesDir, user.photoName),
                    contentDescription = stringResource(R.string.coach_photo),
                    modifier = avatar,
                    contentScale = ContentScale.Crop,
                )
            }
            Text(
                user.name,
                Modifier.align(Alignment.CenterHorizontally),
                style = MaterialTheme.typography.titleLarge,
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                TextButton(
                    onClick = { picker.launch(PickVisualMediaRequest(PickVisualMedia.ImageOnly)) },
                    enabled = !action.busy,
                ) {
                    Text(
                        stringResource(
                            if (user.photoName == null) R.string.choose_photo
                            else R.string.change_photo
                        )
                    )
                }
                if (user.photoName != null) {
                    TextButton({ onPhoto(null) }, enabled = !action.busy) {
                        Text(
                            stringResource(R.string.remove_photo),
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                }
            }
            OutlinedCard(Modifier.fillMaxWidth()) {
                Column(
                    Modifier.padding(AppDimens.spaceNormal),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        stringResource(R.string.achievements),
                        style = MaterialTheme.typography.titleMedium,
                    )
                    user.achievements
                        .lines()
                        .filter { it.isNotBlank() }
                        .forEach { Text("•  " + it.trim()) }
                    TextButton({ editing = true }, enabled = !action.busy) {
                        Text(
                            stringResource(
                                if (user.achievements.isBlank()) R.string.add_achievements
                                else R.string.edit_achievements
                            )
                        )
                    }
                }
            }
            OutlinedButton(onReminders, Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.reminders_title))
            }
            Text(
                stringResource(R.string.coach_sections),
                style = MaterialTheme.typography.titleMedium,
            )
            if (sections.isEmpty()) Text(stringResource(R.string.ask_admin_section))
            sections.forEach { section ->
                val names = section.groups.joinToString { it.name }
                Text(
                    section.name + " · " + names.ifEmpty { stringResource(R.string.no_groups_yet) }
                )
            }
        }
    }
    if (editing) {
        var text by rememberSaveable { mutableStateOf(user.achievements) }
        val revision = remember { action.revision }
        LaunchedEffect(action.revision) { if (action.revision != revision) editing = false }
        AlertDialog(
            onDismissRequest = { editing = false },
            title = { Text(stringResource(R.string.achievements)) },
            text = {
                Column {
                    OutlinedTextField(
                        text,
                        { text = it.take(MAX_ACHIEVEMENTS) },
                        minLines = 3,
                        maxLines = 7,
                        enabled = !action.busy,
                        supportingText = { Text(stringResource(R.string.achievements_hint)) },
                    )
                    ActionError(action)
                }
            },
            confirmButton = {
                TextButton({ onSave(text) }, enabled = !action.busy) {
                    Text(stringResource(R.string.save))
                }
            },
            dismissButton = {
                TextButton({ editing = false }) { Text(stringResource(R.string.cancel)) }
            },
        )
    }
}
