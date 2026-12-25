-- P0 authorization matrix integration test for migration 059.
-- Run only on a disposable database. Every fixture and grant mutation is rolled back.
begin;

do $test$
declare
  v_engineer_old uuid;
  v_engineer_new uuid;
  v_admin uuid;
  v_operator uuid;
  v_fixture_admin uuid := gen_random_uuid();
  v_fixture_engineer_old uuid := gen_random_uuid();
  v_fixture_engineer_new uuid := gen_random_uuid();
  v_fixture_operator uuid := gen_random_uuid();
  v_fixture_support uuid := gen_random_uuid();
  v_fixture_sales uuid := gen_random_uuid();
  v_reservation_id uuid := gen_random_uuid();
  v_completed_reservation_id uuid := gen_random_uuid();
  v_closeout_id uuid;
  v_result public.reservations;
  v_grant_id uuid;
  v_table text;
begin
  -- Disposable branch fixtures. auth.users triggers create linked profiles;
  -- the surrounding transaction removes all six users and grants on rollback.
  insert into auth.users (
    id, email, aud, role, raw_user_meta_data, email_confirmed_at, created_at, updated_at
  ) values
    (v_fixture_admin, 'p059-admin@example.test', 'authenticated', 'authenticated',
      '{"full_name":"P059 Admin"}'::jsonb, now(), now(), now()),
    (v_fixture_engineer_old, 'p059-engineer-old@example.test', 'authenticated', 'authenticated',
      '{"full_name":"P059 Engineer Old"}'::jsonb, now(), now(), now()),
    (v_fixture_engineer_new, 'p059-engineer-new@example.test', 'authenticated', 'authenticated',
      '{"full_name":"P059 Engineer New"}'::jsonb, now(), now(), now()),
    (v_fixture_operator, 'p059-operator@example.test', 'authenticated', 'authenticated',
      '{"full_name":"P059 Operator"}'::jsonb, now(), now(), now()),
    (v_fixture_support, 'p059-support@example.test', 'authenticated', 'authenticated',
      '{"full_name":"P059 Support"}'::jsonb, now(), now(), now()),
    (v_fixture_sales, 'p059-sales@example.test', 'authenticated', 'authenticated',
      '{"full_name":"P059 Sales"}'::jsonb, now(), now(), now());

  update public.profiles set role = 'admin', operational_role = null
  where id = v_fixture_admin;
  update public.profiles set operational_role = 'engineer'
  where id in (v_fixture_engineer_old, v_fixture_engineer_new);
  update public.profiles set operational_role = 'operator'
  where id = v_fixture_operator;
  update public.profiles set role = 'support', operational_role = null
  where id = v_fixture_support;
  update public.profiles set role = 'sales', operational_role = null
  where id = v_fixture_sales;

  insert into public.job_action_permissions(user_id, action_key, granted_by, grant_reason)
  values
    (v_fixture_admin, 'jobs.assign_engineer', v_fixture_admin, 'P059 disposable test fixture'),
    (v_fixture_admin, 'jobs.read_team', v_fixture_admin, 'P059 disposable test fixture'),
    (v_fixture_engineer_old, 'jobs.create', v_fixture_admin, 'P059 disposable test fixture'),
    (v_fixture_engineer_old, 'jobs.status.write', v_fixture_admin, 'P059 disposable test fixture'),
    (v_fixture_engineer_new, 'jobs.create', v_fixture_admin, 'P059 disposable test fixture'),
    (v_fixture_engineer_new, 'jobs.status.write', v_fixture_admin, 'P059 disposable test fixture'),
    (v_fixture_engineer_new, 'jobs.forecast.write', v_fixture_admin, 'P059 disposable test fixture'),
    (v_fixture_engineer_new, 'jobs.attachments.write', v_fixture_admin, 'P059 disposable test fixture'),
    (v_fixture_engineer_new, 'jobs.cancel', v_fixture_admin, 'P059 disposable test fixture'),
    (v_fixture_engineer_new, 'jobs.read_team', v_fixture_admin, 'P059 disposable test fixture'),
    (v_fixture_engineer_new, 'jobs.assign_operators', v_fixture_admin, 'P059 disposable test fixture'),
    (v_fixture_engineer_new, 'jobs.quotation.write', v_fixture_admin, 'P059 disposable test fixture'),
    (v_fixture_engineer_new, 'jobs.quotation.share', v_fixture_admin, 'P059 disposable test fixture'),
    (v_fixture_engineer_new, 'jobs.close', v_fixture_admin, 'P059 disposable test fixture'),
    (v_fixture_engineer_new, 'jobs.budget.write', v_fixture_admin, 'P059 disposable test fixture'),
    (v_fixture_operator, 'jobs.consumption.write', v_fixture_admin, 'P059 disposable test fixture'),
    (v_fixture_operator, 'jobs.read_team', v_fixture_admin, 'P059 disposable test fixture'),
    (v_fixture_support, 'jobs.read_team', v_fixture_admin, 'P059 disposable test fixture'),
    (v_fixture_sales, 'jobs.read_team', v_fixture_admin, 'P059 disposable test fixture');

  -- Use only the exact users created above. Never select ambient project users.
  v_engineer_old := v_fixture_engineer_old;
  v_engineer_new := v_fixture_engineer_new;
  v_admin := v_fixture_admin;
  v_operator := v_fixture_operator;

  if not exists (
    select 1 from public.profiles p
    where p.id = v_engineer_old and p.is_active
      and p.operational_role = 'engineer'
  ) or not exists (
    select 1 from public.profiles p
    where p.id = v_engineer_new and p.is_active
      and p.operational_role = 'engineer'
  ) or not exists (
    select 1 from public.profiles p
    where p.id = v_admin and p.is_active
      and p.role = 'admin' and p.operational_role is null
  ) or not exists (
    select 1 from public.profiles p
    where p.id = v_operator and p.is_active
      and p.operational_role = 'operator'
  ) then
    raise exception 'authorization_059_fixture_profiles_invalid';
  end if;

  if (
    select count(distinct g.action_key)
    from public.job_action_permissions g
    where g.user_id = v_engineer_old
      and g.action_key in ('jobs.create', 'jobs.status.write')
      and g.revoked_at is null
      and (g.expires_at is null or g.expires_at > now())
  ) <> 2 or (
    select count(distinct g.action_key)
    from public.job_action_permissions g
    where g.user_id = v_engineer_new
      and g.action_key in (
        'jobs.create', 'jobs.status.write', 'jobs.forecast.write',
        'jobs.attachments.write', 'jobs.cancel', 'jobs.read_team',
        'jobs.assign_operators', 'jobs.quotation.write',
        'jobs.quotation.share', 'jobs.close', 'jobs.budget.write'
      )
      and g.revoked_at is null
      and (g.expires_at is null or g.expires_at > now())
  ) <> 11 then
    raise exception 'authorization_059_fixture_engineer_grants_invalid';
  end if;

  if not exists (
    select 1 from public.job_action_permissions g
    where g.user_id = v_operator and g.action_key = 'jobs.consumption.write'
      and g.revoked_at is null and (g.expires_at is null or g.expires_at > now())
  ) then
    raise exception 'authorization_059_fixture_operator_grant_invalid';
  end if;

  -- Engineer creates and is assigned automatically.
  perform set_config('request.jwt.claim.sub', v_engineer_old::text, true);
  select * into v_result
  from public.admin_create_reservation(
    v_reservation_id, 'P059 Authorization', 'p059-authorization@example.test',
    '+53000005901', 'solar_panels', current_date + 5, 'morning',
    'Test fixture', 'P0 authorization matrix test'
  );
  if v_result.assigned_to is distinct from v_engineer_old
     or v_result.created_by is distinct from v_engineer_old
     or v_result.status is distinct from 'pending'::public.reservation_status then
    raise exception 'authorization_059_engineer_creation_failed';
  end if;

  if not public.has_job_action_permission('jobs.status.write', v_reservation_id) then
    raise exception 'authorization_059_initial_engineer_access_failed';
  end if;

  perform set_config('request.jwt.claim.sub', v_fixture_support::text, true);
  if not public.has_job_action_permission('jobs.read_team', v_reservation_id)
     or public.has_job_action_permission('jobs.status.write', v_reservation_id)
     or public.has_job_action_permission('jobs.consumption.write', v_reservation_id) then
    raise exception 'authorization_059_support_read_only_matrix_failed';
  end if;

  perform set_config('request.jwt.claim.sub', v_fixture_sales::text, true);
  if not public.has_job_action_permission('jobs.read_team', v_reservation_id)
     or public.has_job_action_permission('jobs.status.write', v_reservation_id)
     or public.has_job_action_permission('jobs.consumption.write', v_reservation_id) then
    raise exception 'authorization_059_sales_read_only_matrix_failed';
  end if;

  -- Admin reassignment immediately removes old Engineer context.
  perform set_config('request.jwt.claim.sub', v_admin::text, true);
  perform public.admin_assign_reservation_engineer(v_reservation_id, v_engineer_new);

  perform set_config('request.jwt.claim.sub', v_engineer_old::text, true);
  if public.has_job_action_permission('jobs.status.write', v_reservation_id) then
    raise exception 'authorization_059_previous_engineer_retained_access';
  end if;

  perform set_config('request.jwt.claim.sub', v_engineer_new::text, true);
  if not public.has_job_action_permission('jobs.status.write', v_reservation_id) then
    raise exception 'authorization_059_new_engineer_not_authorized';
  end if;
  if not public.has_job_action_permission('jobs.assign_operators', v_reservation_id) then
    raise exception 'authorization_059_engineer_operator_assignment_denied';
  end if;
  if not public.has_job_action_permission('jobs.quotation.write', v_reservation_id)
     or not public.has_job_action_permission('jobs.quotation.share', v_reservation_id) then
    raise exception 'authorization_059_engineer_quotation_denied_in_pending';
  end if;

  -- Expired and revoked grants must fail even while role and assignment match.
  select g.id into v_grant_id
  from public.job_action_permissions g
  where g.user_id = v_engineer_new and g.action_key = 'jobs.forecast.write'
    and g.revoked_at is null;
  if v_grant_id is null then raise exception 'authorization_059_forecast_grant_missing'; end if;
  update public.job_action_permissions
  set expires_at = now() - interval '1 second'
  where id = v_grant_id;
  if public.has_job_action_permission('jobs.forecast.write', v_reservation_id) then
    raise exception 'authorization_059_expired_grant_authorized';
  end if;
  execute 'set local role authenticated';
  begin
    perform public.admin_save_business_estimate_v2(
      v_reservation_id, '{}'::jsonb, '[]'::jsonb, '[]'::jsonb,
      'p059-expired-grant', 0
    );
    raise exception 'authorization_059_expired_grant_rpc_write_succeeded';
  exception when others then
    if sqlerrm <> 'job_action_forbidden: jobs.forecast.write' then raise; end if;
  end;
  execute 'reset role';
  update public.job_action_permissions
  set expires_at = null
  where id = v_grant_id;


  select g.id into v_grant_id
  from public.job_action_permissions g
  where g.user_id = v_engineer_new and g.action_key = 'jobs.budget.write'
    and g.revoked_at is null;
  if v_grant_id is null then raise exception 'authorization_059_budget_grant_missing'; end if;
  if not public.has_job_action_permission('jobs.budget.write', v_reservation_id) then
    raise exception 'authorization_059_budget_grant_initially_denied';
  end if;
  update public.job_action_permissions
  set revoked_at = now(),
      revoked_by = v_admin,
      revocation_reason = 'P059 rollback-only revocation test'
  where id = v_grant_id;
  if public.has_job_action_permission('jobs.budget.write', v_reservation_id) then
    raise exception 'authorization_059_revoked_grant_authorized';
  end if;
  execute 'set local role authenticated';
  begin
    perform public.admin_save_business_estimate_v2(
      v_reservation_id, '{}'::jsonb, '[]'::jsonb, '[]'::jsonb,
      'p059-revoked-grant', 0
    );
    raise exception 'authorization_059_revoked_grant_rpc_write_succeeded';
  exception when others then
    if sqlerrm <> 'job_action_forbidden: jobs.forecast.write' then raise; end if;
  end;
  execute 'reset role';

  -- Seed operational child rows while reservation is mutable. All rows roll back.
  insert into public.labor_estimates (
    id, reservation_id, panel_count, panel_installation_amount,
    base_installation_amount, roof_adjustment_percent, roof_adjustment_amount,
    backup_installation_amount, grounding_amount, calculated_cost,
    original_amount, discount_amount, final_amount, policy_version, created_by
  ) values (
    gen_random_uuid(), v_reservation_id, 1, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0,
    'p059-test', v_engineer_new
  );
  insert into public.reservation_consumable_estimates (
    id, reservation_id, product_id, description, quantity, unit, estimated_unit_cost
  ) values (gen_random_uuid(), v_reservation_id, gen_random_uuid(), 'P059 fixture', 1, 'unit', 0);
  insert into public.customer_provided_materials (
    id, reservation_id, description, quantity, unit, recorded_by
  ) values (gen_random_uuid(), v_reservation_id, 'P059 fixture', 1, 'unit', v_engineer_new);
  insert into public.business_estimate_sync_state (reservation_id)
  values (v_reservation_id);
  insert into public.reservation_technical_surveys (
    reservation_id, survey_data, updated_by
  ) values (v_reservation_id, '{}'::jsonb, v_engineer_new);
  insert into public.reservation_quotations (
    reservation_id, quotation_data, generated_by, updated_by
  ) values (v_reservation_id, '{}'::jsonb, v_engineer_new, v_engineer_new);
  -- Restore test actor grant for status transitions; transaction rollback restores original grants.
  perform set_config('request.jwt.claim.sub', v_engineer_new::text, true);
  perform public.admin_update_reservation_status(v_reservation_id, 'confirmed');
  perform public.admin_update_reservation_status(v_reservation_id, 'in_progress');

  if not public.has_job_action_permission('jobs.close', v_reservation_id) then
    raise exception 'authorization_059_engineer_close_denied_in_progress';
  end if;

  perform public.engineer_set_reservation_operator(v_reservation_id, v_operator, true);
  perform set_config('request.jwt.claim.sub', v_operator::text, true);
  if not public.has_job_action_permission('jobs.consumption.write', v_reservation_id) then
    raise exception 'authorization_059_assigned_operator_denied';
  end if;
  if public.has_job_action_permission('jobs.status.write', v_reservation_id) then
    raise exception 'authorization_059_operator_received_engineer_action';
  end if;

  perform set_config('request.jwt.claim.sub', v_engineer_new::text, true);
  perform public.engineer_set_reservation_operator(v_reservation_id, v_operator, false);
  perform set_config('request.jwt.claim.sub', v_operator::text, true);
  if public.has_job_action_permission('jobs.consumption.write', v_reservation_id) then
    raise exception 'authorization_059_removed_operator_retained_access';
  end if;

  -- Reassign Operator for terminal-state denial coverage.
  perform set_config('request.jwt.claim.sub', v_engineer_new::text, true);
  perform public.engineer_set_reservation_operator(v_reservation_id, v_operator, true);

  -- Cancellation creates required liquidation record and transitions to terminal.
  perform set_config('request.jwt.claim.sub', v_engineer_new::text, true);
  perform public.cancel_reservation_job(
    'p059-cancel-' || v_reservation_id::text,
    v_reservation_id,
    0,
    'P059 terminal-state test',
    'Rollback-only fixture'
  );

  if public.has_job_action_permission('jobs.read_team', v_reservation_id) is distinct from true then
    raise exception 'authorization_059_terminal_read_denied';
  end if;
  if public.has_job_action_permission('jobs.status.write', v_reservation_id)
     or public.has_job_action_permission('jobs.close', v_reservation_id)
     or public.has_job_action_permission('jobs.cancel', v_reservation_id)
     or public.has_job_action_permission('jobs.forecast.write', v_reservation_id)
     or public.has_job_action_permission('jobs.quotation.write', v_reservation_id)
     or public.has_job_action_permission('jobs.assign_operators', v_reservation_id)
     or public.has_job_action_permission('jobs.attachments.write', v_reservation_id) then
    raise exception 'authorization_059_terminal_mutation_authorized';
  end if;

  perform set_config('request.jwt.claim.sub', v_operator::text, true);
  if public.has_job_action_permission('jobs.consumption.write', v_reservation_id) then
    raise exception 'authorization_059_terminal_operator_mutation_authorized';
  end if;

  begin
    update public.reservations
    set notes = 'P059 terminal mutation attempt'
    where id = v_reservation_id;
    raise exception 'authorization_059_terminal_reservation_update_not_rejected';
  exception when others then
    if sqlerrm <> 'terminal_reservation_immutable' then raise; end if;
  end;

  perform set_config('request.jwt.claim.sub', v_engineer_new::text, true);
  -- A closeout row exists only for the completed fixture; cancelled INSERT is tested separately.
  begin
    insert into public.job_closeouts (reservation_id) values (v_reservation_id);
    raise exception 'authorization_059_cancelled_closeout_insert_not_rejected';
  exception when others then
    if sqlerrm <> 'terminal_reservation_work_records_immutable' then raise; end if;
  end;

  -- Exercise real INSERT/UPDATE/DELETE statements against every terminal child table.
  -- BEFORE triggers must reject each operation with the same immutable-record error.
  foreach v_table in array array[
    'labor_estimates',
    'reservation_consumable_estimates',
    'customer_provided_materials',
    'business_estimate_sync_state',
    'reservation_technical_surveys',
    'reservation_quotations',
    'reservation_operators',
    'reservation_assignment_events',
    'job_cancellations'
  ] loop
    begin
      execute format('insert into public.%I (reservation_id) values ($1)', v_table)
        using v_reservation_id;
      raise exception 'authorization_059_terminal_child_insert_not_rejected: %', v_table;
    exception when others then
      if sqlerrm like 'authorization_059_terminal_child_insert_not_rejected:%' then raise; end if;
    end;

    begin
      execute format(
        'update public.%I set reservation_id = reservation_id where reservation_id = $1',
        v_table
      ) using v_reservation_id;
      raise exception 'authorization_059_terminal_child_update_not_rejected: %', v_table;
    exception when others then
      if sqlerrm like 'authorization_059_terminal_child_update_not_rejected:%' then raise; end if;
    end;

    begin
      execute format('delete from public.%I where reservation_id = $1', v_table)
        using v_reservation_id;
      raise exception 'authorization_059_terminal_child_delete_not_rejected: %', v_table;
    exception when others then
      if sqlerrm like 'authorization_059_terminal_child_delete_not_rejected:%' then raise; end if;
    end;
  end loop;

  -- The closeout RPC created the completed reservation's job_closeouts row.
  begin
    update public.job_closeouts
    set reservation_id = reservation_id
    where reservation_id = v_completed_reservation_id;
    raise exception 'authorization_059_completed_closeout_update_not_rejected';
  exception when others then
    if sqlerrm <> 'terminal_reservation_work_records_immutable' then raise; end if;
  end;
  begin
    delete from public.job_closeouts
    where reservation_id = v_completed_reservation_id;
    if not found then
      raise exception 'authorization_059_completed_closeout_fixture_missing';
    end if;
    raise exception 'authorization_059_completed_closeout_delete_not_rejected';
  exception when others then
    if sqlerrm <> 'terminal_reservation_work_records_immutable' then raise; end if;
  end;

  -- Admin assignment grant must not imply operational status permission.
  perform set_config('request.jwt.claim.sub', v_admin::text, true);
  if public.has_job_action_permission('jobs.status.write', v_reservation_id) then
    raise exception 'authorization_059_admin_gained_operational_status';
  end if;

  -- Completed terminal state is tested through the real closeout RPC.
  perform set_config('request.jwt.claim.sub', v_engineer_new::text, true);
  perform public.admin_create_reservation(
    v_completed_reservation_id, 'P059 Completed', 'p059-completed@example.test',
    '+53000005902', 'solar_panels', current_date + 6, 'morning',
    'Test fixture', 'P0 completed terminal test'
  );
  perform public.admin_update_reservation_status(v_completed_reservation_id, 'confirmed');
  perform public.admin_update_reservation_status(v_completed_reservation_id, 'in_progress');
  v_closeout_id := public.close_reservation_job(
    'p059-close-' || v_completed_reservation_id::text,
    v_completed_reservation_id,
    0,
    0,
    'P059 completed-state test',
    true,
    300,
    now(),
    'DIRECTORIO_CUBANO'
  );
  if v_closeout_id is null then
    raise exception 'authorization_059_closeout_not_created';
  end if;
  if public.has_job_action_permission('jobs.read_team', v_completed_reservation_id) is distinct from true
     or public.has_job_action_permission('jobs.close', v_completed_reservation_id)
     or public.has_job_action_permission('jobs.quotation.write', v_completed_reservation_id)
     or public.has_job_action_permission('jobs.attachments.write', v_completed_reservation_id) then
    raise exception 'authorization_059_completed_terminal_matrix_failed';
  end if;

  begin
    update public.reservations
    set notes = 'P059 completed terminal mutation attempt'
    where id = v_completed_reservation_id;
    raise exception 'authorization_059_completed_reservation_update_not_rejected';
  exception when others then
    if sqlerrm <> 'terminal_reservation_immutable' then raise; end if;
  end;

  -- Assert terminal guard is installed on every operational child table.
  foreach v_table in array array[
    'labor_estimates',
    'reservation_consumable_estimates',
    'customer_provided_materials',
    'business_estimate_sync_state',
    'reservation_technical_surveys',
    'reservation_quotations',
    'reservation_operators',
    'reservation_assignment_events',
    'job_closeouts',
    'job_cancellations'
  ] loop
    if to_regclass(format('public.%I', v_table)) is not null
       and not exists (
         select 1
         from pg_trigger t
         join pg_class c on c.oid = t.tgrelid
         join pg_namespace n on n.oid = c.relnamespace
         where n.nspname = 'public'
           and c.relname = v_table
           and t.tgname = 'terminal_reservation_owned_record_guard'
           and not t.tgisinternal
           and t.tgenabled <> 'D'
       ) then
      raise exception 'authorization_059_terminal_child_guard_missing: %', v_table;
    end if;
  end loop;
end;
$test$;

rollback;
