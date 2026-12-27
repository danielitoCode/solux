-- SOLUX: cotización prevista vigente por reserva.
-- No conserva snapshots anteriores ni modifica previsión/consumo/cierre.
begin;

insert into public.job_action_catalog(action_key,label,description,allowed_roles)
values
 ('jobs.quotation.write','Generar y modificar cotización prevista','Crear o sustituir cotización prevista de una reserva.',array['admin']),
 ('jobs.quotation.share','Compartir cotización prevista','Registrar distribución de cotización prevista al cliente.',array['admin'])
on conflict(action_key) do update set
 label=excluded.label,
 description=excluded.description,
 allowed_roles=excluded.allowed_roles;

-- Los Ingenieros reciben ambas acciones por matriz operativa dinámica.
insert into public.operational_role_actions(operational_role_code,action_key)
values
 ('engineer','jobs.quotation.write'),
 ('engineer','jobs.quotation.share')
on conflict do nothing;

-- Grants explícitos para perfiles existentes.
insert into public.job_action_permissions(user_id,action_key,grant_reason)
select p.id, a.action_key, 'Bootstrap de cotización prevista en migración 045'
from public.profiles p
cross join (values ('jobs.quotation.write'),('jobs.quotation.share')) a(action_key)
where p.is_active=true
  and p.operational_role is null
  and p.role='admin'
  and not exists (
    select 1 from public.job_action_permissions g
    where g.user_id=p.id and g.action_key=a.action_key and g.revoked_at is null
  );

insert into public.job_action_permissions(user_id,action_key,grant_reason)
select p.id, a.action_key, 'Bootstrap de cotización prevista en migración 045'
from public.profiles p
cross join (values ('jobs.quotation.write'),('jobs.quotation.share')) a(action_key)
where p.is_active=true
  and p.operational_role='engineer'
  and not exists (
    select 1 from public.job_action_permissions g
    where g.user_id=p.id and g.action_key=a.action_key and g.revoked_at is null
  );

-- Añade contexto de reserva para permisos de cotización.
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
    when 'jobs.quotation.write' then
      return (public.current_user_role()='admin' and public.current_operational_role() is null)
        or public.is_reservation_engineer(p_reservation_id);
    when 'jobs.quotation.share' then
      return (public.current_user_role()='admin' and public.current_operational_role() is null)
        or public.is_reservation_engineer(p_reservation_id);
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

create table if not exists public.reservation_quotations (
  reservation_id uuid primary key references public.reservations(id) on delete restrict,
  quotation_data jsonb not null,
  includes_breakdown boolean not null default false,
  generated_by uuid not null references auth.users(id),
  updated_by uuid not null references auth.users(id),
  recipient text,
  last_shared_via text,
  shared_at timestamptz,
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now(),
  constraint reservation_quotations_data_object check (jsonb_typeof(quotation_data)='object'),
  constraint reservation_quotations_share_channel check (
    last_shared_via is null or last_shared_via in ('email','whatsapp','messenger','telegram','other')
  )
);

create index if not exists reservation_quotations_updated_idx
  on public.reservation_quotations(updated_at desc);

alter table public.reservation_quotations enable row level security;
drop policy if exists "Team reads reservation quotations" on public.reservation_quotations;
create policy "Team reads reservation quotations"
  on public.reservation_quotations for select to authenticated
  using (public.can_access_reservation_work(reservation_id));

revoke all on public.reservation_quotations from anon,authenticated;
grant select on public.reservation_quotations to authenticated;

create or replace function public.save_reservation_quotation(
 p_reservation_id uuid,
 p_quotation_data jsonb,
 p_includes_breakdown boolean,
 p_recipient text default null
)
returns timestamptz
language plpgsql
security definer
set search_path=public
as $$
declare
 v_status public.reservation_status;
 v_updated_at timestamptz;
begin
 if not public.has_job_action_permission('jobs.quotation.write',p_reservation_id) then
   raise exception 'job_action_forbidden: jobs.quotation.write';
 end if;
 if p_reservation_id is null or p_quotation_data is null
    or jsonb_typeof(p_quotation_data)<>'object' then
   raise exception 'invalid_reservation_quotation_payload';
 end if;

 select status into v_status
 from public.reservations
 where id=p_reservation_id
 for update;
 if not found then raise exception 'reservation_not_found'; end if;
 if v_status in ('completed','cancelled') then
   raise exception 'terminal_reservation_quotation_immutable';
 end if;

 insert into public.reservation_quotations(
   reservation_id,quotation_data,includes_breakdown,generated_by,updated_by,recipient
 )
 values (
   p_reservation_id,p_quotation_data,coalesce(p_includes_breakdown,false),
   auth.uid(),auth.uid(),nullif(btrim(p_recipient),'')
 )
 on conflict(reservation_id) do update set
   quotation_data=excluded.quotation_data,
   includes_breakdown=excluded.includes_breakdown,
   updated_by=auth.uid(),
   recipient=excluded.recipient,
   last_shared_via=null,
   shared_at=null,
   updated_at=now()
 returning updated_at into v_updated_at;

 return v_updated_at;
end;
$$;

create or replace function public.record_reservation_quotation_share(
 p_reservation_id uuid,
 p_channel text,
 p_recipient text default null
)
returns timestamptz
language plpgsql
security definer
set search_path=public
as $$
declare
 v_shared_at timestamptz;
begin
 if not public.has_job_action_permission('jobs.quotation.share',p_reservation_id) then
   raise exception 'job_action_forbidden: jobs.quotation.share';
 end if;
 if p_channel is null or p_channel not in ('email','whatsapp','messenger','telegram','other') then
   raise exception 'invalid_quotation_share_channel';
 end if;

 update public.reservation_quotations
 set last_shared_via=p_channel,
     recipient=coalesce(nullif(btrim(p_recipient),''),recipient),
     shared_at=now(),
     updated_by=auth.uid(),
     updated_at=now()
 where reservation_id=p_reservation_id
 returning shared_at into v_shared_at;

 if not found then raise exception 'reservation_quotation_not_found'; end if;
 return v_shared_at;
end;
$$;

revoke all on function public.save_reservation_quotation(uuid,jsonb,boolean,text) from public,anon;
revoke all on function public.record_reservation_quotation_share(uuid,text,text) from public,anon;
grant execute on function public.save_reservation_quotation(uuid,jsonb,boolean,text) to authenticated;
grant execute on function public.record_reservation_quotation_share(uuid,text,text) to authenticated;

commit;
