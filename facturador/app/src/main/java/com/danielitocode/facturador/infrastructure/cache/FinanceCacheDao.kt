package com.danielitocode.facturador.infrastructure.cache

import androidx.room3.Dao
import androidx.room3.Insert
import androidx.room3.OnConflictStrategy
import androidx.room3.Query
import androidx.room3.Transaction

@Dao
interface FinanceCacheDao {

    @Query("SELECT * FROM cached_customer_charges ORDER BY occurredAt DESC")
    suspend fun listCharges(): List<CachedCustomerChargeEntity>

    @Query("SELECT * FROM cached_customer_charges WHERE id = :id LIMIT 1")
    suspend fun getCharge(id: String): CachedCustomerChargeEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCharge(entity: CachedCustomerChargeEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCharges(entities: List<CachedCustomerChargeEntity>)

    @Query("DELETE FROM cached_customer_charges")
    suspend fun clearCharges()

    @Query("DELETE FROM cached_financial_operations")
    suspend fun clearAllOperations()

    @Transaction
    suspend fun clearAll() {
        clearCharges()
        clearAllOperations()
    }

    @Transaction
    suspend fun replaceCharges(entities: List<CachedCustomerChargeEntity>) {
        clearCharges()
        if (entities.isNotEmpty()) upsertCharges(entities)
    }

    @Query(
        """
        SELECT * FROM cached_financial_operations
        WHERE relatedOperationId = :chargeId
          AND operationType = 'customer_payment'
        ORDER BY occurredAt DESC
        """
    )
    suspend fun listPayments(chargeId: String): List<CachedFinancialOperationEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertOperation(entity: CachedFinancialOperationEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertOperations(entities: List<CachedFinancialOperationEntity>)

    @Query(
        """
        DELETE FROM cached_financial_operations
        WHERE relatedOperationId = :chargeId
          AND operationType = 'customer_payment'
          AND pendingSync = 0
        """
    )
    suspend fun clearSyncedPayments(chargeId: String)

    @Query(
        """
        DELETE FROM cached_financial_operations
        WHERE relatedOperationId = :chargeId AND operationType = 'customer_payment'
        """
    )
    suspend fun clearAllPayments(chargeId: String)

    @Transaction
    suspend fun replacePayments(
        chargeId: String,
        payments: List<CachedFinancialOperationEntity>
    ) {
        // Conserva líneas locales pendientes de sync
        val pending = listPayments(chargeId).filter { it.pendingSync }
        clearAllPayments(chargeId)
        if (payments.isNotEmpty()) upsertOperations(payments)
        if (pending.isNotEmpty()) upsertOperations(pending)
    }
}
