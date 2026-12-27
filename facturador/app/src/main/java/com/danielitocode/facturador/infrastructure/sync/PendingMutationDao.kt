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

    @Query("""
        SELECT pending.* FROM pending_mutations AS pending
        WHERE pending.actorUserId = :actorUserId
          AND pending.status IN ('PENDING', 'FAILED')
          AND NOT EXISTS (
              SELECT 1 FROM pending_mutations AS blocker
              WHERE blocker.actorUserId = pending.actorUserId
                AND blocker.status = 'CONFLICT'
                AND (
                    blocker.createdAtMs < pending.createdAtMs
                    OR (blocker.createdAtMs = pending.createdAtMs AND blocker.id < pending.id)
                )
          )
        ORDER BY pending.createdAtMs ASC, pending.id ASC
        LIMIT :limit
    """)
    suspend fun listReady(actorUserId: String, limit: Int = 50): List<PendingMutationEntity>

    @Query("SELECT COUNT(*) FROM pending_mutations WHERE actorUserId = :actorUserId AND status IN ('PENDING', 'FAILED')")
    fun observePendingCount(actorUserId: String): Flow<Int>

    @Query("SELECT COUNT(*) FROM pending_mutations WHERE actorUserId = :actorUserId AND status IN ('PENDING', 'FAILED')")
    suspend fun pendingCount(actorUserId: String): Int

    @Query("SELECT COUNT(*) FROM pending_mutations WHERE actorUserId = :actorUserId AND status = 'RUNNING'")
    suspend fun countRunning(actorUserId: String): Int

    @Query("SELECT COUNT(*) FROM pending_mutations WHERE actorUserId = :actorUserId AND status = 'REJECTED'")
    fun observeRejectedCount(actorUserId: String): Flow<Int>

    @Query("SELECT * FROM pending_mutations WHERE actorUserId = :actorUserId AND status = 'REJECTED' ORDER BY updatedAtMs DESC LIMIT :limit")
    suspend fun listRejected(actorUserId: String, limit: Int = 50): List<PendingMutationEntity>

    @Query("SELECT * FROM pending_mutations WHERE actorUserId = :actorUserId AND status = 'CONFLICT' ORDER BY createdAtMs ASC")
    suspend fun listConflicts(actorUserId: String): List<PendingMutationEntity>

    @Query("UPDATE pending_mutations SET status = 'RESOLVED', lastError = :resolution, updatedAtMs = :updatedAtMs WHERE id = :id AND actorUserId = :actorUserId AND status = 'CONFLICT'")
    suspend fun resolveConflict(
        id: Long,
        actorUserId: String,
        resolution: String,
        updatedAtMs: Long = System.currentTimeMillis()
    ): Int

    @Query("""
        UPDATE pending_mutations
        SET status = :status, attempts = :attempts, lastError = :lastError, updatedAtMs = :updatedAtMs
        WHERE id = :id AND actorUserId = :actorUserId
    """)
    suspend fun updateProgress(
        id: Long,
        actorUserId: String,
        status: String,
        attempts: Int,
        lastError: String?,
        updatedAtMs: Long = System.currentTimeMillis()
    )

    @Query("UPDATE pending_mutations SET status = 'PENDING', lastError = 'recovered_after_interruption' WHERE actorUserId = :actorUserId AND status = 'RUNNING'")
    suspend fun recoverInterruptedMutations(actorUserId: String): Int

    @Query("DELETE FROM pending_mutations WHERE id = :id AND actorUserId = :actorUserId")
    suspend fun delete(id: Long, actorUserId: String)

    @Query("SELECT * FROM pending_mutations WHERE actorUserId = :actorUserId AND idempotencyKey = :key LIMIT 1")
    suspend fun findByKey(key: String, actorUserId: String): PendingMutationEntity?
}
