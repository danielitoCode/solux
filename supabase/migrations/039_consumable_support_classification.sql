-- Clasificación explícita para valorar la línea genérica de soporte.
alter table public.consumable_products
  add column if not exists is_support_material boolean not null default false;

create index if not exists consumable_products_support_cost_idx
  on public.consumable_products (is_support_material, default_cost desc)
  where is_active = true;
