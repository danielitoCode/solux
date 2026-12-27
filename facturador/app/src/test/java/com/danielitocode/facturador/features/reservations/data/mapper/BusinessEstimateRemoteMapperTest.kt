package com.danielitocode.facturador.features.reservations.data.mapper

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class BusinessEstimateRemoteMapperTest {

    @Test
    fun `maps remote snapshot preserving decimal precision and version`() {
        val json = Json.parseToJsonElement(
            """
            {
              "reservation_id":"reservation-1",
              "version":7,
              "labor":{
                "id":"labor-1",
                "panel_count":4,
                "panel_installation_amount": "80.00",
                "base_installation_amount":"20.00",
                "roof_adjustment_percent":"10",
                "roof_adjustment_amount":"10.00",
                "backup_installation_power_kw":null,
                "backup_installation_amount":"0",
                "grounding_amount":"10.00",
                "calculated_cost":"75.125",
                "original_amount":"120.00",
                "discount_amount":"0",
                "final_amount":"120.00",
                "policy_version":"v1",
                "created_by":"admin-1"
              },
              "consumables":[{
                "id":"consumable-1",
                "product_id":null,
                "description":"Cable",
                "quantity":"1.250",
                "unit":"m",
                "estimated_unit_cost":"0.3333",
                "notes":""
              }],
              "customer_materials":[{
                "id":"customer-1",
                "consumable_estimate_id":"consumable-1",
                "product_id":null,
                "description":"Cable aportado",
                "quantity":"2.00",
                "unit":"m",
                "recorded_by":"admin-1",
                "notes":"Cliente"
              }]
            }
            """.trimIndent()
        ).jsonObject.toBusinessEstimateSnapshot()

        assertEquals("reservation-1", json.reservationId)
        assertEquals(7L, json.version)
        assertEquals("75.125", json.labor?.calculatedCost)
        assertNull(json.labor?.backupInstallationPowerKw)
        assertEquals("1.250", json.consumables.single().quantity)
        assertEquals("0.3333", json.consumables.single().estimatedUnitCost)
        assertEquals("consumable-1", json.customerMaterials.single().consumableEstimateId)
    }

    @Test
    fun `maps empty remote estimate`() {
        val snapshot = Json.parseToJsonElement(
            """
            {
              "reservation_id":"reservation-2",
              "version":0,
              "labor":null,
              "consumables":[],
              "customer_materials":[]
            }
            """.trimIndent()
        ).jsonObject.toBusinessEstimateSnapshot()

        assertNull(snapshot.labor)
        assertEquals(emptyList<Any>(), snapshot.consumables)
        assertEquals(emptyList<Any>(), snapshot.customerMaterials)
    }
}
