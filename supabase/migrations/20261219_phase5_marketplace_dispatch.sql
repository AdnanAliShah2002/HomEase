-- ============================================================================
-- HomEase — Phase 5: Intelligent Marketplace & Authoritative Dispatch Engine
-- Migration: 20261219_phase5_marketplace_dispatch.sql
--
-- Goals (Non-Destructive, preserves all Phase 1-4 & Operations HQ Admin controls):
--   1. Timestamped provider presence & GPS coordinates (`last_lat`, `last_lng`,
--      `location_updated_at`, `availability_window`) updated safely via RPC
--   2. Marketplace & intelligent intake columns on `public.jobs` and `public.job_offers`
--      (`dispatch_mode` defaulting to 'compare_offers', `requested_date`,
--       `preferred_time_window`, `schedule_flexibility`, `is_safety_sensitive`,
--       `related_prior_job_id`, `prior_service_context`, one pending offer per provider)
--   3. Single authoritative spatial & scheduling eligibility core shared across
--      RLS, FCM dispatch (`notify-job-event`), provider job feed, offer submission,
--      and atomic job acceptance
--   4. Atomic offer submission RPC (`submit_job_offer_atomic`) supporting both
--      same-price offers and counteroffers in `compare_offers` mode
--   5. Restrict `accept_job_direct_atomic` strictly to `fastest_available` mode
--   6. Safe notification retry tracking on `public.notification_events`
-- ============================================================================

-- ----------------------------------------------------------------------------
-- 1. Timestamped Provider Presence & Coordinates (Private to Provider + Admin)
-- ----------------------------------------------------------------------------
alter table public.service_providers add column if not exists last_lat double precision;
alter table public.service_providers add column if not exists last_lng double precision;
alter table public.service_providers add column if not exists location_updated_at timestamptz;
alter table public.service_providers add column if not exists availability_window text not null default 'all_day';

create index if not exists idx_service_providers_dispatch
  on public.service_providers (status, is_online, location_updated_at);

-- Never expose provider exact home/live GPS through public_provider_profiles view;
-- public_provider_profiles keeps strictly public non-PII columns.

create or replace function public.update_provider_presence(
  p_is_online boolean,
  p_lat double precision default null,
  p_lng double precision default null,
  p_availability_window text default null
)
returns boolean
language plpgsql
security definer
set search_path = public
as $$
declare
  v_caller uuid := auth.uid();
  v_has_coords boolean := (
    p_lat is not null and p_lng is not null
    and p_lat between -90.0 and 90.0
    and p_lng between -180.0 and 180.0
    and not (p_lat = 0.0 and p_lng = 0.0)
  );
  v_window text := nullif(lower(trim(coalesce(p_availability_window, ''))), '');
begin
  if v_caller is null then
    raise exception 'Authentication required';
  end if;

  if v_window is not null and v_window not in ('all_day', 'morning', 'afternoon', 'evening', 'flexible') then
    v_window := 'all_day';
  end if;

  update public.service_providers
  set is_online = coalesce(p_is_online, is_online),
      last_lat = case when v_has_coords then p_lat else last_lat end,
      last_lng = case when v_has_coords then p_lng else last_lng end,
      location_updated_at = case when v_has_coords then now() else location_updated_at end,
      availability_window = coalesce(v_window, availability_window),
      updated_at = now()
  where id = v_caller;

  if not found then
    return false;
  end if;

  update public.device_tokens
  set is_online = coalesce(p_is_online, is_online),
      updated_at = now()
  where user_id = v_caller
    and lower(coalesce(role, '')) = 'provider';

  return true;
end;
$$;

revoke all on function public.update_provider_presence(boolean, double precision, double precision, text) from public, anon;
grant execute on function public.update_provider_presence(boolean, double precision, double precision, text) to authenticated, service_role;

-- ----------------------------------------------------------------------------
-- 2. Extend public.jobs & public.job_offers Non-Destructively
-- ----------------------------------------------------------------------------
alter table public.jobs add column if not exists dispatch_mode text not null default 'compare_offers';
alter table public.jobs add column if not exists requested_date date;
alter table public.jobs add column if not exists preferred_time_window text;
alter table public.jobs add column if not exists schedule_flexibility text;
alter table public.jobs add column if not exists is_safety_sensitive boolean not null default false;
alter table public.jobs add column if not exists related_prior_job_id uuid references public.jobs(id) on delete set null;
alter table public.jobs add column if not exists prior_service_context text;

do $$
begin
  if not exists (
    select 1 from pg_constraint
    where conname = 'jobs_dispatch_mode_check' and conrelid = 'public.jobs'::regclass
  ) then
    alter table public.jobs
      add constraint jobs_dispatch_mode_check
      check (lower(dispatch_mode) in ('compare_offers', 'fastest_available'));
  end if;
end $$;

