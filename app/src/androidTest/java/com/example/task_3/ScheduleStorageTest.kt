package com.example.task_3

import android.content.Context
import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.task_3.data.PasswordHasher
import com.example.task_3.data.RoomSportsRepository
import com.example.task_3.data.local.GroupEntity
import com.example.task_3.data.local.MIGRATION_2_3
import com.example.task_3.data.local.MIGRATION_3_4
import com.example.task_3.data.local.SectionCoachEntity
import com.example.task_3.data.local.SectionEntity
import com.example.task_3.data.local.SportsDatabase
import com.example.task_3.data.local.StudentEntity
import com.example.task_3.data.local.UserEntity
import com.example.task_3.domain.Rule
import com.example.task_3.domain.RuleViolation
import com.example.task_3.domain.SportsGroup
import com.example.task_3.domain.UserRole
import java.time.LocalDate
import java.util.UUID
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ScheduleStorageTest {
    private lateinit var context: Context
    private lateinit var databaseName: String
    private lateinit var database: SportsDatabase
    private lateinit var repository: RoomSportsRepository
    private var adminId = 0L
    private var coachId = 0L
    private var otherCoachId = 0L

    @Before
    fun setUp() = runBlocking {
        context = InstrumentationRegistry.getInstrumentation().targetContext
        databaseName = "schedule-test-${UUID.randomUUID()}.db"
        openDatabase()
        val dao = database.sportsDao()
        adminId = dao.insertUser(testUser("admin", UserRole.ADMIN))
        coachId = dao.insertUser(testUser("coach", UserRole.COACH))
        otherCoachId = dao.insertUser(testUser("other", UserRole.COACH))
        dao.insertSection(SectionEntity(SECTION_ID, "Секция", "Зал", 0))
        dao.insertSectionCoach(SectionCoachEntity(SECTION_ID, coachId))
        dao.insertSectionCoach(SectionCoachEntity(SECTION_ID, otherCoachId))
        dao.insertGroup(GroupEntity(GROUP_ID, SECTION_ID, coachId, "Группа"))
        dao.insertStudents(
            listOf(
                StudentEntity(
                    STUDENT_ID,
                    GROUP_ID,
                    "Ученик",
                    LocalDate.now().minusDays(1).toEpochDay(),
                )
            )
        )
    }

    @After
    fun tearDown() {
        database.close()
        context.deleteDatabase(databaseName)
    }

    @Test
    fun profileAndFeedbackSurviveReopenAndCannotBeChangedByAnotherCoach() = runBlocking {
        repository.saveAchievements(coachId, "  Мастер спорта  ")
        repository.replacePhoto(coachId, "profile.jpg")
        repository.saveReminderHours(coachId, 3)
        val day = LocalDate.now()
        repository.saveAttendance(
            coachId,
            GROUP_ID,
            day,
            emptySet(),
            mapOf(STUDENT_ID to " Болел "),
        )
        expectRule(Rule.ACCESS_DENIED) {
            repository.saveAttendance(
                otherCoachId,
                GROUP_ID,
                day,
                emptySet(),
                mapOf(STUDENT_ID to "Нет"),
            )
        }
        expectRule(Rule.ACCESS_DENIED) { repository.saveAchievements(adminId, "Нельзя") }
        expectRule(Rule.STALE_DATA) {
            repository.saveAttendance(coachId, GROUP_ID, day, emptySet(), mapOf("unknown" to "Нет"))
        }
        database.close()
        openDatabase()
        val coach = repository.observeUsers().first().first { it.id == coachId }
        assertEquals("Мастер спорта", coach.achievements)
        assertEquals("profile.jpg", coach.photoName)
        assertEquals(3, coach.reminderHours)
        assertEquals("Болел", group().trainings.single().entries.single().feedback)
        repository.saveAttendance(coachId, GROUP_ID, day, setOf(STUDENT_ID))
        assertEquals("Болел", group().trainings.single().entries.single().feedback)
        repository.saveAttendance(
            coachId,
            GROUP_ID,
            day,
            setOf(STUDENT_ID),
            mapOf(STUDENT_ID to ""),
        )
        assertEquals("", group().trainings.single().entries.single().feedback)
        assertEquals("profile.jpg", repository.replacePhoto(coachId, null))
    }

    @Test
    fun remindersFollowOwnerEditsDisablingAndCascade() = runBlocking {
        val dao = database.sportsDao()
        val day = LocalDate.now().plusDays(1)
        repository.addSchedule(coachId, GROUP_ID, day, START, END)
        assertEquals(0, dao.reminders(coachId).first().size)
        repository.saveReminderHours(coachId, 2)
        val plan = dao.reminders(coachId).first().single()
        assertEquals(2, plan.hours)
        repository.updateSchedule(coachId, plan.scheduleId, day, START + 15, END)
        assertEquals(START + 15, dao.reminders(coachId).first().single().startMinutes)
        repository.saveReminderHours(otherCoachId, 5)
        repository.changeGroupCoach(adminId, GROUP_ID, otherCoachId)
        assertEquals(0, dao.reminders(coachId).first().size)
        assertEquals(5, dao.reminders(otherCoachId).first().single().hours)
        repository.saveReminderHours(otherCoachId, null)
        assertEquals(0, dao.reminders(otherCoachId).first().size)
        repository.saveReminderHours(otherCoachId, 1)
        repository.deleteGroup(adminId, GROUP_ID)
        assertEquals(0, dao.reminders(otherCoachId).first().size)
    }

    @Test
    fun schedulingUsesCurrentGroupOwnerAndAdminPermissions() = runBlocking {
        val date = LocalDate.now().plusDays(1)
        expectRule(Rule.ACCESS_DENIED) {
            repository.addSchedule(otherCoachId, GROUP_ID, date, START, END)
        }
        repository.addSchedule(adminId, GROUP_ID, date, START, END)
        val id = group().schedule.single().id
        expectRule(Rule.ACCESS_DENIED) {
            repository.updateSchedule(otherCoachId, id, date, START + 10, END)
        }
        expectRule(Rule.ACCESS_DENIED) { repository.deleteSchedule(otherCoachId, id) }
        repository.changeGroupCoach(adminId, GROUP_ID, otherCoachId)
        expectRule(Rule.ACCESS_DENIED) { repository.deleteSchedule(coachId, id) }
        repository.updateSchedule(otherCoachId, id, date, START + 10, END)
        repository.deleteSchedule(adminId, id)
        assertEquals(emptyList<Any>(), group().schedule)
    }

    @Test
    fun invalidTimesAndDuplicateDaysAreRejectedForCreateAndEdit() = runBlocking {
        val date = LocalDate.now().plusDays(1)
        listOf(-1 to END, START to 24 * 60, START to START, END to START).forEach { (start, end) ->
            expectRule(Rule.INVALID_TIME) {
                repository.addSchedule(coachId, GROUP_ID, date, start, end)
            }
        }
        repository.addSchedule(coachId, GROUP_ID, date, START, END)
        val id = group().schedule.single().id
        expectRule(Rule.SCHEDULE_EXISTS) {
            repository.addSchedule(coachId, GROUP_ID, date, START, END)
        }
        repository.updateSchedule(coachId, id, date, START + 5, END)
        expectRule(Rule.INVALID_TIME) { repository.updateSchedule(coachId, id, date, END, START) }
        repository.addSchedule(coachId, GROUP_ID, date.plusDays(1), START, END)
        expectRule(Rule.SCHEDULE_EXISTS) {
            repository.updateSchedule(coachId, id, date.plusDays(1), START, END)
        }
        assertEquals(2, group().schedule.size)
        assertEquals(START + 5, group().schedule.first().startMinutes)
    }

    @Test
    fun plansPersistAndCascadeWithoutChangingAttendanceStatistics() = runBlocking {
        repository.saveAttendance(coachId, GROUP_ID, LocalDate.now(), setOf(STUDENT_ID))
        val before = group()
        repository.addSchedule(coachId, GROUP_ID, LocalDate.now().plusDays(2), START, END)
        val scheduled = group().schedule.single()
        assertEquals(before.trainingCount, group().trainingCount)
        assertEquals(before.possibleVisits, group().possibleVisits)
        assertEquals(before.attendedVisits, group().attendedVisits)
        database.close()
        openDatabase()
        assertEquals(scheduled, group().schedule.single())
        repository.deleteGroup(adminId, GROUP_ID)
        assertNull(database.sportsDao().scheduleById(scheduled.id))
    }

    @Test
    fun migrationAddsScheduleAndPreservesExistingGroupAndJournal() = runBlocking {
        repository.saveAttendance(coachId, GROUP_ID, LocalDate.now(), setOf(STUDENT_ID))
        val before = group()
        database.close()
        context.openOrCreateDatabase(databaseName, Context.MODE_PRIVATE, null).use { sqlite ->
            restoreV3Columns(sqlite)
            sqlite.execSQL("DROP TABLE schedule")
            sqlite.version = 2
        }
        openDatabase()
        assertEquals(before, group())
        repository.addSchedule(coachId, GROUP_ID, LocalDate.now().plusDays(1), START, END)
        assertEquals(1, group().schedule.size)
    }

    @Test
    fun migrationFromThreeKeepsMarksAndScheduleAndAvoidsLoginCollisions() = runBlocking {
        repository.saveAttendance(coachId, GROUP_ID, LocalDate.now(), setOf(STUDENT_ID))
        repository.addSchedule(coachId, GROUP_ID, LocalDate.now(), START, END)
        val before = group()
        database.close()
        context.openOrCreateDatabase(databaseName, Context.MODE_PRIVATE, null).use { sqlite ->
            restoreV3Columns(sqlite)
            sqlite.execSQL("UPDATE users SET name = 'Администратор' WHERE id = 1")
            sqlite.execSQL("UPDATE users SET login = '123' WHERE id = 3")
            sqlite.execSQL(
                "UPDATE users SET login = 'coach_2', name = 'Алексей Смирнов' WHERE id = 2"
            )
            sqlite.version = 3
        }
        openDatabase()
        assertEquals(before.copy(coachName = "Алексей Смирнов"), group())
        assertEquals("111", database.sportsDao().user(coachId)?.login)
        assertEquals("admin", database.sportsDao().user(adminId)?.login)
        assertEquals("123", database.sportsDao().user(otherCoachId)?.login)
    }

    private fun restoreV3Columns(sqlite: android.database.sqlite.SQLiteDatabase) {
        // Recreate the two v3 tables without relying on DROP COLUMN (missing on older Android).
        sqlite.execSQL(
            """CREATE TABLE old_users (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
            name TEXT NOT NULL, role TEXT NOT NULL, login TEXT NOT NULL DEFAULT '',
            passwordHash TEXT NOT NULL DEFAULT '', passwordSalt TEXT NOT NULL DEFAULT '')"""
        )
        sqlite.execSQL(
            "INSERT INTO old_users SELECT id,name,role,login,passwordHash,passwordSalt FROM users"
        )
        sqlite.execSQL("DROP TABLE users")
        sqlite.execSQL("ALTER TABLE old_users RENAME TO users")
        sqlite.execSQL("CREATE UNIQUE INDEX index_users_login ON users(login)")
        sqlite.execSQL(
            """CREATE TABLE old_attendance (trainingId TEXT NOT NULL, studentId TEXT NOT NULL,
            present INTEGER NOT NULL, PRIMARY KEY(trainingId,studentId),
            FOREIGN KEY(trainingId) REFERENCES trainings(id) ON DELETE CASCADE,
            FOREIGN KEY(studentId) REFERENCES students(id) ON DELETE CASCADE)"""
        )
        sqlite.execSQL(
            "INSERT INTO old_attendance SELECT trainingId,studentId,present FROM attendance"
        )
        sqlite.execSQL("DROP TABLE attendance")
        sqlite.execSQL("ALTER TABLE old_attendance RENAME TO attendance")
        sqlite.execSQL("CREATE INDEX index_attendance_studentId ON attendance(studentId)")
    }

    private fun openDatabase() {
        database =
            Room.databaseBuilder(context, SportsDatabase::class.java, databaseName)
                .addMigrations(MIGRATION_2_3, MIGRATION_3_4)
                .build()
        repository = RoomSportsRepository(database, database.sportsDao(), PasswordHasher())
    }

    private fun testUser(login: String, role: UserRole) =
        UserEntity(name = login, role = role, login = login, passwordHash = "", passwordSalt = "")

    private suspend fun group(): SportsGroup =
        repository.observeSections(adminId).first().single().groups.single()

    private suspend fun expectRule(rule: Rule, block: suspend () -> Unit) {
        try {
            block()
            fail("Expected $rule")
        } catch (error: RuleViolation) {
            assertEquals(rule, error.rule)
        }
    }

    private companion object {
        const val SECTION_ID = "section"
        const val GROUP_ID = "group"
        const val STUDENT_ID = "student"
        const val START = 18 * 60
        const val END = 19 * 60
    }
}
