-- ============================================================================
-- HomEase — Final Release Hardening & Security Remediation (Phase 5.2)
-- Migration: 20261223_phase5_release_hardening_final.sql
--
-- Non-destructive, backward-compatible remediation addressing:
--   1. Supabase Security Advisor:
--        - Eliminate SECURITY DEFINER view ERROR on public.public_provider_profiles
--          by backing it with RLS-controlled public_provider_directory synced
--          exclusively from approved providers (zero PII columns) and setting
--          WITH (security_invoker = true).
--        - Pin explicit `SET search_path = public` on all 8 mutable functions.
--        - Revoke PUBLIC / anon (and authenticated on trigger & internal helpers)
--          EXECUTE grants across all 12 trigger functions and internal helpers.
--   2. Atomic single-transaction booking + Smart Booking policy activation
--        (`create_job_with_smart_booking_atomic`) with idempotent replay.
--   3. Atomic two-phase AI confirmation claiming + crash-safe lease recovery
--        (`claim_ai_action_confirmation_atomic`, `finalize_ai_action_confirmation_atomic`).
--   4. Atomic offer version/state enforcement INSIDE `submit_job_offer_atomic`
--        and `withdraw_job_offer_atomic` under `FOR UPDATE` row locks.
--   5. Fail-closed AI & Smart Booking governance across `check_and_reserve_ai_budget`,
--        `enable_smart_booking_policy_atomic`, `try_execute_smart_booking_for_job`,
--        and `admin_get_system_health` ($5 / 500c default ceiling preserved).
-- ============================================================================

-- ----------------------------------------------------------------------------
-- 1. Security Advisor Remediation: Non-PII Public Provider Directory + Invoker View
-- ----------------------------------------------------------------------------
create table if not exists public.public_provider_directory (
  id uuid primary key references public.service_providers(id) on delete cascade,
  full_name text,
  profile_photo_url text,
  service_categories text[],
  avg_rating numeric,
  total_jobs integer,
  bio text,
  business_name text,
  city_area text,
  years_of_experience text,
  is_online boolean not null default false,
  updated_at timestamptz not null default now()
);

alter table public.public_provider_directory enable row level security;

drop policy if exists "Public can read approved provider directory" on public.public_provider_directory;
create policy "Public can read approved provider directory"
  on public.public_provider_directory for select
  to anon, authenticated
  using (true);

revoke all on public.public_provider_directory from public;
grant select on public.public_provider_directory to anon, authenticated;
grant all on public.public_provider_directory to service_role;

create or replace function public.sync_public_provider_directory()
returns trigger
language plpgsql
security definer
set search_path = public
as $$
begin
  if tg_op = 'DELETE' then
    delete from public.public_provider_directory where id = old.id;
    return old;
  end if;

  if lower(coalesce(new.status, '')) in ('approved', 'active') then
    insert into public.public_provider_directory (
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
      is_online,
      updated_at
    ) values (
      new.id,
      new.full_name,
      new.profile_photo_url,
      new.service_categories,
      new.avg_rating,
      new.total_jobs,
      new.bio,
      new.business_name,
      new.city_area,
      new.years_of_experience,
      coalesce(new.is_online, false),
      now()
    )
    on conflict (id) do update set
      full_name = excluded.full_name,
      profile_photo_url = excluded.profile_photo_url,
      service_categories = excluded.service_categories,
      avg_rating = excluded.avg_rating,
      total_jobs = excluded.total_jobs,
      bio = excluded.bio,
      business_name = excluded.business_name,
      city_area = excluded.city_area,
      years_of_experience = excluded.years_of_experience,
      is_online = excluded.is_online,
      updated_at = now();
  else
    delete from public.public_provider_directory where id = new.id;
  end if;

  return new;
end;
$$;

revoke all on function public.sync_public_provider_directory() from public, anon, authenticated;
grant execute on function public.sync_public_provider_directory() to service_role;

drop trigger if exists trg_sync_public_provider_directory on public.service_providers;
create trigger trg_sync_public_provider_directory
  after insert or update or delete on public.service_providers
  for each row execute function public.sync_public_provider_directory();

-- Backfill & prune directory deterministically
delete from public.public_provider_directory d
where not exists (
  select 1 from public.service_providers sp
  where sp.id = d.id
    and lower(coalesce(sp.status, '')) in ('approved', 'active')
);

insert into public.public_provider_directory (
  id, full_name, profile_photo_url, service_categories, avg_rating, total_jobs,
  bio, business_name, city_area, years_of_experience, is_online, updated_at
)
select
  sp.id,
  sp.full_name,
  sp.profile_photo_url,
  sp.service_categories,
  sp.avg_rating,
  sp.total_jobs,
  sp.bio,
  sp.business_name,
  sp.city_area,
  sp.years_of_experience,
  coalesce(sp.is_online, false),
  now()
from public.service_providers sp
where lower(coalesce(sp.status, '')) in ('approved', 'active')
on conflict (id) do update set
  full_name = excluded.full_name,
  profile_photo_url = excluded.profile_photo_url,
  service_categories = excluded.service_categories,
  avg_rating = excluded.avg_rating,
  total_jobs = excluded.total_jobs,
  bio = excluded.bio,
  business_name = excluded.business_name,
  city_area = excluded.city_area,
  years_of_experience = excluded.years_of_experience,
  is_online = excluded.is_online,
  updated_at = now();

-- Recreate public_provider_profiles WITHOUT SECURITY DEFINER (strict security_invoker = true)
drop view if exists public.public_provider_profiles;
create view public.public_provider_profiles
with (security_invoker = true)
as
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
from public.public_provider_directory;

revoke all on public.public_provider_profiles from public;
grant select on public.public_provider_profiles to anon, authenticated, service_role;

-- ----------------------------------------------------------------------------
-- 2. Security Advisor Remediation: Pin search_path & Tighten Function Grants
-- ----------------------------------------------------------------------------
alter function public.normalize_category_id(text) set search_path = public;
alter function public.parse_experience_years(text) set search_path = public;
alter function public.is_valid_provider_doc_path(text, uuid) set search_path = public;
alter function public.is_valid_cnic(text) set search_path = public;
alter function public.is_adult_dob(text) set search_path = public;
alter function public.is_valid_provider_payout(text, text) set search_path = public;
alter function public.haversine_km(double precision, double precision, double precision, double precision) set search_path = public;
alter function public.sanitize_scope_text(text) set search_path = public;

-- Revoke direct RPC execute privileges from all trigger functions (PostgreSQL runs triggers internally regardless)
revoke all on function public.dispatch_job_fcm_notification() from public, anon, authenticated;
revoke all on function public.enforce_job_lifecycle_integrity() from public, anon, authenticated;
revoke all on function public.enforce_job_offers_rpc_only() from public, anon, authenticated;
revoke all on function public.enforce_provider_insert_defaults() from public, anon, authenticated;
revoke all on function public.prevent_duplicate_job_rating() from public, anon, authenticated;
revoke all on function public.prevent_provider_self_approval() from public, anon, authenticated;
revoke all on function public.protect_user_verification_fields() from public, anon, authenticated;
revoke all on function public.sync_open_job_broadcasts() from public, anon, authenticated;
revoke all on function public.trg_auto_evaluate_smart_booking() from public, anon, authenticated;
revoke all on function public.trg_cleanup_orchestration_on_job_close() from public, anon, authenticated;
revoke all on function public.update_provider_rating() from public, anon, authenticated;
revoke all on function public.validate_job_insert_integrity() from public, anon, authenticated;