alter table public.job_offers add column if not exists proposed_availability text;
alter table public.job_offers add column if not exists is_same_price boolean not null default false;
alter table public.job_offers add column if not exists proximity_source text;

-- Prevent duplicate pending offers from the same provider on the same job
create unique index if not exists idx_job_offers_one_pending_per_provider
  on public.job_offers (job_id, provider_id)
  where (lower(coalesce(status, 'pending')) = 'pending' and provider_id is not null);

-- Harden insert trigger to validate dispatch_mode & ensure related_prior_job_id belongs to caller
create or replace function public.validate_job_insert_integrity()
returns trigger
language plpgsql
security definer
set search_path = public
as $$
declare
  jwt_role text := coalesce(auth.jwt() ->> 'role', current_setting('role', true));
  v_caller uuid := auth.uid();
  v_prior_owner uuid;
begin
  if jwt_role != 'service_role' then
    if new.budget_rs is null or new.budget_rs <= 0 then
      raise exception 'Budget / price must be a positive amount.';
    end if;

    new.dispatch_mode := case
      when lower(coalesce(new.dispatch_mode, 'compare_offers')) = 'fastest_available' then 'fastest_available'
      else 'compare_offers'
    end;

    if new.related_prior_job_id is not null then
      select customer_id into v_prior_owner
      from public.jobs
      where id = new.related_prior_job_id;
      if v_prior_owner is null or v_prior_owner is distinct from coalesce(v_caller, new.customer_id) then
        new.related_prior_job_id := null;
        new.prior_service_context := null;
      end if;
    end if;

    new.prior_service_context := nullif(left(trim(coalesce(new.prior_service_context, '')), 260), '');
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

-- Keep dispatch_mode and prior-history metadata immutable on UPDATE outside service_role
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

  -- Immutable identity, pricing model & dispatch metadata columns on direct UPDATE
  new.id := old.id;
  new.customer_id := old.customer_id;
  new.client_request_id := old.client_request_id;
  new.booking_type := old.booking_type;
  new.diagnostic_fee_rs := old.diagnostic_fee_rs;
  new.dispatch_mode := old.dispatch_mode;
  new.related_prior_job_id := old.related_prior_job_id;
  new.prior_service_context := old.prior_service_context;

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

  if old_s in ('completed', 'cancelled') then
    raise exception 'Booking is already in terminal state: %', old_s;
  end if;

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

-- ----------------------------------------------------------------------------
-- 3. Authoritative Spatial, Window & Conflict Dispatch Eligibility Engine
-- ----------------------------------------------------------------------------
create or replace function public.haversine_km(
  lat1 double precision,
  lng1 double precision,
  lat2 double precision,
  lng2 double precision
)
returns double precision
language sql
immutable
as $$
  select 6371.0 * 2.0 * atan2(
    sqrt(
      sin(radians(lat2 - lat1) / 2.0) ^ 2 +
      cos(radians(lat1)) * cos(radians(lat2)) *
      sin(radians(lng2 - lng1) / 2.0) ^ 2
    ),
    sqrt(greatest(0.0, 1.0 - (
      sin(radians(lat2 - lat1) / 2.0) ^ 2 +
      cos(radians(lat1)) * cos(radians(lat2)) *
      sin(radians(lng2 - lng1) / 2.0) ^ 2
    )))
  );
$$;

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

  -- Conflicting confirmed booking guard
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

  -- Missing or stale GPS: NEVER treat stale/missing GPS as verified proximity; allow legitimate area fallback only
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

-- Lightweight boolean helper for RLS policies
create or replace function public.is_provider_eligible_for_job(
  p_provider_id uuid,
  p_job_id uuid,
  p_require_online boolean default false
)
returns boolean
language sql
stable
security definer
set search_path = public
as $$
  select coalesce(
    (select e.eligible from public.evaluate_provider_job_eligibility(p_provider_id, p_job_id, p_require_online, true, 40.0) e limit 1),
    false
  );
$$;

revoke all on function public.is_provider_eligible_for_job(uuid, uuid, boolean) from public, anon;
grant execute on function public.is_provider_eligible_for_job(uuid, uuid, boolean) to authenticated, service_role;

-- Replace overly-broad provider open-job browse policy with shared authoritative eligibility
drop policy if exists "Providers can view open jobs in their category" on public.jobs;
drop policy if exists "Providers can view eligible open jobs" on public.jobs;
create policy "Providers can view eligible open jobs"
  on public.jobs for select
  to authenticated
  using (
    lower(coalesce(status, '')) = 'searching'
    and provider_id is null
    and public.is_provider_eligible_for_job(auth.uid(), id, false)
  );

