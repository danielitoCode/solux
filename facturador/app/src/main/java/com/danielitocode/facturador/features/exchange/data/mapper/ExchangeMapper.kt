package com.danielitocode.facturador.features.exchange.data.mapper

import com.danielitocode.facturador.features.exchange.data.dto.CupExchangeDto
import com.danielitocode.facturador.features.exchange.data.dto.CupExchangeLocalDto
import com.danielitocode.facturador.features.exchange.domain.entities.CupExchange
import java.time.Instant

fun CupExchangeDto.toDomain(): CupExchange {
    val usdReference = tasas["USD"]?.CUP
    val euroReference = tasas["EUR"]?.CUP

    if (usdReference == null || euroReference == null) {
        throw IllegalStateException("No se pudieron obtener las tasas USD/CUP y EUR/CUP.")
    }

    val updatedAtValue = actualizado?.takeIf { it.isNotBlank() }
        ?: listOf(fecha, hora).filter { it.isNotBlank() }.joinToString(" ").ifBlank {
            Instant.now().toString()
        }

    return CupExchange(
        id = "directorioCubano-${updatedAtValue.take(10)}",
        usdReference = usdReference,
        euroReference = euroReference,
        updatedAt = updatedAtValue,
        source = "DIRECTORIO_CUBANO"
    )
}

fun CupExchange.toLocalDto(): CupExchangeLocalDto = CupExchangeLocalDto(
    id = id,
    usdReference = usdReference,
    euroReference = euroReference,
    updatedAt = updatedAt,
    source = source
)

fun CupExchangeLocalDto.toDomain(): CupExchange = CupExchange(
    id = id,
    usdReference = usdReference,
    euroReference = euroReference,
    updatedAt = updatedAt,
    source = source
)
