-- SOLUX: SEC-01..SEC-04 public surface hardening.
-- Independent corrective migration. Does not modify reservations, charges, payments,
-- closeouts, assignments, or existing tracking codes.
begin;

-- SEC-03: auth metadata is client-controlled. New profiles always start with the
-- least-privileged staff role; trusted provisioning (admin-create-user/service role)
-- may assign the intended role after Auth user creation.
create or replace function public.handle_new_user()
returns trigger
language plpgsql
security definer
set search_path = pg_catalog
as $$
begin
  insert into public.profiles (id, email, full_name, role)
  values (
    new.id,
    new.email,
    coalesce(nullif(btrim(new.raw_user_meta_data->>'full_name'), ''), split_part(new.email, '@', 1)),
    'support'::public.user_role
  )
  on conflict (id) do nothing;
  return new;
end;
$$;

-- SEC-02: 128 bits of entropy for newly generated tracking codes.
-- Existing codes remain valid and are not rewritten.
create or replace function public.generate_tracking_code()
returns text
language plpgsql
set search_path = pg_catalog
as $$
begin
  return 'SLX-' || upper(encode(extensions.gen_random_bytes(16), 'hex'));
end;
$$;

-- SEC-01: preserve existing RPC names and composite return types for client
-- compatibility, but redact private columns from public tracking responses.
create or replace function public.get_reservation_by_tracking(p_code text)
returns setof public.reservations
language sql
stable
security definer
set search_path = pg_catalog
as $$
  select jsonb_populate_record(
    null::public.reservations,
    to_jsonb(r) - array[
      'customer_email',
      'customer_phone',
      'address',
      'notes',
      'assigned_to'
    ]::text[]
  )
  from public.reservations r
  where r.tracking_code = upper(trim(p_code))
  limit 1;
$$;

revoke all on function public.get_reservation_by_tracking(text) from public;
grant execute on function public.get_reservation_by_tracking(text) to anon, authenticated;

create or replace function public.get_ticket_by_tracking(p_code text)
returns setof public.support_tickets
language sql
stable
security definer
set search_path = pg_catalog
as $$
  select jsonb_populate_record(
    null::public.support_tickets,
    to_jsonb(t) - array[
      'customer_email',
      'customer_phone',
      'assigned_to',
      'related_reservation_id'
    ]::text[]
  )
  from public.support_tickets t
  where t.tracking_code = upper(trim(p_code))
  limit 1;
$$;

revoke all on function public.get_ticket_by_tracking(text) from public;
grant execute on function public.get_ticket_by_tracking(text) to anon, authenticated;

-- Unit cost and internal notes are not exposed through the public tracking API.
-- Keep the return signature unchanged; line_total remains the customer-facing value.
create or replace function public.get_reservation_materials_by_tracking(p_code text)
returns table (
  product_name text,
  unit text,
  quantity numeric,
  unit_cost numeric,
  adjustment_type text,
  adjustment_percent numeric,
  line_total numeric,
  notes text,
  created_at timestamptz
)
language sql
stable
security definer
set search_path = pg_catalog
as $$
  select
    rm.product_name,
    rm.unit,
    rm.quantity,
    null::numeric as unit_cost,
    rm.adjustment_type,
    rm.adjustment_percent,
    round((
      rm.quantity * rm.unit_cost *
      case rm.adjustment_type
        when 'markup' then 1 + rm.adjustment_percent / 100
        when 'discount' then 1 - rm.adjustment_percent / 100
        else 1
      end
    )::numeric, 2) as line_total,
    null::text as notes,
    rm.created_at
  from public.reservation_materials rm
  join public.reservations r on r.id = rm.reservation_id
  where r.tracking_code = upper(trim(p_code))
  order by rm.created_at asc;
$$;

revoke all on function public.get_reservation_materials_by_tracking(text) from public;
grant execute on function public.get_reservation_materials_by_tracking(text) to anon, authenticated;

-- SEC-04: public creation must pass through validated SECURITY DEFINER RPCs.
-- Remove direct table INSERT paths; existing create_* RPCs remain executable.
drop policy if exists "Anyone insert reservations" on public.reservations;
drop policy if exists "Anyone insert support_tickets" on public.support_tickets;
drop policy if exists "Anyone insert contact_messages" on public.contact_messages;

revoke insert on table public.reservations from anon, authenticated;
revoke insert on table public.support_tickets from anon, authenticated;
revoke insert on table public.contact_messages from anon, authenticated;

-- Ticket replies also use a tracking-code-validated RPC rather than direct
-- inserts by ticket UUID. The response contains only the newly created message.
drop policy if exists "Anyone insert customer ticket_messages" on public.ticket_messages;
revoke insert on table public.ticket_messages from anon, authenticated;

create or replace function public.create_ticket_message_by_tracking(
  p_code text,
  p_author_name text,
  p_body text
)
returns public.ticket_messages
language plpgsql
security definer
set search_path = pg_catalog
as $$
declare
  v_ticket_id uuid;
  v_message public.ticket_messages;
  v_author_name text := nullif(btrim(p_author_name), '');
  v_body text := nullif(btrim(p_body), '');
begin
  if p_code is null or length(btrim(p_code)) < 8 or length(btrim(p_code)) > 64 then
    raise exception 'invalid_tracking_code' using errcode = '22023';
  end if;
  if v_author_name is null or length(v_author_name) > 120 then
    raise exception 'invalid_author_name' using errcode = '22023';
  end if;
  if v_body is null or length(v_body) > 4000 then
    raise exception 'invalid_message_body' using errcode = '22023';
  end if;

  select st.id
    into v_ticket_id
  from public.support_tickets st
  where st.tracking_code = upper(btrim(p_code))
  limit 1;

  if v_ticket_id is null then
    raise exception 'invalid_tracking_code' using errcode = '22023';
  end if;

  insert into public.ticket_messages (
    ticket_id, author, author_name, body, is_internal
  )
  values (
    v_ticket_id, 'customer'::public.message_author, v_author_name, v_body, false
  )
  returning * into v_message;

  return v_message;
end;
$$;

revoke all on function public.create_ticket_message_by_tracking(text, text, text) from public;
grant execute on function public.create_ticket_message_by_tracking(text, text, text) to anon, authenticated;

commit;
