-- ============================================================================
-- HomEase — Phase 5.1: Critical Release Hardening (Non-Destructive)
-- Migration: 20261219_phase5_1_release_hardening.sql
--
-- Addresses independent security & concurrency audit findings:
--   1. Lock selected service_providers row & re-evaluate eligibility/conflicts inside
--      accept_job_offer_atomic and accept_job_direct_atomic to serialize same-provider
--      assignments across different jobs.
--   2. Eliminate direct REST INSERT/UPDATE bypasses on public.job_offers; route all
--      offer creation, update, withdrawal, rejection & acceptance through RPCs with
--      authoritative identity/rating/distance derivation & price/version check.
--   3. Atomic claim_notification_event_atomic preventing retry claim races.
--   4. Restrict unassigned providers from reading raw public.jobs (REST & Realtime),
--      exposing only redacted dispatch fields via public.open_job_broadcasts and
--      get_eligible_jobs_for_provider until formal assignment.
-- ============================================================================

-- ----------------------------------------------------------------------------
-- 1. Job Offer Versioning & Strict RPC-Only Mutation Enforcement
-- ----------------------------------------------------------------------------
alter table public.job_offers add column if not exists version int not null default 1;

-- Drop direct client INSERT / UPDATE policies on job_offers (use RPCs only)
drop policy if exists "Approved providers can submit job offers" on public.job_offers;
drop policy if exists "Authorized participants can update job offers" on public.job_offers;
drop policy if exists "Allow reading job offers" on public.job_offers;
drop policy if exists "Allow inserting job offers" on public.job_offers;
drop policy if exists "Allow updating job offers" on public.job_offers;
drop policy if exists "Customers can update offer status" on public.job_offers;
drop policy if exists "Providers can insert offers on open jobs" on public.job_offers;
drop policy if exists "Providers can update own pending offers" on public.job_offers;

-- Defense-in-depth trigger blocking any non-RPC mutation on job_offers
create or replace function public.enforce_job_offers_rpc_only()
returns trigger
language plpgsql
security definer
set search_path = public
as $$
declare
  jwt_role text := coalesce(auth.jwt() ->> 'role', current_setting('role', true));
begin
  if jwt_role != 'service_role'
     and current_setting('homease.allow_offer_mutation', true) is distinct from 'true' then
    raise exception 'Job offers must be submitted, revised, withdrawn, or accepted via authorized RPCs.';
  end if;
  return new;
end;
$$;

drop trigger if exists trg_enforce_job_offers_rpc_only on public.job_offers;
create trigger trg_enforce_job_offers_rpc_only
  before insert or update on public.job_offers
  for each row execute function public.enforce_job_offers_rpc_only();

-- Reconcile submit_job_offer_atomic: sets homease.allow_offer_mutation & increments version
create or replace function public.submit_job_offer_atomic(
  p_job_id uuid,
  p_offer_price_rs int,
  p_offer_note text default null,
  p_proposed_availability text default null
)
returns uuid
language plpgsql
security definer
set search_path = public
as $$
declare
  v_caller uuid := auth.uid();
  v_provider public.service_providers%rowtype;
  v_job public.jobs%rowtype;
  v_elig record;
  v_offer_id uuid;
  v_is_same boolean;
  v_clean_note text := nullif(left(trim(coalesce(p_offer_note, '')), 240), '');
  v_clean_avail text := nullif(left(trim(coalesce(p_proposed_availability, '')), 80), '');
