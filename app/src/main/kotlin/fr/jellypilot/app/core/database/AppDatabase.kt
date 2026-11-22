package fr.jellypilot.app.core.database

import androidx.room.Database
import androidx.room.RoomDatabase

@Database(
    entities = [CachedItemEntity::class],
    version = 1,
    exportSchema = true,
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun cachedItemDao(): CachedItemDao
}
