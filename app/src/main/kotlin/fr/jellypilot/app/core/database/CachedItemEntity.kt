package fr.jellypilot.app.core.database

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "cached_items", primaryKeys = ["itemId", "serverUrl"])
data class CachedItemEntity(
    val itemId: String,
    val serverUrl: String,
    val payload: String,
    val updatedAt: Long,
)

@Dao
interface CachedItemDao {
    @Query("SELECT * FROM cached_items WHERE itemId = :itemId AND serverUrl = :serverUrl")
    fun observe(
        itemId: String,
        serverUrl: String,
    ): Flow<CachedItemEntity?>

    @Upsert
    suspend fun upsert(entity: CachedItemEntity)

    @Query("DELETE FROM cached_items WHERE updatedAt < :olderThan")
    suspend fun purgeOlderThan(olderThan: Long)

    @Query("DELETE FROM cached_items")
    suspend fun clear()
}
