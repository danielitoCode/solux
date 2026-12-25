-- Verification for migration 058.
-- Run in Supabase SQL Editor after applying 058 and setting the endpoint URL.
-- Read-only assertions; no application data or secrets are returned.

do $$
declare
  v_function_def text;
  v_is_security_definer boolean;
  v_function_config text;
  v_secret_count integer;
  v_url text;
begin
  if to_regclass('public.notification_settings') is null then
    raise exception '058: public.notification_settings is missing';
  end if;

  if exists (
    select 1
    from information_schema.columns
    where table_schema = 'public'
      and table_name = 'notification_settings'
      and column_name = 'whatsapp_notify_secret'
  ) then
    raise exception '058: obsolete plaintext secret column still exists';
  end if;

  if has_table_privilege('anon', 'public.notification_settings', 'SELECT')
     or has_table_privilege('authenticated', 'public.notification_settings', 'SELECT')
     or has_table_privilege('anon', 'public.notification_settings', 'INSERT')
     or has_table_privilege('authenticated', 'public.notification_settings', 'INSERT') then
    raise exception '058: API roles have direct access to notification_settings';
  end if;

  select s.whatsapp_function_url
    into v_url
  from public.notification_settings s
  where s.id = 1;

  if v_url is null
     or v_url !~ '^https://[^[:space:]]+/functions/v1/notify-whatsapp$' then
    raise exception '058: configure notification_settings.whatsapp_function_url before enabling notifications';
  end if;

  select count(*) into v_secret_count
  from vault.decrypted_secrets
  where name = 'NOTIFY_WEBHOOK_SECRET'
    and decrypted_secret <> '';

  if v_secret_count <> 1 then
    raise exception '058: expected exactly one non-empty NOTIFY_WEBHOOK_SECRET in Vault; found %', v_secret_count;
  end if;

  if to_regprocedure('public.notify_whatsapp_webhook()') is null then
    raise exception '058: notify_whatsapp_webhook() is missing';
  end if;

  select p.prosecdef, coalesce(array_to_string(p.proconfig, ','), '')
    into v_is_security_definer, v_function_config
  from pg_proc p
  where p.oid = 'public.notify_whatsapp_webhook()'::regprocedure;

  if v_is_security_definer is distinct from true then
    raise exception '058: notify_whatsapp_webhook() must remain SECURITY DEFINER';
  end if;

  if position('search_path=""' in v_function_config) = 0 then
    raise exception '058: trigger function must use an empty search_path';
  end if;

  select pg_get_functiondef('public.notify_whatsapp_webhook()'::regprocedure)
    into v_function_def;

  if position('vault.decrypted_secrets' in v_function_def) = 0
     or position('NOTIFY_WEBHOOK_SECRET' in v_function_def) = 0
     or position('extensions.hmac' in v_function_def) = 0
     or position('x-notify-signature' in v_function_def) = 0
     or position('x-notify-timestamp' in v_function_def) = 0
     or position('net.http_post' in v_function_def) = 0 then
    raise exception '058: trigger function is missing Vault/HMAC/pg_net integration';
  end if;

  if position('x-notify-secret' in v_function_def) > 0 then
    raise exception '058: raw shared secret header must not be used';
  end if;

  if (to_regprocedure('net.http_post(text,jsonb,jsonb,jsonb,integer)') is null) then
    raise exception '058: expected pg_net http_post signature is unavailable';
  end if;

  if pg_catalog.encode(
    extensions.hmac('The quick brown fox jumps over the lazy dog', 'key', 'sha256'),
    'hex'
  ) <> 'f7bc83f430538424b13298e6aa6fb143ef4d59a14946175997479dbc2d1a3cd8' then
    raise exception '058: pgcrypto HMAC-SHA256 self-test failed';
  end if;

  if (
    select count(*)
    from pg_trigger t
    where not t.tgisinternal
      and (
        (t.tgname = 'trg_notify_reservations' and t.tgrelid = 'public.reservations'::regclass)
        or (t.tgname = 'trg_notify_tickets' and t.tgrelid = 'public.support_tickets'::regclass)
        or (t.tgname = 'trg_notify_contact' and t.tgrelid = 'public.contact_messages'::regclass)
      )
  ) <> 3 then
    raise exception '058: expected all three WhatsApp notification triggers';
  end if;
end;
$$;

-- Safe configuration check: URL only, never select or print the Vault secret.
select id,
       whatsapp_function_url,
       updated_at
from public.notification_settings
where id = 1;

-- Configure endpoint after applying migration, if not already set:
-- update public.notification_settings
-- set whatsapp_function_url = 'https://<project-ref>.supabase.co/functions/v1/notify-whatsapp',
--     updated_at = now()
-- where id = 1;
