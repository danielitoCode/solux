-- Confirmación explícita y snapshot inmutable de consumo real al cerrar un trabajo.
alter table public.job_closeouts
  add column if not exists materials_confirmed_by uuid references auth.users(id),
  add column if not exists materials_confirmed_at timestamptz,
  add column if not exists material_consumption_snapshot jsonb not null default '[]'::jsonb,
  add column if not exists customer_materials_snapshot jsonb not null default '[]'::jsonb;

drop function if exists public.close_reservation_job(text, uuid, numeric, numeric, text);

create function public.close_reservation_job(
  p_operation_key text,
  p_reservation_id uuid,
  p_labor_charge numeric,
  p_other_charge numeric,
  p_notes text,
  p_confirm_materials boolean
)
returns uuid
language plpgsql
security definer
set search_path = public
as $$
declare
  v_existing uuid;
  v_reservation public.reservations%rowtype;
  v_material_cost numeric(14,2);
  v_materials_charge numeric(14,2);
  v_labor_cost numeric(14,2);
  v_total numeric(14,2);
  v_margin numeric(14,2);
  v_financial_id uuid;
  v_closeout_id uuid;
  v_material_snapshot jsonb;
  v_customer_snapshot jsonb;
begin
  if not public.is_reservation_engineer(p_reservation_id) then
    raise exception 'forbidden';
  end if;
  if coalesce(trim(p_operation_key),'') = '' or p_reservation_id is null
     or coalesce(p_labor_charge,0) < 0 or coalesce(p_other_charge,0) < 0
     or p_confirm_materials is distinct from true then
    raise exception 'material_consumption_confirmation_required';
  end if;

  select * into v_reservation
  from public.reservations
  where id = p_reservation_id
  for update;
  if not found then raise exception 'reservation_not_found'; end if;

  select id into v_existing
  from public.job_closeouts
  where reservation_id = p_reservation_id;
  if v_existing is not null then return v_existing; end if;
  if v_reservation.status <> 'in_progress' then
    raise exception 'reservation_must_be_in_progress';
  end if;

  select coalesce(jsonb_agg(to_jsonb(m) order by m.created_at, m.id), '[]'::jsonb)
  into v_material_snapshot
  from public.reservation_materials m
  where m.reservation_id = p_reservation_id;

  select coalesce(jsonb_agg(to_jsonb(cm) order by cm.created_at, cm.id), '[]'::jsonb)
  into v_customer_snapshot
  from public.customer_provided_materials cm
  where cm.reservation_id = p_reservation_id;

  select
    coalesce(sum(round((quantity * unit_cost)::numeric,2)),0),
    coalesce(sum(round((quantity * unit_cost *
      case adjustment_type
        when 'markup' then 1 + adjustment_percent / 100
        when 'discount' then 1 - adjustment_percent / 100
        else 1
      end)::numeric,2)),0)
  into v_material_cost, v_materials_charge
  from public.reservation_materials
  where reservation_id = p_reservation_id;

  select coalesce(sum(agreed_amount),0)
  into v_labor_cost
  from public.job_labor
  where reservation_id = p_reservation_id and status <> 'cancelled';

  v_total := round(v_materials_charge + coalesce(p_labor_charge,0) + coalesce(p_other_charge,0),2);
  v_margin := round(v_total - v_material_cost - v_labor_cost,2);

  insert into public.financial_operations (
    operation_key, operation_type, status, amount, currency, occurred_at,
    reservation_id, category, description, related_operation_id, metadata, created_by
  ) values (
    p_operation_key, 'customer_charge', 'posted', v_total, 'USD', now(),
    p_reservation_id, 'job_closeout',
    coalesce(nullif(trim(p_notes),''),'Cargo final de trabajo ' || v_reservation.tracking_code),
    null, jsonb_build_object(
      'source','job_closeout',
      'material_cost',v_material_cost,
      'materials_charge',v_materials_charge,
      'labor_cost',v_labor_cost,
      'labor_charge',round(coalesce(p_labor_charge,0),2),
      'other_charge',round(coalesce(p_other_charge,0),2),
      'materials_confirmed',true,
      'materials_confirmed_by',auth.uid()
    ), auth.uid()
  ) returning id into v_financial_id;

  insert into public.job_closeouts (
    reservation_id, financial_operation_id, material_cost, materials_charge,
    labor_cost, labor_charge, other_charge, total_charge, estimated_margin, notes,
    closed_by, materials_confirmed_by, materials_confirmed_at,
    material_consumption_snapshot, customer_materials_snapshot
  ) values (
    p_reservation_id, v_financial_id, v_material_cost, v_materials_charge,
    v_labor_cost, round(coalesce(p_labor_charge,0),2), round(coalesce(p_other_charge,0),2),
    v_total, v_margin, coalesce(trim(p_notes),''), auth.uid(), auth.uid(), now(),
    v_material_snapshot, v_customer_snapshot
  ) returning id into v_closeout_id;

  update public.reservations
  set status = 'completed', updated_at = now()
  where id = p_reservation_id;

  return v_closeout_id;
end;
$$;

-- Clientes Android antiguos reciben error explícito: deben actualizar para confirmar consumo.
create function public.close_reservation_job(
  p_operation_key text,
  p_reservation_id uuid,
  p_labor_charge numeric,
  p_other_charge numeric,
  p_notes text
)
returns uuid
language plpgsql
security definer
set search_path = public
as $$
begin
  raise exception 'material_consumption_confirmation_required';
end;
$$;

revoke all on function public.close_reservation_job(text, uuid, numeric, numeric, text) from public, anon;
grant execute on function public.close_reservation_job(text, uuid, numeric, numeric, text) to authenticated;

revoke all on function public.close_reservation_job(text, uuid, numeric, numeric, text, boolean) from public, anon;
grant execute on function public.close_reservation_job(text, uuid, numeric, numeric, text, boolean) to authenticated;
