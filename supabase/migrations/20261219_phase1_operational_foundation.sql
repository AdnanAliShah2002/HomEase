-- ============================================================================
-- HomEase — Phase 1: Operational Foundation (Non-Destructive Security & Lifecycle)
-- Migration: 20261219_phase1_operational_foundation.sql
--
-- Goals:
--   1. Consolidate canonical service taxonomy (4 active verticals + legacy preserved)
--   2. Prepare jobs model for booking types (instant, diagnostic, custom_quote)
--   3. Lock down RLS on job_offers, device_tokens, service_providers, storage, jobs
--   4. Enforce provider approval & immutable verification fields server-side
--   5. Enforce unified booking lifecycle transitions, authoritative pricing & atomic RPCs
--   6. Persist job disputes/complaints & prevent duplicate ratings / notifications
-- ============================================================================

-- ----------------------------------------------------------------------------
-- 1. Canonical Service Taxonomy (Non-destructive; compatible with live uuid+slug schema)
-- ----------------------------------------------------------------------------
create table if not exists public.service_categories (
  id uuid primary key default gen_random_uuid(),
  name text not null,
  slug text not null unique,
  icon text not null default 'Wrench',
  pricing_type text not null default 'fixed'
    check (pricing_type in ('hourly', 'fixed', 'per_unit')),
  price_range_min numeric not null default 300,
  price_range_max numeric not null default 2000,
  reference_price_text text not null default 'Rs 300 - 2,000',
  is_featured boolean not null default false,
  is_popular boolean not null default false,
  is_active boolean not null default true,
  display_order integer not null default 100,
  created_at timestamptz not null default now()
);

-- Extend live service_categories non-destructively for Phase 1 booking types & bilingual labels
alter table public.service_categories add column if not exists display_name_en text;
alter table public.service_categories add column if not exists display_name_ur text;
alter table public.service_categories add column if not exists default_booking_type text not null default 'custom_quote';
alter table public.service_categories add column if not exists default_diagnostic_fee_rs int not null default 0;
alter table public.service_categories add column if not exists price_min_rs int not null default 300;
alter table public.service_categories add column if not exists price_max_rs int not null default 2000;
alter table public.service_categories add column if not exists sort_order int not null default 100;
alter table public.service_categories add column if not exists updated_at timestamptz not null default now();

do $$
begin
  if not exists (
    select 1 from pg_constraint
    where conname = 'service_categories_default_booking_type_check'
      and conrelid = 'public.service_categories'::regclass
  ) then
    alter table public.service_categories
      add constraint service_categories_default_booking_type_check
      check (default_booking_type in ('instant', 'diagnostic', 'custom_quote'));
  end if;
end $$;

alter table public.service_categories enable row level security;

drop policy if exists "Public can read service categories" on public.service_categories;
create policy "Public can read service categories"
  on public.service_categories for select
  using (true);

insert into public.service_categories (
  slug, name, display_name_en, display_name_ur, icon, pricing_type,
  price_range_min, price_range_max, reference_price_text,
  default_booking_type, default_diagnostic_fee_rs, price_min_rs, price_max_rs,
  is_featured, is_popular, is_active, display_order, sort_order
)
values
  ('plumbing',         'Plumbing & Water',   'Plumbing & Water',   'پلمبنگ اور پانی',     'Droplets',    'fixed',    300,  2000, 'Rs 300 - 2,000',   'custom_quote', 300,  300, 2000, true,  true,  true,  1,  1),
  ('electrical',       'Electrical & Power', 'Electrical & Power', 'بجلی اور پاور',       'Zap',         'fixed',    300,  2000, 'Rs 300 - 2,000',   'custom_quote', 300,  300, 2000, true,  true,  true,  2,  2),
  ('ac_repair',        'AC & Climate',       'AC & Climate',       'اے سی اور کلائمیٹ',   'Snowflake',   'per_unit', 1200, 2000, 'Rs 1,200 - 2,000', 'instant',      400, 1200, 2000, true,  true,  true,  3,  3),
  ('appliance_repair', 'Appliance Repair',   'Appliance Repair',   'گھریلو آلات کی مرمت', 'Wrench',      'fixed',    400,  2500, 'Rs 400 - 2,500',   'diagnostic',   400,  400, 2500, true,  true,  true,  4,  4),
  ('dry_cleaning',     'Laundry & Ironing',  'Laundry & Ironing',  'لانڈری اور استری',    'Shirt',       'per_unit', 40,   150,  'Rs 40 - 150',      'instant',        0,   40,  150, false, false, false, 90, 90),
  ('cleaning',         'Home Cleaning',      'Home Cleaning',      'گھر کی صفائی',        'Sparkles',    'fixed',    1500, 3500, 'Rs 1,500 - 3,500', 'instant',        0, 1500, 3500, false, false, false, 91, 91),
  ('car_care',         'Car Care',           'Car Care',           'گاڑی کی سروس',        'Car',         'fixed',    500,  1500, 'Rs 500 - 1,500',   'instant',        0,  500, 1500, false, false, false, 92, 92),
  ('carpentry',        'Carpentry',          'Carpentry',          'بڑھئی کا کام',        'Hammer',      'fixed',    400,  2500, 'Rs 400 - 2,500',   'custom_quote', 300,  400, 2500, false, false, false, 93, 93),
  ('painting',         'Painting & Polish',  'Painting & Polish',  'پینٹنگ اور پالش',     'Paintbrush',  'fixed',    1500, 6000, 'Rs 1,500 - 6,000', 'custom_quote', 300, 1500, 6000, false, false, false, 94, 94)
