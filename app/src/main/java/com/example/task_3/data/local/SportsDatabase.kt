package com.example.task_3.data.local

import androidx.room.Database
import androidx.room.RoomDatabase

@Database(
    entities =
        [
            UserEntity::class,
            SectionEntity::class,
            GroupEntity::class,
            StudentEntity::class,
            TrainingEntity::class,
            AttendanceEntity::class,
            SectionCoachEntity::class,
            ScheduleEntity::class,
        ],
    version = 4,
    exportSchema = false,
)
abstract class SportsDatabase : RoomDatabase() {
    abstract fun sportsDao(): SportsDao
}
