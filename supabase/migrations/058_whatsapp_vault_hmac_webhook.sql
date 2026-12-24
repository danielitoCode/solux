-- SOLUX: secure WhatsApp database webhook with Vault-backed HMAC authentication.
-- Requires migration 057 and Vault secret NOTIFY_WEBHOOK_SECRET provisioned out-of-band.
-- No secret values or environment-specific URLs belong in this migration.

begin;

-- The shared secret has one source of truth: Supabase Vault.
-- Remove the obsolete plaintext configuration column.
alter table public.notification_settings
  drop column if exists whatsapp_notify_secret;

comment on table public.notification_settings is
  'Private notify-whatsapp endpoint configuration. Shared authentication secret is stored only in Supabase Vault.';

-- Ensure singleton configuration row exists. Set its URL out-of-band after migration.
insert into public.notification_settings (id, updated_at)
values (1, now())
on conflict (id) do nothing;

revoke all on table public.notification_settings from public, anon, authenticated;

create or replace function public.notify_whatsapp_webhook()
returns trigger
language plpgsql
security definer
set search_path = ''
as $function$
declare
  v_url text;
  v_secret text;
  v_payload jsonb;
  v_body text;
  v_timestamp text;
  v_signature text;
  v_request_id bigint;
begin
  select nullif(pg_catalog.btrim(s.whatsapp_function_url), '')
    into v_url
  from public.notification_settings s
  where s.id = 1;

  if v_url is null then
    raise warning '[notify-whatsapp] endpoint URL is not configured in notification_settings';
    return new;
  end if;

  if v_url !~ '^https://[^[:space:]]+/functions/v1/notify-whatsapp$' then
    raise warning '[notify-whatsapp] configured endpoint URL is invalid';
    return new;
  end if;

  select nullif(ds.decrypted_secret, '')
    into v_secret
  from vault.decrypted_secrets ds
  where ds.name = 'NOTIFY_WEBHOOK_SECRET';

  if v_secret is null then
    raise warning '[notify-whatsapp] Vault secret NOTIFY_WEBHOOK_SECRET is missing';
    return new;
  end if;

  v_payload := pg_catalog.jsonb_build_object(
    'type', tg_op,
    'table', tg_table_name,
    'schema', tg_table_schema,
    'record', pg_catalog.to_jsonb(new)
  );
  v_body := v_payload::text;
  v_timestamp := pg_catalog.extract(epoch from pg_catalog.clock_timestamp())::bigint::text;

  -- Sign the exact body and timestamp. The shared secret never enters pg_net headers.
  v_signature := pg_catalog.encode(
    extensions.hmac(v_timestamp || '.' || v_body, v_secret, 'sha256'),
    'hex'
  );

  select net.http_post(
    url := v_url,
    body := v_body::jsonb,
    headers := pg_catalog.jsonb_build_object(
      'Content-Type', 'application/json',
      'x-notify-timestamp', v_timestamp,
      'x-notify-signature', v_signature
    )
  )
  into v_request_id;

  return new;
exception
  when others then
    raise warning '[notify-whatsapp] webhook request could not be queued: %', sqlerrm;
    return new;
end;
$function$;

comment on function public.notify_whatsapp_webhook() is
  'Queues WhatsApp notifications using a Vault-backed HMAC-SHA256 signature. The raw shared secret is never sent in HTTP headers.';

commit;
