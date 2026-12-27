-- SOLUX: persistencia del levantamiento técnico y autorización real de Ingenieros.
begin;

create table if not exists public.reservation_technical_surveys (
  reservation_id uuid primary key references public.reservations(id) on delete restrict,
  survey_data jsonb not null check (jsonb_typeof(survey_data) = 'object'),
  updated_by uuid not null references auth.users(id),
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now()
);

alter table public.reservation_technical_surveys enable row level security;
drop policy if exists "Team reads technical surveys" on public.reservation_technical_surveys;
create policy "Team reads technical surveys"
  on public.reservation_technical_surveys for select to authenticated
  using (public.can_access_reservation_work(reservation_id));

revoke all on public.reservation_technical_surveys from anon, authenticated;
grant select on public.reservation_technical_surveys to authenticated;

create or replace function public.save_reservation_technical_survey(
  p_reservation_id uuid,
  p_survey_data jsonb
)
returns timestamptz
language plpgsql
security definer
set search_path = public
as $$
declare
  v_status public.reservation_status;
  v_updated_at timestamptz;
begin
  if not public.has_job_action_permission('jobs.forecast.write', p_reservation_id)
     or not public.has_job_action_permission('jobs.budget.write', p_reservation_id) then
    raise exception 'job_action_forbidden: jobs.forecast.write';
  end if;
  -- Validar estructura y tipos antes de convertir valores numéricos.
  if p_reservation_id is null
     or p_survey_data is null
     or jsonb_typeof(p_survey_data) is distinct from 'object'
     or not (p_survey_data ?& array[
       'panel_count','base_count','roof_type','welding_required','support_beam'
     ]) then
    raise exception 'invalid_technical_survey_payload';
  end if;

  if jsonb_typeof(p_survey_data->'panel_count') is distinct from 'number'
     or jsonb_typeof(p_survey_data->'base_count') is distinct from 'number'
     or jsonb_typeof(p_survey_data->'roof_type') is distinct from 'string'
     or jsonb_typeof(p_survey_data->'welding_required') is distinct from 'boolean' then
    raise exception 'invalid_technical_survey_payload';
  end if;

  if (p_survey_data->>'panel_count')::numeric <= 0
     or (p_survey_data->>'panel_count')::numeric <> trunc((p_survey_data->>'panel_count')::numeric)
     or (p_survey_data->>'base_count')::numeric <= 0
     or (p_survey_data->>'base_count')::numeric <> trunc((p_survey_data->>'base_count')::numeric)
     or p_survey_data->>'roof_type' not in ('CONCRETE','ZINC','FIBERCEMENT','OTHER')
     or (p_survey_data->>'roof_type' = 'ZINC'
         and jsonb_typeof(p_survey_data->'support_beam') is distinct from 'boolean')
     or (p_survey_data->>'roof_type' <> 'ZINC'
         and p_survey_data->'support_beam' is distinct from 'null'::jsonb) then
    raise exception 'invalid_technical_survey_payload';
  end if;

  select status into v_status
  from public.reservations
  where id = p_reservation_id
  for update;
  if not found then raise exception 'reservation_not_found'; end if;
  if v_status in ('completed', 'cancelled') then
    raise exception 'technical_survey_locked_after_completion';
  end if;

  insert into public.reservation_technical_surveys(
    reservation_id, survey_data, updated_by
  )
  values (p_reservation_id, p_survey_data, auth.uid())
  on conflict (reservation_id) do update set
    survey_data = excluded.survey_data,
    updated_by = auth.uid(),
    updated_at = now()
  returning updated_at into v_updated_at;

  return v_updated_at;
end;
$$;

revoke all on function public.save_reservation_technical_survey(uuid,jsonb) from public, anon;
grant execute on function public.save_reservation_technical_survey(uuid,jsonb) to authenticated;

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
  if not public.has_job_action_permission('jobs.forecast.write', p_reservation_id)
     or not public.has_job_action_permission('jobs.budget.write', p_reservation_id) then
    raise exception 'job_action_forbidden: jobs.forecast.write';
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
  if not public.has_job_action_permission('jobs.forecast.write', p_reservation_id)
     or not public.has_job_action_permission('jobs.budget.write', p_reservation_id) then
    raise exception 'job_action_forbidden: jobs.forecast.write';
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

commit;
