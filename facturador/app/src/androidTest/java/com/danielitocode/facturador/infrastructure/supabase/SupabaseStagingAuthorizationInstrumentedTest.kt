package com.danielitocode.facturador.infrastructure.supabase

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
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.net.URI

/**
 * Staging-only contract tests. Uses anon key + dedicated Auth users; never service_role.
 *
 * Required instrumentation arguments are documented in facturador/SUPABASE_STAGING_TESTS.md.
 */
@RunWith(AndroidJUnit4::class)
class SupabaseStagingAuthorizationInstrumentedTest {

    @Test
    fun rpcRlsRoleGrantsAndRevocationAreEnforced() = runBlocking {
        val args = InstrumentationRegistry.getArguments()
        val required = listOf(
            "supabase_url",
            "supabase_anon_key",
            "staging_project_ref",
            "admin_email",
            "admin_password",
            "engineer_email",
            "engineer_password",
            "reservation_id"
        )
        val missingArguments = required.filter { args.getString(it).isNullOrBlank() }
        assumeTrue(
            "Missing instrumentation arguments: ${missingArguments.joinToString()}",
            missingArguments.isEmpty()
        )

        val url = requireNotNull(args.getString("supabase_url"))
        val projectRef = requireNotNull(args.getString("staging_project_ref"))
        require(Regex("^[a-z0-9]{20}$").matches(projectRef)) {
            "staging_project_ref must be a 20-character Supabase project ref"
        }
        require(URI(url).host == "$projectRef.supabase.co") {
            "Refusing non-staging Supabase host: expected $projectRef.supabase.co"
        }
        val anonKey = requireNotNull(args.getString("supabase_anon_key"))
        val reservationId = requireNotNull(args.getString("reservation_id"))

        val admin = newClient(url, anonKey)
        val engineer = newClient(url, anonKey)
        try {
            admin.auth.signInWith(Email) {
                email = requireNotNull(args.getString("admin_email"))
                password = requireNotNull(args.getString("admin_password"))
            }
            engineer.auth.signInWith(Email) {
                email = requireNotNull(args.getString("engineer_email"))
                password = requireNotNull(args.getString("engineer_password"))
            }

            val adminId = requireNotNull(admin.auth.currentUserOrNull()?.id)
            val engineerId = requireNotNull(engineer.auth.currentUserOrNull()?.id)
            assertFalse("Staging fixtures must use distinct users", adminId == engineerId)

            // RLS: Engineer reads own grants only; Admin can inspect team grants.
            val engineerGrants = engineer.from("job_action_permissions")
                .select()
                .decodeList<StagingGrant>()
            assertTrue(engineerGrants.isNotEmpty())
            assertTrue(engineerGrants.all { it.userId == engineerId })

            val adminVisibleGrants = admin.from("job_action_permissions")
                .select()
                .decodeList<StagingGrant>()
            assertTrue(adminVisibleGrants.any { it.userId == engineerId })

            // RLS: assigned engineer can read fixture job; RPC verifies role + grant + assignment.
            val visibleReservations = engineer.from("reservations")
                .select {
                    filter { eq("id", reservationId) }
                }
                .decodeList<kotlinx.serialization.json.JsonObject>()
            assertEquals("Engineer fixture must be assigned and readable", 1, visibleReservations.size)

            assertTrue(engineer.hasAction("jobs.read_team"))
            assertTrue(engineer.hasAction("jobs.status.write", reservationId))
            assertTrue(admin.hasAction("jobs.assign_engineer"))

            // Authenticated role without matching role matrix cannot receive Operator-only grant.
            val invalidRoleGrant = runCatching {
                admin.postgrest.rpc(
                    function = "admin_grant_job_action",
                    parameters = buildJsonObject {
                        put("p_user_id", engineerId)
                        put("p_action_key", "jobs.consumption.write")
                        put("p_expires_at", JsonNull)
                        put("p_reason", "negative integration test")
                    }
                )
            }
            assertTrue("Engineer must not receive Operator-only grant", invalidRoleGrant.isFailure)

            // RPC grants are the only write path. Direct table mutation must be denied by grants/RLS.
            val activeStatusGrant = engineerGrants.firstOrNull {
                it.actionKey == "jobs.status.write" && it.revokedAt == null
            } ?: error("Staging engineer fixture requires active jobs.status.write grant")
            val directMutation = runCatching {
                engineer.from("job_action_permissions").update({
                    set("grant_reason", "tampered by client")
                }) {
                    filter { eq("id", activeStatusGrant.id) }
                }
            }
            assertTrue("Direct grant mutation must be denied", directMutation.isFailure)

            // Revoke and restore a dedicated engineer grant. Finally prevents a failed assertion
            // from leaving the staging fixture without its original capability.
            var revoked = false
            try {
                admin.postgrest.rpc(
                    function = "admin_revoke_job_action",
                    parameters = buildJsonObject {
                        put("p_grant_id", activeStatusGrant.id)
                        put("p_reason", "Automated staging revocation test")
                    }
                )
                revoked = true
                assertFalse(
                    "Revoked grant must fail authorization immediately",
                    engineer.hasAction("jobs.status.write", reservationId)
                )
            } finally {
                if (revoked) {
                    admin.postgrest.rpc(
                        function = "admin_grant_job_action",
                        parameters = buildJsonObject {
                            put("p_user_id", engineerId)
                            put("p_action_key", "jobs.status.write")
                            put("p_expires_at", JsonNull)
                            put("p_reason", "Restored after automated staging revocation test")
                        }
                    )
                }
            }
            assertTrue(
                "Restored grant must authorize assigned engineer",
                engineer.hasAction("jobs.status.write", reservationId)
            )
        } finally {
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

    private suspend fun SupabaseClient.hasAction(
        action: String,
        reservationId: String? = null
    ): Boolean = postgrest.rpc(
        function = "has_job_action_permission",
        parameters = buildJsonObject {
            put("p_action_key", action)
            if (reservationId == null) put("p_reservation_id", JsonNull)
            else put("p_reservation_id", reservationId)
        }
    ).decodeAs<Boolean>()

    @Serializable
    private data class StagingGrant(
        val id: String,
        @SerialName("user_id") val userId: String,
        @SerialName("action_key") val actionKey: String,
        @SerialName("revoked_at") val revokedAt: String? = null
    )
}
