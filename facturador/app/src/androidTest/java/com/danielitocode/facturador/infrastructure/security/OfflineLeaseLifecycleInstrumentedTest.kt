package com.danielitocode.facturador.infrastructure.security

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.danielitocode.facturador.features.auth.data.dto.ProfileDto
import com.danielitocode.facturador.features.auth.domain.entities.User
import com.danielitocode.facturador.features.auth.domain.entities.UserRole
import io.github.jan.supabase.auth.Auth
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.auth.providers.builtin.Email
import io.github.jan.supabase.createSupabaseClient
import io.github.jan.supabase.postgrest.Postgrest
import io.github.jan.supabase.postgrest.from
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.net.URI

@RunWith(AndroidJUnit4::class)
class OfflineLeaseLifecycleInstrumentedTest {

    @Test
    fun stagingLeaseIssueRenewPersistenceExpiryRollbackAndInvalidation() = runBlocking {
        val args = InstrumentationRegistry.getArguments()
        val required = listOf(
            "supabase_url", "supabase_anon_key", "staging_project_ref",
            "lease_engineer_email", "lease_engineer_password"
        )
        val missingArguments = required.filter { args.getString(it).isNullOrBlank() }
        assumeTrue(
            "Missing instrumentation arguments: ${missingArguments.joinToString()}",
            missingArguments.isEmpty()
        )

        val url = requireNotNull(args.getString("supabase_url"))
        val projectRef = requireNotNull(args.getString("staging_project_ref"))
        require(Regex("^[a-z0-9]{20}$").matches(projectRef))
        require(URI(url).host == "$projectRef.supabase.co") {
            "Refusing non-staging Supabase host"
        }
        val client = createSupabaseClient(
            supabaseUrl = url,
            supabaseKey = requireNotNull(args.getString("supabase_anon_key"))
        ) {
            install(Auth) {
                autoLoadFromStorage = false
                autoSaveToStorage = false
                alwaysAutoRefresh = false
            }
            install(Postgrest)
        }
        try {
            client.auth.signInWith(Email) {
                email = requireNotNull(args.getString("lease_engineer_email"))
                password = requireNotNull(args.getString("lease_engineer_password"))
            }
            val userId = requireNotNull(client.auth.currentUserOrNull()?.id)
            val profile = client.from("profiles").select {
                filter { eq("id", userId); eq("is_active", true) }
            }.decodeSingle<ProfileDto>()
            val user = profile.toLeaseUser()
            val accessToken = requireNotNull(client.auth.currentSessionOrNull()?.accessToken)

            var clock = System.currentTimeMillis()
            val context = androidx.test.platform.app.InstrumentationRegistry
                .getInstrumentation().targetContext
            val store = OfflineLeaseStore(context) { clock }
            val installationKey = OfflineInstallationKey()
            val originalPublicKey = installationKey.publicKeySpki()
            val originalThumbprint = installationKey.thumbprint()
            val leaseClient = OfflineLeaseClient(context, installationKey, store)

            val issued = leaseClient.issue(accessToken, user)
            assertEquals(userId, issued.userId)
            assertNotNull(store.validate(userId))

            // A new store instance models process recreation: encrypted preferences and
            // Android Keystore installation key must remain usable.
            val recreatedStore = OfflineLeaseStore(context) { clock }
            assertNotNull(recreatedStore.validate(userId))
            assertTrue(originalPublicKey.contentEquals(OfflineInstallationKey().publicKeySpki()))

            val renewed = leaseClient.renew(accessToken, user)
            assertEquals(userId, renewed.userId)
            assertNotNull(store.validate(userId))

            // High-water mark rejects wall-clock rollback.
            clock += 5_000L
            assertNotNull(store.validate(userId))
            clock -= 10_000L
            assertNull(store.validate(userId))
            clock += 10_000L

            // Expiration is evaluated against server time anchored to the device clock.
            val expiryStore = OfflineLeaseStore(context) { clock }
            assertNotNull(expiryStore.validate(userId))
            val latest = requireNotNull(expiryStore.validate(userId))
            clock += (latest.expiresAtEpochSeconds * 1000L) - clock + 1_000L
            assertNull(expiryStore.validate(userId))

            // Revocation removes only the lease, never the installation key.
            store.invalidateLease()
            assertNull(store.storedUserId())
            assertTrue(originalPublicKey.contentEquals(OfflineInstallationKey().publicKeySpki()))
            assertEquals(originalThumbprint, OfflineInstallationKey().thumbprint())

            // Account switching cannot validate another user's lease.
            assertNull(store.validate("different-user-id"))
        } finally {
            runCatching { client.auth.signOut() }
        }
    }

    private fun ProfileDto.toLeaseUser(): User {
        // Operational profiles use role=support plus operational_role=engineer|operator.
        // Prefer the operational role so staging accounts map to their effective app role.
        val effectiveRole = operationalRole?.takeIf { it.isNotBlank() } ?: role
        val mappedRole = when (effectiveRole.lowercase()) {
            "admin" -> UserRole.ADMIN
            "ingeniero", "engineer" -> UserRole.ENGINEER
            "operador", "operator" -> UserRole.OPERATOR
            else -> error("Unsupported staging profile role: $effectiveRole")
        }
        return User(
            id = id,
            email = email,
            fullName = fullName,
            phone = phone,
            role = mappedRole,
            isActive = isActive,
            createdAt = createdAt,
            updatedAt = updatedAt
        )
    }
}
