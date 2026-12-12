package com.danielitocode.facturador.infrastructure.sync

import android.content.Context
import androidx.room3.Database
import androidx.room3.Room
import androidx.room3.RoomDatabase

@Database(
    entities = [PendingMutationEntity::class],
    version = 1,
    exportSchema = true
)
abstract class FacturadorDatabase : RoomDatabase() {
    abstract fun pendingMutationDao(): PendingMutationDao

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