grant execute on function public.dispatch_job_fcm_notification() to service_role;
grant execute on function public.enforce_job_lifecycle_integrity() to service_role;
grant execute on function public.enforce_job_offers_rpc_only() to service_role;
grant execute on function public.enforce_provider_insert_defaults() to service_role;
grant execute on function public.prevent_duplicate_job_rating() to service_role;
grant execute on function public.prevent_provider_self_approval() to service_role;
grant execute on function public.protect_user_verification_fields() to service_role;
grant execute on function public.sync_open_job_broadcasts() to service_role;
grant execute on function public.trg_auto_evaluate_smart_booking() to service_role;
grant execute on function public.trg_cleanup_orchestration_on_job_close() to service_role;
grant execute on function public.update_provider_rating() to service_role;
grant execute on function public.validate_job_insert_integrity() to service_role;

-- Revoke authenticated direct execute on internal-only helper functions
revoke all on function public.require_active_admin(text[]) from public, anon, authenticated;
grant execute on function public.require_active_admin(text[]) to service_role;

revoke all on function public.evaluate_provider_job_eligibility(uuid, uuid, boolean, boolean, double precision) from public, anon, authenticated;
grant execute on function public.evaluate_provider_job_eligibility(uuid, uuid, boolean, boolean, double precision) to service_role;

revoke all on function public.rank_job_offers_internal(uuid, text, integer, numeric, uuid) from public, anon, authenticated;
grant execute on function public.rank_job_offers_internal(uuid, text, integer, numeric, uuid) to service_role;

revoke all on function public.try_execute_smart_booking_for_job(uuid) from public, anon, authenticated;
grant execute on function public.try_execute_smart_booking_for_job(uuid) to service_role;

revoke all on function public.get_eligible_providers_for_job(uuid, double precision) from public, anon, authenticated;
grant execute on function public.get_eligible_providers_for_job(uuid, double precision) to service_role;

revoke all on function public.reconcile_marketplace_orchestration() from public, anon, authenticated;
grant execute on function public.reconcile_marketplace_orchestration() to service_role;

revoke all on function public.run_scheduled_marketplace_reconciliation(text) from public, anon, authenticated;
grant execute on function public.run_scheduled_marketplace_reconciliation(text) to service_role;

-- Keep RLS helper functions restricted strictly to authenticated + service_role (never anon/public)
revoke all on function public.is_active_admin() from public, anon;
grant execute on function public.is_active_admin() to authenticated, service_role;

revoke all on function public.is_provider_eligible_for_job(uuid, uuid, boolean) from public, anon;
grant execute on function public.is_provider_eligible_for_job(uuid, uuid, boolean) to authenticated, service_role;

-- ----------------------------------------------------------------------------
-- 3. Fail-Closed AI & Smart Booking Governance ($5 / 500c Default Preserved)
-- ----------------------------------------------------------------------------
alter table public.ai_orchestration_config
  alter column monthly_budget_cents set default 500;

-- Fail-closed check_and_reserve_ai_budget: NEVER auto-insert permissive config if missing!
create or replace function public.check_and_reserve_ai_budget(
  p_user_id uuid
)
returns table (
  allowed boolean,
  reason text,
  used_today int,
  daily_limit int,
  month_requests int,
  monthly_request_limit int,
  month_cost_cents numeric,
  monthly_budget_cents int,
  ai_enabled boolean,
  actions_enabled boolean
)
language plpgsql
security definer
set search_path = public
as $$
declare
  v_today date := (now() at time zone 'UTC')::date;
  v_month text := to_char(now() at time zone 'UTC', 'YYYY-MM');
  v_cfg public.ai_orchestration_config%rowtype;
  v_daily public.ai_intake_usage%rowtype;
  v_monthly public.ai_monthly_spend%rowtype;
begin
  select * into v_cfg
  from public.ai_orchestration_config
  where id = 'default';

  -- Fail CLOSED when configuration row is absent or unreadable
  if not found then
    return query select
      false,
      'ai_config_unavailable'::text,
      0,
      0,
      0,
      0,
      0::numeric,
      500,
      false,
      false;
    return;
  end if;

  insert into public.ai_monthly_spend (month_key)
  values (v_month)
  on conflict (month_key) do nothing;

  select * into v_monthly
  from public.ai_monthly_spend
  where month_key = v_month
  for update;

  if p_user_id is null then
    return query select false, 'unauthenticated'::text, 0, v_cfg.per_user_daily_limit,
      v_monthly.requests_count, v_cfg.monthly_request_limit, v_monthly.estimated_cost_cents,
      v_cfg.monthly_budget_cents, coalesce(v_cfg.ai_enabled, false), coalesce(v_cfg.actions_enabled, false);
    return;
  end if;

  insert into public.ai_intake_usage (user_id, usage_date, request_count, updated_at)
  values (p_user_id, v_today, 0, now())
  on conflict (user_id, usage_date) do nothing;

  select * into v_daily
  from public.ai_intake_usage
  where user_id = p_user_id and usage_date = v_today
  for update;

  if not coalesce(v_cfg.ai_enabled, false) then
    return query select false, 'ai_disabled'::text, v_daily.request_count, v_cfg.per_user_daily_limit,
      v_monthly.requests_count, v_cfg.monthly_request_limit, v_monthly.estimated_cost_cents,
      v_cfg.monthly_budget_cents, false, coalesce(v_cfg.actions_enabled, false);
    return;
  end if;

  if (v_monthly.estimated_cost_cents + coalesce(v_monthly.reserved_cents, 0)) >= v_cfg.monthly_budget_cents
     or v_monthly.requests_count >= v_cfg.monthly_request_limit then
    update public.ai_monthly_spend
    set rate_limited_count = rate_limited_count + 1,
        updated_at = now()
    where month_key = v_month;

    return query select false, 'monthly_budget_exhausted'::text, v_daily.request_count, v_cfg.per_user_daily_limit,
      v_monthly.requests_count, v_cfg.monthly_request_limit, v_monthly.estimated_cost_cents,
      v_cfg.monthly_budget_cents, v_cfg.ai_enabled, v_cfg.actions_enabled;
    return;
  end if;

  if v_daily.request_count >= v_cfg.per_user_daily_limit then
    update public.ai_monthly_spend
    set rate_limited_count = rate_limited_count + 1,
        updated_at = now()
    where month_key = v_month;

    return query select false, 'daily_user_limit'::text, v_daily.request_count, v_cfg.per_user_daily_limit,
      v_monthly.requests_count, v_cfg.monthly_request_limit, v_monthly.estimated_cost_cents,
      v_cfg.monthly_budget_cents, v_cfg.ai_enabled, v_cfg.actions_enabled;
    return;
  end if;

  update public.ai_intake_usage
  set request_count = request_count + 1,
      updated_at = now()
  where user_id = p_user_id and usage_date = v_today
  returning * into v_daily;

  update public.ai_monthly_spend
  set requests_count = requests_count + 1,
      reserved_cents = reserved_cents + 1.0,
      updated_at = now()
  where month_key = v_month
  returning * into v_monthly;

  return query select true, 'allowed'::text, v_daily.request_count, v_cfg.per_user_daily_limit,
    v_monthly.requests_count, v_cfg.monthly_request_limit, v_monthly.estimated_cost_cents,
    v_cfg.monthly_budget_cents, v_cfg.ai_enabled, v_cfg.actions_enabled;
