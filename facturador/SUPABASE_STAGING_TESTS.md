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

Run workflow **Facturador Supabase Staging Integration** manually on the Android self-hosted runner. The workflow passes credentials as instrumentation arguments; GitHub masks configured secrets in logs.

## Local execution

From `facturador/`:

```bash
./gradlew :app:connectedDebugAndroidTest --stacktrace \
  -Pandroid.testInstrumentationRunnerArguments.supabase_url="$SUPABASE_STAGING_URL" \
  -Pandroid.testInstrumentationRunnerArguments.supabase_anon_key="$SUPABASE_STAGING_ANON_KEY" \
  -Pandroid.testInstrumentationRunnerArguments.staging_project_ref="$SUPABASE_STAGING_PROJECT_REF" \
  -Pandroid.testInstrumentationRunnerArguments.admin_email="$SUPABASE_STAGING_ADMIN_EMAIL" \
  -Pandroid.testInstrumentationRunnerArguments.admin_password="$SUPABASE_STAGING_ADMIN_PASSWORD" \
  -Pandroid.testInstrumentationRunnerArguments.engineer_email="$SUPABASE_STAGING_ENGINEER_EMAIL" \
  -Pandroid.testInstrumentationRunnerArguments.engineer_password="$SUPABASE_STAGING_ENGINEER_PASSWORD" \
  -Pandroid.testInstrumentationRunnerArguments.reservation_id="$SUPABASE_STAGING_RESERVATION_ID"
```

Without all instrumentation arguments, this staging-only test is skipped during the regular local instrumented suite. The dedicated workflow fails fast when any required secret is missing.
