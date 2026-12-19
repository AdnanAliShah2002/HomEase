-- ============================================================================
-- HomEase — Phase 2: Core Product Engineering (Non-Destructive Migration)
-- Migration: 20261219_phase2_core_product.sql
--
-- Goals:
--   1. Atomic global monthly cap (initial 200) & cooldown/rate limits for WhatsApp OTP
--   2. Per-user daily usage tracking for Claude Haiku 5.5 AI service intake
--   3. Fix approve_job_quote_atomic to require an existing provider-submitted quote
--   4. Add submit_job_quote_atomic & enforce quote column integrity
--   5. Reconcile nullable status comparisons and invalid price handling across booking RPCs
-- ============================================================================

-- ----------------------------------------------------------------------------
-- 1. WhatsApp OTP Spend Control & Abuse Prevention (Service-Role Only)
-- ----------------------------------------------------------------------------
create table if not exists public.otp_monthly_spend (
  month_key text primary key,
  paid_attempts int not null default 0 check (paid_attempts >= 0),
  monthly_limit int not null default 200 check (monthly_limit > 0),
  updated_at timestamptz not null default now()
);

alter table public.otp_monthly_spend enable row level security;
-- Zero client policies: accessible only to service_role Edge Functions / SECURITY DEFINER RPCs.

create table if not exists public.otp_rate_limits (
  phone_e164 text primary key,
  last_sent_at timestamptz not null default now(),
  window_started_at timestamptz not null default now(),
  window_attempts int not null default 0 check (window_attempts >= 0),
  updated_at timestamptz not null default now()
);

alter table public.otp_rate_limits enable row level security;
-- Zero client policies: accessible only to service_role Edge Functions / SECURITY DEFINER RPCs.

-- Atomically checks cooldown + hourly phone limit + monthly global spend cap before sending WhatsApp OTP.
create or replace function public.enforce_and_record_whatsapp_otp(
  p_phone_e164 text,
  p_cooldown_seconds int default 45,
  p_hourly_max int default 5,
  p_monthly_limit int default 200
)
returns table (
  allowed boolean,
  reason text,
  retry_after_seconds int,
  monthly_used int,
  monthly_limit int
)
language plpgsql
security definer
set search_path = public
as $$
#variable_conflict use_column
declare
  v_now timestamptz := now();
  v_month text := to_char(v_now at time zone 'UTC', 'YYYY-MM');
  v_rate public.otp_rate_limits%rowtype;
  v_spend public.otp_monthly_spend%rowtype;
  v_elapsed int;
  v_next_window_attempts int;