end;
$$;

revoke all on function public.check_and_reserve_ai_budget(uuid) from public, anon, authenticated;
grant execute on function public.check_and_reserve_ai_budget(uuid) to service_role;

-- Fail-closed Smart Booking evaluation when config is missing or disabled
create or replace function public.try_execute_smart_booking_for_job(
  p_job_id uuid
)
returns jsonb
language plpgsql
security definer
set search_path = public
as $$
declare
  v_job public.jobs%rowtype;
  v_cfg public.ai_orchestration_config%rowtype;
  v_cfg_found boolean := false;
  v_policy public.smart_booking_policies%rowtype;
  v_cand record;
  v_offer public.job_offers%rowtype;
  v_provider public.service_providers%rowtype;
  v_elig record;
  v_auth_price int;
  v_prior_ok boolean;
begin
  if p_job_id is null then
    return jsonb_build_object('executed', false, 'reason', 'invalid_job_id');
  end if;

  select * into v_job
  from public.jobs
  where id = p_job_id
  for update;

  if not found then
    return jsonb_build_object('executed', false, 'reason', 'job_not_found');
  end if;

  if lower(coalesce(v_job.status, '')) != 'searching' or v_job.provider_id is not null then
    update public.smart_booking_policies
    set status = case when lower(coalesce(v_job.status, '')) = 'cancelled' then 'cancelled' else 'expired' end,
        cancelled_at = coalesce(cancelled_at, now()),
        status_reason = 'Booking already assigned or closed',
        updated_at = now()
    where job_id = p_job_id and status = 'active';

    return jsonb_build_object('executed', false, 'reason', 'job_not_searching');
  end if;

  select * into v_policy
  from public.smart_booking_policies
  where job_id = p_job_id
    and status = 'active'
  for update;

  if not found then
    return jsonb_build_object('executed', false, 'reason', 'no_active_policy');
  end if;

  if v_policy.expires_at <= now() then
    update public.smart_booking_policies
    set status = 'expired',
        status_reason = 'Smart Booking wait window elapsed',
        updated_at = now()
    where id = v_policy.id;

    insert into public.smart_booking_evaluations (
      policy_id, job_id, outcome, reason
    ) values (
      v_policy.id, p_job_id, 'expired', 'Smart Booking policy time window elapsed'
    );

    return jsonb_build_object('executed', false, 'reason', 'policy_expired', 'policy_id', v_policy.id);
  end if;

  select * into v_cfg
  from public.ai_orchestration_config
  where id = 'default';
  v_cfg_found := found;

  if not v_cfg_found or not coalesce(v_cfg.smart_booking_enabled, false) then
    insert into public.smart_booking_evaluations (
      policy_id, job_id, outcome, reason
    ) values (
      v_policy.id, p_job_id, 'skipped_kill_switch',
      case when not v_cfg_found then 'AI orchestration config unavailable (fail closed)'
           else 'Smart Booking disabled by Operations kill switch' end
    );
    return jsonb_build_object('executed', false, 'reason', 'kill_switch_active', 'policy_id', v_policy.id);
  end if;

  for v_cand in
    select *
    from public.rank_job_offers_internal(
      p_job_id,
      v_policy.strategy,
      v_policy.max_price_rs,
      v_policy.min_rating,
      v_policy.preferred_prior_provider_id
    )
  loop
    v_prior_ok := (not v_policy.require_prior_provider)
      or (v_policy.preferred_prior_provider_id is not null and v_cand.provider_id = v_policy.preferred_prior_provider_id)
      or v_cand.is_prior_provider;

    if not coalesce(v_cand.eligible, false) then
      insert into public.smart_booking_evaluations (
        policy_id, job_id, offer_id, provider_id, outcome, reason,
        offer_price_rs, provider_rating, distance_km, computed_score
      ) values (
        v_policy.id, p_job_id, v_cand.offer_id, v_cand.provider_id,
        'rejected', coalesce(v_cand.constraint_failure_reason, 'Provider ineligible'),
        v_cand.effective_price_rs, v_cand.provider_rating, v_cand.distance_km, v_cand.score
      );
      continue;
    end if;

    if not coalesce(v_cand.meets_constraints, false) or not v_prior_ok then
      insert into public.smart_booking_evaluations (
        policy_id, job_id, offer_id, provider_id, outcome, reason,
        offer_price_rs, provider_rating, distance_km, computed_score
      ) values (
        v_policy.id, p_job_id, v_cand.offer_id, v_cand.provider_id,
        'rejected',
        case when not v_prior_ok then 'Prior preferred provider required by policy'
             else coalesce(v_cand.constraint_failure_reason, 'Offer outside policy limits') end,
        v_cand.effective_price_rs, v_cand.provider_rating, v_cand.distance_km, v_cand.score
      );
      continue;
    end if;

    select * into v_offer
    from public.job_offers
    where id = v_cand.offer_id
      and job_id = p_job_id
    for update;

    if not found or lower(coalesce(v_offer.status, '')) != 'pending'
       or coalesce(v_offer.version, 1) is distinct from v_cand.offer_version then
      insert into public.smart_booking_evaluations (
        policy_id, job_id, offer_id, provider_id, outcome, reason
      ) values (
        v_policy.id, p_job_id, v_cand.offer_id, v_cand.provider_id,
        'race_lost', 'Offer version or status changed during execution'
      );
      continue;
    end if;

    v_auth_price := coalesce(nullif(v_offer.counter_price_rs, 0), v_offer.offer_price_rs, 0);
    if v_auth_price <= 0 or v_auth_price > v_policy.max_price_rs then
      insert into public.smart_booking_evaluations (
        policy_id, job_id, offer_id, provider_id, outcome, reason, offer_price_rs
      ) values (
        v_policy.id, p_job_id, v_offer.id, v_offer.provider_id,
        'rejected', 'Authoritative price exceeded policy cap at lock time', v_auth_price
      );
      continue;
    end if;

    select * into v_provider
    from public.service_providers
    where id = v_offer.provider_id
    for update;

    if not found or lower(coalesce(v_provider.status, '')) not in ('approved', 'active') then
      insert into public.smart_booking_evaluations (
        policy_id, job_id, offer_id, provider_id, outcome, reason
      ) values (
        v_policy.id, p_job_id, v_offer.id, v_offer.provider_id,
        'rejected', 'Selected provider is no longer approved/active'
      );
      continue;
    end if;

    select * into v_elig
    from public.evaluate_provider_job_eligibility(v_provider.id, p_job_id, false, true, 40.0)
    limit 1;

    if not coalesce(v_elig.eligible, false) then
      insert into public.smart_booking_evaluations (
        policy_id, job_id, offer_id, provider_id, outcome, reason
      ) values (
        v_policy.id, p_job_id, v_offer.id, v_provider.id,
        'rejected', 'Final eligibility/conflict check failed (' || coalesce(v_elig.reason, 'ineligible') || ')'
      );
      continue;
    end if;

    perform set_config('homease.allow_job_acceptance', 'true', true);
    perform set_config('homease.allow_offer_mutation', 'true', true);

    update public.jobs
    set status = 'accepted',
        provider_id = v_provider.id,
        provider_phone = v_provider.phone,
        provider_name = v_provider.full_name,
        agreed_price_rs = v_auth_price,
        accepted_offer_id = v_offer.id,
        assignment_source = 'smart_booking',
        status_updated_at = now()
    where id = p_job_id
      and lower(coalesce(status, '')) = 'searching'
      and provider_id is null;

    if not found then
      insert into public.smart_booking_evaluations (
        policy_id, job_id, offer_id, provider_id, outcome, reason
      ) values (
        v_policy.id, p_job_id, v_offer.id, v_provider.id,
        'race_lost', 'Job was accepted concurrently before Smart Booking committed'
      );
      return jsonb_build_object('executed', false, 'reason', 'race_lost');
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
      and lower(coalesce(status, '')) = 'pending';

    update public.smart_booking_policies
    set status = 'executed',
        selected_offer_id = v_offer.id,
        executed_at = now(),
        status_reason = 'Automatically booked matching specialist',
        updated_at = now()
    where id = v_policy.id;

    update public.dispatch_orchestration_runs
    set status = 'stopped_assigned',
        stop_reason = 'Assigned via Smart Booking',
        next_escalation_at = null,
        updated_at = now()
    where job_id = p_job_id;

    insert into public.smart_booking_evaluations (
      policy_id, job_id, offer_id, provider_id, outcome, reason,
      offer_price_rs, provider_rating, distance_km, computed_score, metadata
    ) values (
      v_policy.id, p_job_id, v_offer.id, v_provider.id,
      'executed', coalesce(v_cand.recommendation_reason, 'Matched all Smart Booking policy constraints'),
      v_auth_price, v_cand.provider_rating, v_elig.distance_km, v_cand.score,
      jsonb_build_object('strategy', v_policy.strategy, 'offer_version', v_offer.version)
    );

    return jsonb_build_object(
      'executed', true,
      'policy_id', v_policy.id,
      'job_id', p_job_id,
      'offer_id', v_offer.id,
      'provider_id', v_provider.id,
      'provider_name', v_provider.full_name,
      'agreed_price_rs', v_auth_price
    );
  end loop;

  return jsonb_build_object('executed', false, 'reason', 'awaiting_qualifying_offer', 'policy_id', v_policy.id);
