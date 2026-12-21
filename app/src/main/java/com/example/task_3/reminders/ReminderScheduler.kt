package com.example.task_3.reminders

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import com.example.task_3.MainActivity
import com.example.task_3.R
import com.example.task_3.data.UserPreferences
import com.example.task_3.data.local.SportsDao
import com.example.task_3.domain.TrainingReminder
import com.example.task_3.domain.dueSince
import com.example.task_3.domain.nextTrigger
import dagger.hilt.android.qualifiers.ApplicationContext
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

fun Context.canSchedulePrecisely(): Boolean =
    Build.VERSION.SDK_INT < 31 ||
        getSystemService(AlarmManager::class.java).canScheduleExactAlarms()

@Singleton
class ReminderScheduler
@Inject
constructor(
    @param:ApplicationContext private val context: Context,
    private val dao: SportsDao,
    private val preferences: UserPreferences,
) {
    private val alarms = context.getSystemService(AlarmManager::class.java)
    private val notifications = context.getSystemService(NotificationManager::class.java)
    private val lock = Mutex()

    @OptIn(ExperimentalCoroutinesApi::class)
    suspend fun observe() {
        preferences.selectedUserId
            .distinctUntilChanged()
            .flatMapLatest { id -> dao.reminders(id ?: -1).map { id to it } }
            .distinctUntilChanged()
            .collect { refresh() }
    }

    suspend fun preview(coachId: Long) =
        lock.withLock {
            if (
                dao.user(coachId)?.reminderHours != null &&
                    preferences.selectedUserId.first() == coachId
            )
                schedule(TEST, coachId, Instant.now().plusSeconds(60))
        }

    // One stable PendingIntent replaces the previous alarm after edits, transfers and deletions.
    // Read the current owner and settings again on delivery, even in a freshly started process.
    suspend fun refresh(event: Intent? = null) =
        lock.withLock {
            val id = preferences.selectedUserId.first() ?: -1
            val enabled = id > 0 && dao.user(id)?.reminderHours != null
            val rows = if (enabled) dao.reminders(id).first() else emptyList()
            val now = Instant.now()
            val zone = ZoneId.systemDefault()
            if (!enabled) {
                alarms.cancel(operation(TEST))
                notifications.cancelAll()
            } else {
                val valid = rows.filter { it.start(zone) > now }.map { it.scheduleId }.toSet()
                notifications.activeNotifications.forEach {
                    if (it.tag != TEST && it.tag !in valid) notifications.cancel(it.tag, it.id)
                }
                if (event?.getLongExtra(OWNER, -1) == id) {
                    when (event.action) {
                        TEST -> show(null)
                        DUE -> {
                            val expected =
                                Instant.ofEpochMilli(event.getLongExtra(AT, now.toEpochMilli()))
                            rows.dueSince(expected, now, zone).forEach { show(it) }
                        }
                    }
                }
            }
            val next = rows.nextTrigger(now, zone)
            if (next == null) alarms.cancel(operation(DUE)) else schedule(DUE, id, next)
        }

    private fun operation(action: String, id: Long = -1, time: Long = 0): PendingIntent {
        val intent =
            Intent(context, ReminderReceiver::class.java)
                .setAction(action)
                .putExtra(OWNER, id)
                .putExtra(AT, time)
        return PendingIntent.getBroadcast(context, 0, intent, FLAGS)
    }

    private fun schedule(action: String, id: Long, at: Instant) {
        val time = at.toEpochMilli()
        val pending = operation(action, id, time)
        if (context.canSchedulePrecisely()) {
            try {
                alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, time, pending)
                return
            } catch (_: SecurityException) {
                // Special access can be revoked between checking and setting the alarm.
            }
        }
        alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, time, pending)
    }

    private fun show(row: TrainingReminder?) {
        if (
            Build.VERSION.SDK_INT >= 33 &&
                context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) !=
                    PackageManager.PERMISSION_GRANTED
        )
            return
        notifications.createNotificationChannel(
            NotificationChannel(
                CHANNEL,
                context.getString(R.string.reminders_title),
                NotificationManager.IMPORTANCE_HIGH,
            )
        )
        val intent =
            Intent(context, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        val title: String
        val body: String
        if (row == null) {
            title = context.getString(R.string.reminders_test_title)
            body = context.getString(R.string.reminders_test_body)
        } else {
            intent.data =
                Uri.Builder()
                    .scheme("training")
                    .authority("schedule")
                    .appendPath(row.scheduleId)
                    .build()
            val local = row.start(ZoneId.systemDefault()).atZone(ZoneId.systemDefault())
            title = context.getString(R.string.reminder_title, row.sectionName, row.groupName)
            body =
                context.getString(
                    R.string.reminder_body,
                    local.format(DateTimeFormatter.ofPattern("dd.MM")),
                    local.toLocalTime().toString(),
                )
        }
        val notification =
            NotificationCompat.Builder(context, CHANNEL)
                .setSmallIcon(R.drawable.ic_training)
                .setContentTitle(title)
                .setContentText(body)
                .setAutoCancel(true)
                .setOnlyAlertOnce(true)
                .setContentIntent(PendingIntent.getActivity(context, 0, intent, FLAGS))
                .build()
        notifications.notify(row?.scheduleId ?: TEST, 1, notification)
    }

    internal companion object {
        const val FLAGS = PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        const val CHANNEL = "training_reminders"
        const val DUE = "com.example.task_3.TRAINING_DUE"
        const val TEST = "com.example.task_3.TEST_REMINDER"
        const val AT = "at"
        const val OWNER = "coach"
    }
}
