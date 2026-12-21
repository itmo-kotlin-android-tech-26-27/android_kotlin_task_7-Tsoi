package com.example.task_3.ui.users

import android.Manifest
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.core.net.toUri
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.example.task_3.R
import com.example.task_3.domain.MAX_REMINDER_HOURS
import com.example.task_3.reminders.canSchedulePrecisely
import com.example.task_3.ui.ActionState
import com.example.task_3.ui.components.AppHeader
import com.example.task_3.ui.theme.AppDimens

private fun Context.canNotify() =
    getSystemService(NotificationManager::class.java).areNotificationsEnabled()

@Composable
fun ReminderScreen(
    hours: Int?,
    action: ActionState,
    onBack: () -> Unit,
    onSave: (Int?) -> Unit,
    onTest: () -> Unit,
) {
    val context = LocalContext.current
    var granted by remember { mutableStateOf(context.canNotify()) }
    var precise by remember { mutableStateOf(context.canSchedulePrecisely()) }
    var value by rememberSaveable(hours) { mutableStateOf((hours ?: 2).toString()) }
    var testRequested by rememberSaveable { mutableStateOf(false) }
    val permission =
        rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { allowed ->
            granted = allowed
            if (allowed && hours == null) onSave(2)
        }
    LifecycleResumeEffect(Unit) {
        granted = context.canNotify()
        precise = context.canSchedulePrecisely()
        onPauseOrDispose {}
    }
    Scaffold(topBar = { AppHeader(stringResource(R.string.reminders_title), onBack = onBack) }) {
        padding ->
        Column(
            Modifier.fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(AppDimens.screenPadding),
            verticalArrangement = Arrangement.spacedBy(AppDimens.spaceMedium),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    stringResource(R.string.reminders_enabled),
                    Modifier.weight(1f),
                    style = MaterialTheme.typography.titleMedium,
                )
                Switch(
                    checked = hours != null,
                    enabled = !action.busy,
                    onCheckedChange = { enabled ->
                        testRequested = false
                        when {
                            !enabled -> onSave(null)
                            granted -> onSave(2)
                            Build.VERSION.SDK_INT >= 33 ->
                                permission.launch(Manifest.permission.POST_NOTIFICATIONS)
                            else -> context.openNotificationSettings()
                        }
                    },
                )
            }
            Text(
                stringResource(R.string.reminders_hint),
                style = MaterialTheme.typography.bodyMedium,
            )
            if (!granted) {
                Text(stringResource(R.string.reminders_blocked))
                TextButton({ context.openNotificationSettings() }) {
                    Text(stringResource(R.string.reminders_settings))
                }
            }
            if (hours != null) {
                Text(
                    stringResource(R.string.reminders_before, hours),
                    style = MaterialTheme.typography.titleLarge,
                )
                listOf(1, 2, 3, 6, 12, 24).chunked(3).forEach { choices ->
                    Row(horizontalArrangement = Arrangement.spacedBy(AppDimens.spaceSmall)) {
                        choices.forEach { option ->
                            FilterChip(
                                selected = hours == option,
                                onClick = {
                                    value = option.toString()
                                    onSave(option)
                                },
                                label = {
                                    Text(stringResource(R.string.reminders_hours_short, option))
                                },
                                modifier = Modifier.weight(1f),
                                enabled = !action.busy,
                            )
                        }
                    }
                }
                val custom = value.toIntOrNull()?.takeIf { it in 1..MAX_REMINDER_HOURS }
                OutlinedTextField(
                    value,
                    { value = it.filter(Char::isDigit).take(3) },
                    label = { Text(stringResource(R.string.reminders_hours)) },
                    singleLine = true,
                    isError = custom == null,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth(),
                )
                if (custom != hours) {
                    Button(
                        { if (custom != null) onSave(custom) },
                        enabled = custom != null && !action.busy,
                    ) {
                        Text(stringResource(R.string.save))
                    }
                }
                if (!precise && Build.VERSION.SDK_INT >= 31) {
                    Text(stringResource(R.string.reminders_delay))
                    val request =
                        Intent(
                            Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,
                            ("package:" + context.packageName).toUri(),
                        )
                    TextButton({ context.startActivity(request) }) {
                        Text(stringResource(R.string.reminders_exact))
                    }
                }
                if (granted) {
                    OutlinedButton(
                        {
                            onTest()
                            testRequested = true
                        },
                        Modifier.fillMaxWidth(),
                        enabled = !action.busy,
                    ) {
                        Text(stringResource(R.string.reminders_test))
                    }
                    if (testRequested && !action.busy && action.error == null)
                        Text(stringResource(R.string.reminders_test_sent))
                }
            }
        }
    }
}

private fun Context.openNotificationSettings() {
    startActivity(
        Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
            .putExtra(Settings.EXTRA_APP_PACKAGE, packageName)
    )
}