-- Authoritative RPC for provider open-job discovery (returns distance & proximity source)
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
    j.customer_id,
    j.customer_phone,
    j.customer_name,
    j.category,
    j.category_id,
    j.service_title,
    j.description,
    j.city_area,
    j.full_address,
    j.budget_rs,
    j.agreed_price_rs,
    j.status,
    j.booking_type,
    j.diagnostic_fee_rs,
    j.urgency,
    j.preferred_schedule,
    j.requested_date,
    j.preferred_time_window,
    j.schedule_flexibility,
    j.asset_name,
    j.dispatch_mode,
    j.is_safety_sensitive,
    j.related_prior_job_id,
    j.prior_service_context,
    j.lat,
    j.lng,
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

-- Service-role RPC for FCM dispatch filtering (uses identical eligibility core + prefers closer techs)
create or replace function public.get_eligible_providers_for_job(
  p_job_id uuid,
  p_max_ceiling_km double precision default 40.0
)
returns table (
  provider_id uuid,
  full_name text,
  distance_km double precision,
  proximity_source text
)
language sql
stable
security definer
set search_path = public
as $$
  select
    sp.id as provider_id,
    sp.full_name,
    elig.distance_km,
    elig.proximity_source
  from public.service_providers sp
  cross join lateral public.evaluate_provider_job_eligibility(sp.id, p_job_id, true, true, coalesce(p_max_ceiling_km, 40.0)) elig
  where lower(coalesce(sp.status, '')) = 'approved'
    and sp.is_online = true
    and elig.eligible = true
  order by
    case when elig.proximity_source = 'gps' then 0 else 1 end asc,
    coalesce(elig.distance_km, 9999.0) asc,
    sp.avg_rating desc nulls last
  limit 50;
$$;

revoke all on function public.get_eligible_providers_for_job(uuid, double precision) from public, anon, authenticated;
grant execute on function public.get_eligible_providers_for_job(uuid, double precision) to service_role;

-- ----------------------------------------------------------------------------
-- 4. Marketplace RPCs: Atomic Offer Submission & Dispatch-Mode-Aware Acceptance
-- ----------------------------------------------------------------------------

-- Atomic offer/same-price submission for Compare Offers (and counteroffers in Fastest Available)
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

  select * into v_job from public.jobs where id = p_job_id for update;
  if not found or lower(coalesce(v_job.status, '')) != 'searching' or v_job.provider_id is not null then
    raise exception 'Job is no longer open for offers';
  end if;

  select * into v_elig
  from public.evaluate_provider_job_eligibility(v_caller, p_job_id, false, true, 40.0)
  limit 1;

  if not coalesce(v_elig.eligible, false) then
    raise exception 'Provider is not eligible for this request (%)', coalesce(v_elig.reason, 'ineligible');
  end if;

  select * into v_provider from public.service_providers where id = v_caller;
  v_is_same := (p_offer_price_rs = v_job.budget_rs);

  -- Update existing pending offer or insert new pending offer (prevents duplicate offers)
  select id into v_offer_id
  from public.job_offers
  where job_id = p_job_id
    and provider_id = v_caller
    and lower(coalesce(status, 'pending')) = 'pending'
  for update;

  if found then
    update public.job_offers
    set offer_price_rs = p_offer_price_rs,
        counter_price_rs = p_offer_price_rs,
        distance_km = v_elig.distance_km,
        proximity_source = v_elig.proximity_source,
        provider_rating = coalesce(v_provider.avg_rating, 0),
        offer_note = v_clean_note,
        proposed_availability = v_clean_avail,
        is_same_price = v_is_same,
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
    'pending'
  )
  returning id into v_offer_id;

  return v_offer_id;
end;
$$;

revoke all on function public.submit_job_offer_atomic(uuid, int, text, text) from public, anon;
grant execute on function public.submit_job_offer_atomic(uuid, int, text, text) to authenticated, service_role;

-- Update accept_job_direct_atomic: ONLY allowed in `fastest_available` mode + shared eligibility check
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

  select * into v_elig
  from public.evaluate_provider_job_eligibility(v_caller, p_job_id, false, true, 40.0)
  limit 1;

  if not coalesce(v_elig.eligible, false) then
    raise exception 'Provider is not eligible for direct acceptance (%)', coalesce(v_elig.reason, 'ineligible');
  end if;

  select * into v_provider
  from public.service_providers
  where id = v_caller;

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

-- Harden job_offers direct INSERT policy with eligibility & uniqueness awareness
drop policy if exists "Approved providers can submit job offers" on public.job_offers;
create policy "Approved providers can submit job offers"
  on public.job_offers for insert
  to authenticated
  with check (
    auth.uid() = provider_id
    and status = 'pending'
    and offer_price_rs > 0
    and public.is_provider_eligible_for_job(auth.uid(), job_id, false)
  );

-- ----------------------------------------------------------------------------
-- 5. Safe Retriable Notification Deduplication Support
-- ----------------------------------------------------------------------------
alter table public.notification_events add column if not exists status text not null default 'sent';
alter table public.notification_events add column if not exists attempts int not null default 1;
alter table public.notification_events add column if not exists last_error text;
alter table public.notification_events add column if not exists updated_at timestamptz not null default now();
