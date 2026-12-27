package com.danielitocode.facturador.infrastructure.cache

import androidx.room3.Dao
import androidx.room3.Entity
import androidx.room3.Insert
import androidx.room3.Index
import androidx.room3.OnConflictStrategy
import androidx.room3.PrimaryKey
import androidx.room3.Query
import com.danielitocode.facturador.features.reservations.domain.entities.AdjustmentType
import com.danielitocode.facturador.features.reservations.domain.entities.CloseoutPreview
import com.danielitocode.facturador.features.reservations.domain.entities.CustomerProvidedMaterial
import com.danielitocode.facturador.features.reservations.domain.entities.JobCloseout
import com.danielitocode.facturador.features.reservations.domain.entities.JobLaborLine
import com.danielitocode.facturador.features.reservations.domain.entities.ReservationMaterialLine
import com.danielitocode.facturador.features.reservations.domain.entities.Reservation
import com.danielitocode.facturador.features.reservations.domain.entities.ReservationStatus
import java.math.BigDecimal
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.Json


@Entity(
    tableName = "invoice_document_index",
    primaryKeys = ["reservationId", "accessUserId"],
    indices = [Index(value = ["accessUserId", "closedAt"])]
)
data class InvoiceDocumentIndexEntity(
    val reservationId: String,
    val accessUserId: String,
    val closeoutId: String,
    val closedAt: String,
    val totalCharge: Double,
    val materialsConfirmedBy: String?,
    val materialsConfirmedAt: String,
    val syncedAtMs: Long = System.currentTimeMillis()
)

@Dao
interface InvoiceDocumentIndexDao {
    @Query("SELECT * FROM invoice_document_index WHERE (:userId IS NULL OR :userId IS NOT NULL) ORDER BY closedAt DESC")
    suspend fun listForUser(userId: String): List<InvoiceDocumentIndexEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(row: InvoiceDocumentIndexEntity)

    @Query("DELETE FROM invoice_document_index WHERE accessUserId = :userId")
    suspend fun clearForUser(userId: String)

    @Query("DELETE FROM invoice_document_index")
    suspend fun clearAll()
}

@Entity(tableName = "invoice_snapshots", primaryKeys = ["reservationId", "accessUserId"])
data class InvoiceSnapshotEntity(
    val reservationId: String,
    val accessUserId: String,
    val snapshotJson: String,
    val savedAtMs: Long = System.currentTimeMillis()
)

@Dao
interface InvoiceSnapshotDao {
    @Query("SELECT * FROM invoice_snapshots WHERE reservationId = :reservationId AND (accessUserId = :userId OR accessUserId = '__shared__') ORDER BY CASE WHEN accessUserId = :userId THEN 0 ELSE 1 END LIMIT 1")
    suspend fun get(reservationId: String, userId: String): InvoiceSnapshotEntity?

    @Query("SELECT * FROM invoice_snapshots WHERE (:userId IS NULL OR :userId IS NOT NULL) ORDER BY savedAtMs DESC")
    suspend fun listAll(userId: String): List<InvoiceSnapshotEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(snapshot: InvoiceSnapshotEntity)

    @Query("DELETE FROM invoice_snapshots WHERE reservationId = :reservationId AND accessUserId = :userId")
    suspend fun delete(reservationId: String, userId: String)

    @Query("DELETE FROM invoice_snapshots")
    suspend fun clearAll()
}

@Serializable
private data class InvoiceSnapshotDto(
    val closeout: CloseoutSnapshotDto,
    val materials: List<MaterialSnapshotDto>,
    val labor: List<LaborSnapshotDto>,
    val customerMaterials: List<CustomerMaterialSnapshotDto>,
    val reservation: ReservationSnapshotDto? = null
)

@Serializable
private data class CloseoutSnapshotDto(
    val id: String,
    val materialCost: Double,
    val materialsCharge: Double,
    val laborCost: Double,
    val laborCharge: Double,
    val otherCharge: Double,
    val totalCharge: Double,
    val estimatedMargin: Double,
    val notes: String,
    val closedAt: String,
    val materialsConfirmedBy: String?,
    val materialsConfirmedAt: String?,
    val materialCostUsd: Double = 0.0,
    val materialsChargeUsd: Double = 0.0,
    val exchangeRate: Double? = null,
    val exchangeRateAt: String? = null,
    val exchangeRateSource: String? = null
)

@Serializable
private data class MaterialSnapshotDto(
    val id: String,
    val productId: String?,
    val productName: String,
    val unit: String,
    val quantity: Double,
    val unitCost: Double,
    val adjustmentType: String,
    val adjustmentPercent: Double,
    val notes: String
)

@Serializable
private data class LaborSnapshotDto(
    val roleDescription: String,
    val hours: Double,
    val agreedAmount: Double,
    val status: String
)

@Serializable
private data class ReservationSnapshotDto(
    val id: String,
    val trackingCode: String,
    val customerName: String,
    val customerEmail: String,
    val customerPhone: String,
    val serviceCategory: String,
    val preferredDate: String,
    val preferredTimeSlot: String,
    val address: String,
    val notes: String?,
    val status: String,
    val assignedTo: String?,
    val createdAt: String,
    val updatedAt: String
)

@Serializable
private data class CustomerMaterialSnapshotDto(
    val id: String,
    val reservationId: String,
    val consumableEstimateId: String?,
    val productId: String?,
    val description: String,
    val quantity: String,
    val unit: String,
    val recordedBy: String,
    val notes: String
)

private val invoiceSnapshotJson = Json { ignoreUnknownKeys = true }

