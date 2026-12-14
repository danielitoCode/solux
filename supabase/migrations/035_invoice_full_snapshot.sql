-- Snapshot documental inmutable para regenerar facturas en otros dispositivos.
-- No crea cargos ni altera cierres existentes.
alter table public.job_closeouts
  add column if not exists labor_snapshot jsonb not null default '[]'::jsonb,
  add column if not exists reservation_snapshot jsonb not null default '{}'::jsonb;

create or replace function public.capture_job_closeout_invoice_snapshot()
returns trigger
language plpgsql
security definer
set search_path = public
as $$
begin
  select coalesce(
    jsonb_agg(to_jsonb(l) order by l.created_at, l.id),
    '[]'::jsonb
  )
  into new.labor_snapshot
  from public.job_labor l
  where l.reservation_id = new.reservation_id;

  select jsonb_build_object(
    'id', r.id,
    'tracking_code', r.tracking_code,
    'customer_name', r.customer_name,
    'customer_email', r.customer_email,
    'customer_phone', r.customer_phone,
    'service_category', r.service_category,
    'preferred_date', r.preferred_date,
    'preferred_time_slot', r.preferred_time_slot,
    'address', r.address,
    'notes', r.notes,
    'status', r.status,
    'assigned_to', r.assigned_to,
    'created_at', r.created_at,
    'updated_at', r.updated_at
  )
  into new.reservation_snapshot
  from public.reservations r
  where r.id = new.reservation_id;

  return new;
end;
$$;

drop trigger if exists job_closeouts_capture_invoice_snapshot on public.job_closeouts;
create trigger job_closeouts_capture_invoice_snapshot
before insert on public.job_closeouts
for each row execute function public.capture_job_closeout_invoice_snapshot();

-- Backfill documental de cierres anteriores; no toca importes, cargos ni estados.
update public.job_closeouts c
set labor_snapshot = coalesce((
  select jsonb_agg(to_jsonb(l) order by l.created_at, l.id)
  from public.job_labor l
  where l.reservation_id = c.reservation_id
), '[]'::jsonb),
reservation_snapshot = coalesce((
  select jsonb_build_object(
    'id', r.id,
    'tracking_code', r.tracking_code,
    'customer_name', r.customer_name,
    'customer_email', r.customer_email,
    'customer_phone', r.customer_phone,
    'service_category', r.service_category,
    'preferred_date', r.preferred_date,
    'preferred_time_slot', r.preferred_time_slot,
    'address', r.address,
    'notes', r.notes,
    'status', r.status,
    'assigned_to', r.assigned_to,
    'created_at', r.created_at,
    'updated_at', r.updated_at
  )
  from public.reservations r
  where r.id = c.reservation_id
), '{}'::jsonb)
where c.labor_snapshot = '[]'::jsonb
   or c.reservation_snapshot = '{}'::jsonb;
