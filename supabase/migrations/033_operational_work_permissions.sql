-- Aplicación de permisos operativos a lectura y mutaciones de trabajos.
-- Requiere 032_work_assignment_roles.sql.

drop policy if exists "Staff read reservations" on public.reservations;
create policy "Scoped read reservations"
  on public.reservations for select to authenticated
  using (public.can_access_reservation_work(id));

drop policy if exists "Sales and admin update reservations" on public.reservations;
create policy "Assigned engineer update reservations"
  on public.reservations for update to authenticated
  using (public.is_reservation_engineer(id))
  with check (public.is_reservation_engineer(id));

create or replace function public.guard_operational_reservation_updates()
returns trigger
language plpgsql
security definer
set search_path = public
as $$
begin
  if old.assigned_to is distinct from new.assigned_to
     and public.current_user_role() is distinct from 'admin'::public.user_role then
    raise exception 'only_admin_can_assign_engineer';
  end if;

  if old.status is distinct from new.status
     and not public.is_reservation_engineer(old.id) then
    raise exception 'only_assigned_engineer_can_change_status';
  end if;

  if public.current_operational_role() = 'engineer'
     and (
       (to_jsonb(new) - array['notes','status','updated_at'])
       is distinct from
       (to_jsonb(old) - array['notes','status','updated_at'])
     ) then
    raise exception 'engineer_reservation_fields_restricted';
  end if;

  return new;
end;
$$;

drop trigger if exists reservations_operational_update_guard on public.reservations;
create trigger reservations_operational_update_guard
before update on public.reservations
for each row execute function public.guard_operational_reservation_updates();

drop policy if exists "Staff manage reservation materials" on public.reservation_materials;
create policy "Assigned users read reservation materials"
  on public.reservation_materials for select to authenticated
  using (public.can_access_reservation_work(reservation_id));
create policy "Assigned users insert reservation materials"
  on public.reservation_materials for insert to authenticated
  with check (public.can_edit_reservation_consumables(reservation_id));
create policy "Assigned users update reservation materials"
  on public.reservation_materials for update to authenticated
  using (public.can_edit_reservation_consumables(reservation_id))
  with check (public.can_edit_reservation_consumables(reservation_id));
create policy "Assigned users delete reservation materials"
  on public.reservation_materials for delete to authenticated
  using (public.can_edit_reservation_consumables(reservation_id));

drop policy if exists "Staff read labor estimates" on public.labor_estimates;
create policy "Assigned users read labor estimates"
  on public.labor_estimates for select to authenticated
  using (public.can_access_reservation_work(reservation_id));
drop policy if exists "Staff read consumable estimates" on public.reservation_consumable_estimates;
create policy "Assigned users read consumable estimates"
  on public.reservation_consumable_estimates for select to authenticated
  using (public.can_access_reservation_work(reservation_id));
drop policy if exists "Staff read customer provided materials" on public.customer_provided_materials;
create policy "Assigned users read customer provided materials"
  on public.customer_provided_materials for select to authenticated
  using (public.can_access_reservation_work(reservation_id));
drop policy if exists "Staff read business estimate sync state" on public.business_estimate_sync_state;
create policy "Assigned users read business estimate sync state"
  on public.business_estimate_sync_state for select to authenticated
  using (public.can_access_reservation_work(reservation_id));


-- Las cuentas operativas no heredan acceso financiero global por su rol legacy.


drop policy if exists "Sales and admin write catalog" on public.catalog_items;
create policy "Backoffice write catalog"
  on public.catalog_items for all to authenticated
  using (
    public.current_user_role() = 'admin'
    or (
      public.current_user_role() = 'sales'
      and public.current_operational_role() is null
    )
  )
  with check (
    public.current_user_role() = 'admin'
    or (
      public.current_user_role() = 'sales'
      and public.current_operational_role() is null
    )
  );

drop policy if exists "Admin and sales manage consumables" on public.consumable_products;
create policy "Backoffice manage consumable catalog"
  on public.consumable_products for all to authenticated
  using (
    public.current_user_role() = 'admin'
    or (
      public.current_user_role() = 'sales'
      and public.current_operational_role() is null
    )
  )
  with check (
    public.current_user_role() = 'admin'
    or (
      public.current_user_role() = 'sales'
      and public.current_operational_role() is null
    )
  );


-- Módulos administrativos y secretos quedan fuera de los perfiles operativos.
drop policy if exists "Staff read notification_settings" on public.notification_settings;
create policy "Admin read notification_settings"
  on public.notification_settings for select to authenticated
  using (public.current_user_role() = 'admin');