end;
$$;

revoke all on function public.try_execute_smart_booking_for_job(uuid) from public, anon, authenticated;
grant execute on function public.try_execute_smart_booking_for_job(uuid) to service_role;

-- Fail-closed enable_smart_booking_policy_atomic
create or replace function public.enable_smart_booking_policy_atomic(
  p_job_id uuid,
  p_max_price_rs int,
  p_min_rating numeric default null,
  p_strategy text default 'best_overall',
  p_require_same_schedule boolean default true,
  p_preferred_prior_provider_id uuid default null,
  p_require_prior_provider boolean default false,
  p_max_wait_minutes int default 30,
  p_conversation_id uuid default null,
  p_created_by text default 'manual_ui'
)
returns jsonb
language plpgsql
security definer
set search_path = public
as $$
declare
  v_caller uuid := auth.uid();
  v_jwt_role text := coalesce(auth.jwt() ->> 'role', current_setting('role', true));
  v_job public.jobs%rowtype;
  v_cfg public.ai_orchestration_config%rowtype;
  v_cfg_found boolean := false;
  v_strategy text := coalesce(nullif(lower(trim(p_strategy)), ''), 'best_overall');
  v_wait int := least(greatest(coalesce(p_max_wait_minutes, 30), 5), 240);
  v_next_ver int := 1;
  v_policy public.smart_booking_policies%rowtype;
  v_exec jsonb;
begin
  if p_job_id is null then
    raise exception 'Invalid job identifier';
  end if;
  if p_max_price_rs is null or p_max_price_rs < 200 or p_max_price_rs > 500000 then
    raise exception 'Max budget must be between Rs 200 and Rs 500,000';
  end if;
  if v_strategy not in ('best_overall', 'lowest_price', 'highest_rated', 'nearest', 'prior_trusted') then
    v_strategy := 'best_overall';
  end if;

  select * into v_cfg from public.ai_orchestration_config where id = 'default';
  v_cfg_found := found;
  if not v_cfg_found or not coalesce(v_cfg.smart_booking_enabled, false) then
    raise exception 'Smart Booking is currently paused or unavailable by Operations. Manual offer comparison remains active.';
  end if;

  select * into v_job from public.jobs where id = p_job_id for update;
  if not found then
    raise exception 'Booking not found';
  end if;

  if v_jwt_role != 'service_role' and (v_caller is null or v_caller is distinct from v_job.customer_id) then
    raise exception 'Only the booking customer can enable Smart Booking';
  end if;

  if lower(coalesce(v_job.status, '')) != 'searching' or v_job.provider_id is not null then
    raise exception 'Smart Booking can only be enabled while the booking is searching for specialists';
  end if;

  select coalesce(max(version), 0) + 1 into v_next_ver
  from public.smart_booking_policies
  where job_id = p_job_id;

  update public.smart_booking_policies
  set status = 'cancelled',
      cancelled_at = now(),
      status_reason = 'Superseded by updated Smart Booking policy',
      updated_at = now()
  where job_id = p_job_id and status = 'active';

  insert into public.smart_booking_policies (
    job_id,
    customer_id,
    conversation_id,
    status,
    max_price_rs,
    min_rating,
    strategy,
    require_same_schedule,
    preferred_prior_provider_id,
    require_prior_provider,
    max_wait_minutes,
    expires_at,
    version,
    status_reason,
    created_by
  ) values (
    p_job_id,
    v_job.customer_id,
    p_conversation_id,
    'active',
    p_max_price_rs,
    case when p_min_rating is not null then least(greatest(p_min_rating, 0), 5) else null end,
    v_strategy,
    coalesce(p_require_same_schedule, true),
    p_preferred_prior_provider_id,
    coalesce(p_require_prior_provider, false),
    v_wait,
    now() + make_interval(mins => v_wait),
    v_next_ver,
    'Active and evaluating qualifying offers',
    case when p_created_by = 'concierge' then 'concierge' else 'manual_ui' end
  )
  returning * into v_policy;

  v_exec := public.try_execute_smart_booking_for_job(p_job_id);
  select * into v_policy from public.smart_booking_policies where id = v_policy.id;

  return jsonb_build_object(
    'policy', row_to_json(v_policy),
    'execution', v_exec
  );
