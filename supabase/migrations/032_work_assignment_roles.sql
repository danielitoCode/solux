-- Roles operativos Android y asignaciones de trabajo.
-- Se conserva profiles.role para compatibilidad con backoffice web.

alter table public.profiles
  add column if not exists operational_role text;

do $$
begin
  if not exists (
    select 1 from pg_constraint
    where conrelid = 'public.profiles'::regclass
      and conname = 'profiles_operational_role_check'
  ) then
    alter table public.profiles
      add constraint profiles_operational_role_check
      check (operational_role is null or operational_role in ('engineer', 'operator'));
  end if;
end;
$$;

do $$
begin
  if not exists (
    select 1 from pg_constraint
    where conrelid = 'public.profiles'::regclass
      and conname = 'profiles_admin_operational_role_check'
  ) then
    alter table public.profiles
      add constraint profiles_admin_operational_role_check
      check (role <> 'admin' or operational_role is null);
  end if;
end;
$$;

create index if not exists profiles_operational_role_active_idx
  on public.profiles (operational_role, full_name)
  where is_active = true and operational_role is not null;

create table if not exists public.reservation_operators (
  id uuid primary key default gen_random_uuid(),
  reservation_id uuid not null references public.reservations(id) on delete restrict,
  operator_id uuid not null references public.profiles(id) on delete restrict,
  assigned_by uuid not null references public.profiles(id) on delete restrict,
  assigned_at timestamptz not null default now(),
  removed_by uuid references public.profiles(id) on delete restrict,
  removed_at timestamptz,
  check ((removed_at is null and removed_by is null) or (removed_at is not null and removed_by is not null))
);

create unique index if not exists reservation_operators_active_unique
  on public.reservation_operators (reservation_id, operator_id)
  where removed_at is null;

create index if not exists reservation_operators_operator_active_idx
  on public.reservation_operators (operator_id, reservation_id)
  where removed_at is null;

create table if not exists public.reservation_assignment_events (
  id uuid primary key default gen_random_uuid(),
  reservation_id uuid not null references public.reservations(id) on delete restrict,
  actor_id uuid not null references public.profiles(id) on delete restrict,
  event_type text not null check (event_type in (
    'engineer_assigned', 'engineer_removed',
    'operator_assigned', 'operator_removed'
  )),
  target_user_id uuid not null references public.profiles(id) on delete restrict,
  created_at timestamptz not null default now()
);

create index if not exists reservation_assignment_events_history_idx
  on public.reservation_assignment_events (reservation_id, created_at desc);

alter table public.reservation_operators enable row level security;
alter table public.reservation_assignment_events enable row level security;

create or replace function public.current_operational_role()
returns text
language sql
stable
security definer
set search_path = public
as $$
  select p.operational_role
  from public.profiles p
  where p.id = auth.uid() and p.is_active = true;
$$;

create or replace function public.is_reservation_engineer(p_reservation_id uuid)
returns boolean
language sql
stable
security definer
set search_path = public
as $$
  select exists (
    select 1
    from public.reservations r
    join public.profiles p on p.id = r.assigned_to
    where r.id = p_reservation_id
      and r.assigned_to = auth.uid()
      and p.is_active = true
      and p.operational_role = 'engineer'
  );
$$;

create or replace function public.is_reservation_operator(p_reservation_id uuid)
returns boolean
language sql
stable
security definer
set search_path = public
as $$
  select exists (
    select 1
    from public.reservation_operators ro
    join public.profiles p on p.id = ro.operator_id
    where ro.reservation_id = p_reservation_id
      and ro.operator_id = auth.uid()
      and ro.removed_at is null
      and p.is_active = true
      and p.operational_role = 'operator'
  );
$$;

create or replace function public.can_access_reservation_work(p_reservation_id uuid)
returns boolean
language sql
stable
security definer
set search_path = public
as $$
  select
    public.current_user_role() = 'admin'
    or (
      public.current_operational_role() is null
      and public.current_user_role() in ('support', 'sales')
    )
    or public.is_reservation_engineer(p_reservation_id)
    or public.is_reservation_operator(p_reservation_id);
$$;

create or replace function public.can_manage_reservation_work(p_reservation_id uuid)
returns boolean
language sql
stable
security definer
set search_path = public
as $$
  select public.is_reservation_engineer(p_reservation_id);
