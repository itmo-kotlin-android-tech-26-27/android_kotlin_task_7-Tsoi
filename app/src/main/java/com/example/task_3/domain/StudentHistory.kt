package com.example.task_3.domain

import java.time.LocalDate
import kotlin.math.roundToInt

const val MAX_FEEDBACK_LENGTH = 500

data class StudentVisit(
    val trainingId: String,
    val date: LocalDate,
    val present: Boolean,
    val feedback: String,
)

data class StudentHistory(val visits: List<StudentVisit>) {
    val attended = visits.count { it.present }
    val missed = visits.size - attended
    val percent = if (visits.isEmpty()) null else (100.0 * attended / visits.size).roundToInt()
}

// Only count actual entries. A student who joined later did not miss earlier sessions.
fun SportsGroup.historyFor(studentId: String) =
    StudentHistory(
        trainings
            .mapNotNull { session ->
                session.entries
                    .firstOrNull { it.studentId == studentId }
                    ?.let { StudentVisit(session.id, session.date, it.present, it.feedback) }
            }
            .sortedByDescending { it.date }
    )
