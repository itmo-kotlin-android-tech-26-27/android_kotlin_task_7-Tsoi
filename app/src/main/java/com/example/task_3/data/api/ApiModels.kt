package com.example.task_3.data.api

import com.example.task_3.domain.SportsGroup
import com.example.task_3.domain.SportsSection
import com.example.task_3.domain.calculateAttendance
import java.time.LocalTime
import java.time.ZoneId
import kotlinx.serialization.Serializable

object LocalApiConfig {
    const val HOST = "127.0.0.1"
    const val PORT = 8080
    val timezone: String
        get() = ZoneId.systemDefault().id

    const val BASE_URL = "http://$HOST:$PORT"
}

@Serializable data class ApiHealth(val status: String, val mockGeocoder: Boolean = true)

@Serializable data class ApiError(val statusCode: Int, val error: String, val message: String)

@Serializable data class ApiCoach(val id: Long, val name: String)

@Serializable
data class ApiStatistics(
    val athleteCount: Int,
    val trainingCount: Int,
    val attendedVisits: Int,
    val possibleVisits: Int,
    val attendancePercent: Double?,
)

@Serializable
data class ApiGroup(
    val id: String,
    val name: String,
    val coach: ApiCoach,
    val statistics: ApiStatistics,
    val scheduleCount: Int,
)

@Serializable
data class ApiSection(
    val id: String,
    val name: String,
    val location: String,
    val coaches: List<ApiCoach>,
    val statistics: ApiStatistics,
    val groups: List<ApiGroup>,
)

@Serializable data class ApiSections(val sections: List<ApiSection>)

@Serializable
data class ApiScheduledTraining(
    val id: String,
    val sectionId: String,
    val sectionName: String,
    val groupId: String,
    val groupName: String,
    val coachId: Long,
    val coachName: String,
    val date: String,
    val startTime: String,
    val endTime: String,
)

@Serializable
data class ApiSchedule(
    val timezone: String = LocalApiConfig.timezone,
    val schedule: List<ApiScheduledTraining>,
)

internal fun List<SportsSection>.toApiSections(): ApiSections =
    ApiSections(
        map { section ->
            ApiSection(
                id = section.id,
                name = section.name,
                location = section.location,
                coaches = section.coaches.map { ApiCoach(it.id, it.name) },
                statistics = section.groups.toApiStatistics(),
                groups =
                    section.groups.map { group ->
                        ApiGroup(
                            id = group.id,
                            name = group.name,
                            coach = ApiCoach(group.coachId, group.coachName),
                            statistics = listOf(group).toApiStatistics(),
                            scheduleCount = group.schedule.size,
                        )
                    },
            )
        }
    )

internal fun List<SportsSection>.toApiSchedule(): ApiSchedule =
    ApiSchedule(
        schedule =
            flatMap { section ->
                    section.groups.flatMap { group ->
                        group.schedule.map { scheduled ->
                            ApiScheduledTraining(
                                id = scheduled.id,
                                sectionId = section.id,
                                sectionName = section.name,
                                groupId = group.id,
                                groupName = group.name,
                                coachId = group.coachId,
                                coachName = group.coachName,
                                date = scheduled.date.toString(),
                                startTime =
                                    LocalTime.ofSecondOfDay(
                                            scheduled.startMinutes * SECONDS_PER_MINUTE
                                        )
                                        .toString(),
                                endTime =
                                    LocalTime.ofSecondOfDay(
                                            scheduled.endMinutes * SECONDS_PER_MINUTE
                                        )
                                        .toString(),
                            )
                        }
                    }
                }
                .sortedWith(
                    compareBy(
                        ApiScheduledTraining::date,
                        ApiScheduledTraining::startTime,
                        ApiScheduledTraining::groupId,
                    )
                )
    )

private fun List<SportsGroup>.toApiStatistics(): ApiStatistics {
    val totals = calculateAttendance(this)
    return ApiStatistics(
        athleteCount = totals.athleteCount,
        trainingCount = sumOf { it.trainingCount },
        attendedVisits = totals.attendedVisits,
        possibleVisits = totals.possibleVisits,
        attendancePercent = totals.percent?.toDouble(),
    )
}

private const val SECONDS_PER_MINUTE = 60L
