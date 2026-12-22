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

commit;