end;
$$;

revoke all on function public.enable_smart_booking_policy_atomic(uuid, int, numeric, text, boolean, uuid, boolean, int, uuid, text) from public, anon;
grant execute on function public.enable_smart_booking_policy_atomic(uuid, int, numeric, text, boolean, uuid, boolean, int, uuid, text) to authenticated, service_role;

-- Update admin_get_system_health() fail-closed flag reporting when config row missing
create or replace function public.admin_get_system_health()
returns jsonb
language plpgsql
stable
security definer
set search_path = public
as $$
declare
  v_admin public.admin_users%rowtype;
  v_month_key text := to_char(now() at time zone 'UTC', 'YYYY-MM');
  v_today date := (now() at time zone 'UTC')::date;
  v_otp_used int := 0;
  v_otp_limit int := 200;
  v_otp_updated_at timestamptz := null;
  v_ai_today int := 0;
  v_ai_today_users int := 0;
  v_ai_7d int := 0;
  v_active_theme jsonb := null;
  v_cfg public.ai_orchestration_config%rowtype;
  v_cfg_found boolean := false;
  v_monthly public.ai_monthly_spend%rowtype;
  v_exec_stats record;
  v_outcomes jsonb := '{}'::jsonb;
  v_last_sched_at timestamptz := null;
  v_last_sched_status text := null;
begin
  v_admin := public.require_active_admin(array['super_admin', 'admin', 'reviewer']);

  select paid_attempts, monthly_limit, updated_at
  into v_otp_used, v_otp_limit, v_otp_updated_at
  from public.otp_monthly_spend
  where month_key = v_month_key;

  select coalesce(sum(request_count), 0), count(*)
  into v_ai_today, v_ai_today_users
  from public.ai_intake_usage
  where usage_date = v_today;

  select coalesce(sum(request_count), 0)
  into v_ai_7d
  from public.ai_intake_usage
  where usage_date >= (v_today - interval '6 days')::date;

  select * into v_cfg from public.ai_orchestration_config where id = 'default';
  v_cfg_found := found;

  select * into v_monthly from public.ai_monthly_spend where month_key = v_month_key;

  select
    count(*) filter (where outcome in ('success', 'clarification', 'confirmation_required')) as ok_7d,
    count(*) filter (where outcome in ('failed', 'timeout', 'injection_blocked')) as fail_7d,
    count(*) filter (where outcome = 'blocked_quota') as quota_7d,
    count(*) filter (where outcome = 'blocked_kill_switch') as kill_7d,
    count(*) filter (where confirmation_required = true) as confirm_req_7d,
    count(*) filter (where confirmation_required = false and outcome = 'success') as auto_ok_7d,
    count(*) filter (where action_level = 3 and outcome = 'success') as level3_exec_7d
  into v_exec_stats
  from public.ai_execution_logs
  where created_at >= (now() - interval '7 days');

  select coalesce(jsonb_object_agg(action_name, cnt), '{}'::jsonb)
  into v_outcomes
  from (
    select coalesce(action_name, 'conversation') as action_name, count(*) as cnt
    from public.ai_execution_logs
    where created_at >= (now() - interval '7 days')
    group by 1
  ) sub;

  select started_at, status into v_last_sched_at, v_last_sched_status
  from public.marketplace_scheduler_runs
  order by started_at desc
  limit 1;

  select jsonb_build_object(
    'id', id,
    'name', name,
    'primary_color', primary_color,
    'accent_color', accent_color,
    'background_color', background_color,
    'text_color', text_color
  )
  into v_active_theme
  from public.app_themes
  where is_active = true
  limit 1;

  return jsonb_build_object(
    'server_time_utc', now(),
    'month_key', v_month_key,
    'otp_budget', jsonb_build_object(
      'paid_attempts', coalesce(v_otp_used, 0),
      'monthly_limit', coalesce(v_otp_limit, 200),
      'updated_at', v_otp_updated_at
    ),
    'ai_usage', jsonb_build_object(
      'requests_today', coalesce(v_ai_today, 0),
      'active_users_today', coalesce(v_ai_today_users, 0),
      'requests_last_7d', coalesce(v_ai_7d, 0),
      'per_user_daily_limit', case when v_cfg_found then coalesce(v_cfg.per_user_daily_limit, 30) else 0 end
    ),
    'ai_intelligence', jsonb_build_object(
      'ai_enabled', case when v_cfg_found then coalesce(v_cfg.ai_enabled, false) else false end,
      'actions_enabled', case when v_cfg_found then coalesce(v_cfg.actions_enabled, false) else false end,
      'smart_booking_enabled', case when v_cfg_found then coalesce(v_cfg.smart_booking_enabled, false) else false end,
      'provider_copilot_enabled', case when v_cfg_found then coalesce(v_cfg.provider_copilot_enabled, false) else false end,
      'provider_copilot_actions_enabled', case when v_cfg_found then coalesce(v_cfg.provider_copilot_actions_enabled, false) else false end,
      'monthly_cost_cents', round(coalesce(v_monthly.estimated_cost_cents, 0)::numeric, 2),
      'monthly_budget_cents', coalesce(v_cfg.monthly_budget_cents, 500),
      'monthly_requests', coalesce(v_monthly.requests_count, 0),
      'monthly_request_limit', coalesce(v_cfg.monthly_request_limit, 8000),
      'requests_ok_7d', coalesce(v_exec_stats.ok_7d, 0),
      'requests_failed_7d', coalesce(v_exec_stats.fail_7d, 0),
      'requests_quota_blocked_7d', coalesce(v_exec_stats.quota_7d, 0),
      'requests_kill_blocked_7d', coalesce(v_exec_stats.kill_7d, 0),
      'confirmation_required_7d', coalesce(v_exec_stats.confirm_req_7d, 0),
      'auto_permitted_7d', coalesce(v_exec_stats.auto_ok_7d, 0),
      'level3_executed_7d', coalesce(v_exec_stats.level3_exec_7d, 0),
      'action_counts_7d', v_outcomes
    ),
    'scheduler_summary', jsonb_build_object(
      'last_run_at', v_last_sched_at,
      'last_status', v_last_sched_status
    ),
    'active_theme', v_active_theme
  );
end;
$$;

revoke all on function public.admin_get_system_health() from public, anon;
grant execute on function public.admin_get_system_health() to authenticated, service_role;

