-- Restrict Android job status changes to active administrators.
-- Web/backoffice policies remain unchanged; this RPC is the app's write boundary.

create or replace function public.admin_update_reservation_status(
  p_reservation_id uuid,
  p_status public.reservation_status
)
returns public.reservations
language plpgsql
security definer
set search_path = public
as $$
declare
  v_reservation public.reservations;
begin
  if public.current_user_role() is distinct from 'admin'::public.user_role then
    raise exception 'forbidden';
  end if;

  if p_reservation_id is null or p_status is null then
    raise exception 'invalid_reservation_status_parameters';
  end if;

  update public.reservations
  set status = p_status,
      updated_at = now()
  where id = p_reservation_id
  returning * into v_reservation;

  if not found then
    raise exception 'reservation_not_found';
  end if;

  return v_reservation;
end;
$$;

revoke all on function public.admin_update_reservation_status(uuid, public.reservation_status) from public, anon;
grant execute on function public.admin_update_reservation_status(uuid, public.reservation_status) to authenticated;
