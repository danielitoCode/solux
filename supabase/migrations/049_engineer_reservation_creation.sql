-- Permite crear reservas desde Android a Admin e Ingeniero.
-- La autorización depende del grant persistente jobs.create.
begin;

update public.job_action_catalog
set allowed_roles = array['admin','engineer']
where action_key = 'jobs.create';

insert into public.job_action_permissions(user_id, action_key, grant_reason)
select p.id, 'jobs.create', 'Habilitación de creación de reservas para Ingenieros'
from public.profiles p
where p.is_active = true
  and (
    p.operational_role = 'engineer'
    or (p.role = 'admin' and p.operational_role is null)
  )
  and not exists (
    select 1 from public.job_action_permissions g
    where g.user_id = p.id
      and g.action_key = 'jobs.create'
      and g.revoked_at is null
  );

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
set search_path = public
as $$
declare
  v_reservation public.reservations;
begin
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

  select * into v_reservation from public.reservations where id = p_id;
  if found then
    if v_reservation.customer_name = btrim(p_customer_name)
      and v_reservation.customer_email = btrim(p_customer_email)
      and v_reservation.customer_phone = btrim(p_customer_phone)
      and v_reservation.service_category = btrim(p_service_category)
      and v_reservation.preferred_date = p_preferred_date
      and v_reservation.preferred_time_slot = btrim(p_preferred_time_slot)
      and v_reservation.address = coalesce(p_address, '')
      and v_reservation.notes is not distinct from nullif(btrim(coalesce(p_notes, '')), '')
    then return v_reservation; end if;
    raise exception 'reservation_id_conflict';
  end if;

  insert into public.reservations (
    id, customer_name, customer_email, customer_phone, service_category,
    preferred_date, preferred_time_slot, address, notes, status
  ) values (
    p_id, btrim(p_customer_name), btrim(p_customer_email), btrim(p_customer_phone),
    btrim(p_service_category), p_preferred_date, btrim(p_preferred_time_slot),
    coalesce(p_address, ''), nullif(btrim(coalesce(p_notes, '')), ''), 'pending'
  )
  returning * into v_reservation;

  return v_reservation;
end;
$$;

revoke all on function public.admin_create_reservation(uuid,text,text,text,text,date,text,text,text) from public, anon;
grant execute on function public.admin_create_reservation(uuid,text,text,text,text,date,text,text,text) to authenticated;

commit;
