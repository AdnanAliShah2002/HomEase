-- ============================================================================
-- HomEase — OTP.com WhatsApp Primary Auth & Secure Supabase Session Bridge
-- Migration: 20261220_otpcom_auth_bridge.sql
--
-- Goals (Non-Destructive, additive hardening on Phase 5.2 baseline):
--   1. Server-generated `public.otp_challenges` table (service_role only) storing
--      provider OTP ID (`otp.com`), normalized E.164 phone, expiry (5 min),
--      single-use atomic status state machine & attempt counter.
--   2. Cost protection extension on `public.otp_monthly_spend`:
--      - Default hard global cap: 120 live sends + $2.70 (270000 millicents)
--      - IP & device-level sliding hourly limits in `public.otp_ip_device_limits`
--   3. `public.phone_auth_bridge_credentials` (service_role only) &
--      `resolve_phone_auth_bridge_account` RPC:
--      - Preserves exact original Supabase UUIDs across `auth.users`, `public.users`,
--        `public.service_providers`, and `public.profiles`
--      - Never overwrites existing user-controlled passwords, bypasses bans,
--        or elevates/mutates admin or provider approval roles.
-- ============================================================================

-- ----------------------------------------------------------------------------
-- 1. Cost Protection: 120 Global Cap, $2.70 Spend Ceiling, IP & Device Limits
-- ----------------------------------------------------------------------------
alter table public.otp_monthly_spend
  add column if not exists estimated_spend_millicents bigint not null default 0 check (estimated_spend_millicents >= 0),
  add column if not exists spend_limit_millicents bigint not null default 270000 check (spend_limit_millicents > 0);

-- Update default limit on existing/current UTC month from 200 to 120 non-destructively
insert into public.otp_monthly_spend (month_key, paid_attempts, monthly_limit, estimated_spend_millicents, spend_limit_millicents, updated_at)
values (to_char(now() at time zone 'UTC', 'YYYY-MM'), 0, 120, 0, 270000, now())
on conflict (month_key) do update
  set monthly_limit = least(public.otp_monthly_spend.monthly_limit, 120),
      spend_limit_millicents = least(public.otp_monthly_spend.spend_limit_millicents, 270000),
      updated_at = now();

create table if not exists public.otp_ip_device_limits (
  limit_key text primary key,
  last_sent_at timestamptz not null default now(),
  window_started_at timestamptz not null default now(),
  window_attempts int not null default 0 check (window_attempts >= 0),
  updated_at timestamptz not null default now()
);

alter table public.otp_ip_device_limits enable row level security;
-- Zero client policies: service_role / SECURITY DEFINER RPCs only.

-- Atomic quota reservation across global cap (120), spend ceiling ($2.70), phone (45s / 5hr), IP & device
create or replace function public.reserve_otp_send_quota(
  p_phone_e164 text,
  p_client_ip text default null,
  p_device_id text default null,
  p_cooldown_seconds int default 45,
  p_phone_hourly_max int default 5,
  p_ip_hourly_max int default 15,
  p_device_hourly_max int default 10,
  p_monthly_limit int default 120,
  p_unit_cost_millicents bigint default 2250,
  p_spend_limit_millicents bigint default 270000
)
returns table (
  allowed boolean,
  reason text,
  retry_after_seconds int,
  monthly_used int,
  monthly_limit int,
  estimated_spend_millicents bigint,
  spend_limit_millicents bigint
)
language plpgsql
security definer
set search_path = public
as $$
#variable_conflict use_column
declare
  v_now timestamptz := now();
  v_month text := to_char(v_now at time zone 'UTC', 'YYYY-MM');
  v_limit int := greatest(coalesce(p_monthly_limit, 120), 1);
  v_spend_limit bigint := greatest(coalesce(p_spend_limit_millicents, 270000), 1);
  v_unit_cost bigint := greatest(coalesce(p_unit_cost_millicents, 2250), 0);
  v_spend public.otp_monthly_spend%rowtype;
  v_phone_rate public.otp_rate_limits%rowtype;
  v_ip_key text := nullif(trim(coalesce(p_client_ip, '')), '');
  v_dev_key text := nullif(trim(coalesce(p_device_id, '')), '');
  v_ip_row public.otp_ip_device_limits%rowtype;
  v_dev_row public.otp_ip_device_limits%rowtype;
  v_elapsed int;