-- ----------------------------------------------------------------------------
-- 4. Atomic Job Creation + Smart Booking Policy Activation (Single Transaction)
-- ----------------------------------------------------------------------------
create or replace function public.create_job_with_smart_booking_atomic(
  p_customer_phone text,
  p_customer_name text,
  p_category text,
  p_category_id text,
  p_service_title text,
  p_description text default '',
  p_city_area text default 'Lahore',
  p_full_address text default '',
  p_budget_rs int default 1000,
  p_lat double precision default null,
  p_lng double precision default null,
  p_booking_type text default 'custom_quote',
  p_diagnostic_fee_rs int default 0,
  p_client_request_id uuid default null,
  p_urgency text default 'standard',
  p_preferred_schedule text default null,
  p_asset_name text default null,
  p_dispatch_mode text default 'compare_offers',
  p_requested_date date default null,
  p_preferred_time_window text default null,
  p_schedule_flexibility text default 'same_day',
  p_is_safety_sensitive boolean default false,
  p_related_prior_job_id uuid default null,
  p_prior_service_context text default null,
  p_enable_smart_booking boolean default false,
  p_sb_max_price_rs int default null,
  p_sb_min_rating numeric default null,
  p_sb_strategy text default 'best_overall',
  p_sb_require_same_schedule boolean default true,
  p_sb_preferred_prior_provider_id uuid default null,
  p_sb_require_prior_provider boolean default false,
  p_sb_max_wait_minutes int default 30,
  p_sb_conversation_id uuid default null,
  p_sb_created_by text default 'manual_ui'
)
returns jsonb
language plpgsql
security definer
set search_path = public
as $$
declare
  v_caller uuid := auth.uid();
  v_existing public.jobs%rowtype;
  v_created public.jobs%rowtype;
  v_sb_out jsonb := null;
  v_cat_id text := public.normalize_category_id(coalesce(nullif(trim(p_category_id), ''), p_category));
  v_cat_title text;
  v_booking_type text := case when lower(trim(coalesce(p_booking_type, ''))) in ('instant', 'diagnostic', 'custom_quote')
    then lower(trim(p_booking_type)) else 'custom_quote' end;
  v_dispatch_mode text := case when lower(trim(coalesce(p_dispatch_mode, ''))) = 'fastest_available'
    then 'fastest_available' else 'compare_offers' end;
  v_urgency text := case when lower(trim(coalesce(p_urgency, ''))) in ('urgent', 'standard', 'flexible')
    then lower(trim(p_urgency)) else 'standard' end;
  v_win text := case when lower(trim(coalesce(p_preferred_time_window, ''))) in ('asap', 'morning', 'afternoon', 'evening', 'night', 'anytime')
    then lower(trim(p_preferred_time_window)) else null end;
  v_flex text := case when lower(trim(coalesce(p_schedule_flexibility, ''))) in ('strict', 'same_day', 'flexible')
    then lower(trim(p_schedule_flexibility)) else 'same_day' end;
  v_addr text := left(trim(coalesce(p_full_address, '')), 240);
  v_city text := coalesce(nullif(left(trim(coalesce(p_city_area, '')), 80), ''), 'Lahore');
  v_title text := coalesce(nullif(left(trim(coalesce(p_service_title, '')), 120), ''), 'Home Service');
  v_desc text := coalesce(left(trim(coalesce(p_description, '')), 500), '');
  v_budget int := greatest(200, least(coalesce(p_budget_rs, 1000), 500000));
  v_sb_price int;
  v_cfg public.ai_orchestration_config%rowtype;
  v_existing_pol public.smart_booking_policies%rowtype;
begin
  if v_caller is null then
    raise exception 'Authentication required';
  end if;

  if v_cat_id not in ('plumbing', 'electrical', 'ac_repair', 'appliance_repair') then
    raise exception 'Unsupported service vertical';
  end if;

  if v_addr = '' then
    raise exception 'Please set your service address before submitting the booking.';
  end if;

  v_cat_title := case v_cat_id
    when 'plumbing' then 'Plumbing & Water'
    when 'electrical' then 'Electrical & Power'
    when 'ac_repair' then 'AC & Climate'
    else 'Appliance Repair'
  end;

  -- Idempotency check (client_request_id deduplication)
  if p_client_request_id is not null then
    select * into v_existing
    from public.jobs
    where customer_id = v_caller
      and client_request_id = p_client_request_id
    for update;

    if found then
      select * into v_existing_pol
      from public.smart_booking_policies
      where job_id = v_existing.id
      order by version desc
      limit 1;

      return jsonb_build_object(
        'idempotent_replay', true,
        'job_id', v_existing.id,
        'job', jsonb_build_object(
          'id', v_existing.id,
          'service_title', v_existing.service_title,
          'category_id', v_existing.category_id,
          'budget_rs', v_existing.budget_rs,
          'booking_type', v_existing.booking_type,
          'dispatch_mode', v_existing.dispatch_mode,
          'status', v_existing.status
        ),
        'smart_booking', case when v_existing_pol.id is not null then jsonb_build_object('policy', row_to_json(v_existing_pol), 'execution', jsonb_build_object('executed', v_existing_pol.status = 'executed')) else null end
      );
    end if;
  end if;

  -- Pre-validate Smart Booking BEFORE inserting into jobs so any failure leaves ZERO partial booking
  if coalesce(p_enable_smart_booking, false) then
    select * into v_cfg from public.ai_orchestration_config where id = 'default';
    if not found or not coalesce(v_cfg.smart_booking_enabled, false) then
      raise exception 'Smart Booking is currently paused or unavailable by Operations. Manual offer comparison remains active.';
    end if;
    v_sb_price := coalesce(p_sb_max_price_rs, v_budget);
    if v_sb_price < 200 or v_sb_price > 500000 then
      raise exception 'Max budget must be between Rs 200 and Rs 500,000';
    end if;
  end if;

  begin
    insert into public.jobs (
      customer_id,
      customer_phone,
      customer_name,
      category,
      category_id,
      service_title,
      description,
      city_area,
      full_address,
      budget_rs,
      lat,
      lng,
      status,
      booking_type,
      diagnostic_fee_rs,
      dispatch_mode,
      urgency,
      preferred_schedule,
      requested_date,
      preferred_time_window,
      schedule_flexibility,
      asset_name,
      is_safety_sensitive,
      related_prior_job_id,
      prior_service_context,
      client_request_id
    ) values (
      v_caller,
      coalesce(nullif(trim(coalesce(p_customer_phone, '')), ''), ''),
      coalesce(nullif(left(trim(coalesce(p_customer_name, '')), 80), ''), 'Customer'),
      v_cat_title,
      v_cat_id,
      v_title,
      v_desc,
      v_city,
      v_addr,
      v_budget,
      case when p_lat is not null and p_lat between -90.0 and 90.0 then p_lat else null end,
      case when p_lng is not null and p_lng between -180.0 and 180.0 then p_lng else null end,
      'searching',
      v_booking_type,
      case when v_booking_type = 'diagnostic' then greatest(coalesce(p_diagnostic_fee_rs, 400), 0) else 0 end,
      v_dispatch_mode,
      v_urgency,
      nullif(left(trim(coalesce(p_preferred_schedule, '')), 100), ''),
      p_requested_date,
      v_win,
      v_flex,
      nullif(left(trim(coalesce(p_asset_name, '')), 80), ''),
      coalesce(p_is_safety_sensitive, false),
      p_related_prior_job_id,
      nullif(left(trim(coalesce(p_prior_service_context, '')), 240), ''),
      p_client_request_id
    )
    returning * into v_created;
  exception when unique_violation then
    if p_client_request_id is not null then
      select * into v_existing
      from public.jobs
      where customer_id = v_caller
        and client_request_id = p_client_request_id;
      if found then
        select * into v_existing_pol
        from public.smart_booking_policies
        where job_id = v_existing.id
        order by version desc
        limit 1;
        return jsonb_build_object(
          'idempotent_replay', true,
          'job_id', v_existing.id,
          'job', jsonb_build_object(
            'id', v_existing.id,
            'service_title', v_existing.service_title,
            'category_id', v_existing.category_id,
            'budget_rs', v_existing.budget_rs,
            'booking_type', v_existing.booking_type,
            'dispatch_mode', v_existing.dispatch_mode,
            'status', v_existing.status
          ),
          'smart_booking', case when v_existing_pol.id is not null then jsonb_build_object('policy', row_to_json(v_existing_pol), 'execution', jsonb_build_object('executed', v_existing_pol.status = 'executed')) else null end
        );
      end if;
    end if;
    raise;
  end;

  if coalesce(p_enable_smart_booking, false) then
    -- Same transaction: any failure here atomically rolls back v_created job insert too!
    v_sb_out := public.enable_smart_booking_policy_atomic(
      v_created.id,
      coalesce(p_sb_max_price_rs, v_budget),
      p_sb_min_rating,
      coalesce(p_sb_strategy, 'best_overall'),
      coalesce(p_sb_require_same_schedule, true),
      p_sb_preferred_prior_provider_id,
      coalesce(p_sb_require_prior_provider, false),
      coalesce(p_sb_max_wait_minutes, 30),
      p_sb_conversation_id,
      coalesce(p_sb_created_by, 'manual_ui')
    );
  end if;

  return jsonb_build_object(
    'idempotent_replay', false,
    'job_id', v_created.id,
    'job', jsonb_build_object(
      'id', v_created.id,
      'service_title', v_created.service_title,
      'category_id', v_created.category_id,
      'budget_rs', v_created.budget_rs,
      'booking_type', v_created.booking_type,
      'dispatch_mode', v_created.dispatch_mode,
      'status', v_created.status
    ),
    'smart_booking', v_sb_out
  );