drop policy if exists "Staff write notification_settings" on public.notification_settings;
create policy "Admin write notification_settings"
  on public.notification_settings for all to authenticated
  using (public.current_user_role() = 'admin')
  with check (public.current_user_role() = 'admin');

drop policy if exists "Staff read contact_messages" on public.contact_messages;
create policy "Backoffice read contact_messages"
  on public.contact_messages for select to authenticated
  using (
    public.current_operational_role() is null
    and public.current_user_role() in ('admin', 'support', 'sales')
  );
drop policy if exists "Staff update contact_messages" on public.contact_messages;
create policy "Backoffice update contact_messages"
  on public.contact_messages for update to authenticated
  using (
    public.current_operational_role() is null
    and public.current_user_role() in ('admin', 'support', 'sales')
  )
  with check (
    public.current_operational_role() is null
    and public.current_user_role() in ('admin', 'support', 'sales')
  );

drop policy if exists "Staff read support_tickets" on public.support_tickets;
create policy "Backoffice read support_tickets"
  on public.support_tickets for select to authenticated
  using (
    public.current_operational_role() is null
    and public.current_user_role() in ('admin', 'support', 'sales')
  );
drop policy if exists "Support and admin update tickets" on public.support_tickets;
create policy "Backoffice update tickets"
  on public.support_tickets for update to authenticated
  using (
    public.current_operational_role() is null
    and public.current_user_role() in ('admin', 'support')
  )
  with check (
    public.current_operational_role() is null
    and public.current_user_role() in ('admin', 'support')
  );

drop policy if exists "Staff read ticket_messages" on public.ticket_messages;
create policy "Backoffice read ticket_messages"
  on public.ticket_messages for select to authenticated
  using (
    public.current_operational_role() is null
    and public.current_user_role() in ('admin', 'support', 'sales')
  );
drop policy if exists "Staff insert ticket_messages" on public.ticket_messages;
create policy "Backoffice insert ticket_messages"
  on public.ticket_messages for insert to authenticated
  with check (
    public.current_operational_role() is null
    and public.current_user_role() in ('admin', 'support')
    and author = 'agent'
  );
drop policy if exists "Staff update ticket_messages" on public.ticket_messages;
create policy "Backoffice update ticket_messages"
  on public.ticket_messages for update to authenticated
  using (
    public.current_operational_role() is null
    and public.current_user_role() in ('admin', 'support')
  )
  with check (
    public.current_operational_role() is null
    and public.current_user_role() in ('admin', 'support')
    and author = 'agent'
  );
drop policy if exists "Staff delete ticket_messages" on public.ticket_messages;
create policy "Backoffice delete ticket_messages"
  on public.ticket_messages for delete to authenticated
  using (
    public.current_operational_role() is null
    and public.current_user_role() in ('admin', 'support')
  );

drop policy if exists "Staff read financial settings" on public.financial_settings;
create policy "Backoffice read financial settings"
  on public.financial_settings for select to authenticated
  using (
    public.current_user_role() = 'admin'
    or (
      public.current_operational_role() is null
      and public.current_user_role() in ('support', 'sales')
    )
  );

drop policy if exists "Staff read employees" on public.employees;
create policy "Backoffice read employees"
  on public.employees for select to authenticated
  using (
    public.current_user_role() = 'admin'
    or (
      public.current_operational_role() is null
      and public.current_user_role() in ('support', 'sales')
    )
  );

drop policy if exists "Staff read financial operations" on public.financial_operations;
create policy "Scoped read financial operations"
  on public.financial_operations for select to authenticated
  using (
    (
      reservation_id is not null
      and public.can_access_reservation_work(reservation_id)
    )
    or (
      reservation_id is null
      and (
        public.current_user_role() = 'admin'
        or (
          public.current_operational_role() is null
          and public.current_user_role() in ('support', 'sales')
        )
      )
    )
  );

drop policy if exists "Admin and sales insert financial operations" on public.financial_operations;
create policy "Backoffice insert financial operations"
  on public.financial_operations for insert to authenticated
  with check (
    public.current_user_role() = 'admin'
    or (
      public.current_user_role() = 'sales'
      and public.current_operational_role() is null
    )
  );

