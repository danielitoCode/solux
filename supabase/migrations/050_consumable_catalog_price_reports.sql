-- Catálogo de consumibles y trazabilidad de reportes de precios.
begin;

alter table public.consumable_products
  add column if not exists currency text not null default 'CUP'
    check (currency = 'CUP'),
  add column if not exists created_by uuid references public.profiles(id) on delete set null,
  add column if not exists max_reported_price numeric(12,2) not null default 0 check (max_reported_price >= 0);

create table if not exists public.consumable_price_reports (
  id uuid primary key default gen_random_uuid(),
  product_id uuid not null references public.consumable_products(id) on delete restrict,
  provider text not null check (length(btrim(provider)) > 0),
  location_note text not null default '' check (length(location_note) <= 180),
  price numeric(12,2) not null check (price > 0),
  currency text not null default 'CUP' check (currency = 'CUP'),
  observed_at timestamptz not null default now(),
  evidence_url text,
  notes text not null default '',
  reported_by uuid not null references public.profiles(id) on delete restrict,
  created_at timestamptz not null default now()
);

create or replace function public.refresh_consumable_max_reported_price()
returns trigger
language plpgsql
security definer
set search_path = public
as $$
declare
  v_product_id uuid;
begin
  if tg_op = 'DELETE' then
    update public.consumable_products p
    set max_reported_price = coalesce((
      select max(r.price) from public.consumable_price_reports r
      where r.product_id = old.product_id
    ), 0), updated_at = now()
    where p.id = old.product_id;
    return old;
  end if;

  if tg_op = 'UPDATE' and old.product_id is distinct from new.product_id then
    update public.consumable_products p
    set max_reported_price = coalesce((
      select max(r.price) from public.consumable_price_reports r
      where r.product_id = old.product_id
    ), 0), updated_at = now()
    where p.id = old.product_id;
  end if;

  update public.consumable_products p
  set max_reported_price = coalesce((
    select max(r.price) from public.consumable_price_reports r
    where r.product_id = new.product_id
  ), 0), updated_at = now()
  where p.id = new.product_id;
  return new;
end;
$$;

revoke all on function public.refresh_consumable_max_reported_price() from public, anon, authenticated;
drop trigger if exists refresh_consumable_max_reported_price on public.consumable_price_reports;
create trigger refresh_consumable_max_reported_price
after insert or update or delete on public.consumable_price_reports
for each row execute function public.refresh_consumable_max_reported_price();

update public.consumable_products p
set max_reported_price = coalesce((
  select max(r.price) from public.consumable_price_reports r where r.product_id = p.id
), 0);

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

insert into public.user_permissions(user_id, feature_key, can_read, can_write, granted_by)
select p.id, 'consumables', true, true, null
from public.profiles p
where p.is_active = true
  and p.operational_role in ('engineer','operator')
on conflict (user_id, feature_key) do nothing;


-- Nuevos perfiles operativos reciben el módulo una vez; nunca se reactiva
-- un grant revocado existente al cambiar de rol.
create or replace function public.grant_consumables_feature_to_operational_profile()
returns trigger
language plpgsql
security definer
set search_path = public
as $$
begin
  if new.is_active = true
     and new.operational_role in ('engineer','operator')
     and not exists (
       select 1 from public.user_permissions up
       where up.user_id = new.id and up.feature_key = 'consumables'
     ) then
    insert into public.user_permissions(user_id, feature_key, can_read, can_write)
    values (new.id, 'consumables', true, true)
    on conflict (user_id, feature_key) do nothing;
  end if;
  return new;
end;
$$;

revoke all on function public.grant_consumables_feature_to_operational_profile() from public, anon, authenticated;
drop trigger if exists grant_consumables_feature_to_operational_profile on public.profiles;
create trigger grant_consumables_feature_to_operational_profile
after insert or update of operational_role, is_active on public.profiles
for each row execute function public.grant_consumables_feature_to_operational_profile();

revoke all on public.consumable_products from anon;
revoke all on public.consumable_price_reports from anon;
revoke update, delete on public.consumable_price_reports from authenticated;
grant select, insert on public.consumable_price_reports to authenticated;
grant select, insert on public.consumable_products to authenticated;

commit;
