package com.example.task_3.data

import androidx.room.withTransaction
import com.example.task_3.data.local.AttendanceEntity
import com.example.task_3.data.local.GroupEntity
import com.example.task_3.data.local.GroupWithDetails
import com.example.task_3.data.local.ScheduleEntity
import com.example.task_3.data.local.SectionCoachEntity
import com.example.task_3.data.local.SectionEntity
import com.example.task_3.data.local.SportsDao
import com.example.task_3.data.local.SportsDatabase
import com.example.task_3.data.local.StudentEntity
import com.example.task_3.data.local.TrainingEntity
import com.example.task_3.data.local.UserEntity
import com.example.task_3.domain.AttendanceEntry
import com.example.task_3.domain.MAX_ACHIEVEMENTS
import com.example.task_3.domain.MAX_FEEDBACK_LENGTH
import com.example.task_3.domain.MAX_PASSWORD_LENGTH
import com.example.task_3.domain.MAX_REMINDER_HOURS
import com.example.task_3.domain.Rule
import com.example.task_3.domain.RuleViolation
import com.example.task_3.domain.ScheduledTraining
import com.example.task_3.domain.SportsGroup
import com.example.task_3.domain.SportsRepository
import com.example.task_3.domain.SportsSection
import com.example.task_3.domain.SportsStudent
import com.example.task_3.domain.SportsUser
import com.example.task_3.domain.TrainingSession
import com.example.task_3.domain.UserRole
import com.example.task_3.domain.validatePassword
import com.example.task_3.domain.validatedLogin
import com.example.task_3.domain.validatedName
import java.time.LocalDate
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