drop policy if exists "Staff read inventory movements" on public.inventory_movements;
create policy "Scoped read inventory movements"
  on public.inventory_movements for select to authenticated
  using (
    (
      reservation_id is not null
      and public.can_access_reservation_work(reservation_id)
    )
    or (
      reservation_id is null
      and (
        public.current_user_role() = 'admin'
        or (
          public.current_operational_role() is null
          and public.current_user_role() in ('support', 'sales')
        )
      )
    )
  );

drop policy if exists "Admin and sales record inventory movements" on public.inventory_movements;
create policy "Backoffice record inventory movements"
  on public.inventory_movements for insert to authenticated
  with check (
    public.current_user_role() = 'admin'
    or (
      public.current_user_role() = 'sales'
      and public.current_operational_role() is null
    )
  );

drop policy if exists "Admin and sales manage job labor" on public.job_labor;
create policy "Backoffice manage job labor"
  on public.job_labor for all to authenticated
  using (
    public.current_user_role() = 'admin'
    or (
      public.current_user_role() = 'sales'
      and public.current_operational_role() is null
    )
  )
  with check (
    public.current_user_role() = 'admin'
    or (
      public.current_user_role() = 'sales'
      and public.current_operational_role() is null
    )
  );

drop policy if exists "Staff read job closeouts" on public.job_closeouts;
create policy "Assigned users read job closeouts"
  on public.job_closeouts for select to authenticated
  using (public.can_access_reservation_work(reservation_id));
drop policy if exists "Staff read job cancellations" on public.job_cancellations;
create policy "Assigned users read job cancellations"
  on public.job_cancellations for select to authenticated
  using (public.can_access_reservation_work(reservation_id));
drop policy if exists "Staff read job labor" on public.job_labor;
create policy "Assigned users read job labor"
  on public.job_labor for select to authenticated
  using (public.can_access_reservation_work(reservation_id));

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
  if not public.can_manage_reservation_work(p_reservation_id) then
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

create or replace function public.add_reservation_material(
  p_reservation_id uuid,
  p_product_id uuid,
  p_quantity numeric,
  p_unit_cost numeric,
  p_adjustment_type text default 'none',
  p_adjustment_percent numeric default 0,
  p_notes text default ''
)
returns uuid
language plpgsql
security definer
set search_path = public
as $$
declare
  v_reservation public.reservations%rowtype;
  v_product public.consumable_products%rowtype;
  v_id uuid;
  v_qty numeric(12,3);
  v_cost_total numeric;
  v_factor_total numeric;
  v_factor numeric;
  v_cost numeric(12,2);
  v_adjustment_type text;
  v_adjustment_percent numeric(7,2);
  v_notes text;