on conflict (slug) do update set
  name = excluded.name,
  display_name_en = excluded.display_name_en,
  display_name_ur = excluded.display_name_ur,
  icon = excluded.icon,
  pricing_type = excluded.pricing_type,
  price_range_min = excluded.price_range_min,
  price_range_max = excluded.price_range_max,
  reference_price_text = excluded.reference_price_text,
  default_booking_type = excluded.default_booking_type,
  default_diagnostic_fee_rs = excluded.default_diagnostic_fee_rs,
  price_min_rs = excluded.price_min_rs,
  price_max_rs = excluded.price_max_rs,
  is_featured = excluded.is_featured,
  is_popular = excluded.is_popular,
  is_active = excluded.is_active,
  display_order = excluded.display_order,
  sort_order = excluded.sort_order,
  updated_at = now();

-- Helper function to normalize category aliases across active & legacy records
create or replace function public.normalize_category_id(raw_cat text)
returns text
language sql
immutable
as $$
  select case
    when raw_cat is null then ''
    when lower(trim(raw_cat)) in ('plumbing', 'plumbing & water') or lower(raw_cat) like '%plumb%' or lower(raw_cat) like '%geyser%' then 'plumbing'
    when lower(trim(raw_cat)) in ('electrical', 'electrical & power') or lower(raw_cat) like '%electr%' then 'electrical'
    when lower(trim(raw_cat)) in ('ac_repair', 'ac_climate', 'ac_servicing', 'ac servicing', 'ac & climate') or lower(raw_cat) like '%air condition%' then 'ac_repair'
    when lower(trim(raw_cat)) in ('appliance_repair', 'appliance repair') or lower(raw_cat) like '%appliance%' or lower(raw_cat) like '%fridge%' then 'appliance_repair'
    when lower(trim(raw_cat)) in ('dry_cleaning', 'laundry', 'laundry & ironing') then 'dry_cleaning'
    when lower(trim(raw_cat)) in ('cleaning', 'home cleaning') then 'cleaning'
    when lower(trim(raw_cat)) in ('car_care', 'car care', 'car care/wash') then 'car_care'
    else lower(trim(raw_cat))
  end;
$$;

-- ----------------------------------------------------------------------------
-- 2. Extend public.jobs for Booking Types, Idempotency & Lifecycle Tracking
-- ----------------------------------------------------------------------------
alter table public.jobs add column if not exists booking_type text not null default 'custom_quote';
alter table public.jobs add column if not exists diagnostic_fee_rs int not null default 0;
alter table public.jobs add column if not exists quoted_repair_price_rs int;
alter table public.jobs add column if not exists quote_approved_at timestamptz;
alter table public.jobs add column if not exists accepted_offer_id uuid;
alter table public.jobs add column if not exists lat double precision;
alter table public.jobs add column if not exists lng double precision;
alter table public.jobs add column if not exists status_updated_at timestamptz;
alter table public.jobs add column if not exists cancelled_by text;
alter table public.jobs add column if not exists cancellation_reason text;
alter table public.jobs add column if not exists cancelled_at timestamptz;
alter table public.jobs add column if not exists client_request_id uuid;

