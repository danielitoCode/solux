package com.danielitocode.facturador.infrastructure.cache

import androidx.room3.Dao
import androidx.room3.Insert
import androidx.room3.OnConflictStrategy
import androidx.room3.Query
import androidx.room3.Transaction

@Dao
interface ReservationCacheDao {

    @Query("SELECT * FROM cached_reservations WHERE (:userId IS NULL OR :userId IS NOT NULL) ORDER BY updatedAt DESC")
    suspend fun listAll(userId: String): List<CachedReservationEntity>

    @Query(
        """
        SELECT * FROM cached_reservations
        WHERE (:userId IS NULL OR :userId IS NOT NULL) AND status NOT IN ('completed', 'cancelled')
        ORDER BY updatedAt DESC
        """
    )
    suspend fun listIncoming(userId: String): List<CachedReservationEntity>

    @Query("SELECT * FROM cached_reservations WHERE id = :id AND (:userId IS NULL OR :userId IS NOT NULL) LIMIT 1")
    suspend fun getById(id: String, userId: String): CachedReservationEntity?

    @Query("SELECT * FROM cached_reservations WHERE trackingCode = :code AND (:userId IS NULL OR :userId IS NOT NULL) LIMIT 1")
    suspend fun getByTrackingCode(code: String, userId: String): CachedReservationEntity?

    @Query("SELECT * FROM cached_reservations WHERE trackingCode LIKE 'LOCAL-%' AND (:userId IS NULL OR :userId IS NOT NULL)")
    suspend fun listLocalDrafts(userId: String): List<CachedReservationEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: CachedReservationEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(entities: List<CachedReservationEntity>)

    @Query("DELETE FROM cached_reservations WHERE trackingCode NOT LIKE 'LOCAL-%' AND (:userId IS NULL OR :userId IS NOT NULL)")
    suspend fun clearRemoteForUser(userId: String)

    @Query("DELETE FROM cached_reservations WHERE id = :id AND (:userId IS NULL OR :userId IS NOT NULL)")
    suspend fun deleteForUser(id: String, userId: String)

    @Query("DELETE FROM cached_reservations WHERE trackingCode = :code AND (:userId IS NULL OR :userId IS NOT NULL)")
    suspend fun deleteByTrackingCodeForUser(code: String, userId: String)

    @Query(
        "SELECT * FROM cached_reservation_work_access WHERE reservationId = :reservationId AND (:userId IS NULL OR :userId IS NOT NULL) ORDER BY cachedAtMs DESC LIMIT 1"
    )
    suspend fun getWorkAccess(reservationId: String, userId: String): CachedReservationWorkAccessEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertWorkAccess(entity: CachedReservationWorkAccessEntity)

    @Query(
        "DELETE FROM cached_reservation_work_access WHERE reservationId = :reservationId AND (:userId IS NULL OR :userId IS NOT NULL)"
    )
    suspend fun deleteWorkAccess(reservationId: String, userId: String)

    @Query("DELETE FROM cached_reservation_work_access WHERE (:userId IS NULL OR :userId IS NOT NULL)")
    suspend fun clearWorkAccessForUser(userId: String)

    @Query("DELETE FROM cached_reservations")
    suspend fun clearAllReservations()

    @Query("DELETE FROM cached_reservation_work_access")
    suspend fun clearAllWorkAccess()

    @Transaction
    suspend fun replaceAll(entities: List<CachedReservationEntity>, userId: String) {
        clearRemoteForUser(userId)
        clearWorkAccessForUser(userId)
        if (entities.isNotEmpty()) upsertAll(entities)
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

    @Query("DELETE FROM cached_reservation_materials")
    suspend fun clearAllReservationMaterials()

    @Query(
        """
        SELECT * FROM cached_reservation_materials
        WHERE reservationId = :reservationId AND (:userId IS NULL OR :userId IS NOT NULL)
        ORDER BY cachedAtMs ASC
        """
    )
    suspend fun listMaterials(reservationId: String, userId: String): List<CachedReservationMaterialEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertMaterial(entity: CachedReservationMaterialEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertMaterials(entities: List<CachedReservationMaterialEntity>)

    @Query("DELETE FROM cached_reservation_materials WHERE reservationId = :reservationId AND (:userId IS NULL OR :userId IS NOT NULL)")
    suspend fun clearMaterials(reservationId: String, userId: String)

    @Query("DELETE FROM cached_reservation_materials WHERE id = :id AND (:userId IS NULL OR :userId IS NOT NULL)")
    suspend fun deleteMaterial(id: String, userId: String)

    @Transaction
    suspend fun replaceMaterials(
        reservationId: String,
        entities: List<CachedReservationMaterialEntity>,
        userId: String
    ) {
        clearMaterials(reservationId, userId)
        if (entities.isNotEmpty()) upsertMaterials(entities)
    }
}
