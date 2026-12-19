-- ============================================================================
-- HomEase — Final Release Hardening: FCM Token Lifecycle & Notification Idempotency
-- Migration: 20261220_phase5_2_fcm_hardening.sql
--
-- Goals (Non-Destructive, additive hardening on Phase 5.1 baseline):
--   1. Prune all legacy synthetic `dev_token_%` / malformed tokens from
--      public.device_tokens, public.users, and public.service_providers, and
--      enforce genuine FCM token format at the database boundary.
--   2. Provide atomic `register_device_token_atomic` (handling shared-device
--      account switching cleanly without RLS conflict on UNIQUE fcm_token) and
--      `unregister_device_token` (explicit logout/session cleanup).
--   3. Add `public.notification_delivery_receipts` (per-event, per-token)
--      so partial-delivery retries never duplicate pushes to already-delivered
--      devices while cleanly removing confirmed invalid/unregistered tokens.
-- ============================================================================

-- 1. Prune existing synthetic / malformed tokens
delete from public.device_tokens
where fcm_token like 'dev_token_%'
   or length(trim(coalesce(fcm_token, ''))) < 20
   or position(' ' in trim(fcm_token)) > 0;

update public.service_providers
set fcm_token = null
where fcm_token is not null
  and (
    fcm_token like 'dev_token_%'
    or length(trim(fcm_token)) < 20
    or position(' ' in trim(fcm_token)) > 0
  );

update public.users
set fcm_token = null
where fcm_token is not null
  and (
    fcm_token like 'dev_token_%'
    or length(trim(fcm_token)) < 20
    or position(' ' in trim(fcm_token)) > 0
  );

-- Enforce genuine FCM tokens on public.device_tokens
do $$
begin
  if not exists (
    select 1 from pg_constraint
    where conname = 'device_tokens_genuine_fcm_check'
      and conrelid = 'public.device_tokens'::regclass
  ) then
    alter table public.device_tokens
      add constraint device_tokens_genuine_fcm_check
      check (
        fcm_token !~* '^dev_token_'
        and length(trim(fcm_token)) >= 20
        and position(' ' in trim(fcm_token)) = 0
      );
  end if;
end $$;

-- 2. Atomic register / unregister RPCs for account switching, token rotation & logout
create or replace function public.register_device_token_atomic(
  p_fcm_token text,
  p_role text default 'customer',
  p_categories text[] default '{}',
  p_is_online boolean default true
)
returns boolean
language plpgsql
security definer
set search_path = public
as $$
declare
  v_uid uuid := auth.uid();
  v_token text := trim(coalesce(p_fcm_token, ''));
  v_role text := case when lower(trim(coalesce(p_role, ''))) = 'provider' then 'provider' else 'customer' end;
  v_phone text := '';
begin
  if v_uid is null then
    raise exception 'Authentication required';
  end if;

  if length(v_token) < 20
     or v_token ~* '^dev_token_'
     or position(' ' in v_token) > 0 then
    raise exception 'Invalid or synthetic FCM registration token rejected';
  end if;

  -- Derive authoritative phone from service_providers, users, or auth.users
  if v_role = 'provider' then
    select nullif(trim(sp.phone), '') into v_phone
    from public.service_providers sp
    where sp.id = v_uid
    limit 1;
  end if;

  if coalesce(v_phone, '') = '' then
    select nullif(trim(u.phone), '') into v_phone
    from public.users u
    where u.id = v_uid
    limit 1;
  end if;

  if coalesce(v_phone, '') = '' then
    select nullif(trim(au.phone), '') into v_phone
    from auth.users au
    where au.id = v_uid
    limit 1;
  end if;

  v_phone := coalesce(v_phone, '');

  -- Upsert & safely transfer device token ownership to the active authenticated account
  insert into public.device_tokens (
    user_id,
    phone,
    role,
    fcm_token,
    categories,
    is_online,
    updated_at
  ) values (
    v_uid,
    v_phone,
    v_role,
    v_token,
    coalesce(p_categories, '{}'::text[]),
    coalesce(p_is_online, true),
    now()
  )
  on conflict (fcm_token) do update set
    user_id = excluded.user_id,
    phone = case when excluded.phone != '' then excluded.phone else public.device_tokens.phone end,
    role = excluded.role,
    categories = excluded.categories,
    is_online = excluded.is_online,
    updated_at = now();

  -- Keep convenience fcm_token column synchronized on active role record
  if v_role = 'provider' then
    update public.service_providers
    set fcm_token = v_token,
        updated_at = now()
    where id = v_uid;
  else
    update public.users
    set fcm_token = v_token,
        updated_at = now()
    where id = v_uid;
  end if;

  -- Clear stale references to this same physical token on any other accounts (account switch)
  update public.service_providers
  set fcm_token = null
  where fcm_token = v_token
    and id != v_uid;

  update public.users
  set fcm_token = null
  where fcm_token = v_token
    and id != v_uid;

  return true;
end;
$$;

revoke all on function public.register_device_token_atomic(text, text, text[], boolean) from public, anon;
grant execute on function public.register_device_token_atomic(text, text, text[], boolean) to authenticated, service_role;

create or replace function public.unregister_device_token(
  p_fcm_token text default null
)
returns int
language plpgsql
security definer
set search_path = public
as $$
declare
  v_uid uuid := auth.uid();
  v_token text := nullif(trim(coalesce(p_fcm_token, '')), '');
  v_deleted int := 0;
begin
  if v_uid is null then
    raise exception 'Authentication required';
  end if;

  delete from public.device_tokens
  where user_id = v_uid
    and (v_token is null or fcm_token = v_token);
  get diagnostics v_deleted = row_count;

  update public.service_providers
  set fcm_token = null,
      is_online = false,
      updated_at = now()
  where id = v_uid
    and (v_token is null or fcm_token = v_token);

  update public.users
  set fcm_token = null,
      updated_at = now()
  where id = v_uid
    and (v_token is null or fcm_token = v_token);

  return v_deleted;
end;
$$;

revoke all on function public.unregister_device_token(text) from public, anon;
grant execute on function public.unregister_device_token(text) to authenticated, service_role;

-- 3. Per-token delivery receipt tracking for partial-delivery retry idempotency
create table if not exists public.notification_delivery_receipts (
  dedupe_key text not null,
  fcm_token text not null,
  user_id uuid,
  status text not null check (status in ('sent', 'invalid_token', 'failed_transient')),
  attempts int not null default 1,
  last_error text,
  updated_at timestamptz not null default now(),
  primary key (dedupe_key, fcm_token)
);

create index if not exists idx_notification_delivery_receipts_status
  on public.notification_delivery_receipts (dedupe_key, status);

alter table public.notification_delivery_receipts enable row level security;
-- No authenticated/anon policies: strictly service_role internal bookkeeping.
