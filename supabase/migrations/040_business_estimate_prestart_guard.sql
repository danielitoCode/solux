-- Bloquea cambios de previsión inicial después de iniciar el trabajo.
-- Los consumos reales continúan en reservation_materials y no se ven afectados.
create or replace function public.guard_prestart_consumable_estimate()
returns trigger
language plpgsql
security definer
set search_path = pg_catalog
as $$
declare
  v_reservation_id uuid;
  v_status text;
begin
  if tg_op = 'DELETE' then
    v_reservation_id := old.reservation_id;
  else
    v_reservation_id := new.reservation_id;
  end if;

  select r.status::text
    into v_status
    from public.reservations r
   where r.id = v_reservation_id;

  if not public.is_reservation_engineer(v_reservation_id) then
    raise exception 'forecast_engineer_required';
  end if;

  if v_status not in ('pending', 'confirmed') then
    raise exception 'business_estimate_locked_after_start';
  end if;

  if tg_table_name = 'reservation_consumable_estimates'
     and tg_op <> 'DELETE'
     and new.product_id is null then
    raise exception 'forecast_product_required';
  end if;

  if tg_op = 'DELETE' then
    return old;
  end if;
  return new;
end;
$$;

drop trigger if exists reservation_consumable_estimates_prestart_guard
  on public.reservation_consumable_estimates;
create trigger reservation_consumable_estimates_prestart_guard
before insert or update or delete on public.reservation_consumable_estimates
for each row execute function public.guard_prestart_consumable_estimate();

drop trigger if exists customer_provided_materials_prestart_guard
  on public.customer_provided_materials;
create trigger customer_provided_materials_prestart_guard
before insert or update or delete on public.customer_provided_materials
for each row execute function public.guard_prestart_consumable_estimate();

-- Mano de obra sigue editable durante el trabajo, pero únicamente por Ingeniero responsable.
create or replace function public.guard_engineer_labor_estimate()
returns trigger
language plpgsql
security definer
set search_path = pg_catalog
as $$
declare
  v_reservation_id uuid;
begin
  if tg_op = 'DELETE' then
    v_reservation_id := old.reservation_id;
  else
    v_reservation_id := new.reservation_id;
  end if;
  if not public.is_reservation_engineer(v_reservation_id) then
    raise exception 'assigned_engineer_required_for_labor_estimate';
  end if;
  if tg_op = 'DELETE' then return old; end if;
  return new;
end;
$$;

drop trigger if exists labor_estimates_engineer_guard on public.labor_estimates;
create trigger labor_estimates_engineer_guard
before insert or update or delete on public.labor_estimates
for each row execute function public.guard_engineer_labor_estimate();
