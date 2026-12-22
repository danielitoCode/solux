-- Catálogo de consumibles y trazabilidad de reportes de precios.
begin;

alter table public.consumable_products
  add column if not exists currency text not null default 'CUP'
    check (currency in ('CUP','USD')),
  add column if not exists created_by uuid references public.profiles(id) on delete set null;

create table if not exists public.consumable_price_reports (
  id uuid primary key default gen_random_uuid(),
  product_id uuid not null references public.consumable_products(id) on delete restrict,
  provider text not null check (length(btrim(provider)) > 0),
  price numeric(12,2) not null check (price > 0),
  currency text not null check (currency in ('CUP','USD')),
  observed_at timestamptz not null default now(),
  evidence_url text,
  notes text not null default '',
  reported_by uuid not null references public.profiles(id) on delete restrict,
  created_at timestamptz not null default now()
);

create index if not exists consumable_price_reports_product_date_idx
  on public.consumable_price_reports(product_id, observed_at desc);

alter table public.consumable_products enable row level security;
alter table public.consumable_price_reports enable row level security;

drop policy if exists "Staff read consumables" on public.consumable_products;
create policy "Active team read consumables"
  on public.consumable_products for select to authenticated
  using (exists (
    select 1 from public.profiles p
    where p.id = auth.uid() and p.is_active = true
      and p.role in ('admin','support','sales')
      and (p.operational_role is null or p.operational_role in ('engineer','operator'))
  ));

drop policy if exists "Admin and sales manage consumables" on public.consumable_products;
drop policy if exists "Operational team create consumables" on public.consumable_products;
create policy "Operational team create consumables"
  on public.consumable_products for insert to authenticated
  with check (
    created_by = auth.uid()
    and exists (
      select 1 from public.profiles p
      where p.id = auth.uid() and p.is_active = true
        and p.role in ('admin','support','sales')
        and (p.operational_role is null or p.operational_role in ('engineer','operator'))
    )
  );

drop policy if exists "Operational team update consumables" on public.consumable_products;
create policy "Operational team update consumables"
  on public.consumable_products for update to authenticated
  using (exists (
    select 1 from public.profiles p
    where p.id = auth.uid() and p.is_active = true
      and p.role in ('admin','support','sales')
      and (p.operational_role is null or p.operational_role in ('engineer','operator'))
  ))
  with check (exists (
    select 1 from public.profiles p
    where p.id = auth.uid() and p.is_active = true
      and p.role in ('admin','support','sales')
      and (p.operational_role is null or p.operational_role in ('engineer','operator'))
  ));

drop policy if exists "Operational team read price reports" on public.consumable_price_reports;
create policy "Operational team read price reports"
  on public.consumable_price_reports for select to authenticated
  using (exists (
    select 1 from public.profiles p
    where p.id = auth.uid() and p.is_active = true
      and p.role in ('admin','support','sales')
      and (p.operational_role is null or p.operational_role in ('engineer','operator'))
  ));

drop policy if exists "Operational team insert price reports" on public.consumable_price_reports;
create policy "Operational team insert price reports"
  on public.consumable_price_reports for insert to authenticated
  with check (
    reported_by = auth.uid()
    and exists (
      select 1 from public.profiles p
      where p.id = auth.uid() and p.is_active = true
        and p.role in ('admin','support','sales')
        and (p.operational_role is null or p.operational_role in ('engineer','operator'))
    )
  );

revoke all on public.consumable_price_reports from anon;
grant select, insert on public.consumable_price_reports to authenticated;
grant select, insert, update on public.consumable_products to authenticated;

commit;
