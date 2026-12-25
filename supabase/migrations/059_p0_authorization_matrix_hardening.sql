-- SOLUX P0: centralize active-grant, assignment and terminal-state authorization.
-- Forward-only. Does not mutate users, grants, reservations or staging data.
begin;

-- Role membership is evaluated against the current active profile and active
-- operational-role matrix. A revoked/expired grant is never treated as active.
create or replace function public.job_action_role_allowed(
  p_user_id uuid,
  p_action_key text
)
returns boolean
language sql
stable
security definer
set search_path = ''
as $$
  select exists (
    select 1
    from public.profiles p
    join public.job_action_catalog c
      on c.action_key = p_action_key
    where p.id = p_user_id
      and p.is_active = true
      and (
        (
          p.operational_role is null
          and p.role::text = any(c.allowed_roles)
        )
        or (
          p.role::text <> 'admin'
          and exists (
            select 1
            from public.operational_roles r
            join public.operational_role_actions a
              on a.operational_role_code = r.code
            where r.code = p.operational_role
              and r.is_active = true
              and a.action_key = p_action_key
          )
        )
      )
  );
$$;

create or replace function public.has_job_action_permission(
  p_action_key text,
  p_reservation_id uuid default null
)
returns boolean
language plpgsql
stable
security definer
set search_path = ''
as $$
declare
  v_status public.reservation_status;
begin
  if auth.uid() is null
     or p_action_key is null
     or not public.job_action_role_allowed(auth.uid(), p_action_key)
     or not exists (
       select 1
       from public.job_action_permissions g
       where g.user_id = auth.uid()
         and g.action_key = p_action_key
         and g.revoked_at is null
         and (g.expires_at is null or g.expires_at > now())
     ) then
    return false;
  end if;

  -- These actions are intentionally usable without a reservation context.
  if p_reservation_id is null then
    return p_action_key in (
      'jobs.read_team',
      'jobs.create',
      'jobs.assign_engineer',
      'jobs.assign_operators'
    );
  end if;

  select r.status
    into v_status
  from public.reservations r
  where r.id = p_reservation_id;

  if not found then
    return false;
  end if;

  if p_action_key = 'jobs.read_team' then
    return true;
  end if;

  -- No operational mutation is allowed after either terminal state.
  if v_status in ('completed', 'cancelled') then
    return false;
  end if;

  case p_action_key
    when 'jobs.create' then
      return false;
    when 'jobs.assign_engineer' then
      return true;
    when 'jobs.assign_operators' then
      return public.is_reservation_engineer(p_reservation_id);
    when 'jobs.labor.write' then
      return public.is_reservation_engineer(p_reservation_id);
    when 'jobs.budget.write' then
      return public.is_reservation_engineer(p_reservation_id);
    when 'jobs.forecast.write' then
      return public.is_reservation_engineer(p_reservation_id);
    when 'jobs.status.write' then
      return public.is_reservation_engineer(p_reservation_id);
    when 'jobs.close' then
      return public.is_reservation_engineer(p_reservation_id);
    when 'jobs.cancel' then
      return public.is_reservation_engineer(p_reservation_id);
    when 'jobs.quotation.write' then
      return v_status in ('pending', 'confirmed')
        and (
          (public.current_user_role() = 'admin'
            and public.current_operational_role() is null)
          or public.is_reservation_engineer(p_reservation_id)
        );
    when 'jobs.quotation.share' then
      return v_status in ('pending', 'confirmed')
        and (
          (public.current_user_role() = 'admin'
            and public.current_operational_role() is null)
          or public.is_reservation_engineer(p_reservation_id)
        );
    when 'jobs.consumption.write' then
      return v_status = 'in_progress'
        and public.is_reservation_operator(p_reservation_id);
    when 'jobs.attachments.write' then
      return public.is_reservation_engineer(p_reservation_id)
        or public.is_reservation_operator(p_reservation_id);
    else
      return false;
  end case;
end;
$$;

