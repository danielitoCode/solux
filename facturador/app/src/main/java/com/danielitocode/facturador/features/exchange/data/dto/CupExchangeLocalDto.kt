package com.danielitocode.facturador.features.exchange.data.dto

import androidx.room3.Entity
import androidx.room3.PrimaryKey

@Entity(tableName = "exchange_rates")
data class CupExchangeLocalDto(
    @PrimaryKey val id: String,
    val usdReference: Float,
    val euroReference: Float,
    val updatedAt: String,
    val source: String
)