begin
  if p_phone_e164 is null or length(trim(p_phone_e164)) < 8 then
    return query select false, 'invalid_phone', 0, 0, v_limit, 0::bigint, v_spend_limit;
    return;
  end if;

  -- 1. Lock and inspect global monthly attempt & spend ceiling
  insert into public.otp_monthly_spend as oms (
    month_key, paid_attempts, monthly_limit, estimated_spend_millicents, spend_limit_millicents, updated_at
  ) values (
    v_month, 0, v_limit, 0, v_spend_limit, v_now
  )
  on conflict (month_key) do update
    set monthly_limit = least(greatest(v_limit, 1), oms.monthly_limit),
        spend_limit_millicents = least(greatest(v_spend_limit, 1), oms.spend_limit_millicents),
        updated_at = v_now;

  select * into v_spend
  from public.otp_monthly_spend oms
  where oms.month_key = v_month
  for update;

  if v_spend.paid_attempts >= v_spend.monthly_limit then
    return query select false, 'monthly_quota_exhausted', 0, v_spend.paid_attempts, v_spend.monthly_limit, v_spend.estimated_spend_millicents, v_spend.spend_limit_millicents;
    return;
  end if;

  if (v_spend.estimated_spend_millicents + v_unit_cost) > v_spend.spend_limit_millicents then
    return query select false, 'monthly_spend_ceiling_reached', 0, v_spend.paid_attempts, v_spend.monthly_limit, v_spend.estimated_spend_millicents, v_spend.spend_limit_millicents;
    return;
  end if;

  -- 2. Lock and inspect per-phone cooldown (45s) and hourly limit (5/hr)
  insert into public.otp_rate_limits (phone_e164, last_sent_at, window_started_at, window_attempts, updated_at)
  values (p_phone_e164, v_now - interval '1 day', v_now, 0, v_now)
  on conflict (phone_e164) do nothing;

  select * into v_phone_rate
  from public.otp_rate_limits r
  where r.phone_e164 = p_phone_e164
  for update;

  v_elapsed := floor(extract(epoch from (v_now - v_phone_rate.last_sent_at)))::int;
  if v_phone_rate.window_attempts > 0 and v_elapsed < greatest(coalesce(p_cooldown_seconds, 45), 1) then
    return query select false, 'cooldown_active', greatest(p_cooldown_seconds - v_elapsed, 1), v_spend.paid_attempts, v_spend.monthly_limit, v_spend.estimated_spend_millicents, v_spend.spend_limit_millicents;
    return;
  end if;

  if v_now - v_phone_rate.window_started_at < interval '1 hour'
     and v_phone_rate.window_attempts >= greatest(coalesce(p_phone_hourly_max, 5), 1) then
    return query select
      false,
      'hourly_rate_limited',
      greatest(ceil(extract(epoch from ((v_phone_rate.window_started_at + interval '1 hour') - v_now)))::int, 1),
      v_spend.paid_attempts,
      v_spend.monthly_limit,
      v_spend.estimated_spend_millicents,
      v_spend.spend_limit_millicents;
    return;
  end if;

  -- 3. Lock and inspect IP hourly abuse limit (when public client IP available)
  if v_ip_key is not null then
    v_ip_key := 'ip:' || left(v_ip_key, 80);
    insert into public.otp_ip_device_limits (limit_key, last_sent_at, window_started_at, window_attempts, updated_at)
    values (v_ip_key, v_now - interval '1 day', v_now, 0, v_now)
    on conflict (limit_key) do nothing;

    select * into v_ip_row
    from public.otp_ip_device_limits l
    where l.limit_key = v_ip_key
    for update;

    if v_now - v_ip_row.window_started_at < interval '1 hour'
       and v_ip_row.window_attempts >= greatest(coalesce(p_ip_hourly_max, 15), 1) then
      return query select
        false,
        'ip_rate_limited',
        greatest(ceil(extract(epoch from ((v_ip_row.window_started_at + interval '1 hour') - v_now)))::int, 1),
        v_spend.paid_attempts,
        v_spend.monthly_limit,
        v_spend.estimated_spend_millicents,
        v_spend.spend_limit_millicents;
      return;
    end if;
  end if;

  -- 4. Lock and inspect Device ID hourly abuse limit (when provided)
  if v_dev_key is not null then
    v_dev_key := 'dev:' || left(v_dev_key, 96);
    insert into public.otp_ip_device_limits (limit_key, last_sent_at, window_started_at, window_attempts, updated_at)
    values (v_dev_key, v_now - interval '1 day', v_now, 0, v_now)
    on conflict (limit_key) do nothing;

    select * into v_dev_row
    from public.otp_ip_device_limits l
    where l.limit_key = v_dev_key
    for update;

    if v_now - v_dev_row.window_started_at < interval '1 hour'
       and v_dev_row.window_attempts >= greatest(coalesce(p_device_hourly_max, 10), 1) then
      return query select
        false,
        'device_rate_limited',
        greatest(ceil(extract(epoch from ((v_dev_row.window_started_at + interval '1 hour') - v_now)))::int, 1),
        v_spend.paid_attempts,
        v_spend.monthly_limit,
        v_spend.estimated_spend_millicents,
        v_spend.spend_limit_millicents;
      return;
    end if;
  end if;

  -- 5. All checks passed -> commit quota reservations atomically
  if v_now - v_phone_rate.window_started_at >= interval '1 hour' then
    update public.otp_rate_limits r
    set last_sent_at = v_now,
        window_started_at = v_now,
        window_attempts = 1,
        updated_at = v_now
    where r.phone_e164 = p_phone_e164;
  else
    update public.otp_rate_limits r
    set last_sent_at = v_now,
        window_attempts = r.window_attempts + 1,
        updated_at = v_now
    where r.phone_e164 = p_phone_e164;
  end if;

  if v_ip_key is not null then
    if v_now - v_ip_row.window_started_at >= interval '1 hour' then
      update public.otp_ip_device_limits l
      set last_sent_at = v_now, window_started_at = v_now, window_attempts = 1, updated_at = v_now
      where l.limit_key = v_ip_key;
    else
      update public.otp_ip_device_limits l
      set last_sent_at = v_now, window_attempts = l.window_attempts + 1, updated_at = v_now
      where l.limit_key = v_ip_key;
    end if;
  end if;

  if v_dev_key is not null then
    if v_now - v_dev_row.window_started_at >= interval '1 hour' then
      update public.otp_ip_device_limits l
      set last_sent_at = v_now, window_started_at = v_now, window_attempts = 1, updated_at = v_now
      where l.limit_key = v_dev_key;
    else
      update public.otp_ip_device_limits l
      set last_sent_at = v_now, window_attempts = l.window_attempts + 1, updated_at = v_now
      where l.limit_key = v_dev_key;
    end if;
  end if;

  update public.otp_monthly_spend oms
  set paid_attempts = oms.paid_attempts + 1,
      estimated_spend_millicents = oms.estimated_spend_millicents + v_unit_cost,
      updated_at = v_now
  where oms.month_key = v_month
    and oms.paid_attempts < oms.monthly_limit
    and (oms.estimated_spend_millicents + v_unit_cost) <= oms.spend_limit_millicents
  returning * into v_spend;

  if not found then
    return query select false, 'monthly_quota_exhausted', 0, v_spend.paid_attempts, v_spend.monthly_limit, v_spend.estimated_spend_millicents, v_spend.spend_limit_millicents;
    return;
  end if;

  return query select true, 'allowed', 0, v_spend.paid_attempts, v_spend.monthly_limit, v_spend.estimated_spend_millicents, v_spend.spend_limit_millicents;
