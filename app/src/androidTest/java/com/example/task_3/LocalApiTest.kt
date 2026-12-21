package com.example.task_3

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.task_3.data.api.LocalSportsApiServer
import com.example.task_3.domain.AttendanceEntry
import com.example.task_3.domain.ScheduledTraining
import com.example.task_3.domain.SportsGroup
import com.example.task_3.domain.SportsSection
import com.example.task_3.domain.SportsStudent
import com.example.task_3.domain.SportsUser
import com.example.task_3.domain.TrainingSession
import com.example.task_3.domain.UserRole
import fi.iki.elonen.NanoHTTPD
import java.io.IOException
import java.net.Socket
import java.net.URLEncoder
import java.time.LocalDate
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class LocalApiTest {
    private lateinit var server: LocalSportsApiServer
    private var port = 0

    @Before
    fun setUp() {
        server = LocalSportsApiServer(0)
        server.start(NanoHTTPD.SOCKET_READ_TIMEOUT, true)
        port = server.listeningPort
    }

    @After
    fun tearDown() {
        server.stop()
    }

    @Test
    fun apiRequiresSnapshotAndExportsCurrentDataWithoutPrivateFields() {
        assertEquals(503, request("/health").status)
        assertEquals(503, request("/api/v1/sections").status)
        server.updateSnapshot(listOf(section()))
        val health = request("/health")
        assertEquals(200, health.status)
        assertEquals("ready", health.json().getValue("status").jsonPrimitive.content)
        val response = request("/api/v1/sections")
        assertTrue(response.headers.lowercase().contains("application/json; charset=utf-8"))
        val sectionJson = response.json().getValue("sections").jsonArray.single().jsonObject
        assertEquals("Бокс", sectionJson.getValue("name").jsonPrimitive.content)
        val statistics = sectionJson.getValue("statistics").jsonObject
        assertEquals("1", statistics.getValue("trainingCount").jsonPrimitive.content)
        assertEquals("100.0", statistics.getValue("attendancePercent").jsonPrimitive.content)
        listOf("private-login", "Private student", "passwordHash", "passwordSalt", "students")
            .forEach { assertFalse("Private value exported: $it", response.body.contains(it)) }
        val schedule =
            request("/api/v1/schedule").json().getValue("schedule").jsonArray.single().jsonObject
        assertEquals("2026-12-10", schedule.getValue("date").jsonPrimitive.content)
        assertEquals("18:00", schedule.getValue("startTime").jsonPrimitive.content)
        assertEquals("19:00", schedule.getValue("endTime").jsonPrimitive.content)
        server.updateSnapshot(listOf(section(planned = false)))
        assertTrue(request("/api/v1/schedule").json().getValue("schedule").jsonArray.isEmpty())
        assertEquals(
            "1",
            request("/api/v1/sections")
                .json()
                .getValue("sections")
                .jsonArray
                .single()
                .jsonObject
                .getValue("statistics")
                .jsonObject
                .getValue("trainingCount")
                .jsonPrimitive
                .content,
        )
    }

    @Test
    fun coachAndStudentRoutesProvideProfilesAndPerSessionFeedback() {
        val section = section()
        val coach = section.coaches.single().copy(achievements = "Мастер спорта\nЧемпион")
        server.updateSnapshot(
            listOf(section),
            listOf(coach, SportsUser(1, "Admin", UserRole.ADMIN)),
        )
        val coaches = request("/api/v1/coaches")
        assertFalse(coaches.body.contains("private-login"))
        assertFalse(coaches.body.contains("Admin"))
        assertEquals(2, request("/api/v1/coaches/2").json().getValue("achievements").jsonArray.size)
        assertEquals(400, request("/api/v1/coaches/abc").status)
        assertEquals(404, request("/api/v1/coaches/2/photo").status)
        assertEquals(404, request("/api/v1/students/missing").status)
        assertEquals(405, request("/api/v1/students/student/attendance", "POST").status)
        assertEquals(
            "student",
            request("/api/v1/students/student").json().getValue("id").jsonPrimitive.content,
        )
        assertTrue(request("/api/v1/students").body.contains("Private student"))
        val attendance = request("/api/v1/students/student/attendance").json()
        assertEquals("100", attendance.getValue("attendancePercent").jsonPrimitive.content)
        assertTrue(request("/api/v1/trainings").body.contains("training"))
        assertTrue(request("/api/v1/trainings/training/attendance").body.contains("Хороший темп"))
        assertTrue(request("/api/v1/students/student/feedback").body.contains("Хороший темп"))
        server.updateSnapshot(emptyList())
        assertEquals(404, request("/api/v1/students/student/attendance").status)
    }

    @Test
    fun mockUsesYandexContractAndDistinguishesEmptyAndErrors() {
        val city = URLEncoder.encode("Санкт-Петербург", "UTF-8")
        val response = request("/v1/?apikey=mock&geocode=$city&lang=ru_RU&format=json")
        assertEquals(200, response.status)
        assertTrue(response.headers.contains("yandex-geocoder-contract"))
        val collection =
            response
                .json()
                .getValue("response")
                .jsonObject
                .getValue("GeoObjectCollection")
                .jsonObject
        val geoObject =
            collection
                .getValue("featureMember")
                .jsonArray
                .single()
                .jsonObject
                .getValue("GeoObject")
                .jsonObject
        assertEquals(
            "30.3141 59.9386",
            geoObject.getValue("Point").jsonObject.getValue("pos").jsonPrimitive.content,
        )
        val empty = request("/v1/?apikey=mock&geocode=unknown&lang=ru_RU&format=json")
        assertEquals(200, empty.status)
        assertTrue(
            empty
                .json()
                .getValue("response")
                .jsonObject
                .getValue("GeoObjectCollection")
                .jsonObject
                .getValue("featureMember")
                .jsonArray
                .isEmpty()
        )
        assertEquals(400, request("/v1/?apikey=mock&lang=ru_RU&format=json").status)
        assertEquals(403, request("/v1/?apikey=bad&geocode=$city&lang=ru_RU&format=json").status)
        assertEquals(400, request("/v1/?apikey=mock&geocode=$city&lang=ru_RU&format=xml").status)
    }

    @Test
    fun writeMethodsAndUnknownRoutesCannotChangeSnapshot() {
        server.updateSnapshot(listOf(section()))
        val before = request("/api/v1/schedule").body
        listOf("POST", "PUT", "PATCH", "DELETE").forEach {
            val response = request("/api/v1/schedule", it)
            assertEquals(405, response.status)
            assertTrue(response.headers.contains("Allow: GET", ignoreCase = true))
        }
        assertEquals(404, request("/missing").status)
        assertEquals(before, request("/api/v1/schedule").body)
    }

    @Test
    fun stoppingServerClosesItsPort() {
        assertEquals(503, request("/health").status)
        server.stop()
        try {
            Socket("127.0.0.1", port).use { fail("Stopped server still accepts connections") }
        } catch (_: IOException) {
            // Connection refusal proves the listener is closed.
        }
    }

    private fun request(path: String, method: String = "GET"): HttpReply =
        Socket("127.0.0.1", port).use { socket ->
            socket.soTimeout = 5_000
            socket
                .getOutputStream()
                .write(
                    "$method $path HTTP/1.1\r\nHost: localhost\r\nConnection: close\r\nContent-Length: 0\r\n\r\n"
                        .toByteArray(Charsets.UTF_8)
                )
            val response = socket.getInputStream().bufferedReader(Charsets.UTF_8).readText()
            val headers = response.substringBefore("\r\n\r\n")
            HttpReply(
                headers.lineSequence().first().split(' ')[1].toInt(),
                headers,
                response.substringAfter("\r\n\r\n"),
            )
        }

    private data class HttpReply(val status: Int, val headers: String, val body: String) {
        fun json() = Json.parseToJsonElement(body).jsonObject
    }

    private fun section(planned: Boolean = true): SportsSection {
        val date = LocalDate.of(2026, 12, 10)
        val coach = SportsUser(2, "Тренер", UserRole.COACH, "private-login")
        val group =
            SportsGroup(
                "group",
                "Группа",
                coach.id,
                coach.name,
                listOf(SportsStudent("student", "Private student", date.minusDays(1), null)),
                listOf(
                    TrainingSession(
                        "training",
                        date,
                        listOf(AttendanceEntry("student", "Private student", true, "Хороший темп")),
                    )
                ),
                if (planned) listOf(ScheduledTraining("plan", date, 18 * 60, 19 * 60))
                else emptyList(),
            )
        return SportsSection("section", "Бокс", "Зал", listOf(group), listOf(coach))
    }
}