-- Reservation notes are operational writes too: require the responsible
-- Engineer's active status-write grant, not merely an assigned role.
create or replace function public.guard_operational_reservation_updates()
returns trigger
language plpgsql
security definer
set search_path = ''
as $$
begin
  if old.status in ('completed', 'cancelled') then
    return new;
  end if;

  if old.assigned_to is distinct from new.assigned_to
     and not public.has_job_action_permission('jobs.assign_engineer', null) then
    raise exception 'only_admin_can_assign_engineer';
  end if;

  if old.status is distinct from new.status
     and not public.has_job_action_permission(
       case new.status::text
         when 'completed' then 'jobs.close'
         when 'cancelled' then 'jobs.cancel'
         else 'jobs.status.write'
       end,
       old.id
     ) then
    raise exception 'only_assigned_engineer_can_change_status';
  end if;

  if old.notes is distinct from new.notes
     and not public.has_job_action_permission('jobs.status.write', old.id) then
    raise exception 'job_action_forbidden: jobs.status.write';
  end if;

  if exists (
    select 1
    from public.profiles p
    join public.operational_roles r on r.code = p.operational_role and r.is_active = true
    join public.operational_role_actions a
      on a.operational_role_code = r.code
     and a.action_key = 'jobs.assign_operators'
    where p.id = auth.uid() and p.is_active = true
  ) and (
    (to_jsonb(new) - array['notes', 'status', 'updated_at'])
    is distinct from
    (to_jsonb(old) - array['notes', 'status', 'updated_at'])
  ) then
    raise exception 'engineer_reservation_fields_restricted';
  end if;

  return new;
end;
$$;

revoke all on function public.guard_operational_reservation_updates()
  from public, anon, authenticated;

-- Terminal reservations are immutable except for the bookkeeping timestamp.
create or replace function public.guard_terminal_reservation_update()
returns trigger
language plpgsql
security definer
set search_path = ''
as $$
begin
  if old.status in ('completed', 'cancelled')
     and (to_jsonb(new) - array['updated_at'])
       is distinct from (to_jsonb(old) - array['updated_at']) then
    raise exception 'terminal_reservation_immutable';
  end if;
  return new;
end;
$$;

drop trigger if exists terminal_reservation_update_guard on public.reservations;
create trigger terminal_reservation_update_guard
before update on public.reservations
for each row execute function public.guard_terminal_reservation_update();

-- Keep the terminal-state check consistent for every reservation-owned record.
-- Existing workflow-specific triggers continue enforcing transition rules.
create or replace function public.guard_terminal_reservation_owned_record()
returns trigger
language plpgsql
security definer
set search_path = ''
as $$
declare
  v_old_reservation_id uuid;
  v_new_reservation_id uuid;
begin
  if tg_op <> 'INSERT' then
    v_old_reservation_id := (to_jsonb(old)->>'reservation_id')::uuid;
  end if;
  if tg_op <> 'DELETE' then
    v_new_reservation_id := (to_jsonb(new)->>'reservation_id')::uuid;
  end if;

  if v_old_reservation_id is not null and exists (
    select 1
    from public.reservations r
    where r.id = v_old_reservation_id
      and r.status in ('completed', 'cancelled')
  ) then
    raise exception 'terminal_reservation_work_records_immutable';
  end if;

  if v_new_reservation_id is not null and exists (
    select 1
    from public.reservations r
    where r.id = v_new_reservation_id
      and r.status in ('completed', 'cancelled')
  ) then
    raise exception 'terminal_reservation_work_records_immutable';
  end if;

  if tg_op = 'DELETE' then
    return old;
  end if;
  return new;
end;
$$;

-- Extend terminal immutability to operational data not covered by migration 016.
do $migration$
declare
  v_table text;
begin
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
    if to_regclass(format('public.%I', v_table)) is not null then
      execute format(
        'drop trigger if exists terminal_reservation_owned_record_guard on public.%I',
        v_table
      );
      execute format(
        'create trigger terminal_reservation_owned_record_guard
         before insert or update or delete on public.%I
         for each row execute function public.guard_terminal_reservation_owned_record()',
        v_table
      );
    end if;
  end loop;
end;
$migration$;

-- Attachment writes use the same grant + current assignment + terminal-state
-- decision as RPC and table writes.
create or replace function public.can_access_job_attachment(
  p_object_name text,
  p_write boolean default false
)
returns boolean
language plpgsql
stable
security definer
set search_path = ''
as $$
declare
  v_reservation_id uuid;
begin
  if p_object_name is null
     or p_object_name !~ '^jobs/[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}/[^/]+$' then
    return false;
  end if;

  v_reservation_id := split_part(p_object_name, '/', 2)::uuid;

  if p_write then
    return public.has_job_action_permission('jobs.attachments.write', v_reservation_id);
  end if;

  return public.can_access_reservation_work(v_reservation_id);
end;
$$;

revoke all on function public.job_action_role_allowed(uuid, text)
  from public, anon, authenticated;
revoke all on function public.has_job_action_permission(text, uuid)
  from public, anon;
revoke all on function public.guard_terminal_reservation_update()
  from public, anon, authenticated;
revoke all on function public.guard_terminal_reservation_owned_record()
  from public, anon, authenticated;
revoke all on function public.can_access_job_attachment(text, boolean)
  from public, anon;
grant execute on function public.has_job_action_permission(text, uuid)
  to authenticated;
grant execute on function public.can_access_job_attachment(text, boolean)
  to authenticated;

commit;