end;
$$;

revoke all on function public.create_job_with_smart_booking_atomic(
  text, text, text, text, text, text, text, text, int, double precision, double precision,
  text, int, uuid, text, text, text, text, date, text, text, boolean, uuid, text,
  boolean, int, numeric, text, boolean, uuid, boolean, int, uuid, text
) from public, anon;
grant execute on function public.create_job_with_smart_booking_atomic(
  text, text, text, text, text, text, text, text, int, double precision, double precision,
  text, int, uuid, text, text, text, text, date, text, text, boolean, uuid, text,
  boolean, int, numeric, text, boolean, uuid, boolean, int, uuid, text
) to authenticated, service_role;

-- ----------------------------------------------------------------------------
-- 5. Atomic AI Confirmation Two-Phase Claim & Lease Recovery
-- ----------------------------------------------------------------------------
alter table public.ai_action_confirmations
  add column if not exists claim_expires_at timestamptz,
  add column if not exists error_message text;

do $$
declare
  v_conname text;
begin
  for v_conname in
    select conname
    from pg_constraint
    where conrelid = 'public.ai_action_confirmations'::regclass
      and contype = 'c'
      and pg_get_constraintdef(oid) like '%status%'
  loop
    execute format('alter table public.ai_action_confirmations drop constraint %I', v_conname);
  end loop;

  alter table public.ai_action_confirmations
    add constraint chk_ai_action_confirmations_status
    check (status in ('pending', 'executing', 'executed', 'expired', 'superseded', 'failed'));
end $$;

create or replace function public.claim_ai_action_confirmation_atomic(
  p_confirmation_id uuid,
  p_caller_id uuid,
  p_assistant_role text,
  p_idempotency_key text default null,
  p_supplied_hash text default null,
  p_legacy_hash text default null
)
returns jsonb
language plpgsql
security definer
set search_path = public
as $$
declare
  v_cfg public.ai_orchestration_config%rowtype;
  v_cfg_found boolean := false;
  v_role text := case when p_assistant_role = 'provider' then 'provider' else 'customer' end;
  v_idemp text := nullif(left(trim(coalesce(p_idempotency_key, '')), 80), '');
  v_prior public.ai_action_confirmations%rowtype;
  v_conf public.ai_action_confirmations%rowtype;
  v_is_prov_action boolean;
  v_recovered boolean := false;
begin
  if p_confirmation_id is null or p_caller_id is null then
    return jsonb_build_object('claim_status', 'invalid_request', 'http_status', 400, 'error', 'confirmation_id is required.');
  end if;

  -- Fail-closed AI governance check inside claim transaction
  select * into v_cfg from public.ai_orchestration_config where id = 'default';
  v_cfg_found := found;

  if not v_cfg_found or not coalesce(v_cfg.actions_enabled, false)
     or (v_role = 'provider' and (not coalesce(v_cfg.provider_copilot_enabled, false) or not coalesce(v_cfg.provider_copilot_actions_enabled, false))) then
    return jsonb_build_object(
      'claim_status', 'blocked_kill_switch',
      'http_status', 503,
      'error_code', case when not v_cfg_found then 'ai_config_unavailable'
                         when v_role = 'provider' then 'provider_copilot_actions_disabled'
                         else 'actions_disabled' end,
      'error', 'AI action execution is temporarily paused by operations. Please complete this action manually.'
    );
  end if;

  -- Check idempotency key under row lock first (handles replays across confirmation IDs)
  if v_idemp is not null then
    select * into v_prior
    from public.ai_action_confirmations
    where customer_id = p_caller_id
      and assistant_role = v_role
      and idempotency_key = v_idemp
    order by created_at desc
    limit 1
    for update;

    if found then
      if v_prior.status = 'executed' then
        return jsonb_build_object(
          'claim_status', 'already_executed',
          'http_status', 200,
          'confirmation', row_to_json(v_prior),
          'result', v_prior.result_summary
        );
      elsif v_prior.status = 'executing' and v_prior.id <> p_confirmation_id and coalesce(v_prior.claim_expires_at, now()) > now() then
        return jsonb_build_object(
          'claim_status', 'in_progress',
          'http_status', 409,
          'error', 'This confirmation is currently being processed. Please wait a moment.'
        );
      end if;
    end if;
  end if;

  select * into v_conf
  from public.ai_action_confirmations
  where id = p_confirmation_id
  for update;

  if not found then
    return jsonb_build_object('claim_status', 'not_found', 'http_status', 404, 'error', 'Confirmation request not found.');
  end if;

  if v_conf.customer_id is distinct from p_caller_id then
    return jsonb_build_object(
      'claim_status', 'blocked_auth',
      'http_status', 403,
      'error_code', 'ownership_mismatch',
      'confirmation', row_to_json(v_conf),
      'error', 'You are not authorized to confirm another account''s action.'
    );
  end if;

  v_is_prov_action := coalesce(v_conf.action_name, '') like 'provider_%';
  if coalesce(v_conf.assistant_role, 'customer') <> v_role
     or (v_role = 'provider' and not v_is_prov_action)
     or (v_role = 'customer' and v_is_prov_action) then
    return jsonb_build_object(
      'claim_status', 'blocked_auth',
      'http_status', 403,
      'error_code', 'cross_role_action_blocked',
      'confirmation', row_to_json(v_conf),
      'error', 'Cross-role action execution is not permitted.'
    );
  end if;

  if v_conf.status = 'executed' then
    return jsonb_build_object(
      'claim_status', 'already_executed',
      'http_status', 200,
      'confirmation', row_to_json(v_conf),
      'result', v_conf.result_summary
    );
  end if;

  if v_conf.status = 'executing' and coalesce(v_conf.claim_expires_at, v_conf.created_at) > now() then
    return jsonb_build_object(
      'claim_status', 'in_progress',
      'http_status', 409,
      'error', 'Confirmation is already executing. Please wait a moment.'
    );
  end if;

  if v_conf.status not in ('pending', 'executing') then
    return jsonb_build_object(
      'claim_status', 'invalid_state',
      'http_status', 409,
      'error', format('This confirmation is no longer valid (%s). Please ask again.', v_conf.status)
    );
  end if;

  -- Check hash parity (supplied hash must match stored payload_hash; optional legacy check)
  if p_supplied_hash is not null and p_supplied_hash <> '' and p_supplied_hash is distinct from v_conf.payload_hash then
    update public.ai_action_confirmations
    set status = 'failed',
        error_message = 'hash_mismatch',
        claim_expires_at = null
    where id = v_conf.id;

    return jsonb_build_object(
      'claim_status', 'hash_mismatch',
      'http_status', 409,
      'error_code', 'hash_mismatch',
      'confirmation', row_to_json(v_conf),
      'error', 'Confirmation integrity check failed. Please generate a new confirmation.'
    );
  end if;

  if v_conf.expires_at <= now() then
    update public.ai_action_confirmations
    set status = 'expired',
        claim_expires_at = null
    where id = v_conf.id;

    return jsonb_build_object(
      'claim_status', 'expired',
      'http_status', 409,
      'error', 'This confirmation expired. Please request a fresh confirmation.'
    );
  end if;

  v_recovered := (v_conf.status = 'executing');

  -- Claim atomically BEFORE executing business logic (eliminates double-confirm concurrency window)
  update public.ai_action_confirmations
  set status = 'executing',
      idempotency_key = coalesce(v_idemp, idempotency_key, id::text),
      claim_expires_at = now() + interval '45 seconds',
      error_message = null
  where id = v_conf.id
  returning * into v_conf;

  return jsonb_build_object(
    'claim_status', 'claimed',
    'recovered_from_lease', v_recovered,
    'http_status', 200,
    'confirmation', row_to_json(v_conf)
  );