begin
  if p_phone_e164 is null or length(trim(p_phone_e164)) < 8 then
    return query select false, 'invalid_phone', 0, 0, greatest(coalesce(p_monthly_limit, 200), 1);
    return;
  end if;

  -- Ensure monthly budget row exists and lock it exclusively
  insert into public.otp_monthly_spend as oms (month_key, paid_attempts, monthly_limit, updated_at)
  values (v_month, 0, greatest(coalesce(p_monthly_limit, 200), 1), v_now)
  on conflict (month_key) do update
    set monthly_limit = greatest(coalesce(p_monthly_limit, oms.monthly_limit), 1),
        updated_at = v_now;

  select * into v_spend
  from public.otp_monthly_spend oms
  where oms.month_key = v_month
  for update;

  if v_spend.paid_attempts >= v_spend.monthly_limit then
    return query select false, 'monthly_quota_exhausted', 0, v_spend.paid_attempts, v_spend.monthly_limit;
    return;
  end if;

  -- Lock or initialize per-phone rate-limit row
  insert into public.otp_rate_limits (phone_e164, last_sent_at, window_started_at, window_attempts, updated_at)
  values (p_phone_e164, v_now - interval '1 day', v_now, 0, v_now)
  on conflict (phone_e164) do nothing;

  select * into v_rate
  from public.otp_rate_limits r
  where r.phone_e164 = p_phone_e164
  for update;

  v_elapsed := floor(extract(epoch from (v_now - v_rate.last_sent_at)))::int;
  if v_rate.window_attempts > 0 and v_elapsed < greatest(coalesce(p_cooldown_seconds, 45), 1) then
    return query select
      false,
      'cooldown_active',
      greatest(p_cooldown_seconds - v_elapsed, 1),
      v_spend.paid_attempts,
      v_spend.monthly_limit;
    return;
  end if;

  if v_now - v_rate.window_started_at >= interval '1 hour' then
    v_next_window_attempts := 1;
    update public.otp_rate_limits r
    set last_sent_at = v_now,
        window_started_at = v_now,
        window_attempts = 1,
        updated_at = v_now
    where r.phone_e164 = p_phone_e164;
  else
    if v_rate.window_attempts >= greatest(coalesce(p_hourly_max, 5), 1) then
      return query select
        false,
        'hourly_rate_limited',
        greatest(ceil(extract(epoch from ((v_rate.window_started_at + interval '1 hour') - v_now)))::int, 1),
        v_spend.paid_attempts,
        v_spend.monthly_limit;
      return;
    end if;

    v_next_window_attempts := v_rate.window_attempts + 1;
    update public.otp_rate_limits r
    set last_sent_at = v_now,
        window_attempts = v_next_window_attempts,
        updated_at = v_now
    where r.phone_e164 = p_phone_e164;
  end if;

  -- Consume 1 monthly attempt atomically
  update public.otp_monthly_spend oms
  set paid_attempts = oms.paid_attempts + 1,
      updated_at = v_now
  where oms.month_key = v_month
    and oms.paid_attempts < oms.monthly_limit
  returning * into v_spend;

  if not found then
    return query select false, 'monthly_quota_exhausted', 0, v_spend.paid_attempts, v_spend.monthly_limit;
    return;
  end if;

  return query select true, 'allowed', 0, v_spend.paid_attempts, v_spend.monthly_limit;
end;
$$;

revoke all on function public.enforce_and_record_whatsapp_otp(text, int, int, int) from public, anon, authenticated;
grant execute on function public.enforce_and_record_whatsapp_otp(text, int, int, int) to service_role;

-- ----------------------------------------------------------------------------
-- 2. AI Intake Daily Usage Tracking (Service-Role Only)
-- ----------------------------------------------------------------------------
create table if not exists public.ai_intake_usage (
  user_id uuid not null,
  usage_date date not null default ((now() at time zone 'UTC')::date),
  request_count int not null default 0 check (request_count >= 0),
  updated_at timestamptz not null default now(),
  primary key (user_id, usage_date)
);

alter table public.ai_intake_usage enable row level security;
-- Zero client policies: accessed only by detect-category Edge Function via service_role.

create or replace function public.check_and_increment_ai_usage(
  p_user_id uuid,
  p_daily_limit int default 30
)
returns table (
  allowed boolean,
  used_today int,
  daily_limit int
)
language plpgsql
security definer
set search_path = public
as $$
declare
  v_today date := (now() at time zone 'UTC')::date;
  v_limit int := greatest(coalesce(p_daily_limit, 30), 1);
  v_row public.ai_intake_usage%rowtype;
begin
  if p_user_id is null then
    return query select false, 0, v_limit;
    return;
  end if;

  insert into public.ai_intake_usage (user_id, usage_date, request_count, updated_at)
  values (p_user_id, v_today, 0, now())
  on conflict (user_id, usage_date) do nothing;

  select * into v_row
  from public.ai_intake_usage
  where user_id = p_user_id and usage_date = v_today
  for update;

  if v_row.request_count >= v_limit then
    return query select false, v_row.request_count, v_limit;
    return;
  end if;

  update public.ai_intake_usage
  set request_count = request_count + 1,
      updated_at = now()
  where user_id = p_user_id and usage_date = v_today
  returning * into v_row;

  return query select true, v_row.request_count, v_limit;
end;
$$;

revoke all on function public.check_and_increment_ai_usage(uuid, int) from public, anon, authenticated;
grant execute on function public.check_and_increment_ai_usage(uuid, int) to service_role;