fun CloseoutPreview.toInvoiceSnapshotJson(reservation: Reservation? = null): String {
    val confirmedCloseout = requireNotNull(closeout) { "No existe cierre confirmado." }
    require(!confirmedCloseout.materialsConfirmedAt.isNullOrBlank()) {
        "No existe confirmación de consumo."
    }
    return invoiceSnapshotJson.encodeToString(
        InvoiceSnapshotDto(
            closeout = CloseoutSnapshotDto(
                id = confirmedCloseout.id,
                materialCost = confirmedCloseout.materialCost,
                materialsCharge = confirmedCloseout.materialsCharge,
                laborCost = confirmedCloseout.laborCost,
                laborCharge = confirmedCloseout.laborCharge,
                otherCharge = confirmedCloseout.otherCharge,
                totalCharge = confirmedCloseout.totalCharge,
                estimatedMargin = confirmedCloseout.estimatedMargin,
                notes = confirmedCloseout.notes,
                closedAt = confirmedCloseout.closedAt,
                materialsConfirmedBy = confirmedCloseout.materialsConfirmedBy,
                materialsConfirmedAt = confirmedCloseout.materialsConfirmedAt,
                materialCostUsd = confirmedCloseout.materialCostUsd,
                materialsChargeUsd = confirmedCloseout.materialsChargeUsd,
                exchangeRate = confirmedCloseout.exchangeRate,
                exchangeRateAt = confirmedCloseout.exchangeRateAt,
                exchangeRateSource = confirmedCloseout.exchangeRateSource
            ),
            materials = materials.map {
                MaterialSnapshotDto(
                    id = it.id,
                    productId = it.productId,
                    productName = it.productName,
                    unit = it.unit,
                    quantity = it.quantity,
                    unitCost = it.unitCost,
                    adjustmentType = it.adjustmentType.toDb(),
                    adjustmentPercent = it.adjustmentPercent,
                    notes = it.notes
                )
            },
            labor = labor.map {
                LaborSnapshotDto(it.roleDescription, it.hours, it.agreedAmount, it.status)
            },
            customerMaterials = customerMaterials.map {
                CustomerMaterialSnapshotDto(
                    id = it.id,
                    reservationId = it.reservationId,
                    consumableEstimateId = it.consumableEstimateId,
                    productId = it.productId,
                    description = it.description,
                    quantity = it.quantity.toPlainString(),
                    unit = it.unit,
                    recordedBy = it.recordedBy,
                    notes = it.notes
                )
            },
            reservation = reservation?.let {
                ReservationSnapshotDto(
                    id = it.id,
                    trackingCode = it.trackingCode,
                    customerName = it.customerName,
                    customerEmail = it.customerEmail,
                    customerPhone = it.customerPhone,
                    serviceCategory = it.serviceCategory,
                    preferredDate = it.preferredDate,
                    preferredTimeSlot = it.preferredTimeSlot,
                    address = it.address,
                    notes = it.notes,
                    status = it.status.toDb(),
                    assignedTo = it.assignedTo,
                    createdAt = it.createdAt,
                    updatedAt = it.updatedAt
                )
            }
        )
    )
}

fun InvoiceSnapshotEntity.toReservation(): Reservation? {
    val snapshot = invoiceSnapshotJson.decodeFromString<InvoiceSnapshotDto>(snapshotJson)
    val r = snapshot.reservation ?: return null
    return Reservation(
        id = r.id,
        trackingCode = r.trackingCode,
        customerName = r.customerName,
        customerEmail = r.customerEmail,
        customerPhone = r.customerPhone,
        serviceCategory = r.serviceCategory,
        preferredDate = r.preferredDate,
        preferredTimeSlot = r.preferredTimeSlot,
        address = r.address,
        notes = r.notes,
        status = ReservationStatus.fromDb(r.status),
        assignedTo = r.assignedTo,
        createdAt = r.createdAt,
        updatedAt = r.updatedAt
    )
}

fun InvoiceSnapshotEntity.toCloseoutPreview(): CloseoutPreview {
    val snapshot = invoiceSnapshotJson.decodeFromString<InvoiceSnapshotDto>(snapshotJson)
    val c = snapshot.closeout
    return CloseoutPreview(
        materials = snapshot.materials.map {
            ReservationMaterialLine(
                id = it.id,
                productId = it.productId,
                productName = it.productName,
                unit = it.unit,
                quantity = it.quantity,
                unitCost = it.unitCost,
                adjustmentType = AdjustmentType.fromDb(it.adjustmentType),
                adjustmentPercent = it.adjustmentPercent,
                notes = it.notes
            )
        },
        labor = snapshot.labor.map {
            JobLaborLine(it.roleDescription, it.hours, it.agreedAmount, it.status)
        },
        closeout = JobCloseout(
            id = c.id,
            materialCost = c.materialCost,
            materialsCharge = c.materialsCharge,
            laborCost = c.laborCost,
            laborCharge = c.laborCharge,
            otherCharge = c.otherCharge,
            totalCharge = c.totalCharge,
            estimatedMargin = c.estimatedMargin,
            notes = c.notes,
            closedAt = c.closedAt,
            materialsConfirmedBy = c.materialsConfirmedBy,
            materialsConfirmedAt = c.materialsConfirmedAt,
            materialCostUsd = c.materialCostUsd,
            materialsChargeUsd = c.materialsChargeUsd,
            exchangeRate = c.exchangeRate,
            exchangeRateAt = c.exchangeRateAt,
            exchangeRateSource = c.exchangeRateSource
        ),
        customerMaterials = snapshot.customerMaterials.map {
            CustomerProvidedMaterial(
                id = it.id,
                reservationId = it.reservationId,
                consumableEstimateId = it.consumableEstimateId,
                productId = it.productId,
                description = it.description,
                quantity = BigDecimal(it.quantity),
                unit = it.unit,
                recordedBy = it.recordedBy,
                notes = it.notes
            )
        }
    )
}
