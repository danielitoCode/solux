-- Verification for migration 057. Run in Supabase SQL Editor after applying 057.
-- Read-only assertions; no application data is inserted or modified.
do $$
declare
  v_bucket record;
  v_policy_count integer;
  v_trigger_count integer;
  v_function_def text;
  v_policy_def text;
  v_is_security_definer boolean;
begin
  if to_regclass('public.notification_settings') is null then
    raise exception '057: public.notification_settings is missing';
  end if;

  if not (
    select c.relrowsecurity
    from pg_class c
    where c.oid = 'public.notification_settings'::regclass
  ) then
    raise exception '057: notification_settings RLS is disabled';
  end if;

  if has_table_privilege('anon', 'public.notification_settings', 'SELECT')
     or has_table_privilege('authenticated', 'public.notification_settings', 'SELECT')
     or has_table_privilege('anon', 'public.notification_settings', 'INSERT')
     or has_table_privilege('authenticated', 'public.notification_settings', 'INSERT') then
    raise exception '057: API roles have direct access to notification_settings';
  end if;

  select count(*) into v_policy_count
  from pg_policies
  where schemaname = 'public'
    and tablename = 'notification_settings';

  if v_policy_count <> 0 then
    raise exception '057: notification_settings must have no direct-access RLS policies; found %', v_policy_count;
  end if;

  select count(*) into v_trigger_count
  from pg_trigger t
  join pg_class c on c.oid = t.tgrelid
  join pg_namespace n on n.oid = c.relnamespace
  where n.nspname = 'public'
    and not t.tgisinternal
    and t.tgname in (
      'trg_notify_reservations',
      'trg_notify_tickets',
      'trg_notify_contact'
    );

  if v_trigger_count <> 3 then
    raise exception '057: expected 3 notification triggers, found %', v_trigger_count;
  end if;

  if not exists (
    select 1 from pg_trigger t
    where t.tgname = 'trg_notify_reservations'
      and t.tgrelid = 'public.reservations'::regclass
      and not t.tgisinternal
  ) or not exists (
    select 1 from pg_trigger t
    where t.tgname = 'trg_notify_tickets'
      and t.tgrelid = 'public.support_tickets'::regclass
      and not t.tgisinternal
  ) or not exists (
    select 1 from pg_trigger t
    where t.tgname = 'trg_notify_contact'
      and t.tgrelid = 'public.contact_messages'::regclass
      and not t.tgisinternal
  ) then
    raise exception '057: notification triggers are not attached to expected tables';
  end if;

  if to_regprocedure('public.notify_whatsapp_webhook()') is null then
    raise exception '057: notify_whatsapp_webhook() is missing';
  end if;

  select p.prosecdef into v_is_security_definer
  from pg_proc p
  where p.oid = 'public.notify_whatsapp_webhook()'::regprocedure;

  if v_is_security_definer is distinct from true then
    raise exception '057: notify_whatsapp_webhook() must remain SECURITY DEFINER';
  end if;

  select pg_get_functiondef('public.notify_whatsapp_webhook()'::regprocedure)
    into v_function_def;

  if position('public.notification_settings' in v_function_def) = 0 then
    raise exception '057: notification trigger function does not reference notification_settings';
  end if;

  select id, name, public, file_size_limit, allowed_mime_types
    into v_bucket
  from storage.buckets
  where id = 'company-assets';

  if not found then
    raise exception '057: company-assets bucket is missing';
  end if;

  if v_bucket.name <> 'company-assets'
     or v_bucket.public is distinct from true
     or v_bucket.file_size_limit <> 2097152
     or not (v_bucket.allowed_mime_types @> array['image/png', 'image/jpeg', 'image/webp']::text[])
     or cardinality(v_bucket.allowed_mime_types) <> 3 then
    raise exception '057: company-assets bucket configuration is incorrect';
  end if;

  select qual into v_policy_def
  from pg_policies
  where schemaname = 'storage'
    and tablename = 'objects'
    and policyname = 'Public can read company assets'
    and cmd = 'SELECT'
    and 'public' = any(roles);

  if v_policy_def is null or position('company-assets' in v_policy_def) = 0 then
    raise exception '057: public read policy is missing or not scoped to company-assets';
  end if;

  if (
    select count(*)
    from pg_policies
    where schemaname = 'storage'
      and tablename = 'objects'
      and policyname in (
        'Admin active can upload company assets',
        'Admin active can update company assets',
        'Admin active can delete company assets'
      )
      and position('company-assets' in coalesce(qual, '') || coalesce(with_check, '')) > 0
      and position('is_active' in coalesce(qual, '') || coalesce(with_check, '')) > 0
      and position('admin' in lower(coalesce(qual, '') || coalesce(with_check, ''))) > 0
  ) <> 3 then
    raise exception '057: expected three Admin-active write policies scoped to company-assets';
  end if;

  if exists (
    select 1
    from pg_policies
    where schemaname = 'storage'
      and tablename = 'objects'
      and policyname in (
        'Authenticated staff can upload company assets',
        'Authenticated staff can update company assets',
        'Authenticated staff can delete company assets'
      )
  ) then
    raise exception '057: legacy broad company-assets write policy remains';
  end if;
end;
$$;

-- Review effective policy definitions and bucket metadata:
select policyname, cmd, roles, qual, with_check
from pg_policies
where schemaname = 'storage'
  and tablename = 'objects'
  and (
    policyname = 'Public can read company assets'
    or policyname like 'Admin active can % company assets'
  )
order by policyname;

select id, name, public, file_size_limit, allowed_mime_types
from storage.buckets
where id = 'company-assets';

-- Configure the URL and secret out-of-band. Do not commit values:
-- insert into public.notification_settings
--   (id, whatsapp_function_url, whatsapp_notify_secret)
-- values
--   (1, '<EDGE_FUNCTION_URL>', '<SECRET_FROM_SECRET_MANAGER>')
-- on conflict (id) do update
-- set whatsapp_function_url = excluded.whatsapp_function_url,
--     whatsapp_notify_secret = excluded.whatsapp_notify_secret,
--     updated_at = now();
