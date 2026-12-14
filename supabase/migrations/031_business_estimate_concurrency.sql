-- Control optimista de concurrencia para presupuestos.
create table if not exists public.business_estimate_sync_state (
  reservation_id uuid primary key references public.reservations(id) on delete restrict,
  version bigint not null default 0 check (version >= 0),
  updated_by uuid references auth.users(id),
  last_operation_key text,
  updated_at timestamptz not null default now()
);

alter table public.business_estimate_sync_state enable row level security;
drop policy if exists "Staff read business estimate sync state" on public.business_estimate_sync_state;
create policy "Staff read business estimate sync state"
  on public.business_estimate_sync_state for select to authenticated
  using (public.is_staff());
revoke all on public.business_estimate_sync_state from anon, authenticated;
grant select on public.business_estimate_sync_state to authenticated;

create or replace function public.admin_get_business_estimate(p_reservation_id uuid)
returns jsonb
language plpgsql
security definer
set search_path = public
as $$
declare
  v_result jsonb;
begin
  if public.is_staff() is distinct from true then raise exception 'forbidden'; end if;
  if p_reservation_id is null then raise exception 'invalid_reservation_id'; end if;
  if not exists (select 1 from public.reservations where id = p_reservation_id) then
    raise exception 'reservation_not_found';
  end if;

  select jsonb_build_object(
    'reservation_id', p_reservation_id,
    'version', coalesce(s.version, 0),
    'labor', (
      select to_jsonb(l) - 'created_at' - 'updated_at'
      from public.labor_estimates l where l.reservation_id = p_reservation_id
    ),
    'consumables', coalesce((
      select jsonb_agg(to_jsonb(c) - 'created_at' - 'updated_at' order by c.id)
      from public.reservation_consumable_estimates c
      where c.reservation_id = p_reservation_id
    ), '[]'::jsonb),
    'customer_materials', coalesce((
      select jsonb_agg(to_jsonb(m) - 'created_at' - 'updated_at' order by m.id)
      from public.customer_provided_materials m
      where m.reservation_id = p_reservation_id
    ), '[]'::jsonb)
  ) into v_result
  from (select 1) seed
  left join public.business_estimate_sync_state s
    on s.reservation_id = p_reservation_id;
  return v_result;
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
  if public.current_user_role() is distinct from 'admin'::public.user_role then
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

revoke all on function public.admin_get_business_estimate(uuid) from public, anon;
grant execute on function public.admin_get_business_estimate(uuid) to authenticated;
revoke all on function public.admin_save_business_estimate_v2(uuid,jsonb,jsonb,jsonb,text,bigint)
  from public, anon;
grant execute on function public.admin_save_business_estimate_v2(uuid,jsonb,jsonb,jsonb,text,bigint)
  to authenticated;
-- Evita que clientes antiguos evadan el control de versión.
revoke execute on function public.admin_save_business_estimate(uuid,jsonb,jsonb,jsonb)
  from authenticated;