$$;

create or replace function public.can_edit_reservation_consumables(p_reservation_id uuid)
returns boolean
language sql
stable
security definer
set search_path = public
as $$
  select (
      public.is_reservation_engineer(p_reservation_id)
      or public.is_reservation_operator(p_reservation_id)
    )
    and exists (
      select 1 from public.reservations r
      where r.id = p_reservation_id and r.status = 'in_progress'
    );
$$;

create or replace function public.admin_assign_reservation_engineer(
  p_reservation_id uuid,
  p_engineer_id uuid
)
returns void
language plpgsql
security definer
set search_path = public
as $$
declare
  v_previous uuid;
  v_status public.reservation_status;
begin
  if public.current_user_role() is distinct from 'admin'::public.user_role then
    raise exception 'forbidden';
  end if;
  if p_reservation_id is null then
    raise exception 'invalid_reservation_assignment_parameters';
  end if;

  select assigned_to, status
    into v_previous, v_status
  from public.reservations
  where id = p_reservation_id
  for update;
  if not found then raise exception 'reservation_not_found'; end if;
  if v_status in ('completed', 'cancelled') then
    raise exception 'terminal_reservation_assignment_immutable';
  end if;

  if p_engineer_id is not null and not exists (
    select 1 from public.profiles
    where id = p_engineer_id
      and is_active = true
      and operational_role = 'engineer'
  ) then
    raise exception 'invalid_engineer';
  end if;

  if v_previous is not distinct from p_engineer_id then return; end if;

  update public.reservations
  set assigned_to = p_engineer_id, updated_at = now()
  where id = p_reservation_id;

  -- Reasignar responsable invalida asignaciones operativas anteriores.
  with removed as (
    update public.reservation_operators
    set removed_at = now(), removed_by = auth.uid()
    where reservation_id = p_reservation_id and removed_at is null
    returning operator_id
  )
  insert into public.reservation_assignment_events(
    reservation_id, actor_id, event_type, target_user_id
  )
  select p_reservation_id, auth.uid(), 'operator_removed', removed.operator_id
  from removed;

  if v_previous is not null then
    insert into public.reservation_assignment_events(
      reservation_id, actor_id, event_type, target_user_id
    ) values (p_reservation_id, auth.uid(), 'engineer_removed', v_previous);
  end if;

  if p_engineer_id is not null then
    insert into public.reservation_assignment_events(
      reservation_id, actor_id, event_type, target_user_id
    ) values (p_reservation_id, auth.uid(), 'engineer_assigned', p_engineer_id);
  end if;
end;
$$;

create or replace function public.engineer_set_reservation_operator(
  p_reservation_id uuid,
  p_operator_id uuid,
  p_assigned boolean
)
returns void
language plpgsql
security definer
set search_path = public
as $$
declare
  v_status public.reservation_status;
  v_assignment_id uuid;
begin
  if p_reservation_id is null or p_operator_id is null or p_assigned is null then
    raise exception 'invalid_operator_assignment_parameters';
  end if;

  select status into v_status
  from public.reservations
  where id = p_reservation_id and assigned_to = auth.uid()
  for update;
  if not found or not public.is_reservation_engineer(p_reservation_id) then
    raise exception 'forbidden';
  end if;
  if v_status in ('completed', 'cancelled') then
    raise exception 'terminal_reservation_assignment_immutable';
  end if;
  if p_assigned and not exists (
    select 1 from public.profiles
    where id = p_operator_id
      and is_active = true
      and operational_role = 'operator'
  ) then
    raise exception 'invalid_operator';
  end if;

  if p_assigned then
    insert into public.reservation_operators(
      reservation_id, operator_id, assigned_by
    ) values (p_reservation_id, p_operator_id, auth.uid())
    on conflict (reservation_id, operator_id) where removed_at is null do nothing
    returning id into v_assignment_id;

    if v_assignment_id is not null then
      insert into public.reservation_assignment_events(
        reservation_id, actor_id, event_type, target_user_id
      ) values (p_reservation_id, auth.uid(), 'operator_assigned', p_operator_id);
    end if;
  else
    update public.reservation_operators
    set removed_at = now(), removed_by = auth.uid()
    where reservation_id = p_reservation_id
      and operator_id = p_operator_id
      and removed_at is null
    returning id into v_assignment_id;

    if v_assignment_id is not null then
      insert into public.reservation_assignment_events(
        reservation_id, actor_id, event_type, target_user_id
      ) values (p_reservation_id, auth.uid(), 'operator_removed', p_operator_id);
    end if;
  end if;