begin
  if not public.can_edit_reservation_consumables(p_reservation_id) then raise exception 'forbidden'; end if;
  if p_reservation_id is null or p_product_id is null or p_quantity is null or p_quantity <= 0
     or p_unit_cost is null or p_unit_cost < 0
     or p_adjustment_type not in ('markup','discount','none')
     or coalesce(p_adjustment_percent,0) < 0 or coalesce(p_adjustment_percent,0) > 1000 then
    raise exception 'invalid_reservation_material_parameters';
  end if;

  select * into v_reservation from public.reservations where id = p_reservation_id for update;
  if not found then raise exception 'reservation_not_found'; end if;
  if v_reservation.status <> 'in_progress' then raise exception 'reservation_must_be_in_progress'; end if;

  select * into v_product from public.consumable_products where id = p_product_id and is_active = true;
  if not found then raise exception 'consumable_product_not_active'; end if;

  -- Operadores solo cambian cantidades y selección de consumibles.
  -- Para una línea existente se conserva precio, ajuste y notas aprobados.
  if public.current_operational_role() = 'operator' then
    select id into v_id
    from public.reservation_materials
    where reservation_id = p_reservation_id and product_id = p_product_id
    order by created_at, id
    limit 1
    for update;

    if v_id is not null then
      update public.reservation_materials
      set quantity = round(quantity + p_quantity, 3), updated_at = now()
      where id = v_id;
    else
      insert into public.reservation_materials (
        reservation_id, product_id, product_name, unit, quantity, unit_cost,
        adjustment_type, adjustment_percent, notes
      ) values (
        p_reservation_id, p_product_id, v_product.name, v_product.unit,
        round(p_quantity, 3), v_product.default_cost,
        case when v_product.default_markup_percent > 0 then 'markup' else 'none' end,
        greatest(v_product.default_markup_percent, 0), ''
      ) returning id into v_id;
    end if;
    return v_id;
  end if;

  v_factor := case p_adjustment_type
    when 'markup' then 1 + coalesce(p_adjustment_percent,0) / 100
    when 'discount' then 1 - coalesce(p_adjustment_percent,0) / 100
    else 1
  end;

  select
    coalesce(sum(quantity),0) + p_quantity,
    coalesce(sum(quantity * unit_cost),0) + p_quantity * p_unit_cost,
    coalesce(sum(quantity * unit_cost * (
      case adjustment_type
        when 'markup' then 1 + adjustment_percent / 100
        when 'discount' then 1 - adjustment_percent / 100
        else 1
      end
    )),0) + p_quantity * p_unit_cost * v_factor,
    string_agg(distinct nullif(trim(notes),''), E'\n')
  into v_qty, v_cost_total, v_factor_total, v_notes
  from public.reservation_materials
  where reservation_id = p_reservation_id and product_id = p_product_id;

  v_qty := round(v_qty,3);
  v_cost := round(v_cost_total / v_qty,2);
  v_factor := case when v_cost_total > 0 then v_factor_total / v_cost_total else 1 end;
  if v_factor > 1 then
    v_adjustment_type := 'markup';
    v_adjustment_percent := round((v_factor - 1) * 100,2);
  elsif v_factor < 1 then
    v_adjustment_type := 'discount';
    v_adjustment_percent := round((1 - v_factor) * 100,2);
  else
    v_adjustment_type := 'none';
    v_adjustment_percent := 0;
  end if;

  select id into v_id from public.reservation_materials
    where reservation_id = p_reservation_id and product_id = p_product_id
    order by created_at, id limit 1 for update;

  if v_id is null then
    insert into public.reservation_materials (
      reservation_id, product_id, product_name, unit, quantity, unit_cost,
      adjustment_type, adjustment_percent, notes
    ) values (
      p_reservation_id, p_product_id, v_product.name, v_product.unit, v_qty, v_cost,
      v_adjustment_type, v_adjustment_percent,
      concat_ws(E'\n', nullif(v_notes,''), nullif(trim(p_notes),''))
    ) returning id into v_id;
  else
    update public.reservation_materials set
      product_name = v_product.name,
      unit = v_product.unit,
      quantity = v_qty,
      unit_cost = v_cost,
      adjustment_type = v_adjustment_type,
      adjustment_percent = v_adjustment_percent,
      notes = concat_ws(E'\n', nullif(v_notes,''), nullif(trim(p_notes),'')),
      updated_at = now()
    where reservation_id = p_reservation_id and product_id = p_product_id;

    -- Conserva una única línea por producto, consolidando filas históricas duplicadas.
    delete from public.reservation_materials
    where reservation_id = p_reservation_id and product_id = p_product_id and id <> v_id;
  end if;
  return v_id;
end;
$$;

create or replace function public.close_reservation_job(
  p_operation_key text,
  p_reservation_id uuid,
  p_labor_charge numeric default 0,
  p_other_charge numeric default 0,
  p_notes text default ''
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
begin
  if not public.can_manage_reservation_work(p_reservation_id) then
    raise exception 'forbidden';
  end if;
  if coalesce(trim(p_operation_key),'') = '' or p_reservation_id is null
     or coalesce(p_labor_charge,0) < 0 or coalesce(p_other_charge,0) < 0 then
    raise exception 'invalid_job_closeout_parameters';
  end if;

  select * into v_reservation from public.reservations where id = p_reservation_id for update;
  if not found then raise exception 'reservation_not_found'; end if;

  select id into v_existing from public.job_closeouts where reservation_id = p_reservation_id;
  if v_existing is not null then return v_existing; end if;
  if v_reservation.status <> 'in_progress' then raise exception 'reservation_must_be_in_progress'; end if;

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
      'other_charge',round(coalesce(p_other_charge,0),2)
    ), auth.uid()
  ) returning id into v_financial_id;

  insert into public.job_closeouts (
    reservation_id, financial_operation_id, material_cost, materials_charge,
    labor_cost, labor_charge, other_charge, total_charge, estimated_margin, notes, closed_by
  ) values (
    p_reservation_id, v_financial_id, v_material_cost, v_materials_charge,
    v_labor_cost, round(coalesce(p_labor_charge,0),2), round(coalesce(p_other_charge,0),2),
    v_total, v_margin, coalesce(trim(p_notes),''), auth.uid()
  ) returning id into v_closeout_id;

  update public.reservations set status = 'completed', updated_at = now()
  where id = p_reservation_id;

  return v_closeout_id;
end;
$$;

