package com.danielitocode.facturador.infrastructure.sync

import androidx.room3.Dao
import androidx.room3.Insert
import androidx.room3.OnConflictStrategy
import androidx.room3.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface PendingMutationDao {

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(entity: PendingMutationEntity): Long

    @Query(
        """
        SELECT * FROM pending_mutations
        WHERE actorUserId = :actorUserId
          AND status IN ('PENDING', 'FAILED')
        ORDER BY createdAtMs ASC, id ASC
        LIMIT :limit
        """
    )
    suspend fun listReady(actorUserId: String, limit: Int = 50): List<PendingMutationEntity>

    @Query("SELECT COUNT(*) FROM pending_mutations WHERE status IN ('PENDING', 'FAILED')")
    fun observePendingCount(): Flow<Int>

    @Query("SELECT COUNT(*) FROM pending_mutations WHERE status IN ('PENDING', 'FAILED')")
    suspend fun pendingCount(): Int

    @Query("SELECT COUNT(*) FROM pending_mutations")
    suspend fun countAll(): Int

    @Query("SELECT COUNT(*) FROM pending_mutations WHERE status = 'REJECTED'")
    fun observeRejectedCount(): Flow<Int>

    @Query("SELECT * FROM pending_mutations WHERE status = 'REJECTED' ORDER BY updatedAtMs DESC LIMIT :limit")
    suspend fun listRejected(limit: Int = 50): List<PendingMutationEntity>

    @Query(
        """
        UPDATE pending_mutations
        SET status = :status, attempts = :attempts, lastError = :lastError, updatedAtMs = :updatedAtMs
        WHERE id = :id
        """
    )
    suspend fun updateProgress(
        id: Long,
        status: String,
        attempts: Int,
        lastError: String?,
        updatedAtMs: Long = System.currentTimeMillis()
    )

    @Query("UPDATE pending_mutations SET status = 'PENDING', lastError = 'recovered_after_interruption' WHERE status = 'RUNNING'")
    suspend fun recoverInterruptedMutations(): Int

    @Query("DELETE FROM pending_mutations WHERE id = :id")
    suspend fun delete(id: Long)

    @Query("SELECT * FROM pending_mutations WHERE idempotencyKey = :key LIMIT 1")
    suspend fun findByKey(key: String): PendingMutationEntity?
}