end;
$$;

create or replace function public.list_operational_users(p_operational_role text)
returns table (
  id uuid,
  full_name text,
  email text,
  operational_role text
)
language plpgsql
stable
security definer
set search_path = public
as $$
begin
  if p_operational_role is null or p_operational_role not in ('engineer', 'operator') then
    raise exception 'invalid_operational_role';
  end if;

  if p_operational_role = 'engineer' then
    if public.current_user_role() is distinct from 'admin'::public.user_role then
      raise exception 'forbidden';
    end if;
  elsif not (
    public.current_user_role() = 'admin'
    or public.current_operational_role() = 'engineer'
  ) then
    raise exception 'forbidden';
  end if;

  return query
  select p.id, p.full_name, p.email, p.operational_role
  from public.profiles p
  where p.is_active = true
    and p.operational_role = p_operational_role
  order by p.full_name, p.id;
end;
$$;


create or replace function public.get_reservation_work_assignments(p_reservation_id uuid)
returns table (
  event_id uuid,
  event_type text,
  target_user_id uuid,
  target_name text,
  target_role text,
  actor_id uuid,
  actor_name text,
  created_at timestamptz
)
language plpgsql
stable
security definer
set search_path = public
as $$
begin
  if p_reservation_id is null or not public.can_access_reservation_work(p_reservation_id) then
    raise exception 'forbidden';
  end if;

  return query
  select e.id, e.event_type, e.target_user_id, target.full_name,
         target.operational_role, e.actor_id, actor.full_name, e.created_at
  from public.reservation_assignment_events e
  join public.profiles target on target.id = e.target_user_id
  join public.profiles actor on actor.id = e.actor_id
  where e.reservation_id = p_reservation_id
  order by e.created_at desc, e.id desc;
end;
$$;

drop policy if exists "Users read reservation operators" on public.reservation_operators;
create policy "Users read reservation operators"
  on public.reservation_operators for select to authenticated
  using (public.can_access_reservation_work(reservation_id));

drop policy if exists "Users read reservation assignment events" on public.reservation_assignment_events;
create policy "Users read reservation assignment events"
  on public.reservation_assignment_events for select to authenticated
  using (public.can_access_reservation_work(reservation_id));

revoke all on public.reservation_operators from anon, authenticated;
revoke all on public.reservation_assignment_events from anon, authenticated;
grant select on public.reservation_operators, public.reservation_assignment_events to authenticated;

revoke all on function public.current_operational_role() from public, anon;
revoke all on function public.is_reservation_engineer(uuid) from public, anon;
revoke all on function public.is_reservation_operator(uuid) from public, anon;
revoke all on function public.can_access_reservation_work(uuid) from public, anon;
revoke all on function public.can_manage_reservation_work(uuid) from public, anon;
revoke all on function public.can_edit_reservation_consumables(uuid) from public, anon;
revoke all on function public.admin_assign_reservation_engineer(uuid, uuid) from public, anon;
revoke all on function public.engineer_set_reservation_operator(uuid, uuid, boolean) from public, anon;
revoke all on function public.list_operational_users(text) from public, anon;
revoke all on function public.get_reservation_work_assignments(uuid) from public, anon;

grant execute on function public.current_operational_role() to authenticated;
grant execute on function public.is_reservation_engineer(uuid) to authenticated;
grant execute on function public.is_reservation_operator(uuid) to authenticated;
grant execute on function public.can_access_reservation_work(uuid) to authenticated;
grant execute on function public.can_manage_reservation_work(uuid) to authenticated;
grant execute on function public.can_edit_reservation_consumables(uuid) to authenticated;
grant execute on function public.admin_assign_reservation_engineer(uuid, uuid) to authenticated;
grant execute on function public.engineer_set_reservation_operator(uuid, uuid, boolean) to authenticated;
grant execute on function public.list_operational_users(text) to authenticated;
grant execute on function public.get_reservation_work_assignments(uuid) to authenticated;
