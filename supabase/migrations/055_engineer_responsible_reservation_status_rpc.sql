-- Keep the legacy RPC name used by existing clients while binding status changes
-- to the Engineer currently responsible for the reservation.
begin;

create or replace function public.admin_update_reservation_status(
  p_reservation_id uuid,
  p_status public.reservation_status
)
returns public.reservations
language plpgsql
security definer
set search_path = ''
as $$
declare
  v_reservation public.reservations;
  v_action text;
begin
  if auth.uid() is null then
    raise exception 'forbidden';
  end if;

  if p_reservation_id is null or p_status is null then
    raise exception 'invalid_reservation_status_parameters';
  end if;

  select r.* into v_reservation
  from public.reservations r
  where r.id = p_reservation_id
  for update;

  if not found then
    raise exception 'reservation_not_found';
  end if;

  v_action := case p_status::text
    when 'completed' then 'jobs.close'
    when 'cancelled' then 'jobs.cancel'
    else 'jobs.status.write'
  end;

  if not public.is_reservation_engineer(p_reservation_id)
     or not public.has_job_action_permission(v_action, p_reservation_id) then
    raise exception 'job_action_forbidden: %', v_action;
  end if;

  update public.reservations
  set status = p_status,
      updated_at = now()
  where id = p_reservation_id
  returning * into v_reservation;

  return v_reservation;
end;
$$;

revoke all on function public.admin_update_reservation_status(uuid,public.reservation_status)
  from public, anon;
grant execute on function public.admin_update_reservation_status(uuid,public.reservation_status)
  to authenticated;

commit;
