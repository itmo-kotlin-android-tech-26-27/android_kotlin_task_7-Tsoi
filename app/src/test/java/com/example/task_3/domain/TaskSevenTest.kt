package com.example.task_3.domain

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import org.junit.Assert.*
import org.junit.Test

class TaskSevenTest {
    private val zone = ZoneId.of("Europe/Moscow")
    private val day = LocalDate.of(2026, 12, 21)
    private val plan =
        TrainingReminder("a", 2, "s", "Бокс", "g", "Юниоры", day.toEpochDay(), 10 * 60, 12)

    @Test
    fun alarmCrossesMidnightAndUsesDeviceZone() {
        assertEquals(Instant.parse("2026-12-20T19:00:00Z"), plan.trigger(zone))
        assertEquals(Instant.parse("2026-12-20T22:00:00Z"), plan.trigger(ZoneId.of("UTC")))
    }

    @Test
    fun changingStartOrLeadTimeReplacesTheNextAlarm() {
        val now = plan.trigger(zone).minusSeconds(1)
        val moved = plan.copy(startMinutes = 11 * 60)
        assertEquals(plan.trigger(zone).plusSeconds(3600), listOf(moved).nextTrigger(now, zone))
        assertNull(listOf(plan.copy(hours = 24)).nextTrigger(now, zone))
        assertNull(emptyList<TrainingReminder>().nextTrigger(now, zone))
    }

    @Test
    fun simultaneousRemindersFireTogetherWithoutRepeatingOrNotifyingAfterStart() {
        val now = plan.trigger(zone)
        val rows = listOf(plan, plan.copy(scheduleId = "b"), plan.copy(scheduleId = "c", hours = 1))
        assertEquals(rows.take(2), rows.dueSince(now, now.plusSeconds(5), zone))
        assertEquals(rows.last().trigger(zone), rows.nextTrigger(now, zone))
        assertTrue(rows.dueSince(now, plan.start(zone), zone).isEmpty())
    }

    @Test
    fun historyCountsOnlyRosterEntriesAndIncludesAbsentNotes() {
        val group =
            SportsGroup(
                "g",
                "Юниоры",
                2,
                "Алексей",
                emptyList(),
                listOf(
                    TrainingSession(
                        "early",
                        day.minusDays(2),
                        listOf(AttendanceEntry("b", "Б", true)),
                    ),
                    TrainingSession(
                        "first",
                        day.minusDays(1),
                        listOf(AttendanceEntry("a", "А", true)),
                    ),
                    TrainingSession("last", day, listOf(AttendanceEntry("a", "А", false, "Болел"))),
                ),
            )
        val history = group.historyFor("a")
        assertEquals(1, history.attended)
        assertEquals(1, history.missed)
        assertEquals(50, history.percent)
        assertEquals("Болел", history.visits.first().feedback)
        assertNull(group.historyFor("new").percent)
    }

    @Test
    fun shortDemoCredentialsStillRequireThreeNonBlankCharacters() {
        validatePassword("123")
        assertEquals("test", validatedLogin(" Test "))
        for (invalid in listOf("12", "   ")) {
            assertThrows(RuleViolation::class.java) { validatePassword(invalid) }
        }
    }
}
