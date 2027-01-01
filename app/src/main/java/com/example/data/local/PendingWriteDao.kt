package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface PendingWriteDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entry: PendingWriteEntity)

    @Query("SELECT * FROM pending_writes ORDER BY createdAtEpochMs DESC LIMIT 50")
    fun observeRecentWrites(): Flow<List<PendingWriteEntity>>

    @Query("SELECT COUNT(*) FROM pending_writes WHERE status = 'QUEUED'")
    fun observePendingCount(): Flow<Int>

    @Query("UPDATE pending_writes SET status = 'SYNCED', lastError = NULL WHERE idempotencyKey = :key")
    suspend fun markSynced(key: String)

    @Query("UPDATE pending_writes SET status = 'FAILED', lastError = :error WHERE idempotencyKey = :key")
    suspend fun markFailed(key: String, error: String)

    @Query("DELETE FROM pending_writes WHERE status = 'SYNCED' AND createdAtEpochMs < :cutoffEpochMs")
    suspend fun pruneSyncedBefore(cutoffEpochMs: Long)

    @Query("SELECT * FROM pending_writes WHERE idempotencyKey = :key LIMIT 1")
    suspend fun getByKey(key: String): PendingWriteEntity?

    @Query("SELECT * FROM pending_writes WHERE status IN ('QUEUED', 'FAILED') ORDER BY createdAtEpochMs ASC")
    suspend fun getPendingOrFailedWrites(): List<PendingWriteEntity>

    @Query("SELECT COUNT(*) FROM pending_writes")
    suspend fun countAll(): Int
}
