# Supabase staging integration tests

## Scope

`SupabaseStagingAuthorizationInstrumentedTest` validates the live Supabase Auth/PostgREST boundary using only the project's anon key and dedicated staging users:

- RLS isolation for `job_action_permissions` and team visibility of a fixture reservation.
- RPC authorization for `has_job_action_permission`.
- Role matrix rejection for an Engineer requesting the Operator-only `jobs.consumption.write` grant.
- Denial of direct client-side grant mutation.
- Grant revocation takes effect immediately; test restores the Engineer's `jobs.status.write` grant in a `finally` block.

The test refuses to run against a host other than `<staging_project_ref>.supabase.co`. It never accepts or uses a `service_role` key.

## Staging fixtures

Create two dedicated, active Auth users with matching active `public.profiles` rows:

1. Admin user with `role=admin`, no `operational_role`, and active `jobs.assign_engineer` grant.
2. Engineer user with `operational_role=engineer`, active `jobs.read_team` and `jobs.status.write` grants.
3. A non-terminal `public.reservations` row assigned to that Engineer. Record its UUID as `SUPABASE_STAGING_RESERVATION_ID`.

Apply migrations through `042_persistent_job_action_permissions.sql` to staging before running. Do not point these tests at production. Use isolated test accounts and a disposable staging reservation.

## GitHub Actions secrets

Configure these repository secrets:

- `SUPABASE_STAGING_URL`
- `SUPABASE_STAGING_ANON_KEY`
- `SUPABASE_STAGING_PROJECT_REF`
- `SUPABASE_STAGING_ADMIN_EMAIL`
- `SUPABASE_STAGING_ADMIN_PASSWORD`
- `SUPABASE_STAGING_ENGINEER_EMAIL`
- `SUPABASE_STAGING_ENGINEER_PASSWORD`
- `SUPABASE_STAGING_RESERVATION_ID`
- `SUPABASE_STAGING_LEASE_ENGINEER_EMAIL` (dedicated active Engineer account allowed to issue offline leases)
- `SUPABASE_STAGING_LEASE_ENGINEER_PASSWORD`
- `OFFLINE_LEASE_PUBLIC_KEY` (Ed25519 public key matching deployed `offline-lease` function)
- `OFFLINE_LEASE_PUBLIC_KEY_ID` (must match the lease JWT `kid`, normally `solux-lease-1`)

Run workflow **Facturador Supabase Staging Integration** manually on the Android self-hosted runner. It runs RPC/RLS authorization tests and `OfflineLeaseLifecycleInstrumentedTest`. The workflow writes temporary `local.properties` for Supabase URL, anon key and offline lease public verification key, then passes staging credentials as instrumentation arguments. GitHub masks configured secrets in logs. The lease account must be an active Engineer with access to the deployed `offline-lease` Edge Function. Never configure a service_role key.

## Local execution

From `facturador/`, configure the following keys in the ignored `local.properties` file, or export environment variables with the same names:

- `SUPABASE_STAGING_URL`
- `SUPABASE_STAGING_ANON_KEY`
- `SUPABASE_STAGING_PROJECT_REF`
- `SUPABASE_STAGING_ADMIN_EMAIL`
- `SUPABASE_STAGING_ADMIN_PASSWORD`
- `SUPABASE_STAGING_ENGINEER_EMAIL`
- `SUPABASE_STAGING_ENGINEER_PASSWORD`
- `SUPABASE_STAGING_RESERVATION_ID`
- `SUPABASE_STAGING_LEASE_ENGINEER_EMAIL`
- `SUPABASE_STAGING_LEASE_ENGINEER_PASSWORD`

The app Gradle config forwards non-empty values automatically to the instrumentation runner. Environment variables take precedence over `local.properties`. Lease verification additionally requires `OFFLINE_LEASE_PUBLIC_KEY` and `OFFLINE_LEASE_PUBLIC_KEY_ID` in `local.properties` (already used to generate BuildConfig).

Then run:

```powershell
.\gradlew :app:connectedDebugAndroidTest --stacktrace
```

Without all required values, the corresponding staging-only test remains skipped. The dedicated workflow fails fast when any required GitHub secret is missing.


## Offline lease lifecycle coverage

`OfflineLeaseLifecycleInstrumentedTest` performs a real staging sign-in and calls the deployed `offline-lease` Edge Function using the dedicated Engineer account. It verifies:

- Lease issuance and renewal against staging.
- Encrypted lease survives a new `OfflineLeaseStore` instance (process-recreation persistence proxy).
- Android Keystore installation key remains stable.
- Wall-clock rollback is rejected using an injectable clock.
- Lease expiry is enforced against server-time anchoring.
- Explicit lease invalidation removes the lease but preserves the installation key.
- A lease cannot validate for a different user ID.

This test requires the public Ed25519 key configured in the app build to match the deployed Edge Function signing key. It does not disable device networking or simulate Auth/PostgREST timeouts, HTTP 401/403, JWT revocation, or repository-level fallback. Those scenarios still require dedicated repository tests with injectable remote/auth dependencies; do not treat this staging lifecycle test as coverage of those paths.
