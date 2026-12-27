-- Integration tests for migration 054.
-- Run against a disposable/staging database after applying migration 054.
-- All fixture reservations are rolled back; existing staff profiles/grants are reused.
begin;

do $$
declare
  v_engineer uuid;
  v_admin uuid;
  v_operator uuid;
  v_engineer_reservation uuid := gen_random_uuid();
  v_admin_reservation uuid := gen_random_uuid();
  v_spoof_reservation uuid := gen_random_uuid();
  v_result public.reservations;
  v_replay public.reservations;
  v_tracking_code text;
begin
  select p.id into v_engineer
  from public.profiles p
  where p.is_active = true
    and p.operational_role = 'engineer'
    and exists (
      select 1 from public.job_action_permissions g
      where g.user_id = p.id
        and g.action_key = 'jobs.create'
        and g.revoked_at is null
        and (g.expires_at is null or g.expires_at > now())
    )
  order by p.id
  limit 1;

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

  select p.id into v_operator
  from public.profiles p
  where p.is_active = true
    and p.operational_role = 'operator'
  order by p.id
  limit 1;

  if v_engineer is null or v_admin is null or v_operator is null then
    raise exception 'migration_054_test_fixtures_missing: require active Engineer, Admin and Operator profiles; Engineer/Admin need jobs.create grants';
  end if;

  -- Engineer creation: pending + self-assigned + immutable actor.
  perform set_config('request.jwt.claim.sub', v_engineer::text, true);
  select * into v_result
  from public.admin_create_reservation(
    v_engineer_reservation, 'M054 Engineer', 'm054-engineer@example.test',
    '+53000005401', 'solar_panels', current_date + 7, 'morning',
    'Test location', 'Migration 054'
  );

  if v_result.assigned_to is distinct from v_engineer
     or v_result.created_by is distinct from v_engineer
     or v_result.status is distinct from 'pending'::public.reservation_status then
    raise exception 'migration_054_engineer_auto_assignment_failed';
  end if;

  -- Same actor + same UUID + same payload is idempotent.
  select * into v_replay
  from public.admin_create_reservation(
    v_engineer_reservation, 'M054 Engineer', 'm054-engineer@example.test',
    '+53000005401', 'solar_panels', current_date + 7, 'morning',
    'Test location', 'Migration 054'
  );

  if v_replay.id is distinct from v_result.id
     or v_replay.created_at is distinct from v_result.created_at
     or v_replay.assigned_to is distinct from v_engineer then
    raise exception 'migration_054_same_actor_replay_failed';
  end if;

  -- Same actor and UUID with a changed payload is a conflict, not an update.
  begin
    perform public.admin_create_reservation(
      v_engineer_reservation, 'M054 Engineer changed', 'm054-engineer@example.test',
      '+53000005401', 'solar_panels', current_date + 7, 'morning',
      'Test location', 'Migration 054'
    );
    raise exception 'migration_054_payload_conflict_not_rejected';
  exception when others then
    if sqlerrm <> 'reservation_id_conflict' then raise; end if;
  end;

  -- Admin may later unassign/reassign; replay must not overwrite that decision.
  perform set_config('request.jwt.claim.sub', v_admin::text, true);
  perform public.admin_assign_reservation_engineer(v_engineer_reservation, null);

  perform set_config('request.jwt.claim.sub', v_engineer::text, true);
  select * into v_replay
  from public.admin_create_reservation(
    v_engineer_reservation, 'M054 Engineer', 'm054-engineer@example.test',
    '+53000005401', 'solar_panels', current_date + 7, 'morning',
    'Test location', 'Migration 054'
  );

  if v_replay.assigned_to is not null then
    raise exception 'migration_054_replay_overwrote_admin_assignment';
  end if;

  -- A different actor cannot replay another user's UUID.
  perform set_config('request.jwt.claim.sub', v_admin::text, true);
  begin
    perform public.admin_create_reservation(
      v_engineer_reservation, 'M054 Engineer', 'm054-engineer@example.test',
      '+53000005401', 'solar_panels', current_date + 7, 'morning',
      'Test location', 'Migration 054'
    );
    raise exception 'migration_054_actor_conflict_not_rejected';
  exception when others then
    if sqlerrm <> 'reservation_actor_conflict' then raise; end if;
  end;

  -- Admin creation remains unassigned.
  select * into v_result
  from public.admin_create_reservation(
    v_admin_reservation, 'M054 Admin', 'm054-admin@example.test',
    '+53000005402', 'solar_panels', current_date + 8, 'afternoon',
    'Test location', 'Migration 054'
  );

  if v_result.assigned_to is not null
     or v_result.created_by is distinct from v_admin
     or v_result.status is distinct from 'pending'::public.reservation_status then
    raise exception 'migration_054_admin_creation_failed';
  end if;

  -- Operator cannot create.
  perform set_config('request.jwt.claim.sub', v_operator::text, true);
  begin
    perform public.admin_create_reservation(
      gen_random_uuid(), 'M054 Operator', 'm054-operator@example.test',
      '+53000005403', 'solar_panels', current_date + 9, 'morning',
      'Test location', 'Migration 054'
    );
    raise exception 'migration_054_operator_creation_not_rejected';
  exception when others then
    if sqlerrm <> 'job_action_forbidden: jobs.create' then raise; end if;
  end;

  -- Direct INSERT cannot spoof an Engineer/Admin assignee.
  perform set_config('request.jwt.claim.sub', v_engineer::text, true);
  begin
    insert into public.reservations (
      id, tracking_code, customer_name, customer_email, customer_phone,
      service_category, preferred_date, preferred_time_slot, address,
      status, assigned_to
    ) values (
      v_spoof_reservation, 'M054-' || replace(gen_random_uuid()::text, '-', ''),
      'M054 Spoof', 'm054-spoof@example.test', '+53000005404',
      'solar_panels', current_date + 10, 'morning', 'Test location',
      'pending', v_admin
    );
    raise exception 'migration_054_engineer_assignment_spoof_not_rejected';
  exception when others then
    if sqlerrm <> 'reservation_assignment_actor_mismatch' then raise; end if;
  end;

  -- Creator identity cannot be changed after insertion.
  perform set_config('request.jwt.claim.sub', v_admin::text, true);
  begin
    update public.reservations
    set created_by = v_engineer
    where id = v_admin_reservation;
    raise exception 'migration_054_creator_mutation_not_rejected';
  exception when others then
    if sqlerrm <> 'reservation_creator_immutable' then raise; end if;
  end;
end;
$$;

rollback;
