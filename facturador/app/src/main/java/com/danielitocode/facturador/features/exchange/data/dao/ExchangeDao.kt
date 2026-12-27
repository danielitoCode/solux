package com.danielitocode.facturador.features.exchange.data.dao

import androidx.room3.Dao
import androidx.room3.Insert
import androidx.room3.OnConflictStrategy
import androidx.room3.Query
import com.danielitocode.facturador.features.exchange.data.dto.CupExchangeLocalDto

@Dao
interface ExchangeDao {
    @Query("SELECT * FROM exchange_rates WHERE id = :id")
    suspend fun getExchangeById(id: String): CupExchangeLocalDto?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertExchange(exchange: CupExchangeLocalDto)
}