begin
  if v_caller is null then
    raise exception 'Authentication required';
  end if;
  if p_job_id is null then
    raise exception 'Invalid job identifier';
  end if;
  if p_offer_price_rs is null or p_offer_price_rs <= 0 or p_offer_price_rs > 1000000 then
    raise exception 'Offer price must be positive and within allowed bounds';
  end if;

  -- Lock job -> provider cleanly
  select * into v_job from public.jobs where id = p_job_id for update;
  if not found or lower(coalesce(v_job.status, '')) != 'searching' or v_job.provider_id is not null then
    raise exception 'Job is no longer open for offers';
  end if;

  select * into v_provider from public.service_providers where id = v_caller for update;
  if not found or lower(coalesce(v_provider.status, '')) != 'approved' then
    raise exception 'Only approved providers can submit offers';
  end if;

  select * into v_elig
  from public.evaluate_provider_job_eligibility(v_caller, p_job_id, false, true, 40.0)
  limit 1;

  if not coalesce(v_elig.eligible, false) then
    raise exception 'Provider is not eligible for this request (%)', coalesce(v_elig.reason, 'ineligible');
  end if;

  v_is_same := (p_offer_price_rs = v_job.budget_rs);
  perform set_config('homease.allow_offer_mutation', 'true', true);

  select id into v_offer_id
  from public.job_offers
  where job_id = p_job_id
    and provider_id = v_caller
    and lower(coalesce(status, 'pending')) = 'pending'
  for update;

  if found then
    update public.job_offers
    set provider_phone = v_provider.phone,
        provider_name = v_provider.full_name,
        offer_price_rs = p_offer_price_rs,
        counter_price_rs = p_offer_price_rs,
        distance_km = v_elig.distance_km,
        proximity_source = v_elig.proximity_source,
        provider_rating = coalesce(v_provider.avg_rating, 0),
        offer_note = v_clean_note,
        proposed_availability = v_clean_avail,
        is_same_price = v_is_same,
        version = coalesce(version, 1) + 1,
        updated_at = now()
    where id = v_offer_id;
    return v_offer_id;
  end if;

  insert into public.job_offers (
    job_id,
    provider_id,
    provider_phone,
    provider_name,
    offer_price_rs,
    counter_price_rs,
    distance_km,
    proximity_source,
    provider_rating,
    offer_note,
    proposed_availability,
    is_same_price,
    version,
    status
  ) values (
    p_job_id,
    v_provider.id,
    v_provider.phone,
    v_provider.full_name,
    p_offer_price_rs,
    p_offer_price_rs,
    v_elig.distance_km,
    v_elig.proximity_source,
    coalesce(v_provider.avg_rating, 0),
    v_clean_note,
    v_clean_avail,
    v_is_same,
    1,
    'pending'
  )
  returning id into v_offer_id;

  return v_offer_id;
end;
$$;

revoke all on function public.submit_job_offer_atomic(uuid, int, text, text) from public, anon;
grant execute on function public.submit_job_offer_atomic(uuid, int, text, text) to authenticated, service_role;

-- Provider withdraw pending offer RPC
create or replace function public.withdraw_job_offer_atomic(
  p_offer_id uuid
)
returns boolean
language plpgsql
security definer
set search_path = public
as $$
declare
  v_caller uuid := auth.uid();
  v_offer public.job_offers%rowtype;
begin
  if v_caller is null then
    raise exception 'Authentication required';
  end if;
  if p_offer_id is null then
    raise exception 'Invalid offer identifier';
  end if;

  select * into v_offer from public.job_offers where id = p_offer_id for update;
  if not found or v_offer.provider_id is distinct from v_caller then
    raise exception 'Not authorized to withdraw this offer';
  end if;
  if lower(coalesce(v_offer.status, '')) != 'pending' then
    return false;
  end if;

  perform set_config('homease.allow_offer_mutation', 'true', true);
  update public.job_offers
  set status = 'withdrawn',
      version = coalesce(version, 1) + 1,
      updated_at = now()
  where id = p_offer_id;

  return true;
end;
$$;

revoke all on function public.withdraw_job_offer_atomic(uuid) from public, anon;
grant execute on function public.withdraw_job_offer_atomic(uuid) to authenticated, service_role;

-- Customer reject single pending offer RPC
create or replace function public.reject_job_offer_atomic(
  p_offer_id uuid
)
returns boolean
language plpgsql
security definer
set search_path = public
as $$
declare
  v_caller uuid := auth.uid();
  v_offer public.job_offers%rowtype;
  v_job public.jobs%rowtype;
begin
  if v_caller is null then
    raise exception 'Authentication required';
  end if;
  if p_offer_id is null then
    raise exception 'Invalid offer identifier';
  end if;

  select * into v_offer from public.job_offers where id = p_offer_id for update;
  if not found then
    return false;
  end if;

  select * into v_job from public.jobs where id = v_offer.job_id for update;
  if not found or v_job.customer_id is distinct from v_caller then
    raise exception 'Only the booking customer can decline an offer';
  end if;

  if lower(coalesce(v_offer.status, '')) != 'pending' then
    return false;
  end if;

  perform set_config('homease.allow_offer_mutation', 'true', true);
  update public.job_offers
  set status = 'rejected',
      version = coalesce(version, 1) + 1,
      updated_at = now()
  where id = p_offer_id;

  return true;
