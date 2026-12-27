-- SOLUX: catálogo dinámico de roles operativos y matriz de acciones.
-- Conserva exactamente los grants iniciales de 042; no altera grants individuales.
begin;

create table if not exists public.operational_roles (
  code text primary key,
  name text not null,
  description text not null default '',
  is_active boolean not null default true,
  is_system boolean not null default false,
  sort_order integer not null default 0,
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now(),
  constraint operational_roles_code_format check (code ~ '^[a-z][a-z0-9_]{1,47}$'),
  constraint operational_roles_name_nonempty check (length(btrim(name)) > 0)
);

insert into public.operational_roles(code,name,description,is_active,is_system,sort_order)
values
 ('engineer','Ingeniero','Responsable operativo del trabajo.',true,true,10),
 ('operator','Operador','Ejecuta tareas y registra consumos asignados.',true,true,20)
on conflict (code) do update set
 name=excluded.name,
 description=excluded.description,
 is_active=true,
 is_system=true,
 sort_order=excluded.sort_order,
 updated_at=now();

alter table public.profiles
  drop constraint if exists profiles_operational_role_check;

alter table public.profiles
  add constraint profiles_operational_role_fkey
  foreign key (operational_role)
  references public.operational_roles(code)
  on update restrict
  on delete restrict;

create index if not exists profiles_operational_role_active_idx
  on public.profiles(operational_role,full_name)
  where is_active=true and operational_role is not null;

create table if not exists public.operational_role_actions (
  operational_role_code text not null
    references public.operational_roles(code) on delete cascade,
  action_key text not null
    references public.job_action_catalog(action_key) on delete cascade,
  created_at timestamptz not null default now(),
  primary key (operational_role_code,action_key)
);

-- Matriz inicial idéntica a migración 042.
insert into public.operational_role_actions(operational_role_code,action_key)
values
 ('engineer','jobs.read_team'),
 ('engineer','jobs.assign_operators'),
 ('engineer','jobs.labor.write'),
 ('engineer','jobs.budget.write'),
 ('engineer','jobs.forecast.write'),
 ('engineer','jobs.status.write'),
 ('engineer','jobs.close'),
 ('engineer','jobs.cancel'),
 ('engineer','jobs.attachments.write'),
 ('operator','jobs.read_team'),
 ('operator','jobs.consumption.write'),
 ('operator','jobs.attachments.write')
on conflict do nothing;

-- Los roles globales siguen siendo admin/support/sales.
-- Los roles operativos se resuelven exclusivamente mediante operational_role_actions.
update public.job_action_catalog
set allowed_roles = array_remove(
  array_remove(array_remove(allowed_roles,'engineer'),'operator'),
  'operational'
);

alter table public.operational_roles enable row level security;
alter table public.operational_role_actions enable row level security;

drop policy if exists "Authenticated read operational roles" on public.operational_roles;
create policy "Authenticated read operational roles"
  on public.operational_roles for select to authenticated using (true);

drop policy if exists "Authenticated read operational role actions" on public.operational_role_actions;
create policy "Authenticated read operational role actions"
  on public.operational_role_actions for select to authenticated using (true);

revoke all on public.operational_roles, public.operational_role_actions from anon,authenticated;
grant select on public.operational_roles, public.operational_role_actions to authenticated;