-- ----------------------------------------------------------------------------
-- 3. Reconcile Booking Integrity, Quote Submission/Approval & Nullable Checks
-- ----------------------------------------------------------------------------

-- Protect direct INSERTs on public.jobs from invalid budget/price/status tampering
create or replace function public.validate_job_insert_integrity()
returns trigger
language plpgsql
security definer
set search_path = public
as $$
declare
  jwt_role text := coalesce(auth.jwt() ->> 'role', current_setting('role', true));
begin
  if jwt_role != 'service_role' then
    if new.budget_rs is null or new.budget_rs <= 0 then
      raise exception 'Budget / price must be a positive amount.';
    end if;
    new.status := 'searching';
    new.provider_id := null;
    new.provider_phone := null;
    new.provider_name := null;
    new.accepted_offer_id := null;
    new.agreed_price_rs := 0;
    new.quoted_repair_price_rs := null;
    new.quote_approved_at := null;
    new.cancelled_by := null;
    new.cancellation_reason := null;
    new.cancelled_at := null;
    new.completed_at := null;
    new.status_updated_at := now();
  end if;
  return new;
end;
$$;

drop trigger if exists trg_validate_job_insert_integrity on public.jobs;
create trigger trg_validate_job_insert_integrity
  before insert on public.jobs
  for each row execute function public.validate_job_insert_integrity();

-- Harden lifecycle trigger: fix nullable status comparisons, protect quote columns & reject invalid prices
create or replace function public.enforce_job_lifecycle_integrity()
returns trigger
language plpgsql
security definer
set search_path = public
as $$
declare
  jwt_role text := coalesce(auth.jwt() ->> 'role', current_setting('role', true));
  caller_id uuid := auth.uid();
  old_s text := lower(coalesce(old.status, ''));
  new_s text := lower(coalesce(new.status, ''));
  transition_ok boolean := false;
begin
  if jwt_role = 'service_role' then
    new.status := new_s;
    new.status_updated_at := now();
    return new;
  end if;

  -- Immutable identity & pricing metadata columns on direct UPDATE
  new.id := old.id;
  new.customer_id := old.customer_id;
  new.client_request_id := old.client_request_id;
  new.booking_type := old.booking_type;
  new.diagnostic_fee_rs := old.diagnostic_fee_rs;

  -- Quote columns can ONLY change via submit_job_quote_atomic / approve_job_quote_atomic
  if new.quoted_repair_price_rs is distinct from old.quoted_repair_price_rs
     or new.quote_approved_at is distinct from old.quote_approved_at then
    if current_setting('homease.allow_quote_submission', true) is distinct from 'true'
       and current_setting('homease.allow_quote_approval', true) is distinct from 'true' then
      raise exception 'Repair quotes must be submitted and approved via authorized quote RPCs.';
    end if;
  end if;

  -- Assignment & price immutability outside atomic acceptance / quote approval RPCs
  if old_s != 'searching' then
    new.budget_rs := old.budget_rs;
    new.provider_id := old.provider_id;
    new.provider_phone := old.provider_phone;
    new.provider_name := old.provider_name;
    new.accepted_offer_id := old.accepted_offer_id;

    if new.agreed_price_rs is distinct from old.agreed_price_rs then
      if not (
        caller_id is not null
        and caller_id = old.customer_id
        and current_setting('homease.allow_quote_approval', true) = 'true'
      ) then
        raise exception 'Agreed price cannot be modified without customer quote approval.';
      end if;
    end if;
  end if;

  if new.agreed_price_rs is not null and new.agreed_price_rs < 0 then
    raise exception 'Agreed price cannot be negative.';
  end if;

  if new_s = old_s then
    return new;
  end if;

  -- Terminal states cannot transition
  if old_s in ('completed', 'cancelled') then
    raise exception 'Booking is already in terminal state: %', old_s;
  end if;

  -- Validate allowed state machine transitions + role authorization
  if old_s = 'searching' and new_s = 'accepted' then
    if current_setting('homease.allow_job_acceptance', true) is distinct from 'true' then
      raise exception 'Jobs must be accepted via atomic acceptance RPC.';
    end if;
    if new.provider_id is null or new.agreed_price_rs is null or new.agreed_price_rs <= 0 then
      raise exception 'Accepted job must have a valid provider and positive agreed price.';
    end if;
    transition_ok := true;
  elsif old_s = 'searching' and new_s = 'cancelled' then
    transition_ok := (caller_id is not null and caller_id = old.customer_id);
  elsif old_s = 'accepted' and new_s in ('on_the_way', 'arrived', 'in_progress') then
    transition_ok := (caller_id is not null and caller_id = old.provider_id);
  elsif old_s = 'on_the_way' and new_s = 'arrived' then
    transition_ok := (caller_id is not null and caller_id = old.provider_id);
  elsif old_s = 'arrived' and new_s = 'in_progress' then
    transition_ok := (caller_id is not null and caller_id = old.provider_id);
  elsif old_s = 'in_progress' and new_s = 'awaiting_customer_confirmation' then
    transition_ok := (caller_id is not null and caller_id = old.provider_id);
  elsif old_s = 'awaiting_customer_confirmation' and new_s = 'completed' then
    transition_ok := (caller_id is not null and caller_id = old.customer_id);
  elsif new_s = 'cancelled' then
    transition_ok := (
      caller_id is not null
      and (caller_id = old.customer_id or caller_id = old.provider_id)
    );
  end if;

  if not transition_ok then
    raise exception 'Unauthorized or invalid booking transition: % -> %', old_s, new_s;
  end if;

  new.status := new_s;
  new.status_updated_at := now();
  if new_s = 'completed' then
    new.completed_at := coalesce(new.completed_at, now());
  elsif new_s = 'cancelled' then
    new.cancelled_at := coalesce(new.cancelled_at, now());
    if new.cancelled_by is null then
      new.cancelled_by := case when caller_id = old.provider_id then 'provider' else 'customer' end;
    end if;
  end if;

  return new;
