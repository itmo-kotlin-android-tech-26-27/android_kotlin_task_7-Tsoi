package com.example.task_3.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import androidx.room.Upsert
import com.example.task_3.domain.TrainingReminder
import kotlinx.coroutines.flow.Flow

@Dao
interface SportsDao {
    @Query(
        """SELECT p.id AS scheduleId, g.coachId, s.id AS sectionId, s.name AS sectionName,
                  g.id AS groupId, g.name AS groupName, p.date AS day, p.startMinutes,
                  u.reminderHours AS hours
           FROM schedule p JOIN sports_groups g ON g.id = p.groupId
           JOIN sections s ON s.id = g.sectionId JOIN users u ON u.id = g.coachId
           WHERE u.id = :userId AND u.role = 'COACH' AND u.reminderHours IS NOT NULL"""
    )
    fun reminders(userId: Long): Flow<List<TrainingReminder>>

    @Query("SELECT * FROM users ORDER BY role, name COLLATE NOCASE, id")
    fun observeUsers(): Flow<List<UserEntity>>

    @Transaction
    @Query("SELECT * FROM sections ORDER BY createdAt, id")
    fun observeSections(): Flow<List<SectionWithGroups>>

    @Query("SELECT COUNT(*) FROM users") suspend fun userCount(): Int

    @Query("SELECT * FROM users WHERE id = :id") suspend fun user(id: Long): UserEntity?

    @Query("SELECT * FROM users WHERE login = :login")
    suspend fun userByLogin(login: String): UserEntity?

    @Query("SELECT * FROM users WHERE passwordHash = ''")
    suspend fun usersWithoutPassword(): List<UserEntity>

    @Update suspend fun updateUser(user: UserEntity)

    @Insert suspend fun insertSectionCoach(assignment: SectionCoachEntity)

    @Query(
        "SELECT COUNT(*) FROM section_coaches WHERE sectionId = :sectionId AND coachId = :coachId"
    )
    suspend fun assignmentCount(sectionId: String, coachId: Long): Int

    @Query("SELECT COUNT(*) FROM sports_groups WHERE sectionId = :sectionId AND coachId = :coachId")
    suspend fun coachGroupCount(sectionId: String, coachId: Long): Int

    @Query("DELETE FROM section_coaches WHERE sectionId = :sectionId AND coachId = :coachId")
    suspend fun deleteSectionCoach(sectionId: String, coachId: Long)

    @Update suspend fun updateGroup(group: GroupEntity)

    @Query("SELECT * FROM sports_groups WHERE id = :id") suspend fun group(id: String): GroupEntity?

    @Query("SELECT * FROM sections WHERE id = :id") suspend fun section(id: String): SectionEntity?

    @Query("SELECT * FROM students WHERE id = :id") suspend fun student(id: String): StudentEntity?

    @Query("SELECT * FROM students WHERE groupId = :groupId")
    suspend fun students(groupId: String): List<StudentEntity>

    @Query("SELECT * FROM trainings WHERE groupId = :groupId AND date = :date")
    suspend fun training(groupId: String, date: Long): TrainingEntity?

    @Query("SELECT * FROM trainings WHERE id = :id")
    suspend fun trainingById(id: String): TrainingEntity?

    @Query("SELECT * FROM schedule WHERE groupId = :groupId AND date = :date")
    suspend fun schedule(groupId: String, date: Long): ScheduleEntity?

    @Query("SELECT * FROM schedule WHERE id = :id")
    suspend fun scheduleById(id: String): ScheduleEntity?

    @Query("SELECT * FROM attendance WHERE trainingId = :trainingId")
    suspend fun attendance(trainingId: String): List<AttendanceEntity>

    @Insert suspend fun insertUser(user: UserEntity): Long

    @Insert suspend fun insertSection(section: SectionEntity)

    @Insert suspend fun insertGroup(group: GroupEntity)

    @Insert suspend fun insertStudents(students: List<StudentEntity>)

    @Insert suspend fun insertTraining(training: TrainingEntity)

    @Insert suspend fun insertSchedule(schedule: ScheduleEntity)

    @Update suspend fun updateSchedule(schedule: ScheduleEntity)

    @Upsert suspend fun upsertAttendance(attendance: List<AttendanceEntity>)

    @Update suspend fun updateStudent(student: StudentEntity)

    @Query("DELETE FROM sections WHERE id = :id") suspend fun deleteSection(id: String)

    @Query("DELETE FROM sports_groups WHERE id = :id") suspend fun deleteGroup(id: String)

    @Query("DELETE FROM trainings WHERE id = :id") suspend fun deleteTraining(id: String)

    @Query("DELETE FROM schedule WHERE id = :id") suspend fun deleteSchedule(id: String)
}
