-- Offline lease: claves de instalación y revocación.
create table if not exists public.offline_installations (
  id uuid primary key default gen_random_uuid(),
  user_id uuid not null references public.profiles(id) on delete cascade,
  key_thumbprint text not null,
  public_key_spki text not null,
  created_at timestamptz not null default now(),
  last_seen_at timestamptz not null default now(),
  revoked_at timestamptz,
  unique (user_id, key_thumbprint),
  check (length(key_thumbprint) = 64)
);

create index if not exists offline_installations_user_active_idx
  on public.offline_installations(user_id, key_thumbprint)
  where revoked_at is null;

alter table public.offline_installations enable row level security;
revoke all on public.offline_installations from public, anon, authenticated;

create table if not exists public.offline_installation_proofs (
  nonce_hash text primary key,
  installation_id uuid not null references public.offline_installations(id) on delete cascade,
  expires_at timestamptz not null,
  created_at timestamptz not null default now(),
  check (length(nonce_hash) = 64)
);

create index if not exists offline_installation_proofs_expiry_idx
  on public.offline_installation_proofs(expires_at);

alter table public.offline_installation_proofs enable row level security;
revoke all on public.offline_installation_proofs from public, anon, authenticated;