@Singleton
class RoomSportsRepository
@Inject
constructor(
    private val database: SportsDatabase,
    private val dao: SportsDao,
    private val hasher: PasswordHasher,
) : SportsRepository {
    override suspend fun initialize() =
        database.withTransaction {
            if (dao.userCount() == 0) seedDemoData(dao, hasher)
            dao.usersWithoutPassword().forEach { user ->
                val digest =
                    hasher.create(
                        when {
                            user.login == "222" -> "222"
                            user.role == UserRole.ADMIN -> DEMO_ADMIN_PASSWORD
                            else -> DEMO_COACH_PASSWORD
                        }
                    )
                dao.updateUser(
                    user.copy(
                        passwordHash = digest.hash,
                        passwordSalt = digest.salt,
                        achievements = demoAchievements(user.login),
                    )
                )
            }
        }

    override fun observeUsers(): Flow<List<SportsUser>> =
        dao.observeUsers().map { users -> users.map { it.toDomain() } }

    override fun observeSections(userId: Long): Flow<List<SportsSection>> =
        dao.observeSections().map { sections ->
            val user = dao.user(userId) ?: throw RuleViolation(Rule.ACCESS_DENIED)
            sections
                .filter {
                    user.role == UserRole.ADMIN || it.coaches.any { coach -> coach.id == userId }
                }
                .map { row ->
                    SportsSection(
                        row.section.id,
                        row.section.name,
                        row.section.location,
                        row.groups
                            .filter { user.role == UserRole.ADMIN || it.group.coachId == userId }
                            .map { it.toDomain() }
                            .sortedBy { it.name.lowercase() },
                        row.coaches.map { it.toDomain() }.sortedBy { it.name.lowercase() },
                    )
                }
        }

    override suspend fun authenticate(login: String, password: String, role: UserRole): SportsUser {
        val normalized = login.trim().lowercase(java.util.Locale.ROOT)
        if (password.length > MAX_PASSWORD_LENGTH) throw RuleViolation(Rule.BAD_CREDENTIALS)
        val user = dao.userByLogin(normalized) ?: throw RuleViolation(Rule.BAD_CREDENTIALS)
        val valid =
            withContext(Dispatchers.Default) {
                hasher.matches(password, user.passwordHash, user.passwordSalt)
            }
        if (!valid || user.role != role) throw RuleViolation(Rule.BAD_CREDENTIALS)
        return user.toDomain()
    }

    private suspend fun coach(actorId: Long): UserEntity =
        dao.user(actorId)?.takeIf { it.role == UserRole.COACH }
            ?: throw RuleViolation(Rule.ACCESS_DENIED)

    override suspend fun saveReminderHours(actorId: Long, hours: Int?) =
        database.withTransaction {
            require(hours == null || hours in 1..MAX_REMINDER_HOURS)
            dao.updateUser(coach(actorId).copy(reminderHours = hours))
        }

    override suspend fun saveAchievements(actorId: Long, text: String) =
        database.withTransaction {
            require(text.length <= MAX_ACHIEVEMENTS)
            dao.updateUser(coach(actorId).copy(achievements = text.trim()))
        }

    override suspend fun replacePhoto(actorId: Long, photoName: String?): String? =
        database.withTransaction {
            val current = coach(actorId)
            dao.updateUser(current.copy(photoName = photoName))
            current.photoName
        }

    override suspend fun addSection(actorId: Long, name: String, location: String) =
        database.withTransaction {
            requireAdmin(actorId)
            dao.insertSection(
                SectionEntity(
                    newId(),
                    validatedName(name),
                    validatedName(location),
                    System.currentTimeMillis(),
                )
            )
        }

    override suspend fun deleteSection(actorId: Long, sectionId: String) =
        database.withTransaction {
            requireAdmin(actorId)
            dao.deleteSection(sectionId)
        }

    override suspend fun addCoach(actorId: Long, name: String, login: String, password: String) {
        database.withTransaction {
            requireAdmin(actorId)
            val normalized = validatedLogin(login)
            validatePassword(password)
            val normalizedName = validatedName(name)
            if (dao.userByLogin(normalized) != null) throw RuleViolation(Rule.LOGIN_TAKEN)
            val digest = hasher.create(password)
            dao.insertUser(
                UserEntity(
                    name = normalizedName,
                    role = UserRole.COACH,
                    login = normalized,
                    passwordHash = digest.hash,
                    passwordSalt = digest.salt,
                )
            )
        }
    }

    override suspend fun setSectionCoach(
        actorId: Long,
        sectionId: String,
        coachId: Long,
        assigned: Boolean,
    ) =
        database.withTransaction {
            requireAdmin(actorId)
            if (dao.section(sectionId) == null) throw RuleViolation(Rule.STALE_DATA)
            if (dao.user(coachId)?.role != UserRole.COACH) throw RuleViolation(Rule.ACCESS_DENIED)
            if (assigned) {
                if (dao.assignmentCount(sectionId, coachId) == 0)
                    dao.insertSectionCoach(SectionCoachEntity(sectionId, coachId))
            } else {
                if (dao.coachGroupCount(sectionId, coachId) > 0)
                    throw RuleViolation(Rule.ASSIGNMENT_IN_USE)
                dao.deleteSectionCoach(sectionId, coachId)
            }
        }

    override suspend fun changeGroupCoach(actorId: Long, groupId: String, coachId: Long) =
        database.withTransaction {
            requireAdmin(actorId)
            val group = dao.group(groupId) ?: throw RuleViolation(Rule.STALE_DATA)
            requireAssignment(group.sectionId, coachId)
            dao.updateGroup(group.copy(coachId = coachId))
        }

    override suspend fun addGroup(actorId: Long, sectionId: String, name: String, coachId: Long?) =
        database.withTransaction {
            val actor = dao.user(actorId) ?: throw RuleViolation(Rule.ACCESS_DENIED)
            if (dao.section(sectionId) == null) throw RuleViolation(Rule.STALE_DATA)
            val responsibleId =
                if (actor.role == UserRole.ADMIN)
                    coachId ?: throw RuleViolation(Rule.COACH_NOT_ASSIGNED)
                else
                    actor.id.also {
                        if (coachId != null && coachId != actor.id)
                            throw RuleViolation(Rule.ACCESS_DENIED)
                    }
            requireAssignment(sectionId, responsibleId)
            dao.insertGroup(GroupEntity(newId(), sectionId, responsibleId, validatedName(name)))
        }

    override suspend fun deleteGroup(actorId: Long, groupId: String) =
        database.withTransaction {
            requireGroupManager(actorId, groupId)
            dao.deleteGroup(groupId)
        }

    override suspend fun addStudent(actorId: Long, groupId: String, name: String) =
        database.withTransaction {
            requireGroupManager(actorId, groupId)
            dao.insertStudents(
                listOf(
                    StudentEntity(
                        newId(),
                        groupId,
                        validatedName(name),
                        LocalDate.now().toEpochDay(),
                    )
                )
            )
        }

    override suspend fun removeStudent(actorId: Long, studentId: String) =
        database.withTransaction {
            val student = dao.student(studentId) ?: throw RuleViolation(Rule.STALE_DATA)
            requireGroupManager(actorId, student.groupId)
            dao.updateStudent(student.copy(leftOn = LocalDate.now().toEpochDay()))
        }

    override suspend fun saveAttendance(
        actorId: Long,
        groupId: String,
        date: LocalDate,
        presentIds: Set<String>,
        feedback: Map<String, String>,
    ) =
        database.withTransaction {
            requireGroupManager(actorId, groupId)
            if (date.isAfter(LocalDate.now())) throw RuleViolation(Rule.INVALID_DATE)
            val existing = dao.training(groupId, date.toEpochDay())
            val previous =
                existing?.let { dao.attendance(it.id).associateBy { row -> row.studentId } }
            val roster =
                if (previous != null) {
                    previous.keys
                } else {
                    dao.students(groupId)
                        .filter {
                            it.joinedOn <= date.toEpochDay() &&
                                (it.leftOn?.let { end -> date.toEpochDay() < end } ?: true)
                        }
                        .map { it.id }
                        .toSet()
                }
            if (roster.isEmpty()) throw RuleViolation(Rule.EMPTY_ROSTER)
            if (!roster.containsAll(presentIds) || !roster.containsAll(feedback.keys))
                throw RuleViolation(Rule.STALE_DATA)
            require(feedback.values.all { it.length <= MAX_FEEDBACK_LENGTH })
            val training =
                existing
                    ?: TrainingEntity(newId(), groupId, date.toEpochDay()).also {
                        dao.insertTraining(it)
                    }
            dao.upsertAttendance(
                roster.map { id ->
                    val note = feedback[id]?.trim() ?: previous?.get(id)?.feedback.orEmpty()
                    AttendanceEntity(training.id, id, id in presentIds, note)
                }
            )
        }

    override suspend fun deleteTraining(actorId: Long, trainingId: String) =
        database.withTransaction {
            val training = dao.trainingById(trainingId) ?: throw RuleViolation(Rule.STALE_DATA)
            requireGroupManager(actorId, training.groupId)
            dao.deleteTraining(trainingId)
        }

    override suspend fun addSchedule(
        actorId: Long,
        groupId: String,
        date: LocalDate,
        startMinutes: Int,
        endMinutes: Int,
    ) =
        database.withTransaction {
            requireGroupManager(actorId, groupId)
            validateSchedule(groupId, date, startMinutes, endMinutes)
            dao.insertSchedule(
                ScheduleEntity(newId(), groupId, date.toEpochDay(), startMinutes, endMinutes)
            )
        }

    override suspend fun updateSchedule(
        actorId: Long,
        scheduleId: String,
        date: LocalDate,
        startMinutes: Int,
        endMinutes: Int,
    ) =
        database.withTransaction {
            val schedule = dao.scheduleById(scheduleId) ?: throw RuleViolation(Rule.STALE_DATA)
            requireGroupManager(actorId, schedule.groupId)
            validateSchedule(schedule.groupId, date, startMinutes, endMinutes, scheduleId)
            dao.updateSchedule(
                schedule.copy(
                    date = date.toEpochDay(),
                    startMinutes = startMinutes,
                    endMinutes = endMinutes,
                )
            )
        }

    override suspend fun deleteSchedule(actorId: Long, scheduleId: String) =
        database.withTransaction {
            val schedule = dao.scheduleById(scheduleId) ?: throw RuleViolation(Rule.STALE_DATA)
            requireGroupManager(actorId, schedule.groupId)
            dao.deleteSchedule(scheduleId)
        }

    private suspend fun validateSchedule(
        groupId: String,
        date: LocalDate,
        startMinutes: Int,
        endMinutes: Int,
        existingId: String? = null,
    ) {
        if (
            startMinutes !in 0 until MINUTES_PER_DAY ||
                endMinutes !in 0 until MINUTES_PER_DAY ||
                endMinutes <= startMinutes
        )
            throw RuleViolation(Rule.INVALID_TIME)
        val duplicate = dao.schedule(groupId, date.toEpochDay())
        if (duplicate != null && duplicate.id != existingId)
            throw RuleViolation(Rule.SCHEDULE_EXISTS)
    }

    private suspend fun requireAdmin(actorId: Long) {
        if (dao.user(actorId)?.role != UserRole.ADMIN) throw RuleViolation(Rule.ACCESS_DENIED)
    }

    private suspend fun requireGroupManager(actorId: Long, groupId: String) {
        val group = dao.group(groupId) ?: throw RuleViolation(Rule.STALE_DATA)
        val actor = dao.user(actorId) ?: throw RuleViolation(Rule.ACCESS_DENIED)
        if (actor.role != UserRole.ADMIN && group.coachId != actorId) {
            throw RuleViolation(Rule.ACCESS_DENIED)
        }
        if (actor.role == UserRole.COACH) requireAssignment(group.sectionId, actorId)
    }

    private suspend fun requireAssignment(sectionId: String, coachId: Long) {
        if (
            dao.user(coachId)?.role != UserRole.COACH ||
                dao.assignmentCount(sectionId, coachId) == 0
        ) {
            throw RuleViolation(Rule.COACH_NOT_ASSIGNED)
        }
    }
}

