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
        SELECT * FROM pending_mutations
        WHERE actorUserId = :actorUserId AND status IN ('PENDING', 'FAILED')
        ORDER BY createdAtMs ASC, id ASC LIMIT :limit
    """)
    suspend fun listReady(actorUserId: String, limit: Int = 50): List<PendingMutationEntity>

    @Query("SELECT COUNT(*) FROM pending_mutations WHERE actorUserId = :actorUserId AND status IN ('PENDING', 'FAILED')")
    fun observePendingCount(actorUserId: String): Flow<Int>

    @Query("SELECT COUNT(*) FROM pending_mutations WHERE actorUserId = :actorUserId AND status IN ('PENDING', 'FAILED')")
    suspend fun pendingCount(actorUserId: String): Int

    // Solo se bloquea el cambio mientras una mutación de la cuenta actual está ejecutándose.
    // Las mutaciones pendientes permanecen asociadas a actorUserId y pueden sincronizarse al volver.
    @Query("SELECT COUNT(*) FROM pending_mutations WHERE actorUserId = :actorUserId AND status = 'RUNNING'")
    suspend fun countRunning(actorUserId: String): Int

    @Query("SELECT COUNT(*) FROM pending_mutations WHERE actorUserId = :actorUserId AND status = 'REJECTED'")
    fun observeRejectedCount(actorUserId: String): Flow<Int>

    @Query("SELECT * FROM pending_mutations WHERE actorUserId = :actorUserId AND status = 'REJECTED' ORDER BY updatedAtMs DESC LIMIT :limit")
    suspend fun listRejected(actorUserId: String, limit: Int = 50): List<PendingMutationEntity>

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
