package com.example.task_3.data.api

import android.util.Log
import com.example.task_3.data.CoachPhotos
import com.example.task_3.domain.SportsSection
import com.example.task_3.domain.SportsUser
import fi.iki.elonen.NanoHTTPD
import java.io.ByteArrayInputStream
import java.util.concurrent.atomic.AtomicReference
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/**
 * The HTTP thread reads an immutable snapshot. Room is collected by ApiViewModel, never blocked
 * here.
 */
class LocalSportsApiServer(
    port: Int = LocalApiConfig.PORT,
    private val photos: CoachPhotos? = null,
) : NanoHTTPD(LocalApiConfig.HOST, port) {
    private val snapshot = AtomicReference<EncodedSnapshot?>(null)

    fun updateSnapshot(
        sections: List<SportsSection>,
        users: List<SportsUser> = sections.flatMap { it.coaches }.distinctBy { it.id },
    ): ApiSnapshotSummary {
        val schedule = sections.toApiSchedule()
        snapshot.set(
            EncodedSnapshot(
                sections = API_JSON.encodeToString(sections.toApiSections()),
                schedule = API_JSON.encodeToString(schedule),
                directory = ApiDirectory(sections, users),
            )
        )
        return ApiSnapshotSummary(sections.size, schedule.schedule.size)
    }

    override fun serve(session: IHTTPSession): Response {
        val path = session.uri
        val knownPath = path in ROUTES || DIRECTORY.matches(path)
        if (!knownPath) return error(Response.Status.NOT_FOUND, "Not Found", "Unknown endpoint")
        if (session.method != Method.GET) {
            return error(
                    Response.Status.METHOD_NOT_ALLOWED,
                    "Method Not Allowed",
                    "Only GET is supported",
                )
                .apply { addHeader("Allow", "GET") }
        }
        return try {
            when (path) {
                "/health" -> {
                    val ready = snapshot.get() != null
                    jsonResponse(
                        if (ready) Response.Status.OK else Response.Status.SERVICE_UNAVAILABLE,
                        API_JSON.encodeToString(ApiHealth(if (ready) "ready" else "starting")),
                    )
                }
                "/api/v1/sections",
                "/api/v1/schedule" -> {
                    val current = snapshot.get()
                    if (current == null) {
                        error(
                            Response.Status.SERVICE_UNAVAILABLE,
                            "Service Unavailable",
                            "Room snapshot is not ready",
                        )
                    } else {
                        jsonResponse(
                            Response.Status.OK,
                            if (path == "/api/v1/sections") current.sections else current.schedule,
                        )
                    }
                }
                "/v1",
                "/v1/" ->
                    geocode(session.parameters.mapValues { it.value.firstOrNull().orEmpty() })
                        .apply { addHeader("X-Mock-Service", MockYandexGeocoder.SERVICE_HEADER) }
                else -> directoryResponse(path)
            }
        } catch (failure: Exception) {
            Log.e(LOG_TAG, "Cannot serve local API", failure)
            error(Response.Status.INTERNAL_ERROR, "Internal Server Error", "Unable to read data")
        }
    }

    private fun directoryResponse(path: String): Response {
        val data =
            snapshot.get()?.directory
                ?: return error(
                    Response.Status.SERVICE_UNAVAILABLE,
                    "Service Unavailable",
                    "Room snapshot is not ready",
                )
        val id = path.removePrefix("/api/v1/").split('/').getOrNull(1)
        if (
            id != null &&
                (id.isBlank() ||
                    (path.startsWith("/api/v1/coaches/") && (id.toLongOrNull() ?: 0) <= 0))
        ) {
            return error(Response.Status.BAD_REQUEST, "Bad Request", "Invalid identifier")
        }
        if (path.endsWith("/photo") && id != null) {
            val name = data.photoName(id.toLong())
            val file = name?.let { photos?.file(it) }
            if (file != null && file.isFile) {
                val bytes = file.readBytes()
                return newFixedLengthResponse(
                        Response.Status.OK,
                        "image/jpeg",
                        ByteArrayInputStream(bytes),
                        bytes.size.toLong(),
                    )
                    .apply { addHeader("Cache-Control", "no-store") }
            }
        } else {
            data.json(path)?.let {
                return jsonResponse(Response.Status.OK, it)
            }
        }
        return error(Response.Status.NOT_FOUND, "Not Found", "Resource not found")
    }

    private fun geocode(parameters: Map<String, String>): Response {
        val key = parameters["apikey"]
        if (key.isNullOrBlank())
            return error(Response.Status.BAD_REQUEST, "Bad Request", "Missing apikey")
        if (key != MockYandexGeocoder.KEY)
            return error(Response.Status.FORBIDDEN, "Forbidden", "Invalid apikey")
        val query = parameters["geocode"]
        if (query.isNullOrBlank())
            return error(
                Response.Status.BAD_REQUEST,
                "Bad Request",
                "Parameter geocode must not be empty",
            )
        if (parameters["format"] != "json")
            return error(
                Response.Status.BAD_REQUEST,
                "Bad Request",
                "This mock supports format=json only",
            )
        if (parameters["lang"] != "ru_RU")
            return error(
                Response.Status.BAD_REQUEST,
                "Bad Request",
                "This mock supports lang=ru_RU only",
            )
        return jsonResponse(Response.Status.OK, MockYandexGeocoder.response(query).toString())
    }

    private fun error(status: Response.Status, title: String, message: String): Response =
        jsonResponse(
            status,
            API_JSON.encodeToString(ApiError(status.requestStatus, title, message)),
        )

    private fun jsonResponse(status: Response.Status, text: String): Response {
        val bytes = text.toByteArray(Charsets.UTF_8)
        return newFixedLengthResponse(
                status,
                JSON_MIME,
                ByteArrayInputStream(bytes),
                bytes.size.toLong(),
            )
            .apply { addHeader("Cache-Control", "no-store") }
    }

    private data class EncodedSnapshot(
        val sections: String,
        val schedule: String,
        val directory: ApiDirectory,
    )

    private companion object {
        const val LOG_TAG = "LocalSportsApiServer"
        const val JSON_MIME = "application/json; charset=utf-8"
        val DIRECTORY =
            Regex(
                "/api/v1/(coaches(/[^/]*(/photo)?)?|students(/[^/]*(/(attendance|feedback))?)?|trainings(/[^/]*/attendance)?)"
            )
        val ROUTES = setOf("/health", "/api/v1/sections", "/api/v1/schedule", "/v1", "/v1/")
        val API_JSON = Json {
            encodeDefaults = true
            prettyPrint = true
        }
    }
}

data class ApiSnapshotSummary(val sectionCount: Int, val scheduleCount: Int)

class LocalApiServerFactory(
    private val port: Int = LocalApiConfig.PORT,
    private val photos: CoachPhotos? = null,
) {
    fun create(): LocalSportsApiServer = LocalSportsApiServer(port, photos)
}
