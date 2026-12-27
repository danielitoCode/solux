package com.danielitocode.facturador.infrastructure.e2e

import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.serialization.json.double
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Android instrumentation contract guard. Reads the exact JSON contract used by Playwright.
 * This test validates fixture parity and deterministic currency arithmetic without staging access.
 */
@RunWith(AndroidJUnit4::class)
class ReservationLifecycleContractInstrumentedTest {

    @Test
    fun androidConsumesSharedWebContractAndMatchesExpectedAmounts() {
        val context = InstrumentationRegistry.getInstrumentation().context
        val source = context.assets.open("reservation-lifecycle.v1.json")
            .bufferedReader().use { it.readText() }
        val root = kotlinx.serialization.json.Json.parseToJsonElement(source).jsonObject

        assertEquals(1, root.getValue("contractVersion").jsonPrimitive.content.toInt())
        assertEquals(
            "solux-p0-reservation-payment-v1",
            root.getValue("fixtureSet").jsonPrimitive.content
        )

        val estimate = root.getValue("estimate").jsonObject
        val closeout = root.getValue("closeout").jsonObject
        val rate = root.getValue("clock").jsonObject
            .getValue("cupPerUsd").jsonPrimitive.double

        assertEquals(
            estimate.getValue("consumablesCup").jsonPrimitive.double / rate,
            estimate.getValue("expectedConsumablesUsd").jsonPrimitive.double,
            0.001
        )
        assertEquals(
            estimate.getValue("expectedConsumablesUsd").jsonPrimitive.double +
                estimate.getValue("laborUsd").jsonPrimitive.double,
            estimate.getValue("expectedTotalUsd").jsonPrimitive.double,
            0.001
        )
        assertEquals(
            closeout.getValue("consumablesChargeCup").jsonPrimitive.double / rate +
                closeout.getValue("laborChargeUsd").jsonPrimitive.double +
                closeout.getValue("otherChargeUsd").jsonPrimitive.double,
            closeout.getValue("expectedTotalChargeUsd").jsonPrimitive.double,
            0.001
        )
        assertTrue(closeout.getValue("createsCustomerCharge").jsonPrimitive.content.toBoolean())
        assertFalse(closeout.getValue("createsCustomerPayment").jsonPrimitive.content.toBoolean())

        val paymentTotal = root.getValue("payments").jsonArray.sumOf {
            it.jsonObject.getValue("amount").jsonPrimitive.double
        }
        assertEquals(closeout.getValue("expectedTotalChargeUsd").jsonPrimitive.double, paymentTotal, 0.001)

        val invariants = root.getValue("invariants").jsonArray.map { it.jsonPrimitive.content }
        assertTrue(invariants.any { it.contains("Closeout creates one customer_charge") })
        assertTrue(invariants.any { it.contains("Payments are independent") })
    }
}
