-- SOLUX: grants persistentes por acción jobs.*.
-- La asignación y el estado del trabajo siguen siendo condiciones adicionales.
begin;

create table if not exists public.job_action_catalog (
  action_key text primary key,
  label text not null,
  description text not null default '',
  allowed_roles text[] not null,
  created_at timestamptz not null default now()
);

insert into public.job_action_catalog(action_key,label,description,allowed_roles) values
 ('jobs.read_team','Leer trabajos del equipo','Lectura global de trabajos y datos operativos asociados.',array['admin','support','sales','engineer','operator']),
 ('jobs.create','Crear trabajos','Crear nuevas reservas/trabajos.',array['admin']),
 ('jobs.assign_engineer','Asignar Ingeniero','Asignar o reasignar Ingeniero responsable.',array['admin']),
 ('jobs.assign_operators','Gestionar Operadores','Asignar y retirar Operadores del trabajo propio.',array['engineer']),
 ('jobs.labor.write','Editar mano de obra','Crear, modificar y eliminar estimaciones de mano de obra.',array['engineer']),
 ('jobs.budget.write','Editar presupuesto','Modificar presupuesto comercial del trabajo.',array['engineer']),
 ('jobs.forecast.write','Editar previsión','Modificar previsión de consumibles y materiales aportados por cliente.',array['engineer']),
 ('jobs.consumption.write','Registrar consumo real','Registrar, modificar y retirar consumibles reales del trabajo asignado.',array['operator']),
 ('jobs.status.write','Cambiar estado','Cambiar estado operativo del trabajo asignado.',array['engineer']),
 ('jobs.close','Cerrar trabajo','Confirmar cierre y generar cargo final.',array['engineer']),
 ('jobs.cancel','Cancelar trabajo','Confirmar cancelación y liquidación.',array['engineer']),
 ('jobs.attachments.write','Gestionar adjuntos','Subir, reemplazar y borrar adjuntos de trabajos asignados.',array['engineer','operator'])
on conflict(action_key) do update set
 label=excluded.label, description=excluded.description, allowed_roles=excluded.allowed_roles;

create table if not exists public.job_action_permissions (
  id uuid primary key default gen_random_uuid(),
  user_id uuid not null references public.profiles(id) on delete cascade,
  action_key text not null references public.job_action_catalog(action_key) on delete restrict,
  granted_by uuid references public.profiles(id) on delete set null,
  granted_at timestamptz not null default now(),
  grant_reason text not null,
  expires_at timestamptz,
  revoked_by uuid references public.profiles(id) on delete set null,
  revoked_at timestamptz,
  revocation_reason text,
  constraint job_action_permissions_reason_nonempty check (length(btrim(grant_reason)) > 0),
  constraint job_action_permissions_revocation_consistent check (
    (revoked_at is null and revoked_by is null and revocation_reason is null)
    or (revoked_at is not null and length(btrim(coalesce(revocation_reason,''))) > 0)
  )
);

create unique index if not exists job_action_permissions_one_active_idx
 on public.job_action_permissions(user_id, action_key)
 where revoked_at is null;

create index if not exists job_action_permissions_active_user_idx
 on public.job_action_permissions(user_id, action_key, expires_at)
 where revoked_at is null;

alter table public.job_action_catalog enable row level security;
alter table public.job_action_permissions enable row level security;

drop policy if exists "Authenticated read job action catalog" on public.job_action_catalog;
create policy "Authenticated read job action catalog"
 on public.job_action_catalog for select to authenticated using (true);

drop policy if exists "Users read own job action grants" on public.job_action_permissions;
create policy "Users read own job action grants"
 on public.job_action_permissions for select to authenticated
 using (
   user_id=auth.uid()
   or exists(select 1 from public.profiles p where p.id=auth.uid() and p.is_active=true and p.role='admin')
 );

revoke all on public.job_action_catalog from anon, authenticated;
grant select on public.job_action_catalog to authenticated;
revoke all on public.job_action_permissions from anon, authenticated;
grant select on public.job_action_permissions to authenticated;

