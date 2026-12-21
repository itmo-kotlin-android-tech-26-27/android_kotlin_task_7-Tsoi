package com.example.task_3.data.local

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.example.task_3.domain.UserRole

@Entity(tableName = "users", indices = [Index(value = ["login"], unique = true)])
data class UserEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val role: UserRole,
    @ColumnInfo(defaultValue = "''") val login: String,
    @ColumnInfo(defaultValue = "''") val passwordHash: String,
    @ColumnInfo(defaultValue = "''") val passwordSalt: String,
    @ColumnInfo(defaultValue = "''") val achievements: String = "",
    val photoName: String? = null,
    val reminderHours: Int? = null,
)

@Entity(
    tableName = "section_coaches",
    primaryKeys = ["sectionId", "coachId"],
    foreignKeys =
        [
            ForeignKey(
                entity = SectionEntity::class,
                parentColumns = ["id"],
                childColumns = ["sectionId"],
                onDelete = ForeignKey.CASCADE,
            ),
            ForeignKey(
                entity = UserEntity::class,
                parentColumns = ["id"],
                childColumns = ["coachId"],
                onDelete = ForeignKey.CASCADE,
            ),
        ],
    indices = [Index("coachId")],
)
data class SectionCoachEntity(val sectionId: String, val coachId: Long)

@Entity(tableName = "sections")
data class SectionEntity(
    @PrimaryKey val id: String,
    val name: String,
    val location: String,
    val createdAt: Long,
)

@Entity(
    tableName = "sports_groups",
    foreignKeys =
        [
            ForeignKey(
                entity = SectionEntity::class,
                parentColumns = ["id"],
                childColumns = ["sectionId"],
                onDelete = ForeignKey.CASCADE,
            ),
            ForeignKey(
                entity = UserEntity::class,
                parentColumns = ["id"],
                childColumns = ["coachId"],
                onDelete = ForeignKey.RESTRICT,
            ),
        ],
    indices = [Index("sectionId"), Index("coachId")],
)
data class GroupEntity(
    @PrimaryKey val id: String,
    val sectionId: String,
    val coachId: Long,
    val name: String,
)

@Entity(
    tableName = "students",
    foreignKeys =
        [
            ForeignKey(
                entity = GroupEntity::class,
                parentColumns = ["id"],
                childColumns = ["groupId"],
                onDelete = ForeignKey.CASCADE,
            )
        ],
    indices = [Index("groupId")],
)
data class StudentEntity(
    @PrimaryKey val id: String,
    val groupId: String,
    val name: String,
    val joinedOn: Long,
    val leftOn: Long? = null,
)

@Entity(
    tableName = "trainings",
    foreignKeys =
        [
            ForeignKey(
                entity = GroupEntity::class,
                parentColumns = ["id"],
                childColumns = ["groupId"],
                onDelete = ForeignKey.CASCADE,
            )
        ],
    indices = [Index(value = ["groupId", "date"], unique = true)],
)
data class TrainingEntity(@PrimaryKey val id: String, val groupId: String, val date: Long)

@Entity(
    tableName = "schedule",
    foreignKeys =
        [
            ForeignKey(
                entity = GroupEntity::class,
                parentColumns = ["id"],
                childColumns = ["groupId"],
                onDelete = ForeignKey.CASCADE,
            )
        ],
    indices = [Index(value = ["groupId", "date"], unique = true)],
)
data class ScheduleEntity(
    @PrimaryKey val id: String,
    val groupId: String,
    val date: Long,
    val startMinutes: Int,
    val endMinutes: Int,
)

@Entity(
    tableName = "attendance",
    primaryKeys = ["trainingId", "studentId"],
    foreignKeys =
        [
            ForeignKey(
                entity = TrainingEntity::class,
                parentColumns = ["id"],
                childColumns = ["trainingId"],
                onDelete = ForeignKey.CASCADE,
            ),
            ForeignKey(
                entity = StudentEntity::class,
                parentColumns = ["id"],
                childColumns = ["studentId"],
                onDelete = ForeignKey.CASCADE,
            ),
        ],
    indices = [Index("studentId")],
)
data class AttendanceEntity(
    val trainingId: String,
    val studentId: String,
    val present: Boolean,
    @ColumnInfo(defaultValue = "''") val feedback: String = "",
)
