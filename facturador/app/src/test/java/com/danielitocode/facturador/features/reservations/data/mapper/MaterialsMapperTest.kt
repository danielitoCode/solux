package com.danielitocode.facturador.features.reservations.data.mapper

import com.danielitocode.facturador.features.reservations.data.dto.ConsumableProductDto
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MaterialsMapperTest {
    @Test
    fun consumableProduct_mapsSupportClassification() {
        val support = ConsumableProductDto(
            id = "support-1",
            name = "Pulling",
            isSupportMaterial = true
        ).toDomain()
        val regular = ConsumableProductDto(
            id = "screw-1",
            name = "Tornillo"
        ).toDomain()

        assertTrue(support.isSupportMaterial)
        assertFalse(regular.isSupportMaterial)
    }
}