create or replace function public.job_action_role_allowed(
 p_user_id uuid, p_action_key text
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
       or (p.operational_role is not null and p.operational_role=any(c.allowed_roles))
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
declare
 v_role text;
begin
 select case when p.operational_role is null then p.role::text else p.operational_role end
 into v_role
 from public.profiles p
 where p.id=auth.uid() and p.is_active=true;

 if v_role is null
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

 if p_reservation_id is null then
   return true;
 end if;

 if not exists(select 1 from public.reservations r where r.id=p_reservation_id) then
   return false;
 end if;

 case p_action_key
   when 'jobs.assign_engineer' then return true;
   when 'jobs.create' then return true;
   when 'jobs.assign_operators' then return public.is_reservation_engineer(p_reservation_id);
   when 'jobs.labor.write' then return public.is_reservation_engineer(p_reservation_id);
   when 'jobs.budget.write' then return public.is_reservation_engineer(p_reservation_id);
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

revoke all on function public.job_action_role_allowed(uuid,text) from public,anon;
revoke all on function public.has_job_action_permission(text,uuid) from public,anon;
grant execute on function public.has_job_action_permission(text,uuid) to authenticated;

-- Administración de grants: solo Admin activo. Cada cambio conserva historial.
create or replace function public.admin_grant_job_action(
 p_user_id uuid,
 p_action_key text,
 p_expires_at timestamptz default null,
 p_reason text default null
)
returns uuid
language plpgsql
security definer
set search_path=public
as $$
declare
 v_grant_id uuid;
begin
 if not exists(select 1 from public.profiles p where p.id=auth.uid() and p.is_active=true and p.role='admin') then
   raise exception 'forbidden';
 end if;
 if p_user_id is null or p_action_key is null or nullif(btrim(p_reason),'') is null then
   raise exception 'invalid_job_permission_parameters';
 end if;
 if p_expires_at is not null and p_expires_at<=now() then
   raise exception 'job_permission_expiry_must_be_future';
 end if;
 if not public.job_action_role_allowed(p_user_id,p_action_key) then
   raise exception 'job_action_not_allowed_for_user_role';
 end if;

 update public.job_action_permissions
 set revoked_at=now(), revoked_by=auth.uid(), revocation_reason='Replaced by a new grant'
 where user_id=p_user_id and action_key=p_action_key and revoked_at is null;

 insert into public.job_action_permissions(user_id,action_key,granted_by,grant_reason,expires_at)
 values(p_user_id,p_action_key,auth.uid(),btrim(p_reason),p_expires_at)
 returning id into v_grant_id;
 return v_grant_id;
end;
$$;

create or replace function public.admin_revoke_job_action(
 p_grant_id uuid,
 p_reason text
)
returns void
language plpgsql
security definer
set search_path=public
as $$
begin
 if not exists(select 1 from public.profiles p where p.id=auth.uid() and p.is_active=true and p.role='admin') then
   raise exception 'forbidden';
 end if;
 if p_grant_id is null or nullif(btrim(p_reason),'') is null then
   raise exception 'invalid_job_permission_revocation';
 end if;
 update public.job_action_permissions
 set revoked_at=now(), revoked_by=auth.uid(), revocation_reason=btrim(p_reason)
 where id=p_grant_id and revoked_at is null;
 if not found then raise exception 'active_job_permission_not_found'; end if;
end;
$$;

revoke all on function public.admin_grant_job_action(uuid,text,timestamptz,text) from public,anon;
revoke all on function public.admin_revoke_job_action(uuid,text) from public,anon;
grant execute on function public.admin_grant_job_action(uuid,text,timestamptz,text) to authenticated;
grant execute on function public.admin_revoke_job_action(uuid,text) to authenticated;

-- Grants iniciales explícitos para usuarios activos existentes.
-- granted_by NULL identifica el bootstrap de esta migración.
insert into public.job_action_permissions(user_id,action_key,grant_reason)
select p.id, x.action_key, 'Bootstrap de matriz aprobada en migración 042'
from public.profiles p
cross join lateral (
 values
  ('jobs.read_team'),
  ('jobs.create'),
  ('jobs.assign_engineer')
) x(action_key)
where p.is_active=true and p.role='admin' and p.operational_role is null
 and not exists(select 1 from public.job_action_permissions g where g.user_id=p.id and g.action_key=x.action_key and g.revoked_at is null);

insert into public.job_action_permissions(user_id,action_key,grant_reason)
select p.id, x.action_key, 'Bootstrap de matriz aprobada en migración 042'
from public.profiles p
cross join lateral (
 values
  ('jobs.read_team'),
  ('jobs.assign_operators'),
  ('jobs.labor.write'),
  ('jobs.budget.write'),
  ('jobs.forecast.write'),
  ('jobs.status.write'),
  ('jobs.close'),
  ('jobs.cancel'),
  ('jobs.attachments.write')
) x(action_key)
where p.is_active=true and p.operational_role='engineer'
 and not exists(select 1 from public.job_action_permissions g where g.user_id=p.id and g.action_key=x.action_key and g.revoked_at is null);

insert into public.job_action_permissions(user_id,action_key,grant_reason)
select p.id, x.action_key, 'Bootstrap de matriz aprobada en migración 042'
from public.profiles p
cross join lateral (
 values ('jobs.read_team'),('jobs.consumption.write'),('jobs.attachments.write')
) x(action_key)
where p.is_active=true and p.operational_role='operator'
 and not exists(select 1 from public.job_action_permissions g where g.user_id=p.id and g.action_key=x.action_key and g.revoked_at is null);

insert into public.job_action_permissions(user_id,action_key,grant_reason)
select p.id,'jobs.read_team','Bootstrap de lectura administrativa en migración 042'
from public.profiles p
where p.is_active=true and p.operational_role is null and p.role in ('support','sales')
 and not exists(select 1 from public.job_action_permissions g where g.user_id=p.id and g.action_key='jobs.read_team' and g.revoked_at is null);


-- Cambios de rol o desactivación revocan grants incompatibles; no se reactivan
-- automáticamente si el usuario vuelve a recibir el rol anterior.
create or replace function public.revoke_incompatible_job_action_grants()
returns trigger
language plpgsql
security definer
set search_path=public
as $$
begin
 if (old.role is distinct from new.role)
    or (old.operational_role is distinct from new.operational_role)
    or (old.is_active=true and new.is_active=false) then
   update public.job_action_permissions g
   set revoked_at=now(),
       revoked_by=auth.uid(),
       revocation_reason='Revoked automatically after profile role/status change'
   where g.user_id=new.id
     and g.revoked_at is null
     and (
       new.is_active=false
       or not public.job_action_role_allowed(new.id,g.action_key)
     );
 end if;
 return new;
end;
$$;

drop trigger if exists revoke_incompatible_job_action_grants on public.profiles;
create trigger revoke_incompatible_job_action_grants
after update of role, operational_role, is_active on public.profiles
for each row execute function public.revoke_incompatible_job_action_grants();

revoke all on function public.revoke_incompatible_job_action_grants() from public,anon,authenticated;

-- Lectura global y consumos reales exigen grant persistente además de contexto.
create or replace function public.can_access_reservation_work(p_reservation_id uuid)
returns boolean
language sql
stable
security definer
set search_path=public
as $$
 select public.has_job_action_permission('jobs.read_team',null)
   and exists(select 1 from public.reservations r where r.id=p_reservation_id);
$$;

create or replace function public.can_edit_reservation_consumables(p_reservation_id uuid)
returns boolean
language sql
stable
security definer
set search_path=public
as $$
 select public.has_job_action_permission('jobs.consumption.write',p_reservation_id)
   and exists(select 1 from public.reservations r where r.id=p_reservation_id and r.status='in_progress');
$$;

-- Trigger central: protege también escrituras realizadas desde RPC SECURITY DEFINER.
create or replace function public.enforce_job_action_grants()
returns trigger
language plpgsql
security definer
set search_path=public
as $$
declare
 v_reservation_id uuid;
 v_action text;
begin
 if tg_table_name='reservations' then
   if tg_op='INSERT' then
     -- Las reservas públicas entran por RPC SECURITY DEFINER y no son creación operativa.
     if auth.uid() is null then return new; end if;
     if not public.has_job_action_permission('jobs.create',null) then raise exception 'job_action_forbidden: jobs.create'; end if;
     return new;
   end if;
   if old.assigned_to is distinct from new.assigned_to
      and not public.has_job_action_permission('jobs.assign_engineer',null) then
     raise exception 'job_action_forbidden: jobs.assign_engineer';
   end if;
   if old.status is distinct from new.status then
     v_action := case new.status::text
       when 'completed' then 'jobs.close'
       when 'cancelled' then 'jobs.cancel'
       else 'jobs.status.write'
     end;
     if not public.has_job_action_permission(v_action,old.id) then
       raise exception 'job_action_forbidden: %',v_action;
     end if;
     if new.status::text='completed'
        and not exists(select 1 from public.job_closeouts c where c.reservation_id=old.id) then
       raise exception 'job_closeout_required';
     end if;
     if new.status::text='cancelled'
        and not exists(select 1 from public.job_cancellations c where c.reservation_id=old.id) then
       raise exception 'job_cancellation_required';
     end if;
   end if;
   return new;
 end if;

 if tg_table_name='reservation_materials' then
   v_reservation_id := case when tg_op='DELETE' then old.reservation_id else new.reservation_id end;
   v_action := 'jobs.consumption.write';
 elsif tg_table_name='labor_estimates' then
   v_reservation_id := case when tg_op='DELETE' then old.reservation_id else new.reservation_id end;
   v_action := 'jobs.labor.write';
 elsif tg_table_name in ('reservation_consumable_estimates','customer_provided_materials','business_estimate_sync_state') then
   v_reservation_id := case when tg_op='DELETE' then old.reservation_id else new.reservation_id end;
   v_action := 'jobs.forecast.write';
 elsif tg_table_name='reservation_operators' then
   v_reservation_id := case when tg_op='DELETE' then old.reservation_id else new.reservation_id end;
   v_action := 'jobs.assign_operators';
   if not public.has_job_action_permission(v_action,v_reservation_id)
      and not public.has_job_action_permission('jobs.assign_engineer',null) then
     raise exception 'job_action_forbidden: jobs.assign_operators';
   end if;
   if tg_op='DELETE' then return old; end if;
   return new;
 elsif tg_table_name='reservation_assignment_events' then
   v_reservation_id := new.reservation_id;
   if new.event_type in ('engineer_assigned','engineer_removed') then
     v_action := 'jobs.assign_engineer';
   elsif new.event_type='operator_removed'
      and public.has_job_action_permission('jobs.assign_engineer',null) then
     v_action := 'jobs.assign_engineer';
   else
     v_action := 'jobs.assign_operators';
   end if;
 elsif tg_table_name='job_closeouts' then
   v_reservation_id := new.reservation_id;
   v_action := 'jobs.close';
 elsif tg_table_name='job_cancellations' then
   v_reservation_id := new.reservation_id;
   v_action := 'jobs.cancel';
 else
   raise exception 'unsupported_job_action_trigger_table';
 end if;

 if not public.has_job_action_permission(v_action,v_reservation_id) then
   raise exception 'job_action_forbidden: %',v_action;
 end if;
 if tg_table_name in ('labor_estimates','reservation_consumable_estimates','customer_provided_materials','business_estimate_sync_state')
    and not public.has_job_action_permission('jobs.budget.write',v_reservation_id) then
   raise exception 'job_action_forbidden: jobs.budget.write';
 end if;

 if tg_op='DELETE' then return old; end if;
 return new;
end;
$$;

drop trigger if exists job_action_grants_reservations on public.reservations;
create trigger job_action_grants_reservations
before insert or update on public.reservations
for each row execute function public.enforce_job_action_grants();

drop trigger if exists job_action_grants_reservation_materials on public.reservation_materials;
create trigger job_action_grants_reservation_materials
before insert or update or delete on public.reservation_materials
for each row execute function public.enforce_job_action_grants();

drop trigger if exists job_action_grants_labor_estimates on public.labor_estimates;
create trigger job_action_grants_labor_estimates
before insert or update or delete on public.labor_estimates
for each row execute function public.enforce_job_action_grants();

drop trigger if exists job_action_grants_consumable_estimates on public.reservation_consumable_estimates;
create trigger job_action_grants_consumable_estimates
before insert or update or delete on public.reservation_consumable_estimates
for each row execute function public.enforce_job_action_grants();

drop trigger if exists job_action_grants_customer_materials on public.customer_provided_materials;
create trigger job_action_grants_customer_materials
before insert or update or delete on public.customer_provided_materials
for each row execute function public.enforce_job_action_grants();

drop trigger if exists job_action_grants_estimate_sync_state on public.business_estimate_sync_state;
create trigger job_action_grants_estimate_sync_state
before insert or update or delete on public.business_estimate_sync_state
for each row execute function public.enforce_job_action_grants();

drop trigger if exists job_action_grants_reservation_operators on public.reservation_operators;
create trigger job_action_grants_reservation_operators
before insert or update or delete on public.reservation_operators
for each row execute function public.enforce_job_action_grants();

drop trigger if exists job_action_grants_assignment_events on public.reservation_assignment_events;
create trigger job_action_grants_assignment_events
before insert on public.reservation_assignment_events
for each row execute function public.enforce_job_action_grants();

drop trigger if exists job_action_grants_closeouts on public.job_closeouts;
create trigger job_action_grants_closeouts
before insert on public.job_closeouts
for each row execute function public.enforce_job_action_grants();

drop trigger if exists job_action_grants_cancellations on public.job_cancellations;
create trigger job_action_grants_cancellations
before insert on public.job_cancellations
for each row execute function public.enforce_job_action_grants();

revoke all on function public.enforce_job_action_grants() from public,anon,authenticated;

-- El bucket privado también exige grant persistente para mutaciones.
create or replace function public.can_access_job_attachment(
 p_object_name text,
 p_write boolean default false
)
returns boolean
language plpgsql
stable
security definer
set search_path=public,storage
as $$
declare
 v_reservation_id uuid;
begin
 if p_object_name is null
    or p_object_name !~ '^jobs/[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}/[^/]+$' then
   return false;
 end if;
 v_reservation_id := split_part(p_object_name,'/',2)::uuid;
 if p_write then
   return public.has_job_action_permission('jobs.attachments.write',v_reservation_id);
 end if;
 return public.can_access_reservation_work(v_reservation_id);
end;
$$;

revoke all on function public.can_access_job_attachment(text,boolean) from public,anon;
grant execute on function public.can_access_job_attachment(text,boolean) to authenticated;


-- Los RPC idempotentes también validan grants antes de devolver resultados.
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
set search_path=public
as $$
declare
 v_reservation public.reservations;
begin
 if not public.has_job_action_permission('jobs.create',null) then
   raise exception 'job_action_forbidden: jobs.create';
 end if;
 if p_id is null
   or nullif(btrim(coalesce(p_customer_name,'')),'') is null
   or nullif(btrim(coalesce(p_customer_email,'')),'') is null
   or nullif(btrim(coalesce(p_customer_phone,'')),'') is null
   or nullif(btrim(coalesce(p_service_category,'')),'') is null
   or p_preferred_date is null
   or nullif(btrim(coalesce(p_preferred_time_slot,'')),'') is null then
   raise exception 'invalid_reservation_parameters';
 end if;

 select * into v_reservation from public.reservations where id=p_id;
 if found then
   if v_reservation.customer_name=btrim(p_customer_name)
     and v_reservation.customer_email=btrim(p_customer_email)
     and v_reservation.customer_phone=btrim(p_customer_phone)
     and v_reservation.service_category=btrim(p_service_category)
     and v_reservation.preferred_date=p_preferred_date
     and v_reservation.preferred_time_slot=btrim(p_preferred_time_slot)
     and v_reservation.address=coalesce(p_address,'')
     and v_reservation.notes is not distinct from nullif(btrim(coalesce(p_notes,'')),'') then
     return v_reservation;
   end if;
   raise exception 'reservation_id_conflict';
 end if;

 insert into public.reservations(
   id,customer_name,customer_email,customer_phone,service_category,
   preferred_date,preferred_time_slot,address,notes,status
 ) values (
   p_id,btrim(p_customer_name),btrim(p_customer_email),btrim(p_customer_phone),
   btrim(p_service_category),p_preferred_date,btrim(p_preferred_time_slot),
   coalesce(p_address,''),nullif(btrim(coalesce(p_notes,'')),''),'pending'
 ) returning * into v_reservation;
 return v_reservation;
end;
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
   raise exception 'job_action_forbidden: jobs.assign_engineer';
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
 if p_engineer_id is not null and not exists(
   select 1 from public.profiles
   where id=p_engineer_id and is_active=true and operational_role='engineer'
 ) then raise exception 'invalid_engineer'; end if;
 if v_previous is not distinct from p_engineer_id then return; end if;

 update public.reservations set assigned_to=p_engineer_id,updated_at=now()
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
 if not public.has_job_action_permission('jobs.assign_operators',p_reservation_id) then
   raise exception 'job_action_forbidden: jobs.assign_operators';
 end if;

 select status into v_status from public.reservations
 where id=p_reservation_id and assigned_to=auth.uid() for update;
 if not found or not public.is_reservation_engineer(p_reservation_id) then
   raise exception 'forbidden';
 end if;
 if v_status in ('completed','cancelled') then
   raise exception 'terminal_reservation_assignment_immutable';
 end if;
 if p_assigned and not exists(
   select 1 from public.profiles
   where id=p_operator_id and is_active=true and operational_role='operator'
 ) then raise exception 'invalid_operator'; end if;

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
   where reservation_id=p_reservation_id and operator_id=p_operator_id and removed_at is null
   returning id into v_assignment_id;
   if v_assignment_id is not null then
     insert into public.reservation_assignment_events(reservation_id,actor_id,event_type,target_user_id)
     values(p_reservation_id,auth.uid(),'operator_removed',p_operator_id);
   end if;
 end if;
end;
$$;

create or replace function public.admin_update_reservation_status(
 p_reservation_id uuid,
 p_status public.reservation_status
)
returns public.reservations
language plpgsql
security definer
set search_path=public
as $$
declare
 v_reservation public.reservations;
 v_action text;
begin
 if p_reservation_id is null or p_status is null then
   raise exception 'invalid_reservation_status_parameters';
 end if;
 v_action := case p_status::text
   when 'completed' then 'jobs.close'
   when 'cancelled' then 'jobs.cancel'
   else 'jobs.status.write'
 end;
 if not public.has_job_action_permission(v_action,p_reservation_id) then
   raise exception 'job_action_forbidden: %',v_action;
 end if;
 if not public.can_manage_reservation_work(p_reservation_id) then
   raise exception 'forbidden';
 end if;

 update public.reservations set status=p_status,updated_at=now()
 where id=p_reservation_id returning * into v_reservation;
 if not found then raise exception 'reservation_not_found'; end if;
 return v_reservation;
end;
$$;

revoke all on function public.admin_create_reservation(uuid,text,text,text,text,date,text,text,text) from public,anon;
grant execute on function public.admin_create_reservation(uuid,text,text,text,text,date,text,text,text) to authenticated;
revoke all on function public.admin_assign_reservation_engineer(uuid,uuid) from public,anon;
grant execute on function public.admin_assign_reservation_engineer(uuid,uuid) to authenticated;
revoke all on function public.engineer_set_reservation_operator(uuid,uuid,boolean) from public,anon;
grant execute on function public.engineer_set_reservation_operator(uuid,uuid,boolean) to authenticated;
revoke all on function public.admin_update_reservation_status(uuid,public.reservation_status) from public,anon;
grant execute on function public.admin_update_reservation_status(uuid,public.reservation_status) to authenticated;

commit;
