package com.example.task_3

import android.content.Context
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.task_3.data.PasswordHasher
import com.example.task_3.data.RoomSportsRepository
import com.example.task_3.data.UserPreferences
import com.example.task_3.data.local.MIGRATION_1_2
import com.example.task_3.data.local.MIGRATION_2_3
import com.example.task_3.data.local.MIGRATION_3_4
import com.example.task_3.data.local.SportsDatabase
import com.example.task_3.domain.Rule
import com.example.task_3.domain.RuleViolation
import com.example.task_3.domain.SportsGroup
import com.example.task_3.domain.SportsUser
import com.example.task_3.domain.UserRole
import java.io.File
import java.time.LocalDate
import java.util.UUID
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class StorageTest {
    private lateinit var context: Context
    private lateinit var database: SportsDatabase
    private lateinit var repository: RoomSportsRepository
    private lateinit var databaseName: String
    private lateinit var admin: SportsUser
    private lateinit var coach: SportsUser

    @Before
    fun setUp() = runBlocking {
        context = InstrumentationRegistry.getInstrumentation().targetContext
        databaseName = "storage-test-${UUID.randomUUID()}.db"
        openDatabase()
        repository.initialize()
        val users = repository.observeUsers().first()
        admin = users.first { it.isAdmin }
        coach = users.first { !it.isAdmin }
    }

    @After
    fun tearDown() {
        database.close()
        context.deleteDatabase(databaseName)
    }

    @Test
    fun sectionsSurviveDatabaseReopeningAndStayDeleted() = runBlocking {
        repository.addSection(admin.id, "Новая секция", "Новый адрес")
        val created =
            repository.observeSections(admin.id).first().first { it.name == "Новая секция" }
        database.close()
        openDatabase()
        assertTrue(repository.observeSections(admin.id).first().any { it.id == created.id })
        repository.deleteSection(admin.id, created.id)
        repository.observeSections(admin.id).first().forEach {
            repository.deleteSection(admin.id, it.id)
        }
        database.close()
        openDatabase()
        repository.initialize()
        assertTrue(repository.observeSections(admin.id).first().isEmpty())
    }

    @Test
    fun rolesAreCheckedInsideRepository() = runBlocking {
        expectRule(Rule.ACCESS_DENIED) { repository.addSection(coach.id, "Запрещено", "Адрес") }
        val allGroups = repository.observeSections(admin.id).first().flatMap { it.groups }
        val foreignGroup = allGroups.first { it.coachId != coach.id }
        expectRule(Rule.ACCESS_DENIED) {
            repository.addStudent(coach.id, foreignGroup.id, "Чужой ученик")
        }
        repository.addStudent(admin.id, foreignGroup.id, "Ученик администратора")
        assertTrue(
            repository
                .observeSections(admin.id)
                .first()
                .flatMap { it.groups }
                .first { it.id == foreignGroup.id }
                .students
                .any { it.name == "Ученик администратора" }
        )
        assertTrue(
            repository
                .observeSections(coach.id)
                .first()
                .flatMap { it.groups }
                .all { it.coachId == coach.id }
        )
    }

    @Test
    fun savedRosterDoesNotChangeWhenStudentJoinsOrLeaves() = runBlocking {
        val initial = ownGroup()
        val date = LocalDate.now()
        repository.saveAttendance(coach.id, initial.id, date, setOf(initial.students.first().id))
        repository.addStudent(coach.id, initial.id, "Новый ученик")
        val afterAdding = ownGroup(initial.id)
        val todayTraining = afterAdding.trainings.first { it.date == date }
        assertEquals(initial.students.size, todayTraining.entries.size)
        assertEquals(initial.students.size + 1, afterAdding.athleteCount)
        repository.removeStudent(coach.id, initial.students.first().id)
        repository.saveAttendance(coach.id, initial.id, date, emptySet())
        val updated = ownGroup(initial.id).trainings.first { it.date == date }
        assertEquals(todayTraining.id, updated.id)
        assertEquals(initial.students.size, updated.entries.size)
        assertTrue(updated.entries.none { it.present })
    }

    @Test
    fun trainingDeletionCascadesAndFutureDatesAreRejected() = runBlocking {
        val group = ownGroup()
        expectRule(Rule.INVALID_DATE) {
            repository.saveAttendance(coach.id, group.id, LocalDate.now().plusDays(1), emptySet())
        }
        val training = group.trainings.first()
        repository.deleteTraining(coach.id, training.id)
        assertFalse(ownGroup(group.id).trainings.any { it.id == training.id })
        assertTrue(database.sportsDao().attendance(training.id).isEmpty())
    }

    @Test
    fun sectionDeletionCascadesThroughAllRelatedTables() = runBlocking {
        val section = repository.observeSections(admin.id).first().first()
        val group = section.groups.first()
        repository.deleteSection(admin.id, section.id)
        assertEquals(null, database.sportsDao().group(group.id))
        assertTrue(database.sportsDao().students(group.id).isEmpty())
        group.trainings.forEach {
            assertEquals(null, database.sportsDao().trainingById(it.id))
            assertTrue(database.sportsDao().attendance(it.id).isEmpty())
        }
    }

    @Test
    fun selectedUserSurvivesPreferencesReopening() = runBlocking {
        val preferencesFile =
            File(context.cacheDir, "preferences-test-${UUID.randomUUID()}.preferences_pb")
        val firstJob = Job()
        val firstPreferences =
            UserPreferences(
                PreferenceDataStoreFactory.create(
                    scope = CoroutineScope(Dispatchers.IO + firstJob),
                    produceFile = { preferencesFile },
                )
            )
        try {
            firstPreferences.selectUser(coach.id)
            assertEquals(coach.id, firstPreferences.selectedUserId.first())
        } finally {
            firstJob.cancelAndJoin()
        }
        val secondJob = Job()
        try {
            val reopened =
                UserPreferences(
                    PreferenceDataStoreFactory.create(
                        scope = CoroutineScope(Dispatchers.IO + secondJob),
                        produceFile = { preferencesFile },
                    )
                )
            assertEquals(coach.id, reopened.selectedUserId.first())
        } finally {
            secondJob.cancelAndJoin()
            preferencesFile.delete()
        }
    }

    @Test
    fun loginChecksPasswordAndRoleAndStoresOnlyHashes() = runBlocking {
        assertEquals(admin.id, repository.authenticate(" 123 ", "123", UserRole.ADMIN).id)
        expectRule(Rule.BAD_CREDENTIALS) {
            repository.authenticate("123", "wrong-password", UserRole.ADMIN)
        }
        expectRule(Rule.BAD_CREDENTIALS) {
            repository.authenticate("123", "123", UserRole.COACH)
        }
        assertEquals(coach.id, repository.authenticate("111", "111", UserRole.COACH).id)
        assertEquals("222", repository.authenticate("222", "222", UserRole.COACH).login)
        repository.addCoach(admin.id, "Новый тренер", "new.coach", "444")
        val created = repository.authenticate("NEW.COACH", "444", UserRole.COACH)
        val stored = database.sportsDao().user(created.id)
        assertTrue(
            stored != null &&
                stored.passwordHash != "444" &&
                stored.passwordSalt.isNotEmpty()
        )
        expectRule(Rule.LOGIN_TAKEN) {
            repository.addCoach(admin.id, "Повтор", "New.Coach", "444")
        }
    }

    @Test
    fun coachOnlyCreatesOwnGroupsInAssignedSections() = runBlocking {
        repository.addSection(admin.id, "Без назначения", "Площадка")
        val section =
            repository.observeSections(admin.id).first().first { it.name == "Без назначения" }
        assertTrue(repository.observeSections(coach.id).first().none { it.id == section.id })
        expectRule(Rule.COACH_NOT_ASSIGNED) { repository.addGroup(coach.id, section.id, "Группа") }
        expectRule(Rule.ACCESS_DENIED) {
            repository.setSectionCoach(coach.id, section.id, coach.id, true)
        }
        repository.setSectionCoach(admin.id, section.id, coach.id, true)
        repository.addGroup(coach.id, section.id, "Своя группа")
        val otherCoach =
            repository.observeUsers().first().first { !it.isAdmin && it.id != coach.id }
        expectRule(Rule.ACCESS_DENIED) {
            repository.addGroup(coach.id, section.id, "Чужая группа", otherCoach.id)
        }
        repository.addGroup(admin.id, section.id, "Группа администратора", coach.id)
        assertEquals(
            2,
            repository.observeSections(coach.id).first().first { it.id == section.id }.groups.size,
        )
    }

    @Test
    fun adminReassignsGroupWithoutLosingItsJournal() = runBlocking {
        val section =
            repository.observeSections(admin.id).first().first {
                it.groups.any { group -> group.coachId == coach.id }
            }
        val group = section.groups.first { it.coachId == coach.id }
        val otherCoach =
            repository.observeUsers().first().first { !it.isAdmin && it.id != coach.id }
        expectRule(Rule.ASSIGNMENT_IN_USE) {
            repository.setSectionCoach(admin.id, section.id, coach.id, false)
        }
        repository.setSectionCoach(admin.id, section.id, otherCoach.id, true)
        expectRule(Rule.ACCESS_DENIED) {
            repository.changeGroupCoach(coach.id, group.id, otherCoach.id)
        }
        repository.changeGroupCoach(admin.id, group.id, otherCoach.id)
        repository.setSectionCoach(admin.id, section.id, coach.id, false)
        val transferred =
            repository
                .observeSections(otherCoach.id)
                .first()
                .flatMap { it.groups }
                .first { it.id == group.id }
        assertEquals(group.trainings, transferred.trainings)
        assertEquals(group.students, transferred.students)
        assertTrue(repository.observeSections(coach.id).first().none { it.id == section.id })
        expectRule(Rule.ACCESS_DENIED) { repository.addStudent(coach.id, group.id, "Нет доступа") }
    }

    private fun openDatabase() {
        database =
            Room.databaseBuilder(context, SportsDatabase::class.java, databaseName)
                .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4)
                .build()
        repository = RoomSportsRepository(database, database.sportsDao(), PasswordHasher())
    }

    private suspend fun ownGroup(id: String? = null): SportsGroup =
        repository
            .observeSections(coach.id)
            .first()
            .flatMap { it.groups }
            .first { id == null || it.id == id }

    private suspend fun expectRule(rule: Rule, block: suspend () -> Unit) {
        try {
            block()
            fail("Expected $rule")
        } catch (error: RuleViolation) {
            assertEquals(rule, error.rule)
        }
    }
}