do $$
begin
  if not exists (
    select 1 from pg_constraint
    where conname = 'jobs_booking_type_check' and conrelid = 'public.jobs'::regclass
  ) then
    alter table public.jobs
      add constraint jobs_booking_type_check
      check (booking_type in ('instant', 'diagnostic', 'custom_quote'));
  end if;
end $$;

create unique index if not exists uq_jobs_customer_client_request
  on public.jobs (customer_id, client_request_id)
  where client_request_id is not null;

-- ----------------------------------------------------------------------------
-- 3. Disputes / Customer Complaints Table
-- ----------------------------------------------------------------------------
create table if not exists public.job_disputes (
  id uuid primary key default gen_random_uuid(),
  job_id uuid not null references public.jobs(id) on delete cascade,
  reporter_id uuid not null,
  reporter_role text not null default 'customer' check (reporter_role in ('customer', 'provider')),
  category text not null,
  description text not null,
  status text not null default 'open' check (status in ('open', 'under_review', 'resolved', 'dismissed')),
  resolution_note text,
  created_at timestamptz not null default now(),
  resolved_at timestamptz
);

create index if not exists idx_job_disputes_job on public.job_disputes(job_id);
create index if not exists idx_job_disputes_reporter on public.job_disputes(reporter_id);

alter table public.job_disputes enable row level security;

drop policy if exists "Participants can view own job disputes" on public.job_disputes;
create policy "Participants can view own job disputes"
  on public.job_disputes for select
  using (
    reporter_id = auth.uid()
    or exists (
      select 1 from public.jobs j
      where j.id = job_disputes.job_id
        and (j.customer_id = auth.uid() or j.provider_id = auth.uid())
    )
  );

drop policy if exists "Participants can file dispute for own job" on public.job_disputes;
create policy "Participants can file dispute for own job"
  on public.job_disputes for insert
  with check (
    reporter_id = auth.uid()
    and status = 'open'
    and exists (
      select 1 from public.jobs j
      where j.id = job_disputes.job_id
        and (j.customer_id = auth.uid() or j.provider_id = auth.uid())
    )
  );

-- ----------------------------------------------------------------------------
-- 4. Notification Deduplication Table (Service-Role Only)
-- ----------------------------------------------------------------------------
create table if not exists public.notification_events (
  id uuid primary key default gen_random_uuid(),
  dedupe_key text unique not null,
  event_type text not null,
  job_id uuid references public.jobs(id) on delete cascade,
  created_at timestamptz not null default now()
);

alter table public.notification_events enable row level security;
-- Zero client-facing policies: only Edge Functions using service_role access this table.

-- ----------------------------------------------------------------------------
-- 5. Protect public.users from client self-verification
-- ----------------------------------------------------------------------------
create or replace function public.protect_user_verification_fields()
returns trigger
language plpgsql
security definer
set search_path = public
as $$
declare
  jwt_role text := coalesce(auth.jwt() ->> 'role', current_setting('role', true));
begin
  if jwt_role != 'service_role' then
    if tg_op = 'INSERT' then
      new.is_verified := false;
    elsif tg_op = 'UPDATE' then
      new.is_verified := old.is_verified;
      new.id := old.id;
    end if;
  end if;
  new.updated_at := now();
  return new;
end;
$$;

drop trigger if exists trg_protect_user_verification on public.users;
create trigger trg_protect_user_verification
  before insert or update on public.users
  for each row execute function public.protect_user_verification_fields();

-- ----------------------------------------------------------------------------
-- 6. Lock down public.service_providers & enforce backend approval
-- ----------------------------------------------------------------------------
drop policy if exists "Customers can view approved provider public info" on public.service_providers;
drop policy if exists "Providers can view own profile" on public.service_providers;
create policy "Providers can view own profile"
  on public.service_providers for select
  using (auth.uid() = id);

drop policy if exists "Providers can insert own profile" on public.service_providers;
create policy "Providers can insert own profile"
  on public.service_providers for insert
  with check (auth.uid() = id and status = 'pending');

drop policy if exists "Providers can update own profile" on public.service_providers;
create policy "Providers can update own profile"
  on public.service_providers for update
  using (auth.uid() = id)
  with check (auth.uid() = id);

create or replace function public.enforce_provider_insert_defaults()
returns trigger
language plpgsql
security definer
set search_path = public
as $$
declare
  jwt_role text := coalesce(auth.jwt() ->> 'role', current_setting('role', true));
