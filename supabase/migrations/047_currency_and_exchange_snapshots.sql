-- SOLUX: monedas de origen y snapshots cambiarios documentales.
-- La previsión y cotización siguen siendo estimativas; no crean cargos ni fijan precio final.
begin;

alter table public.consumable_products
  add column if not exists currency text not null default 'CUP';
alter table public.consumable_products
  drop constraint if exists consumable_products_currency_check;
alter table public.consumable_products
  add constraint consumable_products_currency_check check (currency = 'CUP');

alter table public.reservation_consumable_estimates
  add column if not exists currency text not null default 'CUP';
alter table public.reservation_consumable_estimates
  drop constraint if exists reservation_consumable_estimates_currency_check;
alter table public.reservation_consumable_estimates
  add constraint reservation_consumable_estimates_currency_check check (currency = 'CUP');

alter table public.reservation_quotations
  add column if not exists exchange_rate numeric(14,4),
  add column if not exists exchange_rate_at timestamptz,
  add column if not exists exchange_rate_source text;
alter table public.reservation_quotations
  drop constraint if exists reservation_quotations_exchange_rate_check;
alter table public.reservation_quotations
  add constraint reservation_quotations_exchange_rate_check
  check (
    (exchange_rate is null and exchange_rate_at is null and exchange_rate_source is null)
    or (exchange_rate > 0 and exchange_rate_at is not null
      and exchange_rate_source = 'DIRECTORIO_CUBANO')
  );

alter table public.job_closeouts
  add column if not exists exchange_rate numeric(14,4),
  add column if not exists exchange_rate_at timestamptz,
  add column if not exists exchange_rate_source text;
alter table public.job_closeouts
  drop constraint if exists job_closeouts_exchange_rate_check;
alter table public.job_closeouts
  add constraint job_closeouts_exchange_rate_check
  check (
    (exchange_rate is null and exchange_rate_at is null and exchange_rate_source is null)
    or (exchange_rate > 0 and exchange_rate_at is not null
      and exchange_rate_source = 'DIRECTORIO_CUBANO')
  );

comment on column public.reservation_quotations.exchange_rate is
  'CUP por USD capturada al generar la previsión; nunca determina el precio final.';
comment on column public.job_closeouts.exchange_rate is
  'CUP por USD capturada al confirmar cierre; independiente de tasa de previsión.';
comment on column public.reservation_consumable_estimates.currency is
  'Moneda de origen de consumibles previstos. Política vigente: CUP.';
comment on column public.consumable_products.currency is
  'Moneda de origen del catálogo de consumibles. Política vigente: CUP.';

create or replace function public.sync_reservation_quotation_exchange_snapshot()
returns trigger
language plpgsql
set search_path = public
as $$
declare
  v_rate text;
  v_at text;
  v_source text;
begin
  v_rate := new.quotation_data->>'exchange_rate';
  v_at := new.quotation_data->>'exchange_rate_at';
  v_source := new.quotation_data->>'exchange_rate_source';

  if v_rate is null or v_at is null or v_source is null then
    raise exception 'quotation_exchange_snapshot_required';
  end if;
  if v_rate !~ '^[0-9]+([.][0-9]+)?

  new.exchange_rate := v_rate::numeric;
  new.exchange_rate_at := v_at::timestamptz;
  new.exchange_rate_source := v_source;
  return new;
end;
$$;

drop trigger if exists reservation_quotations_exchange_snapshot
  on public.reservation_quotations;
create trigger reservation_quotations_exchange_snapshot
before insert or update of quotation_data on public.reservation_quotations
for each row execute function public.sync_reservation_quotation_exchange_snapshot();

commit;
 or v_rate::numeric <= 0
     or v_source <> 'DIRECTORIO_CUBANO' then
    raise exception 'invalid_quotation_exchange_snapshot';
  end if;

  new.exchange_rate := v_rate::numeric;
  new.exchange_rate_at := v_at::timestamptz;
  new.exchange_rate_source := v_source;
  return new;
end;
$;

drop trigger if exists reservation_quotations_exchange_snapshot
  on public.reservation_quotations;
create trigger reservation_quotations_exchange_snapshot
before insert or update of quotation_data on public.reservation_quotations
for each row execute function public.sync_reservation_quotation_exchange_snapshot();

commit;
 or v_rate::numeric <= 0
     or v_source <> 'DIRECTORIO_CUBANO'
     or new.quotation_data->>'labor_currency' <> 'USD'
     or jsonb_typeof(new.quotation_data->'lines') <> 'array' then
    raise exception 'invalid_quotation_exchange_snapshot';
  end if;

  if exists (
    select 1
    from jsonb_array_elements(new.quotation_data->'lines') line
    where coalesce(line->>'currency', 'CUP') <> 'CUP'
  ) then
    raise exception 'quotation_consumables_must_be_CUP';
  end if;

  new.exchange_rate := v_rate::numeric;
  new.exchange_rate_at := v_at::timestamptz;
  new.exchange_rate_source := v_source;
  return new;
end;
$$;

drop trigger if exists reservation_quotations_exchange_snapshot
  on public.reservation_quotations;
create trigger reservation_quotations_exchange_snapshot
before insert or update of quotation_data on public.reservation_quotations
for each row execute function public.sync_reservation_quotation_exchange_snapshot();

commit;
 or v_rate::numeric <= 0
     or v_source <> 'DIRECTORIO_CUBANO' then
    raise exception 'invalid_quotation_exchange_snapshot';
  end if;

  new.exchange_rate := v_rate::numeric;
  new.exchange_rate_at := v_at::timestamptz;
  new.exchange_rate_source := v_source;
  return new;
end;
$;

drop trigger if exists reservation_quotations_exchange_snapshot
  on public.reservation_quotations;
create trigger reservation_quotations_exchange_snapshot
before insert or update of quotation_data on public.reservation_quotations
for each row execute function public.sync_reservation_quotation_exchange_snapshot();

commit;