end;
$$;

revoke all on function public.reserve_otp_send_quota(text, text, text, int, int, int, int, int, bigint, bigint) from public, anon, authenticated;
grant execute on function public.reserve_otp_send_quota(text, text, text, int, int, int, int, int, bigint, bigint) to service_role;

-- ----------------------------------------------------------------------------
-- 2. Server-Generated OTP Challenges & Atomic Consumption (Service-Role Only)
-- ----------------------------------------------------------------------------
create table if not exists public.otp_challenges (
  id uuid primary key default gen_random_uuid(),
  phone_e164 text not null,
  provider text not null default 'otpcom',
  provider_otp_id text,
  provider_channel text,
  completion_mode text not null default 'code',
  status text not null default 'creating'
    check (status in ('creating', 'pending', 'verifying', 'consumed', 'expired', 'exhausted', 'superseded', 'send_failed')),
  attempts int not null default 0 check (attempts >= 0),
  max_attempts int not null default 5 check (max_attempts > 0),
  client_ip text,
  device_id text,
  locale text not null default 'en',
  expires_at timestamptz not null,
  verified_at timestamptz,
  consumed_at timestamptz,
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now()
);

create index if not exists idx_otp_challenges_phone_status
  on public.otp_challenges (phone_e164, status, created_at desc);