end;
$$;

revoke all on function public.reject_job_offer_atomic(uuid) from public, anon;
grant execute on function public.reject_job_offer_atomic(uuid) to authenticated, service_role;

-- ----------------------------------------------------------------------------
-- 2. Serialize Cross-Job Provider Assignments, Re-Evaluate Eligibility & Price/Version
-- ----------------------------------------------------------------------------
drop function if exists public.accept_job_offer_atomic(uuid, uuid, uuid, text, text, int);

create or replace function public.accept_job_offer_atomic(
  p_job_id uuid,
  p_offer_id uuid,
  p_provider_id uuid default null,
  p_provider_phone text default null,
  p_provider_name text default null,
  p_agreed_price_rs int default null,
  p_expected_version int default null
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
  v_elig record;
  v_authoritative_price int;
begin
  if v_caller is null then
    raise exception 'Authentication required';
  end if;
  if p_job_id is null or p_offer_id is null then
    raise exception 'Invalid job or offer identifier';
  end if;

  -- Canonical lock order: jobs -> job_offers -> service_providers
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

  select * into v_offer
  from public.job_offers
  where id = p_offer_id
    and job_id = p_job_id
  for update;

  if not found or coalesce(lower(v_offer.status), '') != 'pending' then
    return false;
  end if;

  if v_offer.provider_id is null or v_offer.provider_id is not distinct from v_job.customer_id then
    raise exception 'Invalid provider on offer';
  end if;

  v_authoritative_price := coalesce(
    case when v_offer.counter_price_rs is not null and v_offer.counter_price_rs > 0 then v_offer.counter_price_rs end,
    case when v_offer.offer_price_rs is not null and v_offer.offer_price_rs > 0 then v_offer.offer_price_rs end
  );
  if v_authoritative_price is null or v_authoritative_price <= 0 then
    raise exception 'Invalid offer price';
  end if;

  -- Reject stale confirmation if provider edited price/terms after customer loaded offer
  if p_agreed_price_rs is not null and p_agreed_price_rs is distinct from v_authoritative_price then
    raise exception 'Offer price changed to Rs % while reviewing. Refresh to confirm the latest offer.', v_authoritative_price;
  end if;

  if p_expected_version is not null and p_expected_version is distinct from coalesce(v_offer.version, 1) then
    raise exception 'Offer was updated while reviewing. Please review the latest offer terms.';
  end if;

  -- Lock provider row to serialize concurrent assignments for the same provider across different jobs
  select * into v_provider
  from public.service_providers sp
  where sp.id = v_offer.provider_id
  for update;

  if not found or coalesce(lower(v_provider.status), '') != 'approved' then
    raise exception 'Selected provider is no longer approved';
  end if;

  -- Re-evaluate full eligibility & active booking conflicts right before assignment
  select * into v_elig
  from public.evaluate_provider_job_eligibility(v_provider.id, p_job_id, false, true, 40.0)
  limit 1;

  if not coalesce(v_elig.eligible, false) then
    raise exception 'Selected technician is no longer available for this visit (%)', coalesce(v_elig.reason, 'ineligible');
  end if;

  perform set_config('homease.allow_job_acceptance', 'true', true);
  perform set_config('homease.allow_offer_mutation', 'true', true);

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
  set status = 'accepted',
      version = coalesce(version, 1) + 1,
      updated_at = now()
  where id = v_offer.id;

  update public.job_offers
  set status = 'rejected',
      version = coalesce(version, 1) + 1,
      updated_at = now()
  where job_id = p_job_id
    and id != v_offer.id
    and coalesce(lower(status), '') = 'pending';

  return true;
end;
$$;

revoke all on function public.accept_job_offer_atomic(uuid, uuid, uuid, text, text, int, int) from public, anon;
grant execute on function public.accept_job_offer_atomic(uuid, uuid, uuid, text, text, int, int) to authenticated, service_role;

-- Update accept_job_direct_atomic with identical jobs -> service_providers lock order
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
  v_elig record;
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

  if not found
     or coalesce(lower(v_job.status), '') != 'searching'
     or v_job.provider_id is not null then
    return false;
  end if;

  if lower(coalesce(v_job.dispatch_mode, 'compare_offers')) != 'fastest_available' then
    raise exception 'This request is in Compare Offers mode; submit an offer for the customer to choose.';
  end if;

  if v_job.budget_rs is null or v_job.budget_rs <= 0 then
    raise exception 'Job does not have a valid positive price';
  end if;

  -- Lock provider row to serialize concurrent direct/offer assignments across jobs
  select * into v_provider
  from public.service_providers
  where id = v_caller
  for update;

  if not found or coalesce(lower(v_provider.status), '') != 'approved' then
    raise exception 'Only approved providers can accept jobs';
  end if;

  select * into v_elig
  from public.evaluate_provider_job_eligibility(v_caller, p_job_id, false, true, 40.0)
  limit 1;

  if not coalesce(v_elig.eligible, false) then
    raise exception 'Provider is not eligible for direct acceptance (%)', coalesce(v_elig.reason, 'ineligible');
  end if;

  perform set_config('homease.allow_job_acceptance', 'true', true);
  perform set_config('homease.allow_offer_mutation', 'true', true);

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
  set status = 'rejected',
      version = coalesce(version, 1) + 1,
      updated_at = now()
  where job_id = p_job_id
    and coalesce(lower(status), '') = 'pending';

  return true;
end;
$$;

revoke all on function public.accept_job_direct_atomic(uuid) from public, anon;
grant execute on function public.accept_job_direct_atomic(uuid) to authenticated, service_role;

-- ----------------------------------------------------------------------------
-- 3. Atomic Notification Retry Claiming (Zero Race Between Competing Workers)
-- ----------------------------------------------------------------------------
create or replace function public.claim_notification_event_atomic(
  p_dedupe_key text,
  p_event_type text,
  p_job_id uuid,
  p_max_attempts int default 3
)
returns table (
  claimed boolean,
  status text,
  attempts int
)
language plpgsql
security definer
set search_path = public
as $$
declare
  v_now timestamptz := now();
  v_row public.notification_events%rowtype;
  v_inserted_id uuid;
  v_max int := greatest(coalesce(p_max_attempts, 3), 1);
begin
  if p_dedupe_key is null or trim(p_dedupe_key) = '' then
    return query select false, 'invalid', 0;
    return;
  end if;

  insert into public.notification_events (dedupe_key, event_type, job_id, status, attempts, updated_at)
  values (p_dedupe_key, p_event_type, p_job_id, 'pending', 1, v_now)
  on conflict (dedupe_key) do nothing
  returning id into v_inserted_id;

  if v_inserted_id is not null then
    return query select true, 'pending'::text, 1;
    return;
  end if;

  select * into v_row
  from public.notification_events ne
  where ne.dedupe_key = p_dedupe_key
  for update;

  if not found then
    return query select false, 'missing'::text, 0;
    return;
  end if;

  if lower(coalesce(v_row.status, '')) = 'sent' then
    return query select false, 'sent'::text, coalesce(v_row.attempts, 1);
    return;
  end if;

  if (
       lower(coalesce(v_row.status, '')) in ('failed', 'partial_failed')
       or (lower(coalesce(v_row.status, '')) = 'pending' and v_row.updated_at < (v_now - interval '60 seconds'))
     )
     and coalesce(v_row.attempts, 1) < v_max then
    update public.notification_events ne
    set status = 'pending',
        attempts = coalesce(v_row.attempts, 1) + 1,
        updated_at = v_now
    where ne.id = v_row.id
    returning * into v_row;

    return query select true, v_row.status, v_row.attempts;
    return;
  end if;

  return query select false, coalesce(v_row.status, 'pending'), coalesce(v_row.attempts, 1);
end;
$$;

revoke all on function public.claim_notification_event_atomic(text, text, uuid, int) from public, anon, authenticated;
grant execute on function public.claim_notification_event_atomic(text, text, uuid, int) to service_role;

-- ----------------------------------------------------------------------------
-- 4. Customer Privacy Protection Pre-Assignment (REST, RPC & Realtime)
-- ----------------------------------------------------------------------------

-- Remove raw open-job SELECT policy on public.jobs so unassigned providers CANNOT read
-- customer phone, full_address, exact coordinates, or household history before assignment.
drop policy if exists "Providers can view open jobs in their category" on public.jobs;
drop policy if exists "Providers can view eligible open jobs" on public.jobs;

-- Dedicated redacted broadcast table for Realtime & pre-assignment dispatch
create table if not exists public.open_job_broadcasts (
  job_id uuid primary key references public.jobs(id) on delete cascade,
  category text not null,
  category_id text not null,
  service_title text not null,
  summary_scope text not null default '',
  city_area text not null,
  approx_lat double precision,
  approx_lng double precision,
  budget_rs int not null,
  booking_type text not null default 'custom_quote',
  diagnostic_fee_rs int not null default 0,
  urgency text not null default 'standard',
  preferred_schedule text,
  requested_date date,
  preferred_time_window text,
  schedule_flexibility text,
  asset_label text,
  dispatch_mode text not null default 'compare_offers',
  is_safety_sensitive boolean not null default false,
  is_recurring_hint boolean not null default false,
  created_at timestamptz not null default now()
);

alter table public.open_job_broadcasts enable row level security;

drop policy if exists "Eligible providers view redacted open jobs" on public.open_job_broadcasts;
create policy "Eligible providers view redacted open jobs"
  on public.open_job_broadcasts for select
  to authenticated
  using (
    public.is_provider_eligible_for_job(auth.uid(), job_id, false)
    or public.is_active_admin()
  );

create or replace function public.sanitize_scope_text(raw_text text)
returns text
language sql
immutable
as $$
  select left(
    trim(
      regexp_replace(
        coalesce(raw_text, ''),
        '(\+?\d[\d\s\-]{7,}\d)',
        '[contact hidden]',
        'g'
      )
    ),
    200
  );
$$;

create or replace function public.sync_open_job_broadcasts()
returns trigger
language plpgsql
security definer
set search_path = public
as $$
begin
  if tg_op = 'DELETE' then
    delete from public.open_job_broadcasts where job_id = old.id;
    return old;
  end if;

  if lower(coalesce(new.status, '')) = 'searching' and new.provider_id is null then
    insert into public.open_job_broadcasts (
      job_id,
      category,
      category_id,
      service_title,
      summary_scope,
      city_area,
      approx_lat,
      approx_lng,
      budget_rs,
      booking_type,
      diagnostic_fee_rs,
      urgency,
      preferred_schedule,
      requested_date,
      preferred_time_window,
      schedule_flexibility,
      asset_label,
      dispatch_mode,
      is_safety_sensitive,
      is_recurring_hint,
      created_at
    ) values (
      new.id,
      new.category,
      new.category_id,
      new.service_title,
      public.sanitize_scope_text(new.description),
      new.city_area,
      case when new.lat is not null then round(new.lat::numeric, 2)::double precision else null end,
      case when new.lng is not null then round(new.lng::numeric, 2)::double precision else null end,
      new.budget_rs,
      coalesce(new.booking_type, 'custom_quote'),
      coalesce(new.diagnostic_fee_rs, 0),
      coalesce(new.urgency, 'standard'),
      new.preferred_schedule,
      new.requested_date,
      new.preferred_time_window,
      new.schedule_flexibility,
      nullif(left(trim(coalesce(new.asset_name, '')), 60), ''),
      coalesce(new.dispatch_mode, 'compare_offers'),
      coalesce(new.is_safety_sensitive, false),
      (new.related_prior_job_id is not null or nullif(trim(coalesce(new.prior_service_context, '')), '') is not null),
      new.created_at
    )
    on conflict (job_id) do update set
      category = excluded.category,
      category_id = excluded.category_id,
      service_title = excluded.service_title,
      summary_scope = excluded.summary_scope,
      city_area = excluded.city_area,
      approx_lat = excluded.approx_lat,
      approx_lng = excluded.approx_lng,
      budget_rs = excluded.budget_rs,
      booking_type = excluded.booking_type,
      diagnostic_fee_rs = excluded.diagnostic_fee_rs,
      urgency = excluded.urgency,
      preferred_schedule = excluded.preferred_schedule,
      requested_date = excluded.requested_date,
      preferred_time_window = excluded.preferred_time_window,
      schedule_flexibility = excluded.schedule_flexibility,
      asset_label = excluded.asset_label,
      dispatch_mode = excluded.dispatch_mode,
      is_safety_sensitive = excluded.is_safety_sensitive,
      is_recurring_hint = excluded.is_recurring_hint;
  else
    delete from public.open_job_broadcasts where job_id = new.id;
  end if;

  return new;
end;
$$;

drop trigger if exists trg_sync_open_job_broadcasts on public.jobs;
create trigger trg_sync_open_job_broadcasts
  after insert or update or delete on public.jobs
  for each row execute function public.sync_open_job_broadcasts();

-- Backfill any existing searching unassigned jobs into open_job_broadcasts cleanly
insert into public.open_job_broadcasts (
  job_id, category, category_id, service_title, summary_scope, city_area,
  approx_lat, approx_lng, budget_rs, booking_type, diagnostic_fee_rs,
  urgency, preferred_schedule, requested_date, preferred_time_window,
  schedule_flexibility, asset_label, dispatch_mode, is_safety_sensitive,
  is_recurring_hint, created_at
)
select
  j.id, j.category, j.category_id, j.service_title,
  public.sanitize_scope_text(j.description),
  j.city_area,
  case when j.lat is not null then round(j.lat::numeric, 2)::double precision else null end,
  case when j.lng is not null then round(j.lng::numeric, 2)::double precision else null end,
  j.budget_rs,
  coalesce(j.booking_type, 'custom_quote'),
  coalesce(j.diagnostic_fee_rs, 0),
  coalesce(j.urgency, 'standard'),
  j.preferred_schedule,
  j.requested_date,
  j.preferred_time_window,
  j.schedule_flexibility,
  nullif(left(trim(coalesce(j.asset_name, '')), 60), ''),
  coalesce(j.dispatch_mode, 'compare_offers'),
  coalesce(j.is_safety_sensitive, false),
  (j.related_prior_job_id is not null or nullif(trim(coalesce(j.prior_service_context, '')), '') is not null),
  j.created_at
from public.jobs j
where lower(coalesce(j.status, '')) = 'searching'
  and j.provider_id is null
on conflict (job_id) do nothing;

-- Enable Supabase Realtime replication on open_job_broadcasts safely
do $$
begin
  if not exists (
    select 1 from pg_publication_tables
    where pubname = 'supabase_realtime'
      and schemaname = 'public'
      and tablename = 'open_job_broadcasts'
  ) then
    alter publication supabase_realtime add table public.open_job_broadcasts;
  end if;
end $$;

-- Redact customer PII & household history from get_eligible_jobs_for_provider pre-assignment
create or replace function public.get_eligible_jobs_for_provider(
  p_category text default null
)
returns table (
  id uuid,
  customer_id uuid,
  customer_phone text,
  customer_name text,
  category text,
  category_id text,
  service_title text,
  description text,
  city_area text,
  full_address text,
  budget_rs int,
  agreed_price_rs int,
  status text,
  booking_type text,
  diagnostic_fee_rs int,
  urgency text,
  preferred_schedule text,
  requested_date date,
  preferred_time_window text,
  schedule_flexibility text,
  asset_name text,
  dispatch_mode text,
  is_safety_sensitive boolean,
  related_prior_job_id uuid,
  prior_service_context text,
  lat double precision,
  lng double precision,
  created_at timestamptz,
  distance_km double precision,
  proximity_source text
)
language sql
stable
security definer
set search_path = public
as $$
  select
    j.id,
    null::uuid as customer_id,
    ''::text as customer_phone,
    'Customer'::text as customer_name,
    j.category,
    j.category_id,
    j.service_title,
    public.sanitize_scope_text(j.description) as description,
    j.city_area,
    j.city_area as full_address,
    j.budget_rs,
    0::int as agreed_price_rs,
    j.status,
    j.booking_type,
    j.diagnostic_fee_rs,
    j.urgency,
    j.preferred_schedule,
    j.requested_date,
    j.preferred_time_window,
    j.schedule_flexibility,
    nullif(left(trim(coalesce(j.asset_name, '')), 60), '') as asset_name,
    j.dispatch_mode,
    j.is_safety_sensitive,
    null::uuid as related_prior_job_id,
    case
      when j.related_prior_job_id is not null or nullif(trim(coalesce(j.prior_service_context, '')), '') is not null
      then 'Repeat visit on equipment (full history unlocked upon assignment)'
      else null
    end as prior_service_context,
    null::double precision as lat,
    null::double precision as lng,
    j.created_at,
    elig.distance_km,
    elig.proximity_source
  from public.jobs j
  cross join lateral public.evaluate_provider_job_eligibility(auth.uid(), j.id, false, true, 40.0) elig
  where auth.uid() is not null
    and elig.eligible = true
    and (
      p_category is null
      or trim(p_category) = ''
      or lower(trim(p_category)) = 'all'
      or public.normalize_category_id(j.category_id) = public.normalize_category_id(p_category)
      or public.normalize_category_id(j.category) = public.normalize_category_id(p_category)
    )
  order by
    case when elig.proximity_source = 'gps' then 0 else 1 end asc,
    coalesce(elig.distance_km, 9999.0) asc,
    j.created_at desc
  limit 40;
$$;

revoke all on function public.get_eligible_jobs_for_provider(text) from public, anon;
grant execute on function public.get_eligible_jobs_for_provider(text) to authenticated, service_role;

-- ----------------------------------------------------------------------------
-- 5. Stale Unscheduled Booking Guard in Conflict Evaluation
-- Prevents legacy unclosed 'accepted' bookings from >24h ago (with NULL requested_date)
-- or past-dated accepted bookings from permanently ghost-locking active providers.
-- ----------------------------------------------------------------------------
create or replace function public.evaluate_provider_job_eligibility(
  p_provider_id uuid,
  p_job_id uuid,
  p_require_online boolean default false,
  p_check_conflict boolean default true,
  p_max_ceiling_km double precision default 40.0
)
returns table (
  eligible boolean,
  reason text,
  distance_km double precision,
  proximity_source text
)
language plpgsql
stable
security definer
set search_path = public
as $$
declare
  v_provider public.service_providers%rowtype;
  v_job public.jobs%rowtype;
  v_effective_radius double precision;
  v_gps_fresh boolean;
  v_dist double precision;
  v_prov_area text;
  v_job_area text;
  v_prov_win text;
  v_job_win text;
  v_has_conflict boolean := false;
begin
  if p_provider_id is null or p_job_id is null then
    return query select false, 'invalid_parameters', null::double precision, 'none';
    return;
  end if;

  select * into v_provider from public.service_providers where id = p_provider_id;
  if not found or lower(coalesce(v_provider.status, '')) != 'approved' then
    return query select false, 'provider_not_approved', null::double precision, 'none';
    return;
  end if;

  if p_require_online and not coalesce(v_provider.is_online, false) then
    return query select false, 'provider_offline', null::double precision, 'none';
    return;
  end if;

  select * into v_job from public.jobs where id = p_job_id;
  if not found then
    return query select false, 'job_not_found', null::double precision, 'none';
    return;
  end if;

  if lower(coalesce(v_job.status, '')) != 'searching' or v_job.provider_id is not null then
    return query select false, 'job_not_open', null::double precision, 'none';
    return;
  end if;

  -- Prevent self-booking across IDs and phone numbers
  if v_job.customer_id is not distinct from v_provider.id
     or (
       length(regexp_replace(coalesce(v_provider.phone, ''), '\D', '', 'g')) >= 10
       and right(regexp_replace(coalesce(v_provider.phone, ''), '\D', '', 'g'), 10)
           = right(regexp_replace(coalesce(v_job.customer_phone, ''), '\D', '', 'g'), 10)
     ) then
    return query select false, 'self_booking', null::double precision, 'none';
    return;
  end if;

  -- Category vertical match
  if not exists (
    select 1
    from unnest(coalesce(v_provider.service_categories, array[]::text[])) sc
    where public.normalize_category_id(sc) = public.normalize_category_id(v_job.category_id)
       or public.normalize_category_id(sc) = public.normalize_category_id(v_job.category)
  ) then
    return query select false, 'category_mismatch', null::double precision, 'none';
    return;
  end if;

  -- Availability window compatibility (when both sides constrain a window)
  v_prov_win := lower(trim(coalesce(v_provider.availability_window, 'all_day')));
  v_job_win := lower(trim(coalesce(v_job.preferred_time_window, '')));
  if v_prov_win not in ('', 'all_day', 'any', 'flexible')
     and v_job_win not in ('', 'any', 'anytime', 'flexible', 'asap')
     and lower(coalesce(v_job.schedule_flexibility, '')) != 'flexible' then
    if position(v_prov_win in v_job_win) = 0 and position(v_job_win in v_prov_win) = 0 then
      return query select false, 'window_mismatch', null::double precision, 'none';
      return;
    end if;
  end if;

  -- Conflicting confirmed booking guard (ignore abandoned legacy accepted jobs from >24h ago with null date)
  if p_check_conflict then
    select exists (
      select 1
      from public.jobs active_j
      where active_j.provider_id = v_provider.id
        and active_j.id != v_job.id
        and (
          lower(coalesce(active_j.status, '')) in ('on_the_way', 'arrived', 'in_progress')
          or (
            lower(coalesce(active_j.status, '')) = 'accepted'
            and (
              (active_j.requested_date is null and coalesce(active_j.status_updated_at, active_j.created_at) >= (now() - interval '24 hours'))
              or (active_j.requested_date is not null and active_j.requested_date >= ((now() at time zone 'Asia/Karachi')::date - 1))
            )
            and (
              v_job.requested_date is null
              or active_j.requested_date is null
              or active_j.requested_date = v_job.requested_date
            )
            and (
              lower(coalesce(v_job.preferred_time_window, '')) in ('', 'asap', 'anytime')
              or lower(coalesce(active_j.preferred_time_window, '')) in ('', 'asap', 'anytime')
              or lower(active_j.preferred_time_window) = lower(v_job.preferred_time_window)
            )
          )
        )
    ) into v_has_conflict;

    if v_has_conflict then
      return query select false, 'conflicting_booking', null::double precision, 'none';
      return;
    end if;
  end if;

  -- Geographical proximity: fresh GPS (<= 6h) vs legitimate service_area fallback
  v_effective_radius := least(
    greatest(coalesce(v_provider.service_radius_km, 10)::double precision, 1.0),
    greatest(coalesce(p_max_ceiling_km, 40.0), 1.0)
  );

  v_gps_fresh := (
    v_provider.last_lat is not null
    and v_provider.last_lng is not null
    and v_provider.last_lat between -90.0 and 90.0
    and v_provider.last_lng between -180.0 and 180.0
    and not (v_provider.last_lat = 0.0 and v_provider.last_lng = 0.0)
    and v_provider.location_updated_at is not null
    and v_provider.location_updated_at >= (now() - interval '6 hours')
  );

  if v_gps_fresh
     and v_job.lat is not null and v_job.lng is not null
     and not (v_job.lat = 0.0 and v_job.lng = 0.0) then
    v_dist := round(public.haversine_km(v_provider.last_lat, v_provider.last_lng, v_job.lat, v_job.lng)::numeric, 2)::double precision;
    if v_dist <= v_effective_radius then
      return query select true, 'eligible', v_dist, 'gps';
    else
      return query select false, 'out_of_radius', v_dist, 'gps';
    end if;
    return;
  end if;

  v_prov_area := lower(trim(coalesce(nullif(v_provider.service_area, ''), v_provider.city_area, '')));
  v_job_area := lower(trim(coalesce(v_job.city_area, '')));

  if v_prov_area != '' and v_job_area != '' then
    if v_job_area like ('%' || v_prov_area || '%')
       or v_prov_area like ('%' || v_job_area || '%')
       or (
         split_part(regexp_replace(v_job_area, '[-,]', ' ', 'g'), ' ', 1) != ''
         and split_part(regexp_replace(v_job_area, '[-,]', ' ', 'g'), ' ', 1)
             = split_part(regexp_replace(v_prov_area, '[-,]', ' ', 'g'), ' ', 1)
       ) then
      return query select true, 'eligible_area_fallback', null::double precision, 'service_area_fallback';
      return;
    else
      return query select false, 'area_mismatch', null::double precision, 'uncertain';
      return;
    end if;
  end if;

  return query select false, 'location_unavailable', null::double precision, 'uncertain';
end;
$$;

revoke all on function public.evaluate_provider_job_eligibility(uuid, uuid, boolean, boolean, double precision) from public, anon;
grant execute on function public.evaluate_provider_job_eligibility(uuid, uuid, boolean, boolean, double precision) to authenticated, service_role;