begin
  if jwt_role != 'service_role' then
    new.status := 'pending';
    new.reviewed_by := null;
    new.reviewed_at := null;
    new.avg_rating := 0;
    new.total_jobs := 0;
  end if;
  new.updated_at := now();
  return new;
end;
$$;

drop trigger if exists trg_enforce_provider_insert_defaults on public.service_providers;
create trigger trg_enforce_provider_insert_defaults
  before insert on public.service_providers
  for each row execute function public.enforce_provider_insert_defaults();

create or replace function public.prevent_provider_self_approval()
returns trigger
language plpgsql
security definer
set search_path = public
as $$
declare
  jwt_role text := coalesce(auth.jwt() ->> 'role', current_setting('role', true));
  is_admin boolean := exists (
    select 1 from public.admin_users where id = auth.uid() and is_active = true
  );
begin
  if jwt_role != 'service_role' and not is_admin then
    new.id := old.id;
    new.status := old.status;
    new.reviewed_by := old.reviewed_by;
    new.reviewed_at := old.reviewed_at;
    new.avg_rating := old.avg_rating;
    new.total_jobs := old.total_jobs;
  end if;
  new.updated_at := now();
  return new;
end;
$$;

drop trigger if exists trg_prevent_provider_self_approval on public.service_providers;
create trigger trg_prevent_provider_self_approval
  before update on public.service_providers
  for each row execute function public.prevent_provider_self_approval();

-- Safe public view exposing ONLY non-sensitive columns of approved providers
-- (CNIC number, CNIC images, home address, references, payout details, and FCM tokens are excluded.)
create or replace view public.public_provider_profiles as
select
  id,
  full_name,
  profile_photo_url,
  service_categories,
  avg_rating,
  total_jobs,
  bio,
  business_name,
  city_area,
  years_of_experience,
  is_online
from public.service_providers
where status = 'approved';

revoke all on public.public_provider_profiles from public;
grant select on public.public_provider_profiles to anon, authenticated;

-- ----------------------------------------------------------------------------
-- 7. Lock down storage.objects for provider-documents bucket
-- ----------------------------------------------------------------------------
drop policy if exists "Allow upload to provider-documents" on storage.objects;
drop policy if exists "Allow read provider-documents" on storage.objects;
drop policy if exists "Providers upload own documents" on storage.objects;
drop policy if exists "Providers read own documents" on storage.objects;
drop policy if exists "Providers update own documents" on storage.objects;
drop policy if exists "Providers delete own documents" on storage.objects;

create policy "Providers upload own documents"
  on storage.objects for insert
  to authenticated
  with check (
    bucket_id = 'provider-documents'
    and (storage.foldername(name))[1] = auth.uid()::text
  );

create policy "Providers read own documents"
  on storage.objects for select
  to authenticated
  using (
    bucket_id = 'provider-documents'
    and (storage.foldername(name))[1] = auth.uid()::text
  );

create policy "Providers update own documents"
  on storage.objects for update
  to authenticated
  using (
    bucket_id = 'provider-documents'
    and (storage.foldername(name))[1] = auth.uid()::text
  )
  with check (
    bucket_id = 'provider-documents'
    and (storage.foldername(name))[1] = auth.uid()::text
  );

create policy "Providers delete own documents"
  on storage.objects for delete
  to authenticated
  using (
    bucket_id = 'provider-documents'
    and (storage.foldername(name))[1] = auth.uid()::text
  );

-- ----------------------------------------------------------------------------
-- 8. Lock down public.device_tokens via authenticated ownership (user_id)
-- ----------------------------------------------------------------------------
alter table public.device_tokens add column if not exists user_id uuid references auth.users(id) on delete cascade;
create index if not exists idx_device_tokens_user_id on public.device_tokens(user_id);

-- Backfill user_id where phone matches existing users or service_providers
update public.device_tokens dt
set user_id = u.id
from public.users u
where dt.user_id is null and dt.phone = u.phone;

update public.device_tokens dt
set user_id = sp.id
from public.service_providers sp
where dt.user_id is null and dt.phone = sp.phone;

drop policy if exists "Allow public upsert own device token" on public.device_tokens;
drop policy if exists "Users read own device tokens" on public.device_tokens;
drop policy if exists "Users insert own device tokens" on public.device_tokens;
drop policy if exists "Users update own device tokens" on public.device_tokens;
drop policy if exists "Users delete own device tokens" on public.device_tokens;

