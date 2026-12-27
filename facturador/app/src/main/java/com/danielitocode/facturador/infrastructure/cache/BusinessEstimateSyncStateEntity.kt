package com.danielitocode.facturador.infrastructure.cache

import androidx.room3.Entity
import androidx.room3.PrimaryKey

@Entity(tableName = "business_estimate_sync_state")
data class BusinessEstimateSyncStateEntity(
    @PrimaryKey val reservationId: String,
    val remoteVersion: Long = 0,
    val localRevision: Long = 0,
    val hasLocalChanges: Boolean = false,
    val hasConflict: Boolean = false,
    val conflictRemoteVersion: Long? = null,
    val lastSyncedAtMs: Long? = null
)
