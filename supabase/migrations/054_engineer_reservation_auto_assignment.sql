-- SOLUX: actor-bound, idempotent operational reservation creation.
-- Engineer creates during the visit and becomes responsible immediately.
-- Admin creates without assignment. Public reservation intake remains unassigned.
begin;

-- In the dynamic-role model, allowed_roles alone is insufficient for operational
-- roles: job_action_role_allowed also requires an operational_role_actions row.
insert into public.operational_role_actions(operational_role_code, action_key)
values ('engineer', 'jobs.create')
on conflict (operational_role_code, action_key) do nothing;

update public.job_action_catalog
set allowed_roles = array['admin', 'engineer']
where action_key = 'jobs.create';

-- Preserve the immutable creator independently from the mutable assignment.
alter table public.reservations
  add column if not exists created_by uuid;

create index if not exists reservations_created_by_idx
  on public.reservations(created_by)
  where created_by is not null;

comment on column public.reservations.created_by is
  'Authenticated staff actor that originally created the operational reservation. Immutable; NULL for public intake and legacy rows whose actor cannot be proven.';

create or replace function public.guard_reservation_creation_actor()
returns trigger
language plpgsql
security definer
set search_path = ''
as $$
declare
  v_actor uuid := auth.uid();
  v_role text;
  v_operational_role text;
  v_expected_assignee uuid;
begin
  if tg_op = 'UPDATE' then
    if old.created_by is distinct from new.created_by then
      raise exception 'reservation_creator_immutable';
    end if;
    return new;
  end if;

  -- Public web intake has no authenticated staff actor and remains unassigned.
  if v_actor is null then
    if new.created_by is not null or new.assigned_to is not null then
      raise exception 'reservation_public_intake_must_remain_unassigned';
    end if;
    return new;
  end if;

  select p.role::text, p.operational_role
    into v_role, v_operational_role
  from public.profiles p
  where p.id = v_actor
    and p.is_active = true;

  if not found then
    raise exception 'reservation_creator_inactive_or_missing';
  end if;

  if not public.has_job_action_permission('jobs.create', null) then
    raise exception 'job_action_forbidden: jobs.create';
  end if;

  if v_role = 'admin' and v_operational_role is null then
    v_expected_assignee := null;
  elsif v_operational_role = 'engineer' then
    v_expected_assignee := v_actor;
  else
    raise exception 'job_action_forbidden: jobs.create';
  end if;

  if new.assigned_to is distinct from v_expected_assignee then
    raise exception 'reservation_assignment_actor_mismatch';
  end if;

  if new.status is distinct from 'pending'::public.reservation_status then
    raise exception 'reservation_initial_status_must_be_pending';
  end if;

  -- Never trust a client-supplied creator identifier.
  new.created_by := v_actor;
  return new;
end;
$$;

drop trigger if exists reservations_creation_actor_guard on public.reservations;
create trigger reservations_creation_actor_guard
before insert on public.reservations
for each row execute function public.guard_reservation_creation_actor();

drop trigger if exists reservations_creator_immutable_guard on public.reservations;
create trigger reservations_creator_immutable_guard
before update of created_by on public.reservations
for each row execute function public.guard_reservation_creation_actor();

revoke all on function public.guard_reservation_creation_actor() from public, anon, authenticated;

-- New Admin/Engineer profiles receive the creation grant once. Historical
-- revoked grants are deliberately not recreated when a role is restored.
create or replace function public.grant_default_reservation_creation_action()
returns trigger
language plpgsql
security definer
set search_path = ''
as $$
begin
  if new.is_active
    and (
      (new.role::text = 'admin' and new.operational_role is null)
      or new.operational_role = 'engineer'
    )
    and not exists (
      select 1
      from public.job_action_permissions g
      where g.user_id = new.id
        and g.action_key = 'jobs.create'
    )
  then
    insert into public.job_action_permissions(user_id, action_key, grant_reason)
    values (
      new.id,
      'jobs.create',
      'Initial creation grant provisioned by migration 054'
    )
    on conflict (user_id, action_key) where revoked_at is null do nothing;
  end if;

  return new;
end;
$$;

drop trigger if exists profiles_grant_default_reservation_creation_insert on public.profiles;
create trigger profiles_grant_default_reservation_creation_insert
after insert on public.profiles
for each row execute function public.grant_default_reservation_creation_action();