create policy "Users read own device tokens"
  on public.device_tokens for select
  to authenticated
  using (auth.uid() = user_id);

create policy "Users insert own device tokens"
  on public.device_tokens for insert
  to authenticated
  with check (auth.uid() = user_id);

create policy "Users update own device tokens"
  on public.device_tokens for update
  to authenticated
  using (auth.uid() = user_id)
  with check (auth.uid() = user_id);

create policy "Users delete own device tokens"
  on public.device_tokens for delete
  to authenticated
  using (auth.uid() = user_id);

-- ----------------------------------------------------------------------------
-- 9. Lock down public.job_offers to authorized participants
-- ----------------------------------------------------------------------------
drop policy if exists "Allow reading job offers" on public.job_offers;
drop policy if exists "Allow inserting job offers" on public.job_offers;
drop policy if exists "Allow updating job offers" on public.job_offers;
drop policy if exists "Customers can view offers on their jobs" on public.job_offers;
drop policy if exists "Customers can update offer status" on public.job_offers;
drop policy if exists "Providers can insert offers on open jobs" on public.job_offers;
drop policy if exists "Providers can update own pending offers" on public.job_offers;
drop policy if exists "Providers can view own offers" on public.job_offers;
drop policy if exists "Participants can read job offers" on public.job_offers;
drop policy if exists "Approved providers can submit job offers" on public.job_offers;
drop policy if exists "Authorized participants can update job offers" on public.job_offers;

create policy "Participants can read job offers"
  on public.job_offers for select
  to authenticated
  using (
    auth.uid() = provider_id
    or exists (
      select 1 from public.jobs j
      where j.id = job_offers.job_id and j.customer_id = auth.uid()
    )
  );

create policy "Approved providers can submit job offers"
  on public.job_offers for insert
  to authenticated
  with check (
    auth.uid() = provider_id
    and status = 'pending'
    and offer_price_rs > 0
    and exists (
      select 1 from public.service_providers sp
      where sp.id = auth.uid() and sp.status = 'approved'
    )
    and exists (
      select 1 from public.jobs j
      where j.id = job_offers.job_id
        and j.status = 'searching'
        and j.customer_id is distinct from auth.uid()
    )
  );

create policy "Authorized participants can update job offers"
  on public.job_offers for update
  to authenticated
  using (
    (auth.uid() = provider_id and status = 'pending')
    or exists (
      select 1 from public.jobs j
      where j.id = job_offers.job_id and j.customer_id = auth.uid()
    )
  )
  with check (
    (auth.uid() = provider_id and status in ('pending', 'withdrawn'))
    or (
      status in ('rejected')
      and exists (
        select 1 from public.jobs j
        where j.id = job_offers.job_id and j.customer_id = auth.uid()
      )
    )
  );

-- ----------------------------------------------------------------------------
-- 10. Lock down public.jobs, enforce lifecycle transitions & authoritative pricing
-- ----------------------------------------------------------------------------
drop policy if exists "Providers can view open jobs in their category" on public.jobs;
create policy "Providers can view open jobs in their category"
  on public.jobs for select
  to authenticated
  using (
    status = 'searching'
    and customer_id is distinct from auth.uid()
    and exists (
      select 1 from public.service_providers sp
      where sp.id = auth.uid()
        and sp.status = 'approved'
        and exists (
          select 1 from unnest(coalesce(sp.service_categories, array[]::text[])) sc
          where public.normalize_category_id(sc) = public.normalize_category_id(jobs.category_id)
             or public.normalize_category_id(sc) = public.normalize_category_id(jobs.category)
        )
    )
  );

drop policy if exists "Providers can accept open jobs" on public.jobs;
drop policy if exists "Providers can update assigned jobs" on public.jobs;
create policy "Providers can update assigned jobs"
  on public.jobs for update
  to authenticated
  using (auth.uid() = provider_id)
  with check (auth.uid() = provider_id);

drop policy if exists "Customers can update own jobs" on public.jobs;
create policy "Customers can update own jobs"
  on public.jobs for update
  to authenticated
  using (auth.uid() = customer_id)
  with check (auth.uid() = customer_id);

