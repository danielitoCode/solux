-- SOLUX: restore WhatsApp notification configuration and public company assets.
-- Corrects drift from migrations 005, 018 and 041 without replaying historical migrations.
-- No secrets or environment-specific URLs belong in this file.

begin;

-- ---------------------------------------------------------------------------
-- WhatsApp notification configuration.
-- The trigger function is SECURITY DEFINER and reads this table as its owner.
-- Direct API access is intentionally denied: the row contains a shared secret.
-- ---------------------------------------------------------------------------
create table if not exists public.notification_settings (
  id smallint primary key default 1 check (id = 1),
  whatsapp_function_url text,
  whatsapp_notify_secret text,
  updated_at timestamptz not null default now()
);

comment on table public.notification_settings is
  'Private configuration for notify-whatsapp. Access only through trusted database administration and SECURITY DEFINER trigger code.';

alter table public.notification_settings enable row level security;

drop policy if exists "Staff read notification_settings" on public.notification_settings;
drop policy if exists "Staff write notification_settings" on public.notification_settings;

revoke all on table public.notification_settings from public, anon, authenticated;

-- ---------------------------------------------------------------------------
-- Public company images. Public read is intentional; writes remain Admin-only.
-- Do not alter or delete existing objects.
-- ---------------------------------------------------------------------------
insert into storage.buckets (
  id, name, public, file_size_limit, allowed_mime_types
)
values (
  'company-assets',
  'company-assets',
  true,
  2097152,
  array['image/png', 'image/jpeg', 'image/webp']::text[]
)
on conflict (id) do update
set name = excluded.name,
    public = true,
    file_size_limit = excluded.file_size_limit,
    allowed_mime_types = excluded.allowed_mime_types;

drop policy if exists "Public can read company assets" on storage.objects;
create policy "Public can read company assets"
on storage.objects
for select
to public
using (bucket_id = 'company-assets');

drop policy if exists "Authenticated staff can upload company assets" on storage.objects;
drop policy if exists "Authenticated staff can update company assets" on storage.objects;
drop policy if exists "Authenticated staff can delete company assets" on storage.objects;
drop policy if exists "Admin active can upload company assets" on storage.objects;
drop policy if exists "Admin active can update company assets" on storage.objects;
drop policy if exists "Admin active can delete company assets" on storage.objects;

create policy "Admin active can upload company assets"
on storage.objects
for insert
to authenticated
with check (
  bucket_id = 'company-assets'
  and exists (
    select 1
    from public.profiles p
    where p.id = auth.uid()
      and p.is_active = true
      and p.role = 'admin'
  )
);

create policy "Admin active can update company assets"
on storage.objects
for update
to authenticated
using (
  bucket_id = 'company-assets'
  and exists (
    select 1
    from public.profiles p
    where p.id = auth.uid()
      and p.is_active = true
      and p.role = 'admin'
  )
)
with check (
  bucket_id = 'company-assets'
  and exists (
    select 1
    from public.profiles p
    where p.id = auth.uid()
      and p.is_active = true
      and p.role = 'admin'
  )
);

create policy "Admin active can delete company assets"
on storage.objects
for delete
to authenticated
using (
  bucket_id = 'company-assets'
  and exists (
    select 1
    from public.profiles p
    where p.id = auth.uid()
      and p.is_active = true
      and p.role = 'admin'
  )
);

commit;