end;
$$;

-- A) Reconciled accept_job_offer_atomic (eligibility, null-safe status checks, positive price, no duplicate assignment)
create or replace function public.accept_job_offer_atomic(
  p_job_id uuid,
  p_offer_id uuid,
  p_provider_id uuid default null,
  p_provider_phone text default null,
  p_provider_name text default null,
  p_agreed_price_rs int default null
)
returns boolean
language plpgsql
security definer
set search_path = public
as $$
declare
  v_caller uuid := auth.uid();
  v_job public.jobs%rowtype;
  v_offer public.job_offers%rowtype;
  v_provider public.service_providers%rowtype;
  v_authoritative_price int;
begin
  if v_caller is null then
    raise exception 'Authentication required';
  end if;
  if p_job_id is null or p_offer_id is null then
    raise exception 'Invalid job or offer identifier';
  end if;

  -- Lock job row first (consistent lock ordering prevents deadlocks & racing acceptances)
  select * into v_job
  from public.jobs
  where id = p_job_id
  for update;

  if not found then
    return false;
  end if;

  if v_job.customer_id is distinct from v_caller then
    raise exception 'Only the booking customer can accept an offer';
  end if;

  if coalesce(lower(v_job.status), '') != 'searching' or v_job.provider_id is not null then
    return false;
  end if;

  -- Lock chosen offer row and confirm it belongs to this job & is still pending
  select * into v_offer
  from public.job_offers
  where id = p_offer_id
    and job_id = p_job_id
  for update;

  if not found or coalesce(lower(v_offer.status), '') != 'pending' then
    return false;
  end if;

  if v_offer.provider_id is not distinct from v_job.customer_id then
    raise exception 'Cannot accept your own offer';
  end if;

  -- Confirm provider is still approved and eligible for this vertical
  select * into v_provider
  from public.service_providers sp
  where sp.id = v_offer.provider_id
    and coalesce(lower(sp.status), '') = 'approved';

  if not found then
    raise exception 'Selected provider is no longer approved';
  end if;

  if not exists (
    select 1 from unnest(coalesce(v_provider.service_categories, array[]::text[])) sc
    where public.normalize_category_id(sc) = public.normalize_category_id(v_job.category_id)
       or public.normalize_category_id(sc) = public.normalize_category_id(v_job.category)
  ) then
    raise exception 'Selected provider is not eligible for this service vertical';
  end if;

  -- Derive price strictly from the database offer record (never trust client value)
  v_authoritative_price := coalesce(
    case when v_offer.counter_price_rs is not null and v_offer.counter_price_rs > 0 then v_offer.counter_price_rs end,
    case when v_offer.offer_price_rs is not null and v_offer.offer_price_rs > 0 then v_offer.offer_price_rs end
  );
  if v_authoritative_price is null or v_authoritative_price <= 0 then
    raise exception 'Invalid offer price';
  end if;

  perform set_config('homease.allow_job_acceptance', 'true', true);

  update public.jobs
  set status = 'accepted',
      provider_id = v_provider.id,
      provider_phone = v_provider.phone,
      provider_name = v_provider.full_name,
      agreed_price_rs = v_authoritative_price,
      accepted_offer_id = v_offer.id,
      status_updated_at = now()
  where id = p_job_id
    and coalesce(lower(status), '') = 'searching'
    and provider_id is null;

  if not found then
    return false;
  end if;

  update public.job_offers
  set status = 'accepted', updated_at = now()
  where id = v_offer.id;

  update public.job_offers
  set status = 'rejected', updated_at = now()
  where job_id = p_job_id
    and id != v_offer.id
    and coalesce(lower(status), '') = 'pending';

  return true;