create unique index if not exists uq_otp_challenges_provider_otp_id
  on public.otp_challenges (provider, provider_otp_id)
  where provider_otp_id is not null;

alter table public.otp_challenges enable row level security;
-- Zero client policies: strictly backend Edge Functions via service_role.

create or replace function public.create_otp_challenge(
  p_phone_e164 text,
  p_provider text default 'otpcom',
  p_ttl_seconds int default 300,
  p_max_attempts int default 5,
  p_client_ip text default null,
  p_device_id text default null,
  p_locale text default 'en'
)
returns uuid
language plpgsql
security definer
set search_path = public
as $$
declare
  v_now timestamptz := now();
  v_challenge_id uuid;
begin
  -- Supersede any earlier open challenges for the same phone number
  update public.otp_challenges
  set status = 'superseded',
      updated_at = v_now
  where phone_e164 = p_phone_e164
    and status in ('creating', 'pending');

  insert into public.otp_challenges (
    phone_e164,
    provider,
    status,
    max_attempts,
    client_ip,
    device_id,
    locale,
    expires_at,
    created_at,
    updated_at
  ) values (
    p_phone_e164,
    coalesce(nullif(trim(p_provider), ''), 'otpcom'),
    'creating',
    greatest(coalesce(p_max_attempts, 5), 1),
    nullif(left(trim(coalesce(p_client_ip, '')), 80), ''),
    nullif(left(trim(coalesce(p_device_id, '')), 96), ''),
    coalesce(nullif(trim(p_locale), ''), 'en'),
    v_now + make_interval(secs => greatest(coalesce(p_ttl_seconds, 300), 60)),
    v_now,
    v_now
  )
  returning id into v_challenge_id;

  return v_challenge_id;
end;
$$;

revoke all on function public.create_otp_challenge(text, text, int, int, text, text, text) from public, anon, authenticated;
grant execute on function public.create_otp_challenge(text, text, int, int, text, text, text) to service_role;

create or replace function public.activate_otp_challenge(
  p_challenge_id uuid,
  p_provider_otp_id text,
  p_provider_channel text default 'whatsapp',
  p_completion_mode text default 'code',
  p_ttl_seconds int default 300
)
returns boolean
language plpgsql
security definer
set search_path = public
as $$
declare
  v_now timestamptz := now();
