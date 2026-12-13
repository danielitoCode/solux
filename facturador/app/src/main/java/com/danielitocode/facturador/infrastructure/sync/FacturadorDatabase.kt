package com.danielitocode.facturador.infrastructure.sync

import android.content.Context
import androidx.room3.Database
import androidx.room3.Room
import androidx.room3.RoomDatabase
import com.danielitocode.facturador.infrastructure.cache.CachedConsumableProductEntity
import com.danielitocode.facturador.infrastructure.cache.CachedCustomerChargeEntity
import com.danielitocode.facturador.infrastructure.cache.CachedFinancialOperationEntity
import com.danielitocode.facturador.infrastructure.cache.CachedReservationEntity
import com.danielitocode.facturador.infrastructure.cache.CachedReservationMaterialEntity
import com.danielitocode.facturador.infrastructure.cache.FinanceCacheDao
import com.danielitocode.facturador.infrastructure.cache.MaterialsCacheDao
import com.danielitocode.facturador.infrastructure.cache.ReservationCacheDao

@Database(
    entities = [
        PendingMutationEntity::class,
        CachedReservationEntity::class,
        CachedConsumableProductEntity::class,
        CachedReservationMaterialEntity::class,
        CachedCustomerChargeEntity::class,
        CachedFinancialOperationEntity::class
    ],
    version = 3,
    exportSchema = true
)
abstract class FacturadorDatabase : RoomDatabase() {
    abstract fun pendingMutationDao(): PendingMutationDao
    abstract fun reservationCacheDao(): ReservationCacheDao
    abstract fun materialsCacheDao(): MaterialsCacheDao
    abstract fun financeCacheDao(): FinanceCacheDao

    companion object {
        private const val DB_NAME = "facturador.db"

        fun create(context: Context): FacturadorDatabase =
            Room.databaseBuilder(
                context.applicationContext,
                FacturadorDatabase::class.java,
                DB_NAME
            ).fallbackToDestructiveMigration(dropAllTables = true)
                .build()
    }
}
