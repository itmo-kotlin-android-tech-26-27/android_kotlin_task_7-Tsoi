package com.example.task_3.domain

import java.time.LocalDate

data class SportsStudent(
    val id: String,
    val name: String,
    val joinedOn: LocalDate,
    val leftOn: LocalDate?,
) {
    val isActive: Boolean
        get() = leftOn == null

    fun enrolledOn(date: LocalDate): Boolean =
        !date.isBefore(joinedOn) && (leftOn?.let { date.isBefore(it) } ?: true)
}

data class AttendanceEntry(
    val studentId: String,
    val studentName: String,
    val present: Boolean,
    val feedback: String = "",
)

data class TrainingSession(val id: String, val date: LocalDate, val entries: List<AttendanceEntry>)

data class ScheduledTraining(
    val id: String,
    val date: LocalDate,
    val startMinutes: Int,
    val endMinutes: Int,
)

data class SportsGroup(
    val id: String,
    val name: String,
    val coachId: Long,
    val coachName: String,
    val students: List<SportsStudent>,
    val trainings: List<TrainingSession>,
    val schedule: List<ScheduledTraining> = emptyList(),
) {
    val activeStudents: List<SportsStudent>
        get() = students.filter { it.isActive }

    val athleteCount: Int
        get() = activeStudents.size

    val trainingCount: Int
        get() = trainings.size

    val attendedVisits: Int
        get() = trainings.sumOf { session -> session.entries.count { it.present } }

    val possibleVisits: Int
        get() = trainings.sumOf { it.entries.size }
}