begin
  update public.otp_challenges
  set provider_otp_id = trim(p_provider_otp_id),
      provider_channel = coalesce(nullif(trim(p_provider_channel), ''), 'whatsapp'),
      completion_mode = coalesce(nullif(trim(p_completion_mode), ''), 'code'),
      status = 'pending',
      expires_at = v_now + make_interval(secs => greatest(coalesce(p_ttl_seconds, 300), 60)),
      updated_at = v_now
  where id = p_challenge_id
    and status = 'creating';

  return found;
end;
$$;

revoke all on function public.activate_otp_challenge(uuid, text, text, text, int) from public, anon, authenticated;
grant execute on function public.activate_otp_challenge(uuid, text, text, text, int) to service_role;

-- Atomically locks challenge and moves pending -> verifying to prevent concurrent replay races
create or replace function public.begin_otp_challenge_verification(
  p_challenge_id uuid,
  p_phone_e164 text default null
)
returns table (
  allowed boolean,
  reason text,
  phone_e164 text,
  provider_otp_id text,
  attempts int,
  max_attempts int
)
language plpgsql
security definer
set search_path = public
as $$
declare
  v_now timestamptz := now();
  v_row public.otp_challenges%rowtype;
begin
  if p_challenge_id is null then
    return query select false, 'missing_challenge', null::text, null::text, 0, 0;
    return;
  end if;

  select * into v_row
  from public.otp_challenges c
  where c.id = p_challenge_id
  for update;

  if not found then
    return query select false, 'challenge_not_found', null::text, null::text, 0, 0;
    return;
  end if;

  if p_phone_e164 is not null and trim(p_phone_e164) != '' and v_row.phone_e164 is distinct from trim(p_phone_e164) then
    return query select false, 'phone_mismatch', v_row.phone_e164, null::text, v_row.attempts, v_row.max_attempts;
    return;
  end if;

  if v_row.status = 'consumed' then
    return query select false, 'already_used', v_row.phone_e164, null::text, v_row.attempts, v_row.max_attempts;
    return;
  end if;

  if v_row.status = 'verifying' then
    return query select false, 'verification_in_progress', v_row.phone_e164, null::text, v_row.attempts, v_row.max_attempts;
    return;
  end if;

  if v_row.status in ('superseded', 'send_failed', 'creating') or coalesce(v_row.provider_otp_id, '') = '' then
    return query select false, 'challenge_inactive', v_row.phone_e164, null::text, v_row.attempts, v_row.max_attempts;
    return;
  end if;

  if v_row.status = 'expired' or v_row.expires_at <= v_now then
    if v_row.status != 'expired' then
      update public.otp_challenges set status = 'expired', updated_at = v_now where id = v_row.id;
    end if;
    return query select false, 'expired', v_row.phone_e164, null::text, v_row.attempts, v_row.max_attempts;
    return;
  end if;

  if v_row.status = 'exhausted' or v_row.attempts >= v_row.max_attempts then
    if v_row.status != 'exhausted' then
      update public.otp_challenges set status = 'exhausted', updated_at = v_now where id = v_row.id;
    end if;
    return query select false, 'attempts_exhausted', v_row.phone_e164, null::text, v_row.attempts, v_row.max_attempts;
    return;
  end if;

  update public.otp_challenges
  set status = 'verifying',
      updated_at = v_now
  where id = v_row.id;

  return query select true, 'verifying', v_row.phone_e164, v_row.provider_otp_id, v_row.attempts, v_row.max_attempts;
end;
$$;

revoke all on function public.begin_otp_challenge_verification(uuid, text) from public, anon, authenticated;
grant execute on function public.begin_otp_challenge_verification(uuid, text) to service_role;

create or replace function public.complete_otp_challenge_verification(
  p_challenge_id uuid,
  p_matched boolean,
  p_provider_status text default null
)
returns table (
  status text,
  attempts int,
  remaining_attempts int
)
language plpgsql
security definer
set search_path = public
as $$
declare
  v_now timestamptz := now();
  v_row public.otp_challenges%rowtype;
  v_next_attempts int;
  v_next_status text;