create or replace function public.cancel_reservation_job(
  p_operation_key text,
  p_reservation_id uuid,
  p_customer_charge numeric default 0,
  p_reason text default '',
  p_notes text default ''
)
returns uuid
language plpgsql
security definer
set search_path = public
as $$
declare
  v_reservation public.reservations%rowtype;
  v_existing uuid;
  v_material_cost numeric(14,2);
  v_labor_cost numeric(14,2);
  v_incurred_cost numeric(14,2);
  v_financial_id uuid;
  v_cancellation_id uuid;
  v_reason text;
begin
  if not public.can_manage_reservation_work(p_reservation_id) then
    raise exception 'forbidden';
  end if;

  if coalesce(trim(p_operation_key),'') = ''
     or p_reservation_id is null
     or p_customer_charge is null or p_customer_charge < 0
     or coalesce(trim(p_reason),'') = '' then
    raise exception 'invalid_job_cancellation_parameters';
  end if;

  select * into v_reservation
  from public.reservations where id = p_reservation_id for update;
  if not found then raise exception 'reservation_not_found'; end if;

  select id into v_existing
  from public.job_cancellations where reservation_id = p_reservation_id;
  if v_existing is not null then return v_existing; end if;

  if v_reservation.status <> 'in_progress' then
    raise exception 'reservation_must_be_in_progress';
  end if;

  select coalesce(sum(round((quantity * unit_cost)::numeric,2)),0)
    into v_material_cost
  from public.reservation_materials
  where reservation_id = p_reservation_id;

  select coalesce(sum(agreed_amount),0)
    into v_labor_cost
  from public.job_labor
  where reservation_id = p_reservation_id and status <> 'cancelled';

  v_material_cost := round(v_material_cost,2);
  v_labor_cost := round(v_labor_cost,2);
  v_incurred_cost := round(v_material_cost + v_labor_cost,2);
  v_reason := trim(p_reason);

  insert into public.financial_operations (
    operation_key, operation_type, status, amount, currency, occurred_at,
    reservation_id, category, description, metadata, created_by
  ) values (
    p_operation_key, 'customer_charge', 'posted', round(p_customer_charge,2), 'USD', now(),
    p_reservation_id, 'job_cancellation',
    'Liquidación de cancelación ' || v_reservation.tracking_code,
    jsonb_build_object(
      'source','job_cancellation',
      'reason',v_reason,
      'material_cost',v_material_cost,
      'labor_cost',v_labor_cost,
      'incurred_cost',v_incurred_cost,
      'customer_charge',round(p_customer_charge,2),
      'notes',coalesce(trim(p_notes),'')
    ),
    auth.uid()
  ) returning id into v_financial_id;

  insert into public.job_cancellations (
    reservation_id, financial_operation_id, material_cost, labor_cost,
    incurred_cost, customer_charge, reason, notes, cancelled_by
  ) values (
    p_reservation_id, v_financial_id, v_material_cost, v_labor_cost,
    v_incurred_cost, round(p_customer_charge,2), v_reason,
    coalesce(trim(p_notes),''), auth.uid()
  ) returning id into v_cancellation_id;

  update public.reservations
  set status = 'cancelled', updated_at = now()
  where id = p_reservation_id;

  return v_cancellation_id;
end;
$$;

create or replace function public.admin_get_business_estimate(p_reservation_id uuid)
returns jsonb
language plpgsql
security definer
set search_path = public
as $$
declare
  v_result jsonb;
begin
  if not public.can_access_reservation_work(p_reservation_id) then raise exception 'forbidden'; end if;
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
  if not (public.is_reservation_engineer(p_reservation_id) or public.is_reservation_operator(p_reservation_id)) then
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

  if public.is_reservation_engineer(p_reservation_id) then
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
      p_labor->>'policy_version', auth.uid()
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
  end if;

  insert into public.reservation_consumable_estimates (
    id, reservation_id, product_id, description, quantity, unit,
    estimated_unit_cost, notes
  )
  select id, p_reservation_id, product_id, description, quantity, unit,
         case
           when public.current_operational_role() = 'operator' then
             coalesce((select cp.default_cost from public.consumable_products cp where cp.id = x.product_id), 0)
           else estimated_unit_cost
         end,
         coalesce(notes,'')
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
    estimated_unit_cost = case
      when public.current_operational_role() = 'operator'
        then public.reservation_consumable_estimates.estimated_unit_cost
      else excluded.estimated_unit_cost
    end,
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
         description, quantity, unit, auth.uid(), coalesce(notes,'')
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
  if not (public.is_reservation_engineer(p_reservation_id) or public.is_reservation_operator(p_reservation_id)) then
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

  if exists (
    select 1
    from jsonb_to_recordset(coalesce(p_customer_materials, '[]'::jsonb)) as x(consumable_estimate_id uuid)
    where x.consumable_estimate_id is not null
      and not exists (
        select 1
        from jsonb_to_recordset(coalesce(p_consumables, '[]'::jsonb)) as c(id uuid)
        where c.id = x.consumable_estimate_id
      )
      and not exists (
        select 1 from public.reservation_consumable_estimates existing
        where existing.id = x.consumable_estimate_id
          and existing.reservation_id = p_reservation_id
      )
  ) then
    raise exception 'business_estimate_customer_material_reference_conflict';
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