create or replace function public.job_action_role_allowed(
  p_user_id uuid,
  p_action_key text
)
returns boolean
language sql
stable
security definer
set search_path=public
as $$
  select exists (
    select 1
    from public.profiles p
    join public.job_action_catalog c on c.action_key=p_action_key
    where p.id=p_user_id
      and (
        (p.operational_role is null and p.role::text=any(c.allowed_roles))
        or (
          p.operational_role is not null
          and exists (
            select 1
            from public.operational_roles r
            join public.operational_role_actions a
              on a.operational_role_code=r.code
            where r.code=p.operational_role
              and r.is_active=true
              and a.action_key=p_action_key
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
set search_path=public
as $$
begin
  if not exists(select 1 from public.profiles p where p.id=auth.uid() and p.is_active=true)
     or not public.job_action_role_allowed(auth.uid(),p_action_key)
     or not exists (
       select 1 from public.job_action_permissions g
       where g.user_id=auth.uid()
         and g.action_key=p_action_key
         and g.revoked_at is null
         and (g.expires_at is null or g.expires_at>now())
     ) then
    return false;
  end if;

  if p_reservation_id is null then return true; end if;
  if not exists(select 1 from public.reservations r where r.id=p_reservation_id) then
    return false;
  end if;

  case p_action_key
    when 'jobs.assign_engineer' then return true;
    when 'jobs.create' then return true;
    when 'jobs.assign_operators' then return public.is_reservation_engineer(p_reservation_id);
    when 'jobs.labor.write' then return public.is_reservation_engineer(p_reservation_id);
    when 'jobs.budget.write' then return public.is_reservation_engineer(p_reservation_id);
    when 'jobs.forecast.write' then return public.is_reservation_engineer(p_reservation_id);
    when 'jobs.status.write' then return public.is_reservation_engineer(p_reservation_id);
    when 'jobs.close' then return public.is_reservation_engineer(p_reservation_id);
    when 'jobs.cancel' then return public.is_reservation_engineer(p_reservation_id);
    when 'jobs.consumption.write' then
      return public.is_reservation_operator(p_reservation_id)
        and exists(select 1 from public.reservations r where r.id=p_reservation_id and r.status='in_progress');
    when 'jobs.attachments.write' then
      return public.is_reservation_engineer(p_reservation_id)
        or public.is_reservation_operator(p_reservation_id);
    when 'jobs.read_team' then return true;
    else return false;
  end case;
end;
$$;

create or replace function public.is_reservation_engineer(p_reservation_id uuid)
returns boolean
language sql
stable
security definer
set search_path=public
as $$
  select exists (
    select 1
    from public.reservations r
    join public.profiles p on p.id=r.assigned_to
    join public.operational_roles ro on ro.code=p.operational_role and ro.is_active=true
    join public.operational_role_actions a
      on a.operational_role_code=ro.code
     and a.action_key='jobs.assign_operators'
    where r.id=p_reservation_id
      and p.id=auth.uid()
      and p.is_active=true
  );
$$;

create or replace function public.is_reservation_operator(p_reservation_id uuid)
returns boolean
language sql
stable
security definer
set search_path=public
as $$
  select exists (
    select 1
    from public.reservation_operators ro
    join public.profiles p on p.id=ro.operator_id
    join public.operational_roles r on r.code=p.operational_role and r.is_active=true
    join public.operational_role_actions a
      on a.operational_role_code=r.code
     and a.action_key='jobs.consumption.write'
    where ro.reservation_id=p_reservation_id
      and ro.operator_id=auth.uid()
      and ro.removed_at is null
      and p.is_active=true
  );
$$;

create or replace function public.admin_assign_reservation_engineer(
  p_reservation_id uuid,
  p_engineer_id uuid
)
returns void
language plpgsql
security definer
set search_path=public
as $$
declare
  v_previous uuid;
  v_status public.reservation_status;
begin
  if not public.has_job_action_permission('jobs.assign_engineer',null) then
    raise exception 'forbidden';
  end if;
  if public.current_user_role() is distinct from 'admin'::public.user_role then
    raise exception 'forbidden';
  end if;
  if p_reservation_id is null then
    raise exception 'invalid_reservation_assignment_parameters';
  end if;

  select assigned_to,status into v_previous,v_status
  from public.reservations where id=p_reservation_id for update;
  if not found then raise exception 'reservation_not_found'; end if;
  if v_status in ('completed','cancelled') then
    raise exception 'terminal_reservation_assignment_immutable';
  end if;

  if p_engineer_id is not null and not exists (
    select 1
    from public.profiles p
    join public.operational_roles r on r.code=p.operational_role and r.is_active=true
    join public.operational_role_actions a
      on a.operational_role_code=r.code
     and a.action_key='jobs.assign_operators'
    where p.id=p_engineer_id and p.is_active=true
  ) then
    raise exception 'invalid_engineer';
  end if;
  if v_previous is not distinct from p_engineer_id then return; end if;

  update public.reservations
  set assigned_to=p_engineer_id,updated_at=now()
  where id=p_reservation_id;

  with removed as (
    update public.reservation_operators
    set removed_at=now(),removed_by=auth.uid()
    where reservation_id=p_reservation_id and removed_at is null
    returning operator_id
  )
  insert into public.reservation_assignment_events(reservation_id,actor_id,event_type,target_user_id)
  select p_reservation_id,auth.uid(),'operator_removed',removed.operator_id from removed;

  if v_previous is not null then
    insert into public.reservation_assignment_events(reservation_id,actor_id,event_type,target_user_id)
    values(p_reservation_id,auth.uid(),'engineer_removed',v_previous);
  end if;
  if p_engineer_id is not null then
    insert into public.reservation_assignment_events(reservation_id,actor_id,event_type,target_user_id)
    values(p_reservation_id,auth.uid(),'engineer_assigned',p_engineer_id);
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
set search_path=public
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
  where id=p_reservation_id and assigned_to=auth.uid()
  for update;
  if not found or not public.has_job_action_permission('jobs.assign_operators',p_reservation_id) then
    raise exception 'forbidden';
  end if;
  if v_status in ('completed','cancelled') then
    raise exception 'terminal_reservation_assignment_immutable';
  end if;

  if p_assigned and not exists (
    select 1
    from public.profiles p
    join public.operational_roles r on r.code=p.operational_role and r.is_active=true
    join public.operational_role_actions a
      on a.operational_role_code=r.code
     and a.action_key='jobs.consumption.write'
    where p.id=p_operator_id and p.is_active=true
  ) then
    raise exception 'invalid_operator';
  end if;

  if p_assigned then
    insert into public.reservation_operators(reservation_id,operator_id,assigned_by)
    values(p_reservation_id,p_operator_id,auth.uid())
    on conflict(reservation_id,operator_id) where removed_at is null do nothing
    returning id into v_assignment_id;
    if v_assignment_id is not null then
      insert into public.reservation_assignment_events(reservation_id,actor_id,event_type,target_user_id)
      values(p_reservation_id,auth.uid(),'operator_assigned',p_operator_id);
    end if;
  else
    update public.reservation_operators
    set removed_at=now(),removed_by=auth.uid()
    where reservation_id=p_reservation_id
      and operator_id=p_operator_id
      and removed_at is null
    returning id into v_assignment_id;
    if v_assignment_id is not null then
      insert into public.reservation_assignment_events(reservation_id,actor_id,event_type,target_user_id)
      values(p_reservation_id,auth.uid(),'operator_removed',p_operator_id);
    end if;
  end if;
end;
$$;

create or replace function public.list_operational_users(p_operational_role text)
returns table(id uuid,full_name text,email text,operational_role text)
language plpgsql
stable
security definer
set search_path=public
as $$
begin
  if p_operational_role is null or not exists (
    select 1 from public.operational_roles r
    where r.code=p_operational_role and r.is_active=true
  ) then
    raise exception 'invalid_operational_role';
  end if;

  if not exists (
    select 1 from public.profiles p
    where p.id=auth.uid() and p.is_active=true and p.role='admin'
  ) and not (
    public.has_job_action_permission('jobs.assign_operators',null)
    and exists (
      select 1 from public.operational_role_actions a
      where a.operational_role_code=p_operational_role
        and a.action_key='jobs.consumption.write'
    )
  ) then
    raise exception 'forbidden';
  end if;

  return query
  select p.id,p.full_name,p.email,p.operational_role
  from public.profiles p
  where p.is_active=true and p.operational_role=p_operational_role
  order by p.full_name,p.id;
end;
$$;

create or replace function public.guard_operational_reservation_updates()
returns trigger
language plpgsql
security definer
set search_path=public
as $$
begin
  if old.assigned_to is distinct from new.assigned_to
     and not public.has_job_action_permission('jobs.assign_engineer',null) then
    raise exception 'only_admin_can_assign_engineer';
  end if;
  if old.status is distinct from new.status
     and not public.has_job_action_permission('jobs.status.write',old.id)
     and not public.has_job_action_permission('jobs.close',old.id)
     and not public.has_job_action_permission('jobs.cancel',old.id) then
    raise exception 'only_assigned_engineer_can_change_status';
  end if;
  if exists (
    select 1
    from public.profiles p
    join public.operational_roles r on r.code=p.operational_role and r.is_active=true
    join public.operational_role_actions a
      on a.operational_role_code=r.code
     and a.action_key='jobs.assign_operators'
    where p.id=auth.uid() and p.is_active=true
  ) and (
    (to_jsonb(new)-array['notes','status','updated_at'])
    is distinct from
    (to_jsonb(old)-array['notes','status','updated_at'])
  ) then
    raise exception 'engineer_reservation_fields_restricted';
  end if;
  return new;
end;
$$;

-- Si se desactiva un rol, sus grants quedan revocados y no se reactivan solos.
create or replace function public.revoke_role_action_grants_on_role_deactivation()
returns trigger
language plpgsql
security definer
set search_path=public
as $$
begin
  if old.is_active=true and new.is_active=false then
    update public.job_action_permissions g
    set revoked_at=now(),
        revoked_by=auth.uid(),
        revocation_reason='Revoked automatically after operational role deactivation'
    from public.profiles p
    where p.id=g.user_id
      and p.operational_role=new.code
      and g.revoked_at is null;
  end if;
  return new;
end;
$$;

drop trigger if exists revoke_role_action_grants_on_role_deactivation on public.operational_roles;
create trigger revoke_role_action_grants_on_role_deactivation
after update of is_active on public.operational_roles
for each row execute function public.revoke_role_action_grants_on_role_deactivation();

revoke all on function public.job_action_role_allowed(uuid,text) from public,anon,authenticated;
revoke all on function public.has_job_action_permission(text,uuid) from public,anon;
revoke all on function public.is_reservation_engineer(uuid) from public,anon;
revoke all on function public.is_reservation_operator(uuid) from public,anon;
revoke all on function public.admin_assign_reservation_engineer(uuid,uuid) from public,anon;
revoke all on function public.engineer_set_reservation_operator(uuid,uuid,boolean) from public,anon;
revoke all on function public.list_operational_users(text) from public,anon;
revoke all on function public.guard_operational_reservation_updates() from public,anon,authenticated;
revoke all on function public.revoke_role_action_grants_on_role_deactivation() from public,anon,authenticated;

grant execute on function public.has_job_action_permission(text,uuid) to authenticated;
grant execute on function public.is_reservation_engineer(uuid) to authenticated;
grant execute on function public.is_reservation_operator(uuid) to authenticated;
grant execute on function public.admin_assign_reservation_engineer(uuid,uuid) to authenticated;
grant execute on function public.engineer_set_reservation_operator(uuid,uuid,boolean) to authenticated;
grant execute on function public.list_operational_users(text) to authenticated;


-- Impide asignar perfiles nuevos a roles desactivados.
create or replace function public.guard_profile_operational_role()
returns trigger
language plpgsql
security definer
set search_path=public
as $body$
begin
  if new.operational_role is not null and not exists (
    select 1 from public.operational_roles r
    where r.code=new.operational_role and r.is_active=true
  ) then
    raise exception 'inactive_operational_role';
  end if;
  return new;
end;
$body$;

drop trigger if exists profiles_operational_role_active_guard on public.profiles;
create trigger profiles_operational_role_active_guard
before insert or update of operational_role on public.profiles
for each row execute function public.guard_profile_operational_role();

revoke all on function public.guard_profile_operational_role() from public,anon,authenticated;

-- API administrativa para crear roles operativos y mantener su matriz.
-- Los roles de sistema conservan intacta la matriz inicial de 042.
create or replace function public.admin_save_operational_role(
  p_code text,
  p_name text,
  p_description text default '',
  p_action_keys text[] default '{}',
  p_sort_order integer default 100
)
returns void
language plpgsql
security definer
set search_path=public
as $body$
declare
  v_system boolean;
begin
  if not exists(select 1 from public.profiles p where p.id=auth.uid() and p.is_active=true and p.role='admin') then
    raise exception 'forbidden';
  end if;
  if p_code is null
     or length(p_code) not between 2 and 48
     or left(p_code,1) !~ '[a-z]'
     or p_code ~ '[^a-z0-9_]'
     or nullif(btrim(p_name),'') is null
     or p_action_keys is null then
    raise exception 'invalid_operational_role_parameters';
  end if;
  if exists (
    select 1 from unnest(p_action_keys) as requested(action_key)
    where not exists(select 1 from public.job_action_catalog c where c.action_key=requested.action_key)
  ) then
    raise exception 'unknown_job_action';
  end if;
  if exists (
    select 1 from unnest(p_action_keys) as requested(action_key)
    where requested.action_key in ('jobs.create','jobs.assign_engineer')
  ) then
    raise exception 'admin_only_job_action';
  end if;

  select is_system into v_system
  from public.operational_roles where code=p_code for update;

  if not found then
    insert into public.operational_roles(code,name,description,sort_order)
    values(p_code,btrim(p_name),coalesce(p_description,''),coalesce(p_sort_order,100));
  else
    update public.operational_roles
    set name=btrim(p_name),
        description=coalesce(p_description,''),
        sort_order=coalesce(p_sort_order,100),
        updated_at=now()
    where code=p_code;
  end if;

  if coalesce(v_system,false) then
    if exists (
      select 1
      from unnest(p_action_keys) as requested(action_key)
      where not exists (
        select 1 from public.operational_role_actions current_action
        where current_action.operational_role_code=p_code
          and current_action.action_key=requested.action_key
      )
    ) or exists (
      select 1 from public.operational_role_actions current_action
      where current_action.operational_role_code=p_code
        and not (current_action.action_key=any(p_action_keys))
    ) then
      raise exception 'system_operational_role_matrix_immutable';
    end if;
  else
    delete from public.operational_role_actions where operational_role_code=p_code;
    insert into public.operational_role_actions(operational_role_code,action_key)
    select p_code,distinct_action
    from (select distinct unnest(p_action_keys) as distinct_action) actions;
  end if;

  update public.job_action_permissions g
  set revoked_at=now(),
      revoked_by=auth.uid(),
      revocation_reason='Revoked automatically after operational role matrix change'
  from public.profiles p
  where p.id=g.user_id
    and p.operational_role=p_code
    and g.revoked_at is null
    and not public.job_action_role_allowed(p.id,g.action_key);
end;
$body$;

create or replace function public.admin_set_operational_role_active(
  p_code text,
  p_is_active boolean
)
returns void
language plpgsql
security definer
set search_path=public
as $body$
declare
  v_system boolean;
begin
  if not exists(select 1 from public.profiles p where p.id=auth.uid() and p.is_active=true and p.role='admin') then
    raise exception 'forbidden';
  end if;
  select is_system into v_system from public.operational_roles where code=p_code for update;
  if not found then raise exception 'operational_role_not_found'; end if;
  if coalesce(v_system,false) and p_is_active=false then
    raise exception 'system_operational_role_cannot_be_deactivated';
  end if;
  update public.operational_roles
  set is_active=p_is_active,updated_at=now()
  where code=p_code;
end;
$body$;

revoke all on function public.admin_save_operational_role(text,text,text,text[],integer) from public,anon;
revoke all on function public.admin_set_operational_role_active(text,boolean) from public,anon;
grant execute on function public.admin_save_operational_role(text,text,text,text[],integer) to authenticated;
grant execute on function public.admin_set_operational_role_active(text,boolean) to authenticated;


-- Sustituye comparaciones fijas de rol por capabilities operativas.
create or replace function public.add_reservation_material(
  p_reservation_id uuid,
  p_product_id uuid,
  p_quantity numeric,
  p_unit_cost numeric,
  p_adjustment_type text default 'none',
  p_adjustment_percent numeric default 0,
  p_notes text default ''
)
returns uuid
language plpgsql
security definer
set search_path = public
as $$
declare
  v_reservation public.reservations%rowtype;
  v_product public.consumable_products%rowtype;
  v_id uuid;
  v_qty numeric(12,3);
  v_cost_total numeric;
  v_factor_total numeric;
  v_factor numeric;
  v_cost numeric(12,2);
  v_adjustment_type text;
  v_adjustment_percent numeric(7,2);
  v_notes text;
begin
  if not public.can_edit_reservation_consumables(p_reservation_id) then raise exception 'forbidden'; end if;
  if p_reservation_id is null or p_product_id is null or p_quantity is null or p_quantity <= 0
     or p_unit_cost is null or p_unit_cost < 0
     or p_adjustment_type not in ('markup','discount','none')
     or coalesce(p_adjustment_percent,0) < 0 or coalesce(p_adjustment_percent,0) > 1000 then
    raise exception 'invalid_reservation_material_parameters';
  end if;

  select * into v_reservation from public.reservations where id = p_reservation_id for update;
  if not found then raise exception 'reservation_not_found'; end if;
  if v_reservation.status <> 'in_progress' then raise exception 'reservation_must_be_in_progress'; end if;

  select * into v_product from public.consumable_products where id = p_product_id and is_active = true;
  if not found then raise exception 'consumable_product_not_active'; end if;

  -- Operadores solo cambian cantidades y selección de consumibles.
  -- Para una línea existente se conserva precio, ajuste y notas aprobados.
  if public.is_reservation_operator(p_reservation_id) then
    select id into v_id
    from public.reservation_materials
    where reservation_id = p_reservation_id and product_id = p_product_id
    order by created_at, id
    limit 1
    for update;

    if v_id is not null then
      update public.reservation_materials
      set quantity = round(quantity + p_quantity, 3), updated_at = now()
      where id = v_id;
    else
      insert into public.reservation_materials (
        reservation_id, product_id, product_name, unit, quantity, unit_cost,
        adjustment_type, adjustment_percent, notes
      ) values (
        p_reservation_id, p_product_id, v_product.name, v_product.unit,
        round(p_quantity, 3), v_product.default_cost,
        case when v_product.default_markup_percent > 0 then 'markup' else 'none' end,
        greatest(v_product.default_markup_percent, 0), ''
      ) returning id into v_id;
    end if;
    return v_id;
  end if;

  v_factor := case p_adjustment_type
    when 'markup' then 1 + coalesce(p_adjustment_percent,0) / 100
    when 'discount' then 1 - coalesce(p_adjustment_percent,0) / 100
    else 1
  end;

  select
    coalesce(sum(quantity),0) + p_quantity,
    coalesce(sum(quantity * unit_cost),0) + p_quantity * p_unit_cost,
    coalesce(sum(quantity * unit_cost * (
      case adjustment_type
        when 'markup' then 1 + adjustment_percent / 100
        when 'discount' then 1 - adjustment_percent / 100
        else 1
      end
    )),0) + p_quantity * p_unit_cost * v_factor,
    string_agg(distinct nullif(trim(notes),''), E'\n')
  into v_qty, v_cost_total, v_factor_total, v_notes
  from public.reservation_materials
  where reservation_id = p_reservation_id and product_id = p_product_id;

  v_qty := round(v_qty,3);
  v_cost := round(v_cost_total / v_qty,2);
  v_factor := case when v_cost_total > 0 then v_factor_total / v_cost_total else 1 end;
  if v_factor > 1 then
    v_adjustment_type := 'markup';
    v_adjustment_percent := round((v_factor - 1) * 100,2);
  elsif v_factor < 1 then
    v_adjustment_type := 'discount';
    v_adjustment_percent := round((1 - v_factor) * 100,2);
  else
    v_adjustment_type := 'none';
    v_adjustment_percent := 0;
  end if;

  select id into v_id from public.reservation_materials
    where reservation_id = p_reservation_id and product_id = p_product_id
    order by created_at, id limit 1 for update;

  if v_id is null then
    insert into public.reservation_materials (
      reservation_id, product_id, product_name, unit, quantity, unit_cost,
      adjustment_type, adjustment_percent, notes
    ) values (
      p_reservation_id, p_product_id, v_product.name, v_product.unit, v_qty, v_cost,
      v_adjustment_type, v_adjustment_percent,
      concat_ws(E'\n', nullif(v_notes,''), nullif(trim(p_notes),''))
    ) returning id into v_id;
  else
    update public.reservation_materials set
      product_name = v_product.name,
      unit = v_product.unit,
      quantity = v_qty,
      unit_cost = v_cost,
      adjustment_type = v_adjustment_type,
      adjustment_percent = v_adjustment_percent,
      notes = concat_ws(E'\n', nullif(v_notes,''), nullif(trim(p_notes),'')),
      updated_at = now()
    where reservation_id = p_reservation_id and product_id = p_product_id;

    -- Conserva una única línea por producto, consolidando filas históricas duplicadas.
    delete from public.reservation_materials
    where reservation_id = p_reservation_id and product_id = p_product_id and id <> v_id;
  end if;
  return v_id;
end;
$$;

create or replace function public.admin_save_business_estimate(
  p_reservation_id uuid,
  p_labor jsonb,
  p_consumables jsonb,
  p_customer_materials jsonb
)
returns void
language plpgsql
security definer
set search_path = public
as $$
declare
  v_status public.reservation_status;
begin
  if not (public.is_reservation_engineer(p_reservation_id) or public.is_reservation_operator(p_reservation_id)) then
    raise exception 'forbidden';
  end if;
  if p_reservation_id is null
    or jsonb_typeof(coalesce(p_consumables, '[]'::jsonb)) <> 'array'
    or jsonb_typeof(coalesce(p_customer_materials, '[]'::jsonb)) <> 'array'
    or (p_labor is not null and p_labor <> 'null'::jsonb and jsonb_typeof(p_labor) <> 'object') then
    raise exception 'invalid_business_estimate_payload';
  end if;

  select status into v_status
  from public.reservations
  where id = p_reservation_id
  for update;
  if not found then raise exception 'reservation_not_found'; end if;
  if v_status in ('completed','cancelled') then
    raise exception 'terminal_reservation_estimate_immutable';
  end if;

  if public.is_reservation_engineer(p_reservation_id) then
  if p_labor is null or p_labor = 'null'::jsonb then
    delete from public.labor_estimates where reservation_id = p_reservation_id;
  else
    insert into public.labor_estimates (
      id, reservation_id, panel_count, panel_installation_amount,
      base_installation_amount, roof_adjustment_percent, roof_adjustment_amount,
      backup_installation_power_kw, backup_installation_amount, grounding_amount,
      calculated_cost, original_amount, discount_amount, final_amount,
      policy_version, created_by
    )
    values (
      (p_labor->>'id')::uuid, p_reservation_id,
      (p_labor->>'panel_count')::integer,
      (p_labor->>'panel_installation_amount')::numeric,
      (p_labor->>'base_installation_amount')::numeric,
      (p_labor->>'roof_adjustment_percent')::numeric,
      (p_labor->>'roof_adjustment_amount')::numeric,
      nullif(p_labor->>'backup_installation_power_kw','')::numeric,
      (p_labor->>'backup_installation_amount')::numeric,
      (p_labor->>'grounding_amount')::numeric,
      (p_labor->>'calculated_cost')::numeric,
      (p_labor->>'original_amount')::numeric,
      (p_labor->>'discount_amount')::numeric,
      (p_labor->>'final_amount')::numeric,
      p_labor->>'policy_version', auth.uid()
    )
    on conflict (reservation_id) do update set
      id = excluded.id,
      panel_count = excluded.panel_count,
      panel_installation_amount = excluded.panel_installation_amount,
      base_installation_amount = excluded.base_installation_amount,
      roof_adjustment_percent = excluded.roof_adjustment_percent,
      roof_adjustment_amount = excluded.roof_adjustment_amount,
      backup_installation_power_kw = excluded.backup_installation_power_kw,
      backup_installation_amount = excluded.backup_installation_amount,
      grounding_amount = excluded.grounding_amount,
      calculated_cost = excluded.calculated_cost,
      original_amount = excluded.original_amount,
      discount_amount = excluded.discount_amount,
      final_amount = excluded.final_amount,
      policy_version = excluded.policy_version,
      created_by = excluded.created_by,
      updated_at = now();
  end if;
  end if;

  insert into public.reservation_consumable_estimates (
    id, reservation_id, product_id, description, quantity, unit,
    estimated_unit_cost, notes
  )
  select id, p_reservation_id, product_id, description, quantity, unit,
         case
           when public.is_reservation_operator(p_reservation_id) then
             coalesce((select cp.default_cost from public.consumable_products cp where cp.id = x.product_id), 0)
           else estimated_unit_cost
         end,
         coalesce(notes,'')
  from jsonb_to_recordset(coalesce(p_consumables,'[]'::jsonb)) as x(
    id uuid, product_id uuid, description text, quantity numeric,
    unit text, estimated_unit_cost numeric, notes text
  )
  on conflict (id) do update set
    reservation_id = excluded.reservation_id,
    product_id = excluded.product_id,
    description = excluded.description,
    quantity = excluded.quantity,
    unit = excluded.unit,
    estimated_unit_cost = case
      when public.is_reservation_operator(p_reservation_id)
        then public.reservation_consumable_estimates.estimated_unit_cost
      else excluded.estimated_unit_cost
    end,
    notes = excluded.notes,
    updated_at = now()
  where public.reservation_consumable_estimates.reservation_id = excluded.reservation_id;

  -- Materiales aportados pueden referenciar previsiones que se eliminan en este snapshot.
  delete from public.customer_provided_materials
  where reservation_id = p_reservation_id;

  delete from public.reservation_consumable_estimates
  where reservation_id = p_reservation_id
    and id not in (
      select id from jsonb_to_recordset(coalesce(p_consumables,'[]'::jsonb)) as x(id uuid)
    );

  insert into public.customer_provided_materials (
    id, reservation_id, consumable_estimate_id, product_id,
    description, quantity, unit, recorded_by, notes
  )
  select id, p_reservation_id, consumable_estimate_id, product_id,
         description, quantity, unit, auth.uid(), coalesce(notes,'')
  from jsonb_to_recordset(coalesce(p_customer_materials,'[]'::jsonb)) as x(
    id uuid, consumable_estimate_id uuid, product_id uuid,
    description text, quantity numeric, unit text, recorded_by uuid, notes text
  )
  on conflict (id) do update set
    reservation_id = excluded.reservation_id,
    consumable_estimate_id = excluded.consumable_estimate_id,
    product_id = excluded.product_id,
    description = excluded.description,
    quantity = excluded.quantity,
    unit = excluded.unit,
    recorded_by = excluded.recorded_by,
    notes = excluded.notes,
    updated_at = now()
  where public.customer_provided_materials.reservation_id = excluded.reservation_id;
end;
$$;

create or replace function public.admin_save_business_estimate_v2(
  p_reservation_id uuid,
  p_labor jsonb,
  p_consumables jsonb,
  p_customer_materials jsonb,
  p_operation_key text,
  p_expected_version bigint
)
returns bigint
language plpgsql
security definer
set search_path = public
as $$
declare
  v_version bigint;
begin
  if not (public.is_reservation_engineer(p_reservation_id) or public.is_reservation_operator(p_reservation_id)) then
    raise exception 'forbidden';
  end if;
  if p_reservation_id is null or p_operation_key is null or btrim(p_operation_key) = ''
    or p_expected_version is null or p_expected_version < 0 then
    raise exception 'invalid_business_estimate_sync_parameters';
  end if;

  insert into public.business_estimate_sync_state(reservation_id, version)
  values (p_reservation_id, 0)
  on conflict (reservation_id) do nothing;

  select version into v_version
  from public.business_estimate_sync_state
  where reservation_id = p_reservation_id
  for update;

  -- Reintento de una operación ya confirmada: respuesta idempotente.
  if exists (
    select 1 from public.business_estimate_sync_state
    where reservation_id = p_reservation_id
      and last_operation_key = p_operation_key
  ) then
    return v_version;
  end if;

  if v_version <> p_expected_version then
    raise exception 'business_estimate_conflict: expected %, actual %',
      p_expected_version, v_version;
  end if;

  if exists (
    select 1
    from jsonb_to_recordset(coalesce(p_consumables, '[]'::jsonb)) as x(id uuid)
    join public.reservation_consumable_estimates existing on existing.id = x.id
    where existing.reservation_id <> p_reservation_id
  ) then
    raise exception 'business_estimate_consumable_id_conflict';
  end if;

  if exists (
    select 1
    from jsonb_to_recordset(coalesce(p_customer_materials, '[]'::jsonb)) as x(id uuid)
    join public.customer_provided_materials existing on existing.id = x.id
    where existing.reservation_id <> p_reservation_id
  ) then
    raise exception 'business_estimate_customer_material_id_conflict';
  end if;

  if exists (
    select 1
    from jsonb_to_recordset(coalesce(p_customer_materials, '[]'::jsonb)) as x(consumable_estimate_id uuid)
    where x.consumable_estimate_id is not null
      and not exists (
        select 1
        from jsonb_to_recordset(coalesce(p_consumables, '[]'::jsonb)) as c(id uuid)
        where c.id = x.consumable_estimate_id
      )
      and not exists (
        select 1 from public.reservation_consumable_estimates existing
        where existing.id = x.consumable_estimate_id
          and existing.reservation_id = p_reservation_id
      )
  ) then
    raise exception 'business_estimate_customer_material_reference_conflict';
  end if;

  if (
    select count(*) <> count(distinct id)
    from jsonb_to_recordset(coalesce(p_consumables, '[]'::jsonb)) as x(id uuid)
  ) or (
    select count(*) <> count(distinct id)
    from jsonb_to_recordset(coalesce(p_customer_materials, '[]'::jsonb)) as x(id uuid)
  ) then
    raise exception 'business_estimate_duplicate_ids';
  end if;

  perform public.admin_save_business_estimate(
    p_reservation_id, p_labor, p_consumables, p_customer_materials
  );

  v_version := v_version + 1;
  update public.business_estimate_sync_state
  set version = v_version, updated_by = auth.uid(),
      last_operation_key = p_operation_key, updated_at = now()
  where reservation_id = p_reservation_id;
  return v_version;
end;
$$;

commit;
