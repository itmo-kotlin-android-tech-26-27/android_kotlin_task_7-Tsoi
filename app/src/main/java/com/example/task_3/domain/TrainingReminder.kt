package com.example.task_3.domain

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit

const val MAX_REMINDER_HOURS = 168

data class TrainingReminder(
    val scheduleId: String,
    val coachId: Long,
    val sectionId: String,
    val sectionName: String,
    val groupId: String,
    val groupName: String,
    val day: Long,
    val startMinutes: Int,
    val hours: Int,
) {
    fun start(zone: ZoneId): Instant =
        LocalDate.ofEpochDay(day)
            .atTime(startMinutes / 60, startMinutes % 60)
            .atZone(zone)
            .toInstant()

    fun trigger(zone: ZoneId): Instant = start(zone).minus(hours.toLong(), ChronoUnit.HOURS)
}

// Only the earliest trigger needs a system alarm. Deliver ties together, even after a Doze delay.
fun List<TrainingReminder>.nextTrigger(now: Instant, zone: ZoneId): Instant? =
    map { it.trigger(zone) }.filter { it > now }.minOrNull()

fun List<TrainingReminder>.dueSince(expected: Instant, now: Instant, zone: ZoneId) = filter {
    it.trigger(zone) in expected..now && it.start(zone) > now
}