private fun UserEntity.toDomain() =
    SportsUser(id, name, role, login, achievements, photoName, reminderHours)

private fun GroupWithDetails.toDomain(): SportsGroup {
    val studentNames = students.associate { it.id to it.name }
    return SportsGroup(
        group.id,
        group.name,
        coach.id,
        coach.name,
        students
            .map {
                SportsStudent(
                    it.id,
                    it.name,
                    LocalDate.ofEpochDay(it.joinedOn),
                    it.leftOn?.let(LocalDate::ofEpochDay),
                )
            }
            .sortedBy { it.name.lowercase() },
        trainings
            .map { row ->
                TrainingSession(
                    row.training.id,
                    LocalDate.ofEpochDay(row.training.date),
                    row.attendance
                        .map {
                            AttendanceEntry(
                                it.studentId,
                                studentNames.getValue(it.studentId),
                                it.present,
                                it.feedback,
                            )
                        }
                        .sortedBy { it.studentName.lowercase() },
                )
            }
            .sortedByDescending { it.date },
        schedule
            .map {
                ScheduledTraining(
                    it.id,
                    LocalDate.ofEpochDay(it.date),
                    it.startMinutes,
                    it.endMinutes,
                )
            }
            .sortedWith(compareBy<ScheduledTraining> { it.date }.thenBy { it.startMinutes }),
    )
}

internal fun newId(): String = UUID.randomUUID().toString()

private const val MINUTES_PER_DAY = 24 * 60