begin
  select * into v_row
  from public.otp_challenges c
  where c.id = p_challenge_id
  for update;

  if not found then
    return query select 'challenge_not_found', 0, 0;
    return;
  end if;

  if p_matched then
    update public.otp_challenges
    set status = 'consumed',
        verified_at = v_now,
        consumed_at = v_now,
        updated_at = v_now
    where id = v_row.id
    returning * into v_row;

    return query select v_row.status, v_row.attempts, greatest(v_row.max_attempts - v_row.attempts, 0);
    return;
  end if;

  if lower(coalesce(p_provider_status, '')) = 'transient_error' then
    v_next_status := case when v_row.expires_at <= v_now then 'expired' else 'pending' end;
    update public.otp_challenges
    set status = v_next_status,
        updated_at = v_now
    where id = v_row.id
    returning * into v_row;

    return query select v_row.status, v_row.attempts, greatest(v_row.max_attempts - v_row.attempts, 0);
    return;
  end if;

  v_next_attempts := v_row.attempts + 1;
  if lower(coalesce(p_provider_status, '')) = 'expired' or v_row.expires_at <= v_now then
    v_next_status := 'expired';
  elsif lower(coalesce(p_provider_status, '')) = 'failed' or v_next_attempts >= v_row.max_attempts then
    v_next_status := 'exhausted';
  else
    v_next_status := 'pending';
  end if;

  update public.otp_challenges
  set attempts = v_next_attempts,
      status = v_next_status,
      updated_at = v_now
  where id = v_row.id
  returning * into v_row;

  return query select v_row.status, v_row.attempts, greatest(v_row.max_attempts - v_row.attempts, 0);
end;
$$;

revoke all on function public.complete_otp_challenge_verification(uuid, boolean, text) from public, anon, authenticated;
grant execute on function public.complete_otp_challenge_verification(uuid, boolean, text) to service_role;

-- ----------------------------------------------------------------------------
-- 3. Secure Supabase Phone Auth Bridge Credentials (Service-Role Only)
-- ----------------------------------------------------------------------------
create table if not exists public.phone_auth_bridge_credentials (
  user_id uuid primary key references auth.users(id) on delete cascade,
  phone_e164 text not null unique,
  credential_nonce text not null,
  enabled boolean not null default true,
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now()
);

alter table public.phone_auth_bridge_credentials enable row level security;
-- Zero client policies: accessible strictly via service_role Edge Functions.

create or replace function public.resolve_phone_auth_bridge_account(
  p_phone_e164 text
)
returns table (
  eligible boolean,
  block_reason text,
  auth_user_id uuid,
  profile_user_id uuid,
  has_existing_profile boolean,
  existing_phone text,
  existing_app_metadata jsonb,
  existing_user_metadata jsonb,
  credential_nonce text,
  needs_password_attach boolean
)
language plpgsql
security definer
set search_path = public, auth
as $$
declare
  v_e164 text := trim(coalesce(p_phone_e164, ''));
  v_digits text := regexp_replace(v_e164, '\D', '', 'g');
  v_last10 text := right(regexp_replace(v_e164, '\D', '', 'g'), 10);
  v_variants text[];
  v_profile_id uuid := null;
  v_user_row_id uuid := null;
  v_prov_row_id uuid := null;
  v_prof_row_id uuid := null;
  v_has_profile boolean := false;
  v_au record;
  v_bridge public.phone_auth_bridge_credentials%rowtype;
  v_is_admin boolean := false;
  v_has_password boolean := false;
  v_is_firebase_bridge boolean := false;
  v_is_phone_bridge_meta boolean := false;
  v_has_user_controlled_password boolean := false;