end;
$$;

revoke all on function public.accept_job_offer_atomic(uuid, uuid, uuid, text, text, int) from public, anon;
grant execute on function public.accept_job_offer_atomic(uuid, uuid, uuid, text, text, int) to authenticated, service_role;

-- B) Reconciled accept_job_direct_atomic (positive budget validation & null-safe status checks)
create or replace function public.accept_job_direct_atomic(
  p_job_id uuid
)
returns boolean
language plpgsql
security definer
set search_path = public
as $$
declare
  v_caller uuid := auth.uid();
  v_job public.jobs%rowtype;
  v_provider public.service_providers%rowtype;
begin
  if v_caller is null then
    raise exception 'Authentication required';
  end if;
  if p_job_id is null then
    raise exception 'Invalid job identifier';
  end if;

  select * into v_provider
  from public.service_providers
  where id = v_caller
    and coalesce(lower(status), '') = 'approved';

  if not found then
    raise exception 'Only approved providers can accept jobs';
  end if;

  select * into v_job
  from public.jobs
  where id = p_job_id
  for update;

  if not found
     or coalesce(lower(v_job.status), '') != 'searching'
     or v_job.provider_id is not null then
    return false;
  end if;

  if v_job.customer_id is not distinct from v_caller then
    raise exception 'Cannot accept your own booking';
  end if;

  if v_job.budget_rs is null or v_job.budget_rs <= 0 then
    raise exception 'Job does not have a valid positive price';
  end if;

  if not exists (
    select 1 from unnest(coalesce(v_provider.service_categories, array[]::text[])) sc
    where public.normalize_category_id(sc) = public.normalize_category_id(v_job.category_id)
       or public.normalize_category_id(sc) = public.normalize_category_id(v_job.category)
  ) then
    raise exception 'Provider is not registered for this service vertical';
  end if;

  perform set_config('homease.allow_job_acceptance', 'true', true);

  update public.jobs
  set status = 'accepted',
      provider_id = v_provider.id,
      provider_phone = v_provider.phone,
      provider_name = v_provider.full_name,
      agreed_price_rs = v_job.budget_rs,
      status_updated_at = now()
  where id = p_job_id
    and coalesce(lower(status), '') = 'searching'
    and provider_id is null;

  if not found then
    return false;
  end if;

  update public.job_offers
  set status = 'rejected', updated_at = now()
  where job_id = p_job_id
    and coalesce(lower(status), '') = 'pending';

  return true;
end;
$$;