create or replace function public.receive_catalog_purchase(
  p_operation_key text,
  p_catalog_item_id uuid,
  p_quantity numeric,
  p_unit_cost numeric,
  p_description text default 'Compra de inventario',
  p_document_reference text default null
)
returns uuid
language plpgsql
security definer
set search_path = public
as $$
declare
  v_item public.catalog_items%rowtype;
  v_operation_id uuid;
  v_existing_id uuid;
  v_total_qty numeric;
  v_total_cost numeric;
begin
  if not (public.current_user_role() = 'admin' or (public.current_user_role() = 'sales' and public.current_operational_role() is null)) then
    raise exception 'forbidden';
  end if;
  if p_operation_key is null or length(trim(p_operation_key)) = 0
     or p_quantity is null or p_quantity <= 0
     or p_unit_cost is null or p_unit_cost < 0 then
    raise exception 'invalid_purchase_parameters';
  end if;

  select id into v_existing_id from public.financial_operations where operation_key = p_operation_key;
  if v_existing_id is not null then return v_existing_id; end if;

  select * into v_item from public.catalog_items
  where id = p_catalog_item_id for update;
  if not found then raise exception 'catalog_item_not_found'; end if;
  if v_item.fulfillment_model <> 'owned_stock' then
    raise exception 'managed_sale_has_no_owned_inventory';
  end if;

  insert into public.financial_operations (
    operation_key, operation_type, status, amount, currency, category,
    catalog_item_id, description, document_reference, created_by
  ) values (
    p_operation_key, 'purchase', 'posted', round(p_quantity * p_unit_cost, 2),
    v_item.currency, 'inventory_purchase', v_item.id,
    p_description, p_document_reference, auth.uid()
  ) returning id into v_operation_id;

  v_total_qty := v_item.stock_quantity + p_quantity;
  v_total_cost := (v_item.stock_quantity * v_item.average_cost) + (p_quantity * p_unit_cost);

  update public.catalog_items
  set stock_quantity = v_total_qty,
      acquisition_cost = p_unit_cost,
      average_cost = case when v_total_qty = 0 then 0 else round(v_total_cost / v_total_qty, 2) end
  where id = v_item.id;

  insert into public.inventory_movements (
    operation_key, item_kind, catalog_item_id, movement_type, quantity,
    unit_cost, financial_operation_id, reason, created_by
  ) values (
    p_operation_key, 'catalog_product', v_item.id, 'purchase_receipt',
    p_quantity, p_unit_cost, v_operation_id, p_description, auth.uid()
  );

  return v_operation_id;
end;
$$;

create or replace function public.record_catalog_sale(
  p_operation_key text,
  p_catalog_item_id uuid,
  p_quantity numeric,
  p_sale_unit_price numeric,
  p_description text default 'Venta de producto'
)
returns uuid
language plpgsql
security definer
set search_path = public
as $$
declare
  v_item public.catalog_items%rowtype;
  v_charge_id uuid;
  v_existing_id uuid;
  v_gross numeric(14,2);
  v_commission numeric(14,2);
  v_supplier_amount numeric(14,2);
