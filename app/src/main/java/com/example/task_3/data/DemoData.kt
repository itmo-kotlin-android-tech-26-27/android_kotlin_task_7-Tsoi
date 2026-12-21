package com.example.task_3.data

import com.example.task_3.data.local.AttendanceEntity
import com.example.task_3.data.local.GroupEntity
import com.example.task_3.data.local.ScheduleEntity
import com.example.task_3.data.local.SectionCoachEntity
import com.example.task_3.data.local.SectionEntity
import com.example.task_3.data.local.SportsDao
import com.example.task_3.data.local.StudentEntity
import com.example.task_3.data.local.TrainingEntity
import com.example.task_3.data.local.UserEntity
import com.example.task_3.domain.UserRole
import java.time.LocalDate

internal suspend fun seedDemoData(dao: SportsDao, hasher: PasswordHasher) {
    fun demoUser(name: String, login: String, role: UserRole): UserEntity {
        val digest = hasher.create(login)
        return UserEntity(
            name = name,
            role = role,
            login = login,
            achievements = demoAchievements(login),
            passwordHash = digest.hash,
            passwordSalt = digest.salt,
        )
    }
    dao.insertUser(demoUser("Администратор", "123", UserRole.ADMIN))
    val firstCoach = dao.insertUser(demoUser("Алексей Смирнов", "111", UserRole.COACH))
    val secondCoach = dao.insertUser(demoUser("Мария Петрова", "222", UserRole.COACH))
    val today = LocalDate.now()
    val samples =
        listOf(
            DemoSection(
                "Бокс",
                "Центр · Лиговский проспект, 50",
                "Юниоры",
                firstCoach,
                listOf("Иван Соколов", "Анна Волкова", "Михаил Орлов"),
            ),
            DemoSection(
                "Дзюдо",
                "Север · проспект Просвещения, 32",
                "Начальная",
                firstCoach,
                listOf("София Морозова", "Максим Попов", "Артём Кузнецов"),
            ),
            DemoSection(
                "Плавание",
                "Юг · Московский проспект, 120",
                "Оздоровительная",
                secondCoach,
                listOf("Дарья Алексеева", "Егор Васильев", "Полина Павлова"),
            ),
        )
    samples.forEachIndexed { index, sample ->
        val sectionId = newId()
        val groupId = newId()
        dao.insertSection(
            SectionEntity(
                sectionId,
                sample.name,
                sample.location,
                System.currentTimeMillis() + index,
            )
        )
        dao.insertSectionCoach(SectionCoachEntity(sectionId, sample.coachId))
        dao.insertGroup(GroupEntity(groupId, sectionId, sample.coachId, sample.group))
        val students =
            sample.students.map {
                StudentEntity(
                    newId(),
                    groupId,
                    it,
                    today.minusDays(DEMO_ENROLLMENT_DAYS_AGO).toEpochDay(),
                )
            }
        dao.insertStudents(students)
        dao.insertSchedule(
            ScheduleEntity(
                newId(),
                groupId,
                today.plusDays(1).toEpochDay(),
                (16 + index) * 60,
                (17 + index) * 60,
            )
        )
        DEMO_TRAINING_DAYS_AGO.forEach { daysAgo ->
            val training = TrainingEntity(newId(), groupId, today.minusDays(daysAgo).toEpochDay())
            dao.insertTraining(training)
            dao.upsertAttendance(
                students.mapIndexed { studentIndex, student ->
                    val present = (studentIndex + daysAgo) % students.size != index.toLong()
                    val note =
                        when {
                            !present ->
                                "Пропуск по болезни. Повторить разминку на следующем занятии."
                            daysAgo == 1L -> "Отличный темп. Продолжить работу над техникой."
                            else -> "Хорошо выполнил комплекс упражнений."
                        }
                    AttendanceEntity(training.id, student.id, present, note)
                }
            )
        }
    }
}

private data class DemoSection(
    val name: String,
    val location: String,
    val group: String,
    val coachId: Long,
    val students: List<String>,
)

private const val DEMO_ENROLLMENT_DAYS_AGO = 30L
private val DEMO_TRAINING_DAYS_AGO = listOf(2L, 1L)

internal const val DEMO_ADMIN_PASSWORD = "123"
internal const val DEMO_COACH_PASSWORD = "111"

internal fun demoAchievements(login: String) =
    when (login) {
        "111" -> "Тренирую юниоров с 2018 года\nМастер спорта по боксу\nТренер первой категории"
        "222" -> "Обучаю плаванию с 2019 года\nМастер спорта по плаванию\nЧемпионка Санкт-Петербурга"
        else -> ""
    }