drop trigger if exists profiles_grant_default_reservation_creation_update on public.profiles;
create trigger profiles_grant_default_reservation_creation_update
after update of role, operational_role, is_active on public.profiles
for each row execute function public.grant_default_reservation_creation_action();

revoke all on function public.grant_default_reservation_creation_action() from public, anon, authenticated;

create or replace function public.admin_create_reservation(
  p_id uuid,
  p_customer_name text,
  p_customer_email text,
  p_customer_phone text,
  p_service_category text,
  p_preferred_date date,
  p_preferred_time_slot text,
  p_address text default '',
  p_notes text default null
)
returns public.reservations
language plpgsql
security definer
set search_path = ''
as $$
declare
  v_actor uuid := auth.uid();
  v_role text;
  v_operational_role text;
  v_assigned_to uuid;
  v_reservation public.reservations;
begin
  if v_actor is null then
    raise exception 'forbidden';
  end if;

  select p.role::text, p.operational_role
    into v_role, v_operational_role
  from public.profiles p
  where p.id = v_actor
    and p.is_active = true;

  if not found then
    raise exception 'reservation_creator_inactive_or_missing';
  end if;

  if v_role = 'admin' and v_operational_role is null then
    v_assigned_to := null;
  elsif v_operational_role = 'engineer' then
    v_assigned_to := v_actor;
  else
    raise exception 'job_action_forbidden: jobs.create';
  end if;

  if not public.has_job_action_permission('jobs.create', null) then
    raise exception 'job_action_forbidden: jobs.create';
  end if;

  if p_id is null
    or nullif(btrim(coalesce(p_customer_name, '')), '') is null
    or nullif(btrim(coalesce(p_customer_email, '')), '') is null
    or nullif(btrim(coalesce(p_customer_phone, '')), '') is null
    or nullif(btrim(coalesce(p_service_category, '')), '') is null
    or p_preferred_date is null
    or nullif(btrim(coalesce(p_preferred_time_slot, '')), '') is null
  then
    raise exception 'invalid_reservation_parameters';
  end if;

  -- The unique primary key arbitrates concurrent retries. A losing request
  -- waits for the winning insert, then validates the immutable creator.
  insert into public.reservations (
    id,
    customer_name,
    customer_email,
    customer_phone,
    service_category,
    preferred_date,
    preferred_time_slot,
    address,
    notes,
    status,
    assigned_to,
    created_by
  ) values (
    p_id,
    btrim(p_customer_name),
    btrim(p_customer_email),
    btrim(p_customer_phone),
    btrim(p_service_category),
    p_preferred_date,
    btrim(p_preferred_time_slot),
    coalesce(p_address, ''),
    nullif(btrim(coalesce(p_notes, '')), ''),
    'pending',
    v_assigned_to,
    v_actor
  )
  on conflict (id) do nothing
  returning * into v_reservation;

  if found then
    return v_reservation;
  end if;

  select *
    into v_reservation
  from public.reservations r
  where r.id = p_id
  for update;

  if not found then
    raise exception 'reservation_id_conflict';
  end if;

  if v_reservation.created_by is null then
    raise exception 'reservation_creator_unverifiable';
  end if;

  if v_reservation.created_by is distinct from v_actor then
    raise exception 'reservation_actor_conflict';
  end if;

  if v_reservation.customer_name is distinct from btrim(p_customer_name)
    or v_reservation.customer_email is distinct from btrim(p_customer_email)
    or v_reservation.customer_phone is distinct from btrim(p_customer_phone)
    or v_reservation.service_category is distinct from btrim(p_service_category)
    or v_reservation.preferred_date is distinct from p_preferred_date
    or v_reservation.preferred_time_slot is distinct from btrim(p_preferred_time_slot)
    or v_reservation.address is distinct from coalesce(p_address, '')
    or v_reservation.notes is distinct from nullif(btrim(coalesce(p_notes, '')), '')
  then
    raise exception 'reservation_id_conflict';
  end if;

  -- Do not reset status or assignment during replay: either may have changed
  -- after initial creation (e.g. Admin reassignment).
  return v_reservation;
end;
$$;

revoke all on function public.admin_create_reservation(uuid,text,text,text,text,date,text,text,text)
  from public, anon;
grant execute on function public.admin_create_reservation(uuid,text,text,text,text,date,text,text,text)
  to authenticated;

commit;