begin
  if not (public.current_user_role() = 'admin' or (public.current_user_role() = 'sales' and public.current_operational_role() is null)) then
    raise exception 'forbidden';
  end if;
  if p_operation_key is null or length(trim(p_operation_key)) = 0
     or p_quantity is null or p_quantity <= 0
     or p_sale_unit_price is null or p_sale_unit_price < 0 then
    raise exception 'invalid_sale_parameters';
  end if;

  select id into v_existing_id from public.financial_operations where operation_key = p_operation_key;
  if v_existing_id is not null then return v_existing_id; end if;

  select * into v_item from public.catalog_items
  where id = p_catalog_item_id for update;
  if not found or not v_item.is_active or v_item.type <> 'product' then
    raise exception 'catalog_item_unavailable';
  end if;

  if v_item.fulfillment_model = 'owned_stock' and v_item.stock_quantity < p_quantity then
    raise exception 'insufficient_stock';
  end if;
  if v_item.fulfillment_model = 'managed_sale' and v_item.external_availability <> 'available' then
    raise exception 'supplier_item_unavailable';
  end if;

  v_gross := round(p_quantity * p_sale_unit_price, 2);

  insert into public.financial_operations (
    operation_key, operation_type, status, amount, currency, category,
    catalog_item_id, description, created_by, metadata
  ) values (
    p_operation_key, 'customer_charge', 'posted', v_gross, v_item.currency,
    'product_sale', v_item.id, p_description, auth.uid(),
    jsonb_build_object('quantity', p_quantity, 'unit_price', p_sale_unit_price,
      'fulfillment_model', v_item.fulfillment_model)
  ) returning id into v_charge_id;

  if v_item.fulfillment_model = 'owned_stock' then
    update public.catalog_items
    set stock_quantity = stock_quantity - p_quantity
    where id = v_item.id;

    insert into public.inventory_movements (
      operation_key, item_kind, catalog_item_id, movement_type, quantity,
      unit_cost, financial_operation_id, reason, created_by
    ) values (
      p_operation_key || ':stock', 'catalog_product', v_item.id, 'sale',
      p_quantity, v_item.average_cost, v_charge_id, p_description, auth.uid()
    );
  else
    v_commission := round(v_gross * v_item.commission_percent / 100, 2);
    v_supplier_amount := v_gross - v_commission;

    insert into public.financial_operations (
      operation_key, operation_type, status, amount, currency, category,
      catalog_item_id, description, related_operation_id, created_by, metadata
    ) values (
      p_operation_key || ':commission', 'managed_sale_commission', 'posted',
      v_commission, v_item.currency, 'sales_commission', v_item.id,
      'Comisión por venta gestionada: ' || v_item.name, v_charge_id, auth.uid(),
      jsonb_build_object('commission_percent', v_item.commission_percent)
    );

    insert into public.financial_operations (
      operation_key, operation_type, status, amount, currency, category,
      catalog_item_id, description, related_operation_id, created_by
    ) values (
      p_operation_key || ':supplier', 'supplier_payable', 'posted',
      v_supplier_amount, v_item.currency, 'supplier_payable', v_item.id,
      'Importe pendiente de proveedor por venta gestionada: ' || v_item.name,
      v_charge_id, auth.uid()
    );
  end if;

  return v_charge_id;
end;
$$;

create or replace function public.accrue_job_labor(
  p_operation_key text,
  p_reservation_id uuid,
  p_employee_id uuid,
  p_role_description text,
  p_hours numeric,
  p_amount numeric,
  p_notes text default ''
)
returns uuid
language plpgsql
security definer
set search_path = public
as $$
declare
  v_operation_id uuid;
  v_labor_id uuid;
  v_existing uuid;
begin
  if not (public.current_user_role() = 'admin' or (public.current_user_role() = 'sales' and public.current_operational_role() is null)) then
      raise exception 'forbidden';
    end if;
  if coalesce(trim(p_operation_key),'') = '' or p_reservation_id is null or p_employee_id is null
     or p_hours is null or p_hours < 0 or p_amount is null or p_amount <= 0
     or coalesce(trim(p_role_description),'') = '' then
    raise exception 'invalid_labor_parameters';
  end if;

  select id into v_existing from public.financial_operations where operation_key = p_operation_key;
  if v_existing is not null then return v_existing; end if;

  perform 1 from public.reservations where id = p_reservation_id for update;
  if not found then raise exception 'reservation_not_found'; end if;
  perform 1 from public.employees where id = p_employee_id and is_active = true for update;
  if not found then raise exception 'employee_not_active'; end if;

  insert into public.financial_operations (
    operation_key, operation_type, status, amount, currency, reservation_id,
    employee_id, category, description, created_by
  ) values (
    p_operation_key, 'labor_accrual', 'posted', round(p_amount,2), 'USD',
    p_reservation_id, p_employee_id, 'job_labor',
    'Mano de obra: ' || trim(p_role_description), auth.uid()
  ) returning id into v_operation_id;

  insert into public.job_labor (
    reservation_id, employee_id, role_description, hours, agreed_amount,
    accrued_amount, paid_amount, status, notes, created_by
  ) values (
    p_reservation_id, p_employee_id, trim(p_role_description), p_hours,
    round(p_amount,2), round(p_amount,2), 0, 'accrued', coalesce(p_notes,''), auth.uid()
  )
  on conflict (reservation_id, employee_id, role_description)
  do update set
    hours = public.job_labor.hours + excluded.hours,
    agreed_amount = public.job_labor.agreed_amount + excluded.agreed_amount,
    accrued_amount = public.job_labor.accrued_amount + excluded.accrued_amount,
    status = case when public.job_labor.paid_amount > 0 then 'partially_paid' else 'accrued' end,
    notes = case when excluded.notes = '' then public.job_labor.notes
      when public.job_labor.notes = '' then excluded.notes
      else public.job_labor.notes || E'\n' || excluded.notes end,
    updated_at = now()
  returning id into v_labor_id;

  return v_operation_id;