-- Enforce strict booking lifecycle transitions & prevent unauthorized price/assignment tampering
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

  -- Immutable identity columns
  new.id := old.id;
  new.customer_id := old.customer_id;
  new.client_request_id := old.client_request_id;
  new.booking_type := old.booking_type;

  -- Once assigned, provider and agreed price cannot be arbitrarily changed via direct UPDATE
  if old_s != 'searching' then
    new.budget_rs := old.budget_rs;
    new.provider_id := old.provider_id;
    new.provider_phone := old.provider_phone;
    new.provider_name := old.provider_name;
    new.accepted_offer_id := old.accepted_offer_id;
    -- Agreed price can only be updated by customer approving a diagnostic repair quote (or internal RPC)
    if new.agreed_price_rs is distinct from old.agreed_price_rs then
      if not (
        caller_id = old.customer_id
        and current_setting('homease.allow_quote_approval', true) = 'true'
      ) then
        raise exception 'Agreed price cannot be modified without customer quote approval.';
      end if;
    end if;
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
    -- Must be performed via accept_job_offer_atomic or accept_job_direct_atomic RPC
    if current_setting('homease.allow_job_acceptance', true) != 'true' then
      raise exception 'Jobs must be accepted via atomic acceptance RPC.';
    end if;
    transition_ok := true;
  elsif old_s = 'searching' and new_s = 'cancelled' then
    transition_ok := (caller_id = old.customer_id);
  elsif old_s = 'accepted' and new_s in ('on_the_way', 'arrived', 'in_progress') then
    transition_ok := (caller_id = old.provider_id);
  elsif old_s = 'on_the_way' and new_s = 'arrived' then
    transition_ok := (caller_id = old.provider_id);
  elsif old_s = 'arrived' and new_s = 'in_progress' then
    transition_ok := (caller_id = old.provider_id);
  elsif old_s = 'in_progress' and new_s = 'awaiting_customer_confirmation' then
    transition_ok := (caller_id = old.provider_id);
  elsif old_s = 'awaiting_customer_confirmation' and new_s = 'completed' then
    transition_ok := (caller_id = old.customer_id);
  elsif new_s = 'cancelled' then
    transition_ok := (caller_id = old.customer_id or caller_id = old.provider_id);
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

drop trigger if exists trg_enforce_job_lifecycle_integrity on public.jobs;
create trigger trg_enforce_job_lifecycle_integrity
  before update on public.jobs
  for each row execute function public.enforce_job_lifecycle_integrity();

-- ----------------------------------------------------------------------------
-- 11. Atomic, Authorized Booking RPCs
-- ----------------------------------------------------------------------------

-- A) Secure accept_job_offer_atomic (customer accepts a specific pending offer)
-- Note: p_provider_id and p_agreed_price_rs parameters are retained for client
-- backward compatibility, but authoritative values are ALWAYS read from job_offers.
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
  v_authoritative_price int;
begin
  if v_caller is null then
    raise exception 'Authentication required';
  end if;

  -- Lock job row first (consistent lock ordering prevents deadlocks)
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

  if lower(v_job.status) != 'searching' then
    return false;
  end if;

  -- Lock chosen offer row and confirm it belongs to this job & is still pending
  select * into v_offer
  from public.job_offers
  where id = p_offer_id
    and job_id = p_job_id
  for update;

  if not found or lower(v_offer.status) != 'pending' then
    return false;
  end if;

  -- Confirm provider is still approved
  if not exists (
    select 1 from public.service_providers sp
    where sp.id = v_offer.provider_id and sp.status = 'approved'
  ) then
    raise exception 'Selected provider is no longer approved';
  end if;

  -- Derive price strictly from the database offer record (never trust client value)
  v_authoritative_price := coalesce(nullif(v_offer.counter_price_rs, 0), v_offer.offer_price_rs);
  if v_authoritative_price is null or v_authoritative_price <= 0 then
    raise exception 'Invalid offer price';
  end if;

  perform set_config('homease.allow_job_acceptance', 'true', true);

  update public.jobs
  set status = 'accepted',
      provider_id = v_offer.provider_id,
      provider_phone = v_offer.provider_phone,
      provider_name = v_offer.provider_name,
      agreed_price_rs = v_authoritative_price,
      accepted_offer_id = v_offer.id,
      status_updated_at = now()
  where id = p_job_id
    and lower(status) = 'searching';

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
    and lower(status) = 'pending';

  return true;
end;
$$;

revoke all on function public.accept_job_offer_atomic(uuid, uuid, uuid, text, text, int) from public, anon;
grant execute on function public.accept_job_offer_atomic(uuid, uuid, uuid, text, text, int) to authenticated, service_role;

