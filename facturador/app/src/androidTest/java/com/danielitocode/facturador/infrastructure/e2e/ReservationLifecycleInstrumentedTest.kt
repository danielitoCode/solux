package com.danielitocode.facturador.infrastructure.e2e

import android.util.Log
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.auth.Auth
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.auth.providers.builtin.Email
import io.github.jan.supabase.createSupabaseClient
import io.github.jan.supabase.postgrest.Postgrest
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.postgrest.postgrest
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.double
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.int
import kotlinx.serialization.json.long
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.time.Instant
import java.util.UUID

/**
 * Full Android-client lifecycle against disposable local Supabase.
 * Uses anon key and three scoped Auth identities; no service_role key in APK/test process.
 */
@RunWith(AndroidJUnit4::class)
class ReservationLifecycleInstrumentedTest {

    @Test
    fun engineerOnSiteLifecycleThroughFinalPaymentPersistsExpectedState() = runBlocking {
        val args = InstrumentationRegistry.getArguments()
        val keys = listOf(
            "e2e_supabase_url", "e2e_anon_key",
            "e2e_admin_email", "e2e_admin_password",
            "e2e_engineer_email", "e2e_engineer_password",
            "e2e_operator_email", "e2e_operator_password",
            "e2e_consumable_product_id"
        )
        val missing = keys.filter { args.getString(it).isNullOrBlank() }
        assumeTrue("Missing local E2E args: ${missing.joinToString()}", missing.isEmpty())

        val context = InstrumentationRegistry.getInstrumentation().context
        val contractText = context.assets.open("reservation-lifecycle.v1.json").bufferedReader().use { it.readText() }
        val contract = Json.parseToJsonElement(contractText).jsonObject
        val reservationFixture = contract.getValue("reservation").jsonObject
        val surveyFixture = contract.getValue("survey").jsonObject
        val estimateFixture = contract.getValue("estimate").jsonObject
        val closeoutFixture = contract.getValue("closeout").jsonObject
        val paymentFixtures = contract.getValue("payments").jsonArray
        val clockFixture = contract.getValue("clock").jsonObject
        val cupPerUsd = clockFixture.getValue("cupPerUsd").jsonPrimitive.double
        val exchangeRateAtOffsetSeconds = clockFixture.getValue("exchangeRateAtOffsetSeconds").jsonPrimitive.long

        val url = requireNotNull(args.getString("e2e_supabase_url"))
        require(url.startsWith("http://127.0.0.1:") || url.startsWith("http://10.0.2.2:")) {
            "Android lifecycle test accepts only loopback Supabase URL"
        }
        val anonKey = requireNotNull(args.getString("e2e_anon_key"))
        val admin = newClient(url, anonKey)
        val engineer = newClient(url, anonKey)
        val operator = newClient(url, anonKey)
        try {
            admin.auth.signInWith(Email) {
                email = requireNotNull(args.getString("e2e_admin_email"))
                password = requireNotNull(args.getString("e2e_admin_password"))
            }
            engineer.auth.signInWith(Email) {
                email = requireNotNull(args.getString("e2e_engineer_email"))
                password = requireNotNull(args.getString("e2e_engineer_password"))
            }
            operator.auth.signInWith(Email) {
                email = requireNotNull(args.getString("e2e_operator_email"))
                password = requireNotNull(args.getString("e2e_operator_password"))
            }

            val engineerId = requireNotNull(engineer.auth.currentUserOrNull()?.id)
            val operatorId = requireNotNull(operator.auth.currentUserOrNull()?.id)
            val reservationId = UUID.randomUUID().toString()
            val productId = requireNotNull(args.getString("e2e_consumable_product_id"))
            val customerEmail = "android.${reservationId.take(8)}@solux.invalid"

            engineer.postgrest.rpc(
                function = "admin_create_reservation",
                parameters = buildJsonObject {
                    put("p_id", reservationId)
                    put("p_customer_name", reservationFixture.getValue("customerName").jsonPrimitive.content)
                    put("p_customer_email", customerEmail)
                    put("p_customer_phone", reservationFixture.getValue("customerPhone").jsonPrimitive.content)
                    put("p_service_category", reservationFixture.getValue("serviceCategory").jsonPrimitive.content)
                    put("p_preferred_date", reservationFixture.getValue("preferredDate").jsonPrimitive.content)
                    put("p_preferred_time_slot", reservationFixture.getValue("preferredTimeSlot").jsonPrimitive.content)
                    put("p_address", reservationFixture.getValue("address").jsonPrimitive.content)
                    put("p_notes", reservationFixture.getValue("notes").jsonPrimitive.content)
                }
            )
            val created = engineer.from("reservations").select {
                filter { eq("id", reservationId) }
            }.decodeList<JsonObject>().single()
            assertEquals("pending", created.getValue("status").toString().trim('"'))
            assertEquals(engineerId, created.getValue("assigned_to").toString().trim('"'))

            engineer.postgrest.rpc(
                function = "admin_update_reservation_status",
                parameters = buildJsonObject {
                    put("p_reservation_id", reservationId)
                    put("p_status", "confirmed")
                }
            )
            engineer.postgrest.rpc(
                function = "save_reservation_technical_survey",
                parameters = buildJsonObject {
                    put("p_reservation_id", reservationId)
                    put("p_survey_data", buildJsonObject {
                        put("panel_count", surveyFixture.getValue("panel_count").jsonPrimitive.int)
                        put("base_count", surveyFixture.getValue("base_count").jsonPrimitive.int)
                        put("roof_type", surveyFixture.getValue("roof_type").jsonPrimitive.content)
                        put("welding_required", surveyFixture.getValue("welding_required").jsonPrimitive.content.toBoolean())
                        put("support_beam", JsonNull)
                    })
                }
            )

            val estimateId = UUID.randomUUID().toString()
            engineer.postgrest.rpc(
                function = "admin_save_business_estimate_v2",
                parameters = buildJsonObject {
                    put("p_reservation_id", reservationId)
                    put("p_labor", buildJsonObject {
                        put("id", UUID.randomUUID().toString())
                        put("panel_count", surveyFixture.getValue("panel_count").jsonPrimitive.int)
                        put("panel_installation_amount", estimateFixture.getValue("laborUsd").jsonPrimitive.double)
                        put("base_installation_amount", 0)
                        put("roof_adjustment_percent", 0)
                        put("roof_adjustment_amount", 0)
                        put("backup_installation_power_kw", JsonNull)
                        put("backup_installation_amount", 0)
                        put("grounding_amount", 0)
                        put("calculated_cost", estimateFixture.getValue("laborUsd").jsonPrimitive.double)
                        put("original_amount", estimateFixture.getValue("laborUsd").jsonPrimitive.double)
                        put("discount_amount", 0)
                        put("final_amount", estimateFixture.getValue("laborUsd").jsonPrimitive.double)
                        put("policy_version", "e2e-v1")
                        put("created_by", engineerId)
                    })
                    put("p_consumables", kotlinx.serialization.json.buildJsonArray {
                        add(buildJsonObject {
                            put("id", estimateId)
                            put("product_id", productId)
                            put("description", "E2E Cable Solar")
                            put("quantity", 1)
                            put("unit", "rollo")
                            put("estimated_unit_cost", estimateFixture.getValue("consumablesCup").jsonPrimitive.double)
                            put("notes", "Forecast Android")
                        })
                    })
                    put("p_customer_materials", kotlinx.serialization.json.buildJsonArray {})
                    put("p_operation_key", "e2e-p0-business-estimate-android-$reservationId")
                    put("p_expected_version", 0)
                }
            )

            val quotationAt = Instant.now().plusSeconds(exchangeRateAtOffsetSeconds).toString()
            engineer.postgrest.rpc(
                function = "save_reservation_quotation",
                parameters = buildJsonObject {
                    put("p_reservation_id", reservationId)
                    put("p_quotation_data", buildJsonObject {
                        put("schema_version", 1)
                        put("reservation_id", reservationId)
                        put("labor_amount", estimateFixture.getValue("laborUsd").jsonPrimitive.double.toString())
                        put("labor_currency", "USD")
                        put("exchange_rate", cupPerUsd.toString())
                        put("exchange_rate_at", quotationAt)
                        put("exchange_rate_source", "DIRECTORIO_CUBANO")
                        put("lines", kotlinx.serialization.json.buildJsonArray {
                            add(buildJsonObject {
                                put("product_id", productId)
                                put("description", "E2E Cable Solar")
                                put("quantity", 1)
                                put("unit", "rollo")
                                put("unit_price", estimateFixture.getValue("consumablesCup").jsonPrimitive.double)
                                put("currency", "CUP")
                                put("notes", "")
                            })
                        })
                    })
                    put("p_includes_breakdown", true)
                    put("p_recipient", customerEmail)
                }
            )

            engineer.postgrest.rpc(
                function = "admin_update_reservation_status",
                parameters = buildJsonObject {
                    put("p_reservation_id", reservationId)
                    put("p_status", "in_progress")
                }
            )
            engineer.postgrest.rpc(
                function = "engineer_set_reservation_operator",
                parameters = buildJsonObject {
                    put("p_reservation_id", reservationId)
                    put("p_operator_id", operatorId)
                    put("p_assigned", true)
                }
            )
            operator.postgrest.rpc(
                function = "add_reservation_material",
                parameters = buildJsonObject {
                    put("p_reservation_id", reservationId)
                    put("p_product_id", productId)
                    put("p_quantity", 1)
                    put("p_unit_cost", estimateFixture.getValue("consumablesCup").jsonPrimitive.double)
                    put("p_adjustment_type", "none")
                    put("p_adjustment_percent", 0)
                    put("p_notes", "Actual consumption Android")
                }
            )

            val closeoutArgs = buildJsonObject {
                put("p_operation_key", "e2e-p0-closeout-android-$reservationId")
                put("p_reservation_id", reservationId)
                put("p_labor_charge", closeoutFixture.getValue("laborChargeUsd").jsonPrimitive.double)
                put("p_other_charge", closeoutFixture.getValue("otherChargeUsd").jsonPrimitive.double)
                put("p_notes", "Android E2E closeout")
                put("p_confirm_materials", true)
                put("p_exchange_rate", cupPerUsd)
                put("p_exchange_rate_at", Instant.now().plusSeconds(exchangeRateAtOffsetSeconds).toString())
                put("p_exchange_rate_source", "DIRECTORIO_CUBANO")
            }
            engineer.postgrest.rpc(function = "close_reservation_job", parameters = closeoutArgs)
            engineer.postgrest.rpc(function = "close_reservation_job", parameters = closeoutArgs)

            val closeouts = admin.from("job_closeouts").select {
                filter { eq("reservation_id", reservationId) }
            }.decodeList<JsonObject>()
            assertEquals(1, closeouts.size)
            val chargeId = closeouts.single().getValue("financial_operation_id").toString().trim('"')

            val firstPayment = buildJsonObject {
                put("p_operation_key", paymentFixtures[0].jsonObject.getValue("operationKey").jsonPrimitive.content + "-android-$reservationId")
                put("p_charge_operation_id", chargeId)
                put("p_amount", paymentFixtures[0].jsonObject.getValue("amount").jsonPrimitive.double)
                put("p_description", "Android partial payment")
            }
            val finalPayment = buildJsonObject {
                put("p_operation_key", paymentFixtures[1].jsonObject.getValue("operationKey").jsonPrimitive.content + "-android-$reservationId")
                put("p_charge_operation_id", chargeId)
                put("p_amount", paymentFixtures[1].jsonObject.getValue("amount").jsonPrimitive.double)
                put("p_description", "Android final payment")
            }
            admin.postgrest.rpc(function = "record_customer_payment", parameters = firstPayment)
            admin.postgrest.rpc(function = "record_customer_payment", parameters = finalPayment)
            admin.postgrest.rpc(function = "record_customer_payment", parameters = finalPayment)

            val payments = admin.from("financial_operations").select {
                filter {
                    eq("reservation_id", reservationId)
                    eq("operation_type", "customer_payment")
                }
            }.decodeList<JsonObject>()
            assertEquals("Idempotent payment replay must not duplicate", 2, payments.size)

            val finalReservation = admin.from("reservations").select {
                filter { eq("id", reservationId) }
            }.decodeList<JsonObject>().single()
            assertEquals("completed", finalReservation.getValue("status").toString().trim('"'))
            assertEquals(engineerId, finalReservation.getValue("assigned_to").toString().trim('"'))

            val target = InstrumentationRegistry.getInstrumentation().targetContext
            target.openFileOutput("e2e-reservation-id.txt", android.content.Context.MODE_PRIVATE)
                .bufferedWriter().use { it.write(reservationId) }
            Log.i("SoluxE2E", "RESERVATION_ID=$reservationId")
            assertNotNull(reservationId)
        } finally {
            runCatching { operator.auth.signOut() }
            runCatching { engineer.auth.signOut() }
            runCatching { admin.auth.signOut() }
        }
    }

    private fun newClient(url: String, anonKey: String): SupabaseClient =
        createSupabaseClient(supabaseUrl = url, supabaseKey = anonKey) {
            install(Auth) {
                autoLoadFromStorage = false
                autoSaveToStorage = false
                alwaysAutoRefresh = false
            }
            install(Postgrest)
        }
}
