package com.danielitocode.facturador.infrastructure.cache

import androidx.room3.Dao
import androidx.room3.Insert
import androidx.room3.OnConflictStrategy
import androidx.room3.Query
import androidx.room3.Transaction

@Dao
interface ReservationCacheDao {

    @Query("SELECT * FROM cached_reservations ORDER BY updatedAt DESC")
    suspend fun listAll(): List<CachedReservationEntity>

    @Query(
        """
        SELECT * FROM cached_reservations
        WHERE status NOT IN ('completed', 'cancelled')
        ORDER BY updatedAt DESC
        """
    )
    suspend fun listIncoming(): List<CachedReservationEntity>

    @Query("SELECT * FROM cached_reservations WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): CachedReservationEntity?

    @Query("SELECT * FROM cached_reservations WHERE trackingCode = :code LIMIT 1")
    suspend fun getByTrackingCode(code: String): CachedReservationEntity?

    @Query("SELECT * FROM cached_reservations WHERE trackingCode LIKE 'LOCAL-%'")
    suspend fun listLocalDrafts(): List<CachedReservationEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: CachedReservationEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(entities: List<CachedReservationEntity>)

    @Query("DELETE FROM cached_reservations")
    suspend fun clearAll()

    @Transaction
    suspend fun replaceAll(entities: List<CachedReservationEntity>) {
        val remoteIds = entities.mapTo(mutableSetOf()) { it.id }
        val unsyncedLocal = listLocalDrafts().filterNot { it.id in remoteIds }
        clearAll()
        val merged = entities + unsyncedLocal
        if (merged.isNotEmpty()) upsertAll(merged)
    }
}

@Dao
interface MaterialsCacheDao {

    @Query("SELECT * FROM cached_consumable_products WHERE isActive = 1 ORDER BY name ASC")
    suspend fun listActiveProducts(): List<CachedConsumableProductEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertProducts(entities: List<CachedConsumableProductEntity>)

    @Query("DELETE FROM cached_consumable_products")
    suspend fun clearProducts()

    @Transaction
    suspend fun replaceProducts(entities: List<CachedConsumableProductEntity>) {
        clearProducts()
        if (entities.isNotEmpty()) upsertProducts(entities)
    }

    @Query(
        """
        SELECT * FROM cached_reservation_materials
        WHERE reservationId = :reservationId
        ORDER BY cachedAtMs ASC
        """
    )
    suspend fun listMaterials(reservationId: String): List<CachedReservationMaterialEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertMaterial(entity: CachedReservationMaterialEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertMaterials(entities: List<CachedReservationMaterialEntity>)

    @Query("DELETE FROM cached_reservation_materials WHERE reservationId = :reservationId")
    suspend fun clearMaterials(reservationId: String)

    @Query("DELETE FROM cached_reservation_materials WHERE id = :id")
    suspend fun deleteMaterial(id: String)

    @Transaction
    suspend fun replaceMaterials(
        reservationId: String,
        entities: List<CachedReservationMaterialEntity>
    ) {
        clearMaterials(reservationId)
        if (entities.isNotEmpty()) upsertMaterials(entities)
    }
}
