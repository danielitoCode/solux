-- Enforce one staff account per Android installation key.
create unique index if not exists offline_installations_key_thumbprint_global_uidx
  on public.offline_installations(key_thumbprint);
