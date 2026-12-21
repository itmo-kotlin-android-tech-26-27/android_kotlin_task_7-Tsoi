package com.example.task_3.data.api

import com.example.task_3.domain.SportsSection
import com.example.task_3.domain.SportsUser
import com.example.task_3.domain.historyFor
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@Serializable
internal data class CoachProfile(
    val id: Long,
    val name: String,
    val achievements: List<String>,
    val photoUrl: String?,
    val sectionIds: List<String>,
    val groupIds: List<String>,
)

@Serializable
internal data class ApiStudent(
    val id: String,
    val name: String,
    val groupId: String,
    val active: Boolean,
)

@Serializable
internal data class ApiVisit(
    val trainingId: String,
    val date: String,
    val present: Boolean,
    val feedback: String,
)

@Serializable
internal data class ApiStudentAttendance(
    val studentId: String,
    val totalTrainings: Int,
    val attended: Int,
    val missed: Int,
    val attendancePercent: Int?,
    val history: List<ApiVisit>,
)

@Serializable
internal data class ApiStudentFeedback(val studentId: String, val feedback: List<ApiVisit>)

@Serializable
internal data class ApiTraining(val id: String, val groupId: String, val date: String)

@Serializable
internal data class ApiMark(
    val studentId: String,
    val studentName: String,
    val present: Boolean,
    val feedback: String,
)

@Serializable
internal data class ApiJournal(
    val trainingId: String,
    val date: String,
    val groupId: String,
    val entries: List<ApiMark>,
)

// Explicit DTOs keep account details and private file names out of the HTTP contract.
internal class ApiDirectory(sections: List<SportsSection>, users: List<SportsUser>) {
    private val groups = sections.flatMap { it.groups }.associateBy { it.id }
    private val coaches = users.filterNot { it.isAdmin }
    private val profiles =
        coaches.associate { coach ->
            coach.id to
                CoachProfile(
                    coach.id,
                    coach.name,
                    coach.achievements.lines().map(String::trim).filter(String::isNotEmpty),
                    coach.photoName?.let { "/api/v1/coaches/" + coach.id + "/photo" },
                    sections
                        .filter { section -> section.coaches.any { it.id == coach.id } }
                        .map { it.id },
                    groups.values.filter { it.coachId == coach.id }.map { it.id },
                )
        }
    private val students =
        groups.values
            .flatMap { group ->
                group.students.map { ApiStudent(it.id, it.name, group.id, it.isActive) }
            }
            .associateBy { it.id }
    private val trainings =
        groups.values
            .flatMap { group ->
                group.trainings.map { ApiTraining(it.id, group.id, it.date.toString()) }
            }
            .associateBy { it.id }

    fun photoName(id: Long) = coaches.firstOrNull { it.id == id }?.photoName

    fun json(path: String): String? {
        val parts = path.removePrefix("/api/v1/").split('/')
        val id = parts.getOrNull(1)
        return when (path) {
            "/api/v1/coaches" -> Json.encodeToString(mapOf("coaches" to profiles.values.toList()))
            "/api/v1/students" -> Json.encodeToString(mapOf("students" to students.values.toList()))
            "/api/v1/trainings" ->
                Json.encodeToString(mapOf("trainings" to trainings.values.toList()))
            "/api/v1/coaches/$id" -> profiles[id?.toLongOrNull()]?.let { Json.encodeToString(it) }
            "/api/v1/students/$id" -> students[id]?.let { Json.encodeToString(it) }
            "/api/v1/students/$id/attendance",
            "/api/v1/students/$id/feedback" -> {
                val student = students[id] ?: return null
                val history = groups.getValue(student.groupId).historyFor(student.id)
                val visits =
                    history.visits.map {
                        ApiVisit(it.trainingId, it.date.toString(), it.present, it.feedback)
                    }
                if (parts.last() == "feedback") {
                    Json.encodeToString(
                        ApiStudentFeedback(student.id, visits.filter { it.feedback.isNotBlank() })
                    )
                } else {
                    Json.encodeToString(
                        ApiStudentAttendance(
                            student.id,
                            visits.size,
                            history.attended,
                            history.missed,
                            history.percent,
                            visits,
                        )
                    )
                }
            }
            "/api/v1/trainings/$id/attendance" -> {
                val training = trainings[id] ?: return null
                val entries =
                    groups.getValue(training.groupId).trainings.first { it.id == id }.entries
                Json.encodeToString(
                    ApiJournal(
                        training.id,
                        training.date,
                        training.groupId,
                        entries.map {
                            ApiMark(it.studentId, it.studentName, it.present, it.feedback)
                        },
                    )
                )
            }
            else -> null
        }
    }
}