begin
  if length(v_digits) < 8 then
    return query select false, 'invalid_phone', null::uuid, null::uuid, false, null::text, '{}'::jsonb, '{}'::jsonb, null::text, false;
    return;
  end if;

  -- Serialize concurrent provisioning / resolution per phone number
  perform pg_advisory_xact_lock(hashtext('homease_phone_bridge:' || v_e164));

  v_variants := array[
    v_e164,
    v_digits,
    case when v_digits like '92%' and length(v_digits) >= 12 then '0' || substring(v_digits from 3) else v_e164 end,
    case when length(v_last10) = 10 then '0' || v_last10 else v_e164 end,
    case when length(v_last10) = 10 then '+92' || v_last10 else v_e164 end,
    case when length(v_last10) = 10 then '92' || v_last10 else v_e164 end
  ];

  select u.id into v_user_row_id
  from public.users u
  where u.phone = any(v_variants)
     or (length(v_last10) = 10 and right(regexp_replace(coalesce(u.phone, ''), '\D', '', 'g'), 10) = v_last10)
  order by
    case when u.phone = v_e164 then 0 else 1 end,
    case when exists (select 1 from public.service_providers sp2 where sp2.id = u.id and lower(coalesce(sp2.status, '')) = 'approved') then 0 else 1 end,
    u.updated_at desc nulls last,
    u.created_at desc
  limit 1;

  select sp.id into v_prov_row_id
  from public.service_providers sp
  where sp.phone = any(v_variants)
     or (length(v_last10) = 10 and right(regexp_replace(coalesce(sp.phone, ''), '\D', '', 'g'), 10) = v_last10)
  order by
    case when lower(coalesce(sp.status, '')) = 'approved' then 0 else 1 end,
    case when sp.phone = v_e164 then 0 else 1 end,
    sp.updated_at desc nulls last,
    sp.created_at desc
  limit 1;

  select p.id into v_prof_row_id
  from public.profiles p
  where p.phone = any(v_variants)
     or (length(v_last10) = 10 and right(regexp_replace(coalesce(p.phone, ''), '\D', '', 'g'), 10) = v_last10)
  order by
    case when p.phone = v_e164 then 0 else 1 end,
    p.created_at desc
  limit 1;

  v_profile_id := coalesce(v_prov_row_id, v_user_row_id, v_prof_row_id);
  v_has_profile := (v_user_row_id is not null or v_prov_row_id is not null);

  -- Find matching auth.users row preferring exact linked profile ID / E.164 phone first
  select
    au.id,
    au.phone,
    au.email,
    au.encrypted_password,
    au.banned_until,
    au.deleted_at,
    coalesce(au.raw_app_meta_data, '{}'::jsonb) as raw_app_meta_data,
    coalesce(au.raw_user_meta_data, '{}'::jsonb) as raw_user_meta_data
  into v_au
  from auth.users au
  where (v_profile_id is not null and au.id = v_profile_id)
     or au.phone = any(v_variants)
     or (length(v_last10) = 10 and right(regexp_replace(coalesce(au.phone, ''), '\D', '', 'g'), 10) = v_last10)
  order by
    case when v_profile_id is not null and au.id = v_profile_id then 0 else 1 end,
    case when au.phone = v_e164 then 0 else 1 end,
    au.created_at desc
  limit 1;

  if not found then
    return query select
      true,
      null::text,
      null::uuid,
      v_profile_id,
      v_has_profile,
      v_e164,
      '{}'::jsonb,
      '{}'::jsonb,
      null::text,
      true;
    return;
  end if;

  -- Never bypass bans or deleted users
  if v_au.deleted_at is not null or (v_au.banned_until is not null and v_au.banned_until > now()) then
    return query select false, 'account_suspended', v_au.id, v_profile_id, v_has_profile, v_au.phone, v_au.raw_app_meta_data, v_au.raw_user_meta_data, null::text, false;
    return;
  end if;

  -- Never elevate or allow phone-OTP bridge takeover of admin / Operations HQ accounts
  if lower(coalesce(v_au.raw_app_meta_data->>'role', '')) in ('admin', 'ops_admin', 'superadmin', 'super_admin')
     or coalesce((v_au.raw_app_meta_data->>'is_admin')::boolean, false) then
    v_is_admin := true;
  elsif to_regclass('public.admin_users') is not null then
    execute 'select exists(select 1 from public.admin_users where id = $1)' into v_is_admin using v_au.id;
  end if;

  if v_is_admin then
    return query select false, 'admin_password_required', v_au.id, v_profile_id, v_has_profile, v_au.phone, v_au.raw_app_meta_data, v_au.raw_user_meta_data, null::text, false;
    return;
  end if;

  -- Check bridge credential registry
  select * into v_bridge
  from public.phone_auth_bridge_credentials bc
  where bc.user_id = v_au.id;

  v_has_password := coalesce(nullif(trim(v_au.encrypted_password), ''), '') != '';

  if found then
    if not v_bridge.enabled then
      return query select false, 'bridge_disabled', v_au.id, v_profile_id, v_has_profile, v_au.phone, v_au.raw_app_meta_data, v_au.raw_user_meta_data, null::text, false;
      return;
    end if;

    return query select
      true,
      null::text,
      v_au.id,
      coalesce(v_profile_id, v_au.id),
      v_has_profile,
      v_au.phone,
      v_au.raw_app_meta_data,
      v_au.raw_user_meta_data,
      v_bridge.credential_nonce,
      (not v_has_password);
    return;
  end if;

  -- Not yet in bridge registry: ONLY adopt eligible mobile phone accounts
  -- (empty password OR phone-only auth accounts created without email/user-controlled passwords).
  -- Never overwrite email/password or explicitly user-controlled password accounts.
  v_is_firebase_bridge := (v_au.raw_user_meta_data ? 'firebase_uid');
  v_is_phone_bridge_meta := (
    lower(coalesce(v_au.raw_app_meta_data->>'phone_bridge_managed', 'false')) = 'true'
    or (
      coalesce(nullif(trim(v_au.email), ''), '') = ''
      and lower(coalesce(v_au.raw_app_meta_data->>'provider', '')) = 'phone'
      and not coalesce((v_au.raw_app_meta_data->>'user_controlled_password')::boolean, false)
    )
  );
  v_has_user_controlled_password := v_has_password and not v_is_firebase_bridge and not v_is_phone_bridge_meta;

  if v_has_user_controlled_password then
    return query select false, 'user_password_protected', v_au.id, v_profile_id, v_has_profile, v_au.phone, v_au.raw_app_meta_data, v_au.raw_user_meta_data, null::text, false;
    return;
  end if;

  return query select
    true,
    null::text,
    v_au.id,
    coalesce(v_profile_id, v_au.id),
    v_has_profile,
    v_au.phone,
    v_au.raw_app_meta_data,
    v_au.raw_user_meta_data,
    null::text,
    true;
end;
$$;

revoke all on function public.resolve_phone_auth_bridge_account(text) from public, anon, authenticated;
grant execute on function public.resolve_phone_auth_bridge_account(text) to service_role;

create or replace function public.upsert_phone_auth_bridge_credential(
  p_user_id uuid,
  p_phone_e164 text,
  p_credential_nonce text
)
returns boolean
language plpgsql
security definer
set search_path = public
as $$
begin
  if p_user_id is null or length(trim(coalesce(p_credential_nonce, ''))) < 32 then
    return false;
  end if;

  insert into public.phone_auth_bridge_credentials (user_id, phone_e164, credential_nonce, enabled, updated_at)
  values (p_user_id, trim(p_phone_e164), trim(p_credential_nonce), true, now())
  on conflict (user_id) do update
    set phone_e164 = excluded.phone_e164,
        credential_nonce = excluded.credential_nonce,
        updated_at = now()
    where public.phone_auth_bridge_credentials.enabled = true;

  return found;
end;
$$;

revoke all on function public.upsert_phone_auth_bridge_credential(uuid, text, text) from public, anon, authenticated;
grant execute on function public.upsert_phone_auth_bridge_credential(uuid, text, text) to service_role;