end;
$$;

revoke all on function public.claim_ai_action_confirmation_atomic(uuid, uuid, text, text, text, text) from public, anon, authenticated;
grant execute on function public.claim_ai_action_confirmation_atomic(uuid, uuid, text, text, text, text) to service_role;

create or replace function public.finalize_ai_action_confirmation_atomic(
  p_confirmation_id uuid,
  p_status text,
  p_result_summary jsonb default null,
  p_error_message text default null
)
returns public.ai_action_confirmations
language plpgsql
security definer
set search_path = public
as $$
declare
  v_next text := lower(trim(coalesce(p_status, 'failed')));
  v_row public.ai_action_confirmations%rowtype;
begin
  if v_next not in ('pending', 'executed', 'expired', 'failed') then
    v_next := 'failed';
  end if;

  update public.ai_action_confirmations
  set status = v_next,
      result_summary = case when v_next = 'executed' then p_result_summary else result_summary end,
      executed_at = case when v_next = 'executed' then coalesce(executed_at, now()) else executed_at end,
      error_message = nullif(left(trim(coalesce(p_error_message, '')), 240), ''),
      claim_expires_at = null
  where id = p_confirmation_id
  returning * into v_row;

  return v_row;
end;
$$;

revoke all on function public.finalize_ai_action_confirmation_atomic(uuid, text, jsonb, text) from public, anon, authenticated;
grant execute on function public.finalize_ai_action_confirmation_atomic(uuid, text, jsonb, text) to service_role;

-- ----------------------------------------------------------------------------
-- 6. Atomic Offer Version & Status Enforcement Inside Mutation RPCs
-- ----------------------------------------------------------------------------
drop function if exists public.submit_job_offer_atomic(uuid, int, text, text);

create or replace function public.submit_job_offer_atomic(
  p_job_id uuid,
  p_offer_price_rs int,
  p_offer_note text default null,
  p_proposed_availability text default null,
  p_expected_offer_id uuid default null,
  p_expected_version int default null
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
  v_offer public.job_offers%rowtype;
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
  if not found or lower(coalesce(v_provider.status, '')) not in ('approved', 'active') then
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

  -- Enforce atomic optimistic lock inside transaction whenever revising a known offer/version
  if p_expected_offer_id is not null then
    select * into v_offer
    from public.job_offers
    where id = p_expected_offer_id
      and job_id = p_job_id
      and provider_id = v_caller
    for update;

    if not found or lower(coalesce(v_offer.status, '')) != 'pending' then
      raise exception 'Offer is no longer pending (accepted, withdrawn, or declined). Refresh offers and try again.';
    end if;

    if p_expected_version is not null and coalesce(v_offer.version, 1) is distinct from p_expected_version then
      raise exception 'Offer was updated concurrently (expected v%, found v%). Refresh offers and try again.',
        p_expected_version, coalesce(v_offer.version, 1);
    end if;

    v_offer_id := v_offer.id;
  else
    select * into v_offer
    from public.job_offers
    where job_id = p_job_id
      and provider_id = v_caller
      and lower(coalesce(status, 'pending')) = 'pending'
    for update;

    if found then
      if p_expected_version is not null and coalesce(v_offer.version, 1) is distinct from p_expected_version then
        raise exception 'Offer was updated concurrently (expected v%, found v%). Refresh offers and try again.',
          p_expected_version, coalesce(v_offer.version, 1);
      end if;
      v_offer_id := v_offer.id;
    elsif p_expected_version is not null then
      raise exception 'Expected pending offer no longer exists (stale version v%). Refresh offers and try again.', p_expected_version;
    end if;
  end if;

  if v_offer_id is not null then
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

revoke all on function public.submit_job_offer_atomic(uuid, int, text, text, uuid, int) from public, anon;
grant execute on function public.submit_job_offer_atomic(uuid, int, text, text, uuid, int) to authenticated, service_role;

drop function if exists public.withdraw_job_offer_atomic(uuid);

create or replace function public.withdraw_job_offer_atomic(
  p_offer_id uuid,
  p_expected_version int default null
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
    if p_expected_version is not null then
      raise exception 'Offer is no longer pending (status: %). Refresh offers before withdrawing.', v_offer.status;
    end if;
    return false;
  end if;

  if p_expected_version is not null and coalesce(v_offer.version, 1) is distinct from p_expected_version then
    raise exception 'Offer version changed concurrently (expected v%, found v%). Refresh offers before withdrawing.',
      p_expected_version, coalesce(v_offer.version, 1);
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

revoke all on function public.withdraw_job_offer_atomic(uuid, int) from public, anon;
grant execute on function public.withdraw_job_offer_atomic(uuid, int) to authenticated, service_role;
