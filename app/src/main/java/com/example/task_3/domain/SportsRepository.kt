package com.example.task_3.domain

import java.time.LocalDate
import kotlinx.coroutines.flow.Flow

interface SportsRepository {
    suspend fun initialize()

    fun observeUsers(): Flow<List<SportsUser>>

    fun observeSections(userId: Long): Flow<List<SportsSection>>

    suspend fun authenticate(login: String, password: String, role: UserRole): SportsUser

    suspend fun saveReminderHours(actorId: Long, hours: Int?)

    suspend fun saveAchievements(actorId: Long, text: String)

    suspend fun replacePhoto(actorId: Long, photoName: String?): String?

    suspend fun addSection(actorId: Long, name: String, location: String)

    suspend fun deleteSection(actorId: Long, sectionId: String)

    suspend fun addCoach(actorId: Long, name: String, login: String, password: String)

    suspend fun setSectionCoach(actorId: Long, sectionId: String, coachId: Long, assigned: Boolean)

    suspend fun changeGroupCoach(actorId: Long, groupId: String, coachId: Long)

    suspend fun addGroup(actorId: Long, sectionId: String, name: String, coachId: Long? = null)

    suspend fun deleteGroup(actorId: Long, groupId: String)

    suspend fun addStudent(actorId: Long, groupId: String, name: String)

    suspend fun removeStudent(actorId: Long, studentId: String)

    suspend fun saveAttendance(
        actorId: Long,
        groupId: String,
        date: LocalDate,
        presentIds: Set<String>,
        feedback: Map<String, String> = emptyMap(),
    )

    suspend fun deleteTraining(actorId: Long, trainingId: String)

    suspend fun addSchedule(
        actorId: Long,
        groupId: String,
        date: LocalDate,
        startMinutes: Int,
        endMinutes: Int,
    )

    suspend fun updateSchedule(
        actorId: Long,
        scheduleId: String,
        date: LocalDate,
        startMinutes: Int,
        endMinutes: Int,
    )

    suspend fun deleteSchedule(actorId: Long, scheduleId: String)
}
