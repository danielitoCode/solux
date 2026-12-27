package com.danielitocode.facturador.infrastructure.sync

import android.content.Context
import androidx.room3.Database
import androidx.room3.Room
import androidx.room3.RoomDatabase
import com.danielitocode.facturador.features.exchange.data.dao.ExchangeDao
import com.danielitocode.facturador.features.exchange.data.dto.CupExchangeLocalDto
import com.danielitocode.facturador.infrastructure.cache.CachedConsumableProductEntity
import com.danielitocode.facturador.infrastructure.cache.CachedCustomerChargeEntity
import com.danielitocode.facturador.infrastructure.cache.CachedFinancialOperationEntity
import com.danielitocode.facturador.infrastructure.cache.CachedReservationEntity
import com.danielitocode.facturador.infrastructure.cache.CachedReservationMaterialEntity
import com.danielitocode.facturador.infrastructure.cache.CachedReservationWorkAccessEntity
import com.danielitocode.facturador.infrastructure.cache.InvoiceSnapshotEntity
import com.danielitocode.facturador.infrastructure.cache.InvoiceSnapshotDao
import com.danielitocode.facturador.infrastructure.cache.InvoiceDocumentIndexEntity
import com.danielitocode.facturador.infrastructure.cache.InvoiceDocumentIndexDao
import com.danielitocode.facturador.infrastructure.cache.LaborEstimateEntity
import com.danielitocode.facturador.infrastructure.cache.ConsumableEstimateEntity
import com.danielitocode.facturador.infrastructure.cache.CustomerProvidedMaterialEntity
import com.danielitocode.facturador.infrastructure.cache.BusinessEstimateDao
import com.danielitocode.facturador.infrastructure.cache.BusinessEstimateSyncStateEntity
import com.danielitocode.facturador.infrastructure.cache.FinanceCacheDao
import com.danielitocode.facturador.infrastructure.cache.MaterialsCacheDao
import com.danielitocode.facturador.infrastructure.cache.ReservationCacheDao

@Database(
    entities = [
        PendingMutationEntity::class,
        CachedReservationEntity::class,
        CachedConsumableProductEntity::class,
        CachedReservationMaterialEntity::class,
        CachedReservationWorkAccessEntity::class,
        CachedCustomerChargeEntity::class,
        CachedFinancialOperationEntity::class,
        LaborEstimateEntity::class,
        ConsumableEstimateEntity::class,
        CustomerProvidedMaterialEntity::class,
        BusinessEstimateSyncStateEntity::class,
        CupExchangeLocalDto::class,
        InvoiceSnapshotEntity::class,
        InvoiceDocumentIndexEntity::class,
        TechnicalSurveyCacheEntity::class
    ],
    version = 16,
    exportSchema = true
)
abstract class FacturadorDatabase : RoomDatabase() {
    abstract fun pendingMutationDao(): PendingMutationDao
    abstract fun reservationCacheDao(): ReservationCacheDao
    abstract fun materialsCacheDao(): MaterialsCacheDao
    abstract fun financeCacheDao(): FinanceCacheDao
    abstract fun businessEstimateDao(): BusinessEstimateDao
    abstract fun exchangeDao(): ExchangeDao
    abstract fun invoiceSnapshotDao(): InvoiceSnapshotDao
    abstract fun invoiceDocumentIndexDao(): InvoiceDocumentIndexDao
    abstract fun technicalSurveyCacheDao(): TechnicalSurveyCacheDao

    companion object {
        private const val DB_NAME = "facturador.db"

        fun create(context: Context): FacturadorDatabase =
            Room.databaseBuilder(
                context.applicationContext,
                FacturadorDatabase::class.java,
                DB_NAME
            ).addMigrations(
                MIGRATION_3_4,
                MIGRATION_4_5,
                MIGRATION_5_6,
                MIGRATION_6_7,
                MIGRATION_7_8,
                MIGRATION_8_9,
                MIGRATION_9_10,
                MIGRATION_10_11,
                MIGRATION_11_12,
                MIGRATION_12_13,
                MIGRATION_13_14,
                MIGRATION_14_15,
                MIGRATION_15_16
            )
                .build()
    }
}