end;
$$;

create or replace function public.record_customer_payment(
  p_operation_key text,
  p_charge_operation_id uuid,
  p_amount numeric,
  p_description text default 'Cobro de cliente',
  p_document_reference text default null,
  p_occurred_at timestamptz default now()
)
returns uuid
language plpgsql
security definer
set search_path = public
as $$
declare
  v_existing uuid;
  v_charge public.financial_operations%rowtype;
  v_paid numeric(14,2);
  v_payment_id uuid;
begin
  if not (public.current_user_role() = 'admin' or (public.current_user_role() = 'sales' and public.current_operational_role() is null)) then
      raise exception 'forbidden';
    end if;
  if coalesce(trim(p_operation_key),'') = '' or p_charge_operation_id is null
     or p_amount is null or p_amount <= 0 then
    raise exception 'invalid_customer_payment_parameters';
  end if;

  select id into v_existing from public.financial_operations where operation_key = p_operation_key;
  if v_existing is not null then return v_existing; end if;

  select * into v_charge from public.financial_operations
  where id = p_charge_operation_id and operation_type = 'customer_charge' and status = 'posted'
  for update;
  if not found then raise exception 'customer_charge_not_found'; end if;

  select coalesce(sum(amount),0) into v_paid
  from public.financial_operations
  where related_operation_id = v_charge.id
    and operation_type = 'customer_payment' and status = 'posted';

  if p_amount > v_charge.amount - v_paid then
    raise exception 'payment_exceeds_outstanding_charge';
  end if;

  insert into public.financial_operations (
    operation_key, operation_type, status, amount, currency, occurred_at,
    reservation_id, catalog_item_id, category, description, document_reference,
    related_operation_id, created_by
  ) values (
    p_operation_key, 'customer_payment', 'posted', round(p_amount,2), v_charge.currency,
    coalesce(p_occurred_at,now()), v_charge.reservation_id, v_charge.catalog_item_id,
    'customer_payment', coalesce(nullif(trim(p_description),''),'Cobro de cliente'),
    nullif(trim(p_document_reference),''), v_charge.id, auth.uid()
  ) returning id into v_payment_id;

  return v_payment_id;
end;
$$;

revoke all on function public.admin_update_reservation_status(uuid, public.reservation_status) from public, anon;
grant execute on function public.admin_update_reservation_status(uuid, public.reservation_status) to authenticated;
revoke insert, update on public.reservation_materials from anon, authenticated;
grant select, delete on public.reservation_materials to authenticated;
revoke all on function public.add_reservation_material(uuid,uuid,numeric,numeric,text,numeric,text) from public, anon;
grant execute on function public.add_reservation_material(uuid,uuid,numeric,numeric,text,numeric,text) to authenticated;
revoke all on function public.close_reservation_job(text,uuid,numeric,numeric,text) from public, anon;
grant execute on function public.close_reservation_job(text,uuid,numeric,numeric,text) to authenticated;
revoke all on function public.cancel_reservation_job(text,uuid,numeric,text,text) from public, anon;
grant execute on function public.cancel_reservation_job(text,uuid,numeric,text,text) to authenticated;
revoke all on function public.admin_get_business_estimate(uuid) from public, anon;
grant execute on function public.admin_get_business_estimate(uuid) to authenticated;
revoke all on function public.admin_save_business_estimate_v2(uuid,jsonb,jsonb,jsonb,text,bigint) from public, anon;
grant execute on function public.admin_save_business_estimate_v2(uuid,jsonb,jsonb,jsonb,text,bigint) to authenticated;
