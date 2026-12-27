-- Reproducible optimistic-concurrency contract for admin_save_business_estimate_v2.
-- Run only against a disposable local Supabase database after migrations.
-- Uses an existing active Admin with jobs.create; all fixture rows are rolled back.
begin;

do $$
declare
  v_admin uuid;
  v_reservation uuid := gen_random_uuid();
  v_created public.reservations;
  v_first_version bigint;
  v_replay_version bigint;
  v_remote jsonb;
begin
  select p.id into v_admin
  from public.profiles p
  where p.is_active = true
    and p.role = 'admin'
    and p.operational_role is null
    and exists (
      select 1 from public.job_action_permissions g
      where g.user_id = p.id
        and g.action_key = 'jobs.create'
        and g.revoked_at is null
        and (g.expires_at is null or g.expires_at > now())
    )
  order by p.id
  limit 1;

  if v_admin is null then
    raise exception 'business_estimate_031_test_fixture_missing: active Admin with jobs.create grant required';
  end if;

  perform set_config('request.jwt.claim.sub', v_admin::text, true);

  select * into v_created
  from public.admin_create_reservation(
    v_reservation,
    'M031 concurrency fixture',
    'm031-concurrency@example.test',
    '+53000003101',
    'solar_panels',
    current_date + 7,
    'morning',
    'Disposable local fixture',
    'business estimate concurrency test'
  );

  if v_created.id is distinct from v_reservation then
    raise exception 'business_estimate_031_fixture_creation_failed';
  end if;

  -- First writer advances version 0 -> 1.
  v_first_version := public.admin_save_business_estimate_v2(
    v_reservation, null, '[]'::jsonb, '[]'::jsonb,
    'm031-operation-first', 0
  );
  if v_first_version <> 1 then
    raise exception 'business_estimate_031_first_write_version_invalid: %', v_first_version;
  end if;

  -- Same operation key is idempotent, even when client retries old expected version.
  v_replay_version := public.admin_save_business_estimate_v2(
    v_reservation, null, '[]'::jsonb, '[]'::jsonb,
    'm031-operation-first', 0
  );
  if v_replay_version <> 1 then
    raise exception 'business_estimate_031_idempotent_replay_failed: %', v_replay_version;
  end if;

  -- A different writer with stale expected version must receive a conflict.
  begin
    perform public.admin_save_business_estimate_v2(
      v_reservation, null, '[]'::jsonb, '[]'::jsonb,
      'm031-operation-stale', 0
    );
    raise exception 'business_estimate_031_stale_write_not_rejected';
  exception when others then
    if sqlerrm not like 'business_estimate_conflict:%' then
      raise;
    end if;
  end;

  v_remote := public.admin_get_business_estimate(v_reservation);
  if (v_remote->>'version')::bigint <> 1 then
    raise exception 'business_estimate_031_remote_version_changed_after_conflict';
  end if;
  if (select last_operation_key
      from public.business_estimate_sync_state
      where reservation_id = v_reservation) <> 'm031-operation-first' then
    raise exception 'business_estimate_031_stale_write_overwrote_operation_key';
  end if;
end;
$$;

rollback;