-- B) Secure accept_job_direct_atomic (approved provider accepts job at customer's budget)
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

  select * into v_provider
  from public.service_providers
  where id = v_caller and status = 'approved';

  if not found then
    raise exception 'Only approved providers can accept jobs';
  end if;

  select * into v_job
  from public.jobs
  where id = p_job_id
  for update;

  if not found or lower(v_job.status) != 'searching' then
    return false;
  end if;

  if v_job.customer_id = v_caller then
    raise exception 'Cannot accept your own booking';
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
    and lower(status) = 'searching';

  if not found then
    return false;
  end if;

  update public.job_offers
  set status = 'rejected', updated_at = now()
  where job_id = p_job_id and lower(status) = 'pending';

  return true;
end;
$$;

revoke all on function public.accept_job_direct_atomic(uuid) from public, anon;
grant execute on function public.accept_job_direct_atomic(uuid) to authenticated, service_role;

-- C) Secure diagnostic repair quote approval by customer
create or replace function public.approve_job_quote_atomic(
  p_job_id uuid,
  p_approved_price_rs int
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
  if p_approved_price_rs is null or p_approved_price_rs <= 0 then
    raise exception 'Invalid repair quote amount';
  end if;

  select * into v_job
  from public.jobs
  where id = p_job_id
  for update;

  if not found or v_job.customer_id is distinct from v_caller then
    raise exception 'Only the booking customer can approve a repair quote';
  end if;

  if lower(v_job.status) not in ('arrived', 'in_progress') then
    raise exception 'Quote can only be approved while provider is on site';
  end if;

  if v_job.quoted_repair_price_rs is not null and v_job.quoted_repair_price_rs != p_approved_price_rs then
    raise exception 'Approved amount does not match the submitted quote';
  end if;

  perform set_config('homease.allow_quote_approval', 'true', true);

  update public.jobs
  set agreed_price_rs = p_approved_price_rs,
      quoted_repair_price_rs = p_approved_price_rs,
      quote_approved_at = now(),
      status_updated_at = now()
  where id = p_job_id;

  return true;
end;
$$;

revoke all on function public.approve_job_quote_atomic(uuid, int) from public, anon;
grant execute on function public.approve_job_quote_atomic(uuid, int) to authenticated, service_role;

-- ----------------------------------------------------------------------------
-- 12. Prevent duplicate ratings & restrict ratings to completed/awaiting jobs
-- ----------------------------------------------------------------------------
create or replace function public.prevent_duplicate_job_rating()
returns trigger
language plpgsql
security definer
set search_path = public
as $$
begin
  if exists (select 1 from public.job_ratings where job_id = new.job_id) then
    raise exception 'A rating has already been submitted for this job.';
  end if;
  return new;
end;
$$;

drop trigger if exists trg_prevent_duplicate_job_rating on public.job_ratings;
create trigger trg_prevent_duplicate_job_rating
  before insert on public.job_ratings
  for each row execute function public.prevent_duplicate_job_rating();

do $$
begin
  if not exists (
    select 1 from public.job_ratings
    group by job_id having count(*) > 1
  ) then
    create unique index if not exists uq_job_ratings_job_id on public.job_ratings(job_id);
  end if;
end $$;

drop policy if exists "Customers can rate own jobs" on public.job_ratings;
create policy "Customers can rate own jobs"
  on public.job_ratings for insert
  to authenticated
  with check (
    auth.uid() = customer_id
    and exists (
      select 1 from public.jobs j
      where j.id = job_ratings.job_id
        and j.customer_id = auth.uid()
        and j.provider_id = job_ratings.provider_id
        and lower(j.status) in ('awaiting_customer_confirmation', 'completed')
    )
  );

-- ----------------------------------------------------------------------------
-- 13. Restrict provider_locations to assigned provider on active job
-- ----------------------------------------------------------------------------
drop policy if exists "Provider can update own location" on public.provider_locations;
create policy "Provider can update own location"
  on public.provider_locations for all
  to authenticated
  using (
    auth.uid() = provider_id
    and exists (
      select 1 from public.jobs j
      where j.id = provider_locations.job_id
        and j.provider_id = auth.uid()
        and lower(j.status) in ('accepted', 'on_the_way')
    )
  )
  with check (
    auth.uid() = provider_id
    and exists (
      select 1 from public.jobs j
      where j.id = provider_locations.job_id
        and j.provider_id = auth.uid()
        and lower(j.status) in ('accepted', 'on_the_way')
    )
  );

-- ----------------------------------------------------------------------------
-- 14. Harden webhook notification trigger with optional internal secret header
-- ----------------------------------------------------------------------------
create or replace function public.dispatch_job_fcm_notification()
returns trigger
language plpgsql
security definer
set search_path = public
as $$
declare
  payload jsonb;
  target_url text;
  webhook_secret text;
  headers_json jsonb;
begin
  -- Avoid firing duplicate notifications when non-status columns are patched on jobs
  if tg_table_name = 'jobs' and tg_op = 'UPDATE' and new.status is not distinct from old.status then
    return new;
  end if;

  payload := jsonb_build_object(
    'type', tg_op,
    'table', tg_table_name,
    'record', row_to_json(new),
    'old_record', case when tg_op = 'UPDATE' then row_to_json(old) else null end
  );

  target_url := current_setting('app.settings.supabase_url', true);
  if target_url is null or target_url = '' then
    target_url := 'https://nsqrfagylbqrwlbvnsug.supabase.co';
  end if;

  webhook_secret := current_setting('app.settings.webhook_secret', true);
  headers_json := jsonb_build_object('Content-Type', 'application/json');
  if webhook_secret is not null and webhook_secret != '' then
    headers_json := headers_json || jsonb_build_object('x-internal-webhook-secret', webhook_secret);
  end if;

  if exists (select 1 from pg_extension where extname = 'pg_net') then
    perform net.http_post(
      url := target_url || '/functions/v1/notify-job-event',
      headers := headers_json,
      body := payload
    );
  end if;

  return new;
exception when others then
  return new;
end;
$$;

-- ----------------------------------------------------------------------------
-- 15. Reconcile remaining permissive policies discovered in live DB audit
-- ----------------------------------------------------------------------------
-- A) app_themes: public read allowed, mutations strictly active admins only
alter table public.app_themes enable row level security;
drop policy if exists "Allow managing app_themes" on public.app_themes;
drop policy if exists "Admins can manage app_themes" on public.app_themes;
create policy "Admins can manage app_themes"
  on public.app_themes for all
  to authenticated
  using (exists (select 1 from public.admin_users where id = auth.uid() and is_active = true))
  with check (exists (select 1 from public.admin_users where id = auth.uid() and is_active = true));

