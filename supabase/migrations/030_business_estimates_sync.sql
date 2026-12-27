-- Presupuestos de trabajo: persistencia remota separada de consumos reales.
create table if not exists public.labor_estimates (
  id uuid primary key,
  reservation_id uuid not null unique references public.reservations(id) on delete restrict,
  panel_count integer not null check (panel_count >= 0),
  panel_installation_amount numeric not null check (panel_installation_amount >= 0),
  base_installation_amount numeric not null check (base_installation_amount >= 0),
  roof_adjustment_percent numeric not null check (roof_adjustment_percent between 0 and 30),
  roof_adjustment_amount numeric not null check (roof_adjustment_amount >= 0),
  backup_installation_power_kw numeric check (backup_installation_power_kw > 0),
  backup_installation_amount numeric not null check (backup_installation_amount >= 0),
  grounding_amount numeric not null check (grounding_amount >= 0),
  calculated_cost numeric not null check (calculated_cost >= 0),
  original_amount numeric not null check (original_amount >= 0),
  discount_amount numeric not null check (discount_amount between 0 and original_amount),
  final_amount numeric not null check (final_amount >= 0),
  policy_version text not null,
  created_by uuid not null references auth.users(id),
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now()
);

create table if not exists public.reservation_consumable_estimates (
  id uuid primary key,
  reservation_id uuid not null references public.reservations(id) on delete restrict,
  product_id uuid,
  description text not null,
  quantity numeric not null check (quantity > 0),
  unit text not null,
  estimated_unit_cost numeric not null check (estimated_unit_cost >= 0),
  notes text not null default '',
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now(),
  unique (reservation_id, id)
);

create table if not exists public.customer_provided_materials (
  id uuid primary key,
  reservation_id uuid not null references public.reservations(id) on delete restrict,
  consumable_estimate_id uuid,
  product_id uuid,
  description text not null,
  quantity numeric not null check (quantity > 0),
  unit text not null,
  recorded_by uuid not null references auth.users(id),
  notes text not null default '',
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now(),
  constraint customer_material_estimate_same_job_fk
    foreign key (reservation_id, consumable_estimate_id)
    references public.reservation_consumable_estimates(reservation_id, id)
    on delete restrict
);

create index if not exists labor_estimates_reservation_idx
  on public.labor_estimates(reservation_id);
create index if not exists reservation_consumable_estimates_reservation_idx
  on public.reservation_consumable_estimates(reservation_id);
create index if not exists customer_provided_materials_reservation_idx
  on public.customer_provided_materials(reservation_id);

alter table public.labor_estimates enable row level security;
alter table public.reservation_consumable_estimates enable row level security;
alter table public.customer_provided_materials enable row level security;

drop policy if exists "Staff read labor estimates" on public.labor_estimates;
create policy "Staff read labor estimates" on public.labor_estimates
  for select to authenticated using (public.is_staff());
drop policy if exists "Staff read consumable estimates" on public.reservation_consumable_estimates;
create policy "Staff read consumable estimates" on public.reservation_consumable_estimates
  for select to authenticated using (public.is_staff());
drop policy if exists "Staff read customer provided materials" on public.customer_provided_materials;
create policy "Staff read customer provided materials" on public.customer_provided_materials
  for select to authenticated using (public.is_staff());

revoke insert, update, delete, truncate, references, trigger
  on public.labor_estimates, public.reservation_consumable_estimates, public.customer_provided_materials
  from anon, authenticated;
grant select on public.labor_estimates, public.reservation_consumable_estimates, public.customer_provided_materials
  to authenticated;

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
  if public.current_user_role() is distinct from 'admin'::public.user_role then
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
      p_labor->>'policy_version', (p_labor->>'created_by')::uuid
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

  insert into public.reservation_consumable_estimates (
    id, reservation_id, product_id, description, quantity, unit,
    estimated_unit_cost, notes
  )
  select id, p_reservation_id, product_id, description, quantity, unit,
         estimated_unit_cost, coalesce(notes,'')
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
    estimated_unit_cost = excluded.estimated_unit_cost,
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
         description, quantity, unit, recorded_by, coalesce(notes,'')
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

revoke all on function public.admin_save_business_estimate(uuid,jsonb,jsonb,jsonb) from public, anon;
grant execute on function public.admin_save_business_estimate(uuid,jsonb,jsonb,jsonb) to authenticated;