revoke all on function public.accept_job_direct_atomic(uuid) from public, anon;
grant execute on function public.accept_job_direct_atomic(uuid) to authenticated, service_role;

-- C) Secure submit_job_quote_atomic (only assigned provider while on-site can submit a repair quote)
create or replace function public.submit_job_quote_atomic(
  p_job_id uuid,
  p_quoted_repair_price_rs int
)
returns boolean
language plpgsql
security definer
set search_path = public
as $$
declare
  v_caller uuid := auth.uid();
  v_job public.jobs%rowtype;
begin
  if v_caller is null then
    raise exception 'Authentication required';
  end if;
  if p_job_id is null then
    raise exception 'Invalid job identifier';
  end if;
  if p_quoted_repair_price_rs is null or p_quoted_repair_price_rs <= 0 or p_quoted_repair_price_rs > 1000000 then
    raise exception 'Repair quote amount must be positive and within allowed bounds';
  end if;

  select * into v_job
  from public.jobs
  where id = p_job_id
  for update;

  if not found or v_job.provider_id is distinct from v_caller then
    raise exception 'Only the assigned provider can submit a repair quote';
  end if;

  if coalesce(lower(v_job.status), '') not in ('arrived', 'in_progress') then
    raise exception 'Repair quote can only be submitted while on site';
  end if;

  if v_job.quote_approved_at is not null then
    raise exception 'Repair quote has already been approved by the customer';
  end if;

  perform set_config('homease.allow_quote_submission', 'true', true);

  update public.jobs
  set quoted_repair_price_rs = p_quoted_repair_price_rs,
      quote_approved_at = null,
      status_updated_at = now()
  where id = p_job_id;

  return true;
end;
$$;

revoke all on function public.submit_job_quote_atomic(uuid, int) from public, anon;
grant execute on function public.submit_job_quote_atomic(uuid, int) to authenticated, service_role;

-- D) Fixed approve_job_quote_atomic:
--    Approval CANNOT occur unless a valid provider-submitted quote already exists.
--    Always sets agreed_price_rs strictly from the authoritative stored quoted_repair_price_rs.
create or replace function public.approve_job_quote_atomic(
  p_job_id uuid,
  p_approved_price_rs int default null
)
returns boolean
language plpgsql
security definer
set search_path = public
as $$
declare
  v_caller uuid := auth.uid();
  v_job public.jobs%rowtype;
  v_authoritative_quote int;
begin
  if v_caller is null then
    raise exception 'Authentication required';
  end if;
  if p_job_id is null then
    raise exception 'Invalid job identifier';
  end if;

  select * into v_job
  from public.jobs
  where id = p_job_id
  for update;

  if not found or v_job.customer_id is distinct from v_caller then
    raise exception 'Only the booking customer can approve a repair quote';
  end if;

  if v_job.provider_id is null then
    raise exception 'Cannot approve a quote before a provider is assigned';
  end if;

  if coalesce(lower(v_job.status), '') not in ('arrived', 'in_progress') then
    raise exception 'Quote can only be approved while provider is on site';
  end if;

  -- Require an existing positive provider-submitted quote (never trust client-supplied price)
  v_authoritative_quote := v_job.quoted_repair_price_rs;
  if v_authoritative_quote is null or v_authoritative_quote <= 0 then
    raise exception 'No valid provider-submitted repair quote exists for this booking';
  end if;

  if v_job.quote_approved_at is not null then
    raise exception 'Repair quote has already been approved';
  end if;

  if p_approved_price_rs is not null and p_approved_price_rs is distinct from v_authoritative_quote then
    raise exception 'Approved amount does not match the provider-submitted quote';
  end if;

  perform set_config('homease.allow_quote_approval', 'true', true);

  update public.jobs
  set agreed_price_rs = v_authoritative_quote,
      quote_approved_at = now(),
      status_updated_at = now()
  where id = p_job_id;

  return true;
end;
$$;

revoke all on function public.approve_job_quote_atomic(uuid, int) from public, anon;
grant execute on function public.approve_job_quote_atomic(uuid, int) to authenticated, service_role;