-- B) profiles: remove public read/insert policies; restrict strictly to owner
alter table public.profiles enable row level security;
drop policy if exists "Enable insert for signup" on public.profiles;
drop policy if exists "Enable read access for users" on public.profiles;
drop policy if exists "Users can view own legacy profile" on public.profiles;
drop policy if exists "Users can insert own legacy profile" on public.profiles;
drop policy if exists "Users can update own legacy profile" on public.profiles;
create policy "Users can view own legacy profile"
  on public.profiles for select
  to authenticated
  using (auth.uid() = id);
create policy "Users can insert own legacy profile"
  on public.profiles for insert
  to authenticated
  with check (auth.uid() = id);
create policy "Users can update own legacy profile"
  on public.profiles for update
  to authenticated
  using (auth.uid() = id)
  with check (auth.uid() = id);

-- C) issue_reports: remove wide-open insert policy; bind reporter_id to auth.uid()
alter table public.issue_reports enable row level security;
drop policy if exists "Users can submit issue reports" on public.issue_reports;
drop policy if exists "Users can view own issue reports" on public.issue_reports;
create policy "Users can submit issue reports"
  on public.issue_reports for insert
  to authenticated
  with check (auth.uid() = reporter_id);
create policy "Users can view own issue reports"
  on public.issue_reports for select
  to authenticated
  using (auth.uid() = reporter_id);

-- D) admin_users: prevent non-admins from enumerating active admin emails
alter table public.admin_users enable row level security;
drop policy if exists "Active admins can read all admins" on public.admin_users;

-- E) otp_codes: ensure RLS enabled with zero client-facing policies (service_role only)
alter table public.otp_codes enable row level security;

-- F) jobs insert policy: require authenticated role matching customer_id
drop policy if exists "Customers can insert own jobs" on public.jobs;
create policy "Customers can insert own jobs"
  on public.jobs for insert
  to authenticated
  with check (auth.uid() = customer_id);
