-- ============================================================================
-- HomEase — Phase 4: Intelligent Marketplace, Bidding & Automated Dispatch
-- Migration: 20261221_phase4_intelligent_marketplace.sql
--
-- Non-destructive, backward-compatible migration adding:
--   1. $5.00 (500c) shared monthly AI budget ceiling & dispatch/automation controls
--   2. Unification of legacy check_and_increment_ai_usage with check_and_reserve_ai_budget
--   3. Provider rating_count tracking & job assignment_source attribution
--   4. Server-authoritative deterministic offer ranking RPC (rank_job_offers)
--   5. Scoped, versioned, revocable Smart Booking policies & evaluation audit logs
--   6. Atomic Smart Booking executor + trigger + concurrency-safe accept RPC sync
--   7. Staged dispatch orchestration runs & background reconciler RPCs
--   8. Admin Ops HQ marketplace intelligence telemetry & kill switch RPCs
-- ============================================================================

-- ----------------------------------------------------------------------------
-- 1. Operational AI Ceiling ($5.00 / 500c) & Marketplace Automation Config
-- ----------------------------------------------------------------------------
alter table public.ai_orchestration_config
  alter column monthly_budget_cents set default 500;

alter table public.ai_orchestration_config
  add column if not exists smart_booking_enabled boolean not null default true,
  add column if not exists dispatch_stage1_radius_km numeric(5,2) not null default 10.0,
  add column if not exists dispatch_stage2_radius_km numeric(5,2) not null default 20.0,
  add column if not exists dispatch_stage3_radius_km numeric(5,2) not null default 40.0,
  add column if not exists dispatch_stage_delay_seconds int not null default 180;

do $$
begin
  if not exists (
    select 1 from pg_constraint where conname = 'chk_ai_orch_dispatch_radii'
  ) then
    alter table public.ai_orchestration_config
      add constraint chk_ai_orch_dispatch_radii
      check (
        dispatch_stage1_radius_km >= 2.0
        and dispatch_stage2_radius_km >= dispatch_stage1_radius_km
        and dispatch_stage3_radius_km >= dispatch_stage2_radius_km
        and dispatch_stage3_radius_km <= 40.0
        and dispatch_stage_delay_seconds between 30 and 1800
      );
  end if;
end;
$$;

update public.ai_orchestration_config
set monthly_budget_cents = 500
where id = 'default'
  and monthly_budget_cents = 1500;

alter table public.ai_monthly_spend
  add column if not exists reserved_cents numeric(12,4) not null default 0 check (reserved_cents >= 0);

-- Harden check_and_reserve_ai_budget with atomic conservative reservation (1c/in-flight req)
-- so concurrent callers at the $5 (500c) ceiling cannot overshoot past remaining headroom.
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

  if not found then
    insert into public.ai_orchestration_config (id) values ('default')
    on conflict (id) do nothing;
    select * into v_cfg from public.ai_orchestration_config where id = 'default';
  end if;

  insert into public.ai_monthly_spend (month_key)
  values (v_month)
  on conflict (month_key) do nothing;

  select * into v_monthly
  from public.ai_monthly_spend
  where month_key = v_month
  for update;

  if p_user_id is null then
    return query select false, 'unauthenticated', 0, v_cfg.per_user_daily_limit,
      v_monthly.requests_count, v_cfg.monthly_request_limit, v_monthly.estimated_cost_cents,
      v_cfg.monthly_budget_cents, v_cfg.ai_enabled, v_cfg.actions_enabled;
    return;
  end if;

  insert into public.ai_intake_usage (user_id, usage_date, request_count, updated_at)
  values (p_user_id, v_today, 0, now())
  on conflict (user_id, usage_date) do nothing;

  select * into v_daily
  from public.ai_intake_usage
  where user_id = p_user_id and usage_date = v_today
  for update;

  if not v_cfg.ai_enabled then
    return query select false, 'ai_disabled', v_daily.request_count, v_cfg.per_user_daily_limit,
      v_monthly.requests_count, v_cfg.monthly_request_limit, v_monthly.estimated_cost_cents,
      v_cfg.monthly_budget_cents, v_cfg.ai_enabled, v_cfg.actions_enabled;
    return;
  end if;

  if (v_monthly.estimated_cost_cents + coalesce(v_monthly.reserved_cents, 0)) >= v_cfg.monthly_budget_cents
     or v_monthly.requests_count >= v_cfg.monthly_request_limit then
    update public.ai_monthly_spend
    set rate_limited_count = rate_limited_count + 1,
        updated_at = now()
    where month_key = v_month;

    return query select false, 'monthly_budget_exhausted', v_daily.request_count, v_cfg.per_user_daily_limit,
      v_monthly.requests_count, v_cfg.monthly_request_limit, v_monthly.estimated_cost_cents,
      v_cfg.monthly_budget_cents, v_cfg.ai_enabled, v_cfg.actions_enabled;
    return;
  end if;

  if v_daily.request_count >= v_cfg.per_user_daily_limit then
    update public.ai_monthly_spend
    set rate_limited_count = rate_limited_count + 1,
        updated_at = now()
    where month_key = v_month;

    return query select false, 'daily_user_limit', v_daily.request_count, v_cfg.per_user_daily_limit,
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

  return query select true, 'allowed', v_daily.request_count, v_cfg.per_user_daily_limit,
    v_monthly.requests_count, v_cfg.monthly_request_limit, v_monthly.estimated_cost_cents,
    v_cfg.monthly_budget_cents, v_cfg.ai_enabled, v_cfg.actions_enabled;
end;
$$;

create or replace function public.record_ai_usage_metrics(
  p_success boolean,
  p_input_tokens int default 0,
  p_output_tokens int default 0,
  p_cost_cents numeric default 0
)
returns void
language plpgsql
security definer
set search_path = public
as $$
declare
  v_month text := to_char(now() at time zone 'UTC', 'YYYY-MM');
begin
  insert into public.ai_monthly_spend (month_key)
  values (v_month)
  on conflict (month_key) do nothing;

  update public.ai_monthly_spend
  set successful_count = successful_count + case when p_success then 1 else 0 end,
      failed_count = failed_count + case when not p_success then 1 else 0 end,
      input_tokens = input_tokens + greatest(coalesce(p_input_tokens, 0), 0),
      output_tokens = output_tokens + greatest(coalesce(p_output_tokens, 0), 0),
      reserved_cents = greatest(coalesce(reserved_cents, 0) - 1.0, 0),
      estimated_cost_cents = estimated_cost_cents + greatest(coalesce(p_cost_cents, 0), 0),
      updated_at = now()
  where month_key = v_month;
end;
$$;

-- Unify detect-category rate/budget check with ai_orchestration_config & shared 500c monthly cap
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
  v_res record;
begin
  select * into v_res
  from public.check_and_reserve_ai_budget(p_user_id)
  limit 1;

  return query select
    coalesce(v_res.allowed, false),
    coalesce(v_res.used_today, 0),
    coalesce(v_res.daily_limit, greatest(coalesce(p_daily_limit, 30), 1));
end;
$$;

revoke all on function public.check_and_increment_ai_usage(uuid, int) from public, anon, authenticated;
grant execute on function public.check_and_increment_ai_usage(uuid, int) to service_role;

-- ----------------------------------------------------------------------------
-- 2. Provider Rating Sample Size & Assignment Source Attribution
-- ----------------------------------------------------------------------------
alter table public.service_providers
  add column if not exists rating_count int not null default 0;

-- Backfill rating_count & avg_rating from verified job_ratings rows without shrinking legacy total_jobs
update public.service_providers sp
set rating_count = coalesce(sub.cnt, 0),
    avg_rating = case when coalesce(sub.cnt, 0) > 0 then sub.avg_val else sp.avg_rating end,
    total_jobs = greatest(coalesce(sp.total_jobs, 0), coalesce(sub.cnt, 0))
from (
  select provider_id, count(*)::int as cnt, round(avg(rating)::numeric, 1) as avg_val
  from public.job_ratings
  group by provider_id
) sub
where sp.id = sub.provider_id;

create or replace function public.update_provider_rating()
returns trigger
language plpgsql
security definer
set search_path = public
as $$
declare
  v_avg numeric;
  v_cnt int;
begin
  select round(avg(rating)::numeric, 1), count(*)::int
  into v_avg, v_cnt
  from public.job_ratings
  where provider_id = new.provider_id;

  update public.service_providers
  set avg_rating = coalesce(v_avg, 0),
      rating_count = coalesce(v_cnt, 0),
      total_jobs = greatest(coalesce(total_jobs, 0), coalesce(v_cnt, 0))
  where id = new.provider_id;

  return new;
end;
$$;

alter table public.jobs
  add column if not exists assignment_source text not null default 'manual';

do $$
begin
  if not exists (
    select 1 from pg_constraint where conname = 'chk_jobs_assignment_source'
  ) then
    alter table public.jobs
      add constraint chk_jobs_assignment_source
      check (assignment_source in ('manual', 'fastest_available', 'smart_booking'));
  end if;
end;
$$;

-- ----------------------------------------------------------------------------
-- 3. Smart Booking Policies, Audit Logs & Staged Dispatch Tracking
-- ----------------------------------------------------------------------------
create table if not exists public.smart_booking_policies (
  id uuid primary key default gen_random_uuid(),
  job_id uuid not null references public.jobs(id) on delete cascade,
  customer_id uuid not null references public.users(id),
  conversation_id uuid references public.ai_conversations(id) on delete set null,
  status text not null default 'active' check (
    status in ('active', 'executed', 'cancelled', 'expired', 'failed')
  ),
  max_price_rs int not null check (max_price_rs between 200 and 500000),
  min_rating numeric(3,2) check (min_rating is null or (min_rating >= 0 and min_rating <= 5)),
  strategy text not null default 'best_overall' check (
    strategy in ('best_overall', 'lowest_price', 'highest_rated', 'nearest', 'prior_trusted')
  ),
  require_same_schedule boolean not null default true,
  preferred_prior_provider_id uuid references public.service_providers(id) on delete set null,
  require_prior_provider boolean not null default false,
  max_wait_minutes int not null default 30 check (max_wait_minutes between 5 and 240),
  expires_at timestamptz not null,
  version int not null default 1 check (version >= 1),
  selected_offer_id uuid references public.job_offers(id) on delete set null,
  status_reason text,
  created_by text not null default 'manual_ui' check (created_by in ('concierge', 'manual_ui')),
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now(),
  executed_at timestamptz,
  cancelled_at timestamptz
);

create unique index if not exists uq_smart_booking_active_job
  on public.smart_booking_policies(job_id)
  where status = 'active';

create index if not exists idx_smart_booking_customer_status
  on public.smart_booking_policies(customer_id, status, expires_at desc);

alter table public.smart_booking_policies enable row level security;

drop policy if exists "Customers read own smart booking policies" on public.smart_booking_policies;
create policy "Customers read own smart booking policies"
  on public.smart_booking_policies for select
  using (customer_id = auth.uid());
-- Zero client INSERT/UPDATE/DELETE policies: created/cancelled exclusively via atomic RPCs.

create table if not exists public.smart_booking_evaluations (
  id uuid primary key default gen_random_uuid(),
  policy_id uuid references public.smart_booking_policies(id) on delete cascade,
  job_id uuid not null references public.jobs(id) on delete cascade,
  offer_id uuid references public.job_offers(id) on delete set null,
  provider_id uuid references public.service_providers(id) on delete set null,
  outcome text not null check (
    outcome in ('qualified', 'rejected', 'executed', 'skipped_kill_switch', 'expired', 'race_lost', 'failed')
  ),
  reason text not null,
  offer_price_rs int,
  provider_rating numeric(3,2),
  distance_km double precision,
  computed_score numeric(6,2),
  metadata jsonb not null default '{}'::jsonb,
  created_at timestamptz not null default now()
);

create index if not exists idx_smart_booking_evals_policy
  on public.smart_booking_evaluations(policy_id, created_at desc);
create index if not exists idx_smart_booking_evals_created
  on public.smart_booking_evaluations(created_at desc);

alter table public.smart_booking_evaluations enable row level security;
-- Zero client policies: read in aggregate via admin_get_marketplace_intelligence().

create table if not exists public.dispatch_orchestration_runs (
  job_id uuid primary key references public.jobs(id) on delete cascade,
  current_stage int not null default 1 check (current_stage between 1 and 3),
  stage_1_radius_km numeric(5,2) not null default 10.0,
  stage_2_radius_km numeric(5,2) not null default 20.0,
  stage_3_radius_km numeric(5,2) not null default 40.0,
  max_radius_km numeric(5,2) not null default 40.0,
  eligible_count_last int not null default 0,
  notified_count_total int not null default 0,
  status text not null default 'active' check (
    status in ('active', 'stopped_assigned', 'stopped_cancelled', 'exhausted_radius')
  ),
  stop_reason text,
  next_escalation_at timestamptz,
  last_dispatched_at timestamptz,
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now()
);

create index if not exists idx_dispatch_runs_status_next
  on public.dispatch_orchestration_runs(status, next_escalation_at);

alter table public.dispatch_orchestration_runs enable row level security;
-- Zero direct client policies; customers inspect safe summary via get_customer_dispatch_status().

-- Update ai_action_confirmations allowlist to include Smart Booking confirmation
do $$
declare
  v_conname text;
begin
  for v_conname in
    select conname
    from pg_constraint
    where conrelid = 'public.ai_action_confirmations'::regclass
      and contype = 'c'
      and pg_get_constraintdef(oid) ilike '%action_name%'
  loop
    execute format('alter table public.ai_action_confirmations drop constraint %I', v_conname);
  end loop;

  alter table public.ai_action_confirmations
    add constraint chk_ai_action_confirmations_action_name
    check (
      action_name in (
        'submit_service_request',
        'accept_job_offer',
        'approve_diagnostic_quote',
        'cancel_booking',
        'reschedule_booking',
        'enable_smart_booking',
        'adjust_booking_budget'
      )
    );
end;
$$;

-- ----------------------------------------------------------------------------
-- 4. Server-Authoritative Deterministic Provider & Offer Ranking Engine
-- ----------------------------------------------------------------------------
-- Internal privilege-separated ranking core (invoked by try_execute_smart_booking_for_job & rank_job_offers)
create or replace function public.rank_job_offers_internal(
  p_job_id uuid,
  p_strategy text default 'best_overall',
  p_max_price_rs int default null,
  p_min_rating numeric default null,
  p_prior_provider_id uuid default null
)
returns table (
  offer_id uuid,
  job_id uuid,
  provider_id uuid,
  provider_name text,
  effective_price_rs int,
  price_scope text,
  is_same_price boolean,
  offer_version int,
  provider_rating numeric,
  rating_count int,
  completed_jobs int,
  experience_years int,
  is_online boolean,
  distance_km double precision,
  proximity_source text,
  is_prior_provider boolean,
  prior_positive_history boolean,
  eligible boolean,
  ineligible_reason text,
  meets_constraints boolean,
  constraint_failure_reason text,
  score numeric,
  rank_position int,
  is_recommended boolean,
  recommendation_reason text,
  proposed_availability text,
  offer_note text,
  created_at timestamptz
)
language plpgsql
stable
security definer
set search_path = public
as $$
declare
  v_job public.jobs%rowtype;
  v_strategy text := coalesce(nullif(lower(trim(p_strategy)), ''), 'best_overall');
  v_max_offer_price int := 1;
  v_budget int := 1000;
  v_prior_provider uuid := p_prior_provider_id;
begin
  if p_job_id is null then
    raise exception 'Invalid job identifier';
  end if;

  if v_strategy not in ('best_overall', 'lowest_price', 'highest_rated', 'nearest', 'prior_trusted') then
    v_strategy := 'best_overall';
  end if;

  select * into v_job from public.jobs where id = p_job_id;
  if not found then
    return;
  end if;

  v_budget := greatest(coalesce(v_job.budget_rs, 1000), 200);

  if v_prior_provider is null and v_job.related_prior_job_id is not null then
    select j_prior.provider_id into v_prior_provider
    from public.jobs j_prior
    where j_prior.id = v_job.related_prior_job_id
      and j_prior.customer_id = v_job.customer_id
      and lower(coalesce(j_prior.status, '')) = 'completed'
    limit 1;
  end if;

  select greatest(
    v_budget,
    coalesce(max(coalesce(nullif(o.counter_price_rs, 0), o.offer_price_rs, v_budget)), v_budget)
  )
  into v_max_offer_price
  from public.job_offers o
  where o.job_id = p_job_id
    and lower(coalesce(o.status, '')) = 'pending';

  return query
  with evaluated as (
    select
      o.id as _offer_id,
      o.job_id as _job_id,
      o.provider_id as _provider_id,
      coalesce(nullif(trim(sp.full_name), ''), nullif(trim(o.provider_name), ''), 'Technician') as _provider_name,
      coalesce(nullif(o.counter_price_rs, 0), o.offer_price_rs, v_budget)::int as _effective_price,
      case
        when lower(coalesce(v_job.booking_type, 'custom_quote')) = 'diagnostic'
          then 'diagnostic_inspection_fee'
        else 'full_job_offer'
      end as _price_scope,
      coalesce(o.is_same_price, false) as _is_same_price,
      coalesce(o.version, 1) as _offer_version,
      coalesce(sp.avg_rating, 0)::numeric(3,1) as _raw_rating,
      coalesce(sp.rating_count, 0) as _rating_count,
      coalesce(sp.total_jobs, 0) as _completed_jobs,
      greatest(coalesce(public.parse_experience_years(sp.years_of_experience), 0), 0) as _experience_years,
      coalesce(sp.is_online, false) as _is_online,
      coalesce(elig.distance_km, o.distance_km) as _distance_km,
      coalesce(elig.proximity_source, o.proximity_source, 'uncertain') as _proximity_source,
      coalesce(elig.eligible, false) as _eligible,
      coalesce(elig.reason, 'ineligible') as _ineligible_reason,
      (v_prior_provider is not null and o.provider_id = v_prior_provider) as _is_prior_provider,
      exists (
        select 1
        from public.job_ratings jr
        where jr.customer_id = v_job.customer_id
          and jr.provider_id = o.provider_id
          and jr.rating >= 4
      ) as _prior_positive,
      o.proposed_availability as _proposed_availability,
      o.offer_note as _offer_note,
      o.created_at as _created_at
    from public.job_offers o
    join public.service_providers sp on sp.id = o.provider_id
    cross join lateral public.evaluate_provider_job_eligibility(sp.id, p_job_id, false, true, 40.0) elig
    where o.job_id = p_job_id
      and lower(coalesce(o.status, '')) = 'pending'
  ),
  scored as (
    select
      e.*,
      -- Constraint validation for budget / rating caps
      (
        e._eligible = true
        and e._effective_price > 0
        and (p_max_price_rs is null or e._effective_price <= p_max_price_rs)
        and (
          p_min_rating is null
          or (e._rating_count > 0 and e._raw_rating >= p_min_rating)
        )
      ) as _meets_constraints,
      case
        when not e._eligible then 'Provider no longer eligible (' || e._ineligible_reason || ')'
        when p_max_price_rs is not null and e._effective_price > p_max_price_rs
          then 'Price Rs ' || e._effective_price || ' exceeds max budget Rs ' || p_max_price_rs
        when p_min_rating is not null and (e._rating_count = 0 or e._raw_rating < p_min_rating)
          then case
            when e._rating_count = 0 then 'Minimum rating ' || round(p_min_rating, 1) || ' required (no ratings yet)'
            else 'Rating ' || round(e._raw_rating, 1) || ' below minimum ' || round(p_min_rating, 1)
          end
        else null
      end as _constraint_reason,
      -- Deterministic composite score (0..100) using verified data only; fair neutral baseline for newcomers
      round((
        -- Price component (up to 36 pts)
        (1.0 - least(e._effective_price::double precision / greatest(v_max_offer_price * 1.35, 1.0), 1.0)) * 36.0
        + case when e._effective_price <= v_budget then 4.0 else 0.0 end
        -- Rating component with Bayesian smoothing & newcomer baseline (up to 24 pts)
        + (
          (
            case
              when e._rating_count = 0 then 4.25
              else ((e._raw_rating::double precision * e._rating_count) + (4.25 * 3.0)) / (e._rating_count + 3.0)
            end - 1.0
          ) / 4.0
        ) * 24.0
        -- Proximity component distinguishing fresh GPS from coarse area fallback (up to 20 pts)
        + case
            when e._proximity_source = 'gps' and e._distance_km is not null
              then (1.0 - least(e._distance_km / 25.0, 1.0)) * 20.0
            when e._proximity_source = 'service_area_fallback' then 9.0
            else 3.0
          end
        -- Experience, completed jobs & availability readiness (up to 10 pts)
        + least(e._completed_jobs, 30) / 30.0 * 5.0
        + least(e._experience_years, 10) / 10.0 * 3.0
        + case when e._is_online then 2.0 else 0.0 end
        -- Prior trusted positive history boost (up to 6 pts)
        + case
            when e._prior_positive then 6.0
            when e._is_prior_provider then 4.0
            else 0.0
          end
      )::numeric, 2) as _score
    from evaluated e
  ),
  ordered as (
    select
      s.*,
      row_number() over (
        order by
          s._eligible desc,
          case
            when v_strategy = 'lowest_price' then s._effective_price::double precision
            when v_strategy = 'highest_rated' then
              -(case
                  when s._rating_count = 0 then 4.1
                  else ((s._raw_rating::double precision * s._rating_count) + (4.2 * 2.0)) / (s._rating_count + 2.0)
                end)
            when v_strategy = 'nearest' then
              (case when s._proximity_source = 'gps' and s._distance_km is not null then s._distance_km else 999.0 + coalesce(s._distance_km, 50.0) end)
            when v_strategy = 'prior_trusted' then
              -(case when s._prior_positive then 2 else case when s._is_prior_provider then 1 else 0 end end)
            else -(s._score::double precision)
          end asc,
          s._score desc,
          s._effective_price asc,
          s._created_at asc
      )::int as _rank_pos
    from scored s
  )
  select
    o._offer_id,
    o._job_id,
    o._provider_id,
    o._provider_name,
    o._effective_price,
    o._price_scope,
    o._is_same_price,
    o._offer_version,
    o._raw_rating,
    o._rating_count,
    o._completed_jobs,
    o._experience_years,
    o._is_online,
    o._distance_km,
    o._proximity_source,
    o._is_prior_provider,
    o._prior_positive,
    o._eligible,
    o._ineligible_reason,
    o._meets_constraints,
    o._constraint_reason,
    o._score,
    o._rank_pos,
    (o._eligible and o._rank_pos = 1) as is_recommended,
    trim(both ' · ' from concat_ws(
      ' · ',
      case when o._prior_positive then 'Trusted from your past visit'
           when o._is_prior_provider then 'Serviced your home before'
           else null end,
      case when o._effective_price <= v_budget then 'Within budget (Rs ' || o._effective_price || ')'
           else 'Rs ' || (o._effective_price - v_budget) || ' over initial budget' end,
      case when o._rating_count = 0 then 'New verified specialist'
           else round(o._raw_rating, 1) || '★ (' || o._rating_count || ' reviews)' end,
      case when o._proximity_source = 'gps' and o._distance_km is not null
             then round(o._distance_km::numeric, 1) || ' km straight-line'
           else 'Area match (GPS distance unconfirmed)' end
    )) as recommendation_reason,
    o._proposed_availability,
    o._offer_note,
    o._created_at
  from ordered o
  order by o._rank_pos asc;
end;
$$;

revoke all on function public.rank_job_offers_internal(uuid, text, int, numeric, uuid) from public, anon, authenticated;
grant execute on function public.rank_job_offers_internal(uuid, text, int, numeric, uuid) to service_role;

create or replace function public.rank_job_offers(
  p_job_id uuid,
  p_strategy text default 'best_overall',
  p_max_price_rs int default null,
  p_min_rating numeric default null,
  p_prior_provider_id uuid default null
)
returns table (
  offer_id uuid,
  job_id uuid,
  provider_id uuid,
  provider_name text,
  effective_price_rs int,
  price_scope text,
  is_same_price boolean,
  offer_version int,
  provider_rating numeric,
  rating_count int,
  completed_jobs int,
  experience_years int,
  is_online boolean,
  distance_km double precision,
  proximity_source text,
  is_prior_provider boolean,
  prior_positive_history boolean,
  eligible boolean,
  ineligible_reason text,
  meets_constraints boolean,
  constraint_failure_reason text,
  score numeric,
  rank_position int,
  is_recommended boolean,
  recommendation_reason text,
  proposed_availability text,
  offer_note text,
  created_at timestamptz
)
language plpgsql
stable
security definer
set search_path = public
as $$
declare
  v_caller uuid := auth.uid();
  v_jwt_role text := coalesce(auth.jwt() ->> 'role', current_setting('role', true));
  v_job public.jobs%rowtype;
begin
  if p_job_id is null then
    raise exception 'Invalid job identifier';
  end if;

  select * into v_job from public.jobs where id = p_job_id;
  if not found then
    return;
  end if;

  if v_jwt_role != 'service_role' then
    if v_caller is null or v_caller is distinct from v_job.customer_id then
      raise exception 'Only the booking customer can view ranked offers';
    end if;
  end if;

  return query
  select *
  from public.rank_job_offers_internal(
    p_job_id,
    p_strategy,
    p_max_price_rs,
    p_min_rating,
    p_prior_provider_id
  );
end;
$$;

revoke all on function public.rank_job_offers(uuid, text, int, numeric, uuid) from public, anon;
grant execute on function public.rank_job_offers(uuid, text, int, numeric, uuid) to authenticated, service_role;

-- ----------------------------------------------------------------------------
-- 5. Safe Atomic Smart Booking Executor & Policy Lifecycle RPCs
-- ----------------------------------------------------------------------------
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

  -- Lock job row FIRST (canonical lock order matching accept_job_offer_atomic)
  select * into v_job
  from public.jobs
  where id = p_job_id
  for update;

  if not found then
    return jsonb_build_object('executed', false, 'reason', 'job_not_found');
  end if;

  if lower(coalesce(v_job.status, '')) != 'searching' or v_job.provider_id is not null then
    -- Close any stale active policy if the job already left searching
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

  if not coalesce(v_cfg.smart_booking_enabled, true) then
    insert into public.smart_booking_evaluations (
      policy_id, job_id, outcome, reason
    ) values (
      v_policy.id, p_job_id, 'skipped_kill_switch', 'Smart Booking disabled by Operations kill switch'
    );
    return jsonb_build_object('executed', false, 'reason', 'kill_switch_active', 'policy_id', v_policy.id);
  end if;

  -- Evaluate deterministic ranked offers against policy constraints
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

    -- Candidate qualifies: lock offer -> lock provider (exact canonical order)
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

    -- All checks passed: perform atomic assignment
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

create or replace function public.trg_auto_evaluate_smart_booking()
returns trigger
language plpgsql
security definer
set search_path = public
as $$
begin
  if lower(coalesce(new.status, '')) = 'pending' and pg_trigger_depth() <= 1 then
    perform public.try_execute_smart_booking_for_job(new.job_id);
  end if;
  return new;
end;
$$;

drop trigger if exists z_trg_auto_evaluate_smart_booking on public.job_offers;
create trigger z_trg_auto_evaluate_smart_booking
after insert or update on public.job_offers
for each row execute function public.trg_auto_evaluate_smart_booking();

-- Enable Smart Booking policy (scoped, versioned, revocable) & execute immediately if offer already qualifies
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
  if not coalesce(v_cfg.smart_booking_enabled, true) then
    raise exception 'Smart Booking is currently paused by Operations. Manual offer comparison remains active.';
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

create or replace function public.cancel_smart_booking_policy_atomic(
  p_job_id uuid,
  p_policy_id uuid default null,
  p_reason text default 'Stopped by customer'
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
  v_policy public.smart_booking_policies%rowtype;
begin
  if p_job_id is null then
    raise exception 'Invalid job identifier';
  end if;

  select * into v_job from public.jobs where id = p_job_id for update;
  if not found then
    return jsonb_build_object('cancelled', false, 'reason', 'job_not_found');
  end if;

  if v_jwt_role != 'service_role' and (v_caller is null or v_caller is distinct from v_job.customer_id) then
    raise exception 'Only the booking customer can stop Smart Booking';
  end if;

  select * into v_policy
  from public.smart_booking_policies
  where job_id = p_job_id
    and status = 'active'
    and (p_policy_id is null or id = p_policy_id)
  for update;

  if not found then
    return jsonb_build_object('cancelled', false, 'reason', 'no_active_policy');
  end if;

  update public.smart_booking_policies
  set status = 'cancelled',
      cancelled_at = now(),
      status_reason = left(coalesce(nullif(trim(p_reason), ''), 'Stopped by customer'), 200),
      updated_at = now()
  where id = v_policy.id
  returning * into v_policy;

  return jsonb_build_object('cancelled', true, 'policy', row_to_json(v_policy));
end;
$$;

revoke all on function public.cancel_smart_booking_policy_atomic(uuid, uuid, text) from public, anon;
grant execute on function public.cancel_smart_booking_policy_atomic(uuid, uuid, text) to authenticated, service_role;

-- Update accept_job_offer_atomic and accept_job_direct_atomic to stay synchronized
-- with dispatch_orchestration_runs, smart_booking_policies, and assignment_source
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

  select * into v_job
  from public.jobs
  where id = p_job_id
  for update;

  if not found then
    raise exception 'Job not found';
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

  if p_agreed_price_rs is not null and p_agreed_price_rs is distinct from v_authoritative_price then
    raise exception 'Offer price changed to Rs % while reviewing. Refresh to confirm the latest offer.', v_authoritative_price;
  end if;

  if p_expected_version is not null and p_expected_version is distinct from coalesce(v_offer.version, 1) then
    raise exception 'Offer was updated while reviewing. Please review the latest offer terms.';
  end if;

  select * into v_provider
  from public.service_providers sp
  where sp.id = v_offer.provider_id
  for update;

  if not found or coalesce(lower(v_provider.status), '') not in ('approved', 'active') then
    raise exception 'Selected provider is no longer approved';
  end if;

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
      assignment_source = 'manual',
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

  update public.smart_booking_policies
  set status = 'cancelled',
      cancelled_at = now(),
      status_reason = 'Manual offer accepted by customer',
      updated_at = now()
  where job_id = p_job_id and status = 'active';

  update public.dispatch_orchestration_runs
  set status = 'stopped_assigned',
      stop_reason = 'Manual offer accepted',
      next_escalation_at = null,
      updated_at = now()
  where job_id = p_job_id;

  return true;
end;
$$;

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

  select * into v_provider
  from public.service_providers
  where id = v_caller
  for update;

  if not found or coalesce(lower(v_provider.status), '') not in ('approved', 'active') then
    raise exception 'Only approved providers can accept jobs';
  end if;

  select * into v_elig
  from public.evaluate_provider_job_eligibility(v_caller, p_job_id, true, true, 40.0)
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
      assignment_source = 'fastest_available',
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

  update public.smart_booking_policies
  set status = 'cancelled',
      cancelled_at = now(),
      status_reason = 'Accepted in fastest available mode',
      updated_at = now()
  where job_id = p_job_id and status = 'active';

  update public.dispatch_orchestration_runs
  set status = 'stopped_assigned',
      stop_reason = 'Accepted in fastest available mode',
      next_escalation_at = null,
      updated_at = now()
  where job_id = p_job_id;

  return true;
end;
$$;

-- Trigger on jobs cancellation/completion to close active automation/dispatch runs
create or replace function public.trg_cleanup_orchestration_on_job_close()
returns trigger
language plpgsql
security definer
set search_path = public
as $$
begin
  if lower(coalesce(old.status, '')) = 'searching'
     and lower(coalesce(new.status, '')) != 'searching' then
    if lower(coalesce(new.status, '')) = 'cancelled' then
      update public.smart_booking_policies
      set status = 'cancelled',
          cancelled_at = coalesce(cancelled_at, now()),
          status_reason = coalesce(nullif(new.cancellation_reason, ''), 'Booking cancelled'),
          updated_at = now()
      where job_id = new.id and status = 'active';

      update public.dispatch_orchestration_runs
      set status = 'stopped_cancelled',
          stop_reason = 'Booking cancelled',
          next_escalation_at = null,
          updated_at = now()
      where job_id = new.id and status = 'active';
    else
      update public.dispatch_orchestration_runs
      set status = 'stopped_assigned',
          stop_reason = 'Booking left searching stage',
          next_escalation_at = null,
          updated_at = now()
      where job_id = new.id and status = 'active';
    end if;
  end if;
  return new;
end;
$$;

drop trigger if exists z_trg_cleanup_orchestration_on_job_close on public.jobs;
create trigger z_trg_cleanup_orchestration_on_job_close
after update of status on public.jobs
for each row execute function public.trg_cleanup_orchestration_on_job_close();

-- ----------------------------------------------------------------------------
-- 6. Staged Dispatch & Reconciler Helpers
-- ----------------------------------------------------------------------------
create or replace function public.get_customer_dispatch_status(
  p_job_id uuid
)
returns jsonb
language plpgsql
stable
security definer
set search_path = public
as $$
declare
  v_caller uuid := auth.uid();
  v_job public.jobs%rowtype;
  v_run public.dispatch_orchestration_runs%rowtype;
  v_policy public.smart_booking_policies%rowtype;
  v_offers_count int := 0;
  v_eligible_online int := 0;
  v_stage_radius numeric := 10.0;
begin
  if p_job_id is null or v_caller is null then
    raise exception 'Authentication and job id required';
  end if;

  select * into v_job from public.jobs where id = p_job_id;
  if not found or v_job.customer_id is distinct from v_caller then
    raise exception 'Booking not found in your account';
  end if;

  select * into v_run from public.dispatch_orchestration_runs where job_id = p_job_id;
  select * into v_policy
  from public.smart_booking_policies
  where job_id = p_job_id
  order by created_at desc
  limit 1;

  select count(*)::int into v_offers_count
  from public.job_offers
  where job_id = p_job_id and lower(coalesce(status, '')) = 'pending';

  if v_run.job_id is not null then
    v_stage_radius := case v_run.current_stage
      when 1 then v_run.stage_1_radius_km
      when 2 then v_run.stage_2_radius_km
      else v_run.stage_3_radius_km
    end;
  end if;

  if lower(coalesce(v_job.status, '')) = 'searching' then
    select count(*)::int into v_eligible_online
    from public.service_providers sp
    cross join lateral public.evaluate_provider_job_eligibility(sp.id, p_job_id, true, true, v_stage_radius::double precision) elig
    where elig.eligible = true;
  end if;

  return jsonb_build_object(
    'job_id', v_job.id,
    'job_status', v_job.status,
    'assignment_source', v_job.assignment_source,
    'pending_offers_count', v_offers_count,
    'eligible_online_count', greatest(v_eligible_online, coalesce(v_run.eligible_count_last, 0)),
    'dispatch_run', case when v_run.job_id is null then null else jsonb_build_object(
      'current_stage', v_run.current_stage,
      'stage_radius_km', v_stage_radius,
      'max_radius_km', v_run.max_radius_km,
      'notified_count_total', v_run.notified_count_total,
      'status', v_run.status,
      'next_escalation_at', v_run.next_escalation_at
    ) end,
    'latest_policy', case when v_policy.id is null then null else row_to_json(v_policy) end
  );
end;
$$;

revoke all on function public.get_customer_dispatch_status(uuid) from public, anon;
grant execute on function public.get_customer_dispatch_status(uuid) to authenticated, service_role;

create or replace function public.reconcile_marketplace_orchestration()
returns jsonb
language plpgsql
security definer
set search_path = public
as $$
declare
  v_expired_count int := 0;
  v_executed_count int := 0;
  v_escalate_jobs uuid[] := array[]::uuid[];
  v_rec record;
  v_exec jsonb;
begin
  -- 1. Expire elapsed active Smart Booking policies & write audit logs
  for v_rec in
    select p.id, p.job_id
    from public.smart_booking_policies p
    where p.status = 'active' and p.expires_at <= now()
    for update skip locked
  loop
    update public.smart_booking_policies
    set status = 'expired',
        status_reason = 'Policy expired during scheduled reconciliation',
        updated_at = now()
    where id = v_rec.id;

    insert into public.smart_booking_evaluations (
      policy_id, job_id, outcome, reason
    ) values (
      v_rec.id, v_rec.job_id, 'expired', 'Policy expired before qualifying offer arrived'
    );
    v_expired_count := v_expired_count + 1;
  end loop;

  -- 2. Attempt Smart Booking execution on any active non-expired policies (e.g., if kill switch turned back on)
  for v_rec in
    select distinct p.job_id
    from public.smart_booking_policies p
    join public.jobs j on j.id = p.job_id
    where p.status = 'active'
      and p.expires_at > now()
      and lower(coalesce(j.status, '')) = 'searching'
  loop
    v_exec := public.try_execute_smart_booking_for_job(v_rec.job_id);
    if coalesce((v_exec ->> 'executed')::boolean, false) then
      v_executed_count := v_executed_count + 1;
    end if;
  end loop;

  -- 3. Stop dispatch runs for non-searching jobs
  update public.dispatch_orchestration_runs r
  set status = case when lower(coalesce(j.status, '')) = 'cancelled' then 'stopped_cancelled' else 'stopped_assigned' end,
      stop_reason = 'Reconciled with job status: ' || j.status,
      next_escalation_at = null,
      updated_at = now()
  from public.jobs j
  where r.job_id = j.id
    and r.status = 'active'
    and lower(coalesce(j.status, '')) != 'searching';

  -- 4. Identify jobs ready for staged radius expansion (stage 1->2 or 2->3)
  select coalesce(array_agg(r.job_id), array[]::uuid[])
  into v_escalate_jobs
  from public.dispatch_orchestration_runs r
  join public.jobs j on j.id = r.job_id
  where r.status = 'active'
    and lower(coalesce(j.status, '')) = 'searching'
    and r.current_stage < 3
    and r.next_escalation_at is not null
    and r.next_escalation_at <= now();

  return jsonb_build_object(
    'expired_policies', v_expired_count,
    'executed_policies', v_executed_count,
    'jobs_ready_for_escalation', to_jsonb(v_escalate_jobs)
  );
end;
$$;

revoke all on function public.reconcile_marketplace_orchestration() from public, anon, authenticated;
grant execute on function public.reconcile_marketplace_orchestration() to service_role;

-- ----------------------------------------------------------------------------
-- 7. Admin Ops HQ Controls & Marketplace Intelligence Telemetry
-- ----------------------------------------------------------------------------
create or replace function public.admin_set_marketplace_automation_config(
  p_smart_booking_enabled boolean default null,
  p_stage1_km numeric default null,
  p_stage2_km numeric default null,
  p_stage3_km numeric default null,
  p_stage_delay_sec int default null,
  p_reason text default null
)
returns public.ai_orchestration_config
language plpgsql
security definer
set search_path = public
as $$
declare
  v_admin public.admin_users%rowtype;
  v_before public.ai_orchestration_config%rowtype;
  v_after public.ai_orchestration_config%rowtype;
  v_s1 numeric;
  v_s2 numeric;
  v_s3 numeric;
begin
  v_admin := public.require_active_admin(array['super_admin', 'admin']);

  insert into public.ai_orchestration_config (id) values ('default')
  on conflict (id) do nothing;

  select * into v_before from public.ai_orchestration_config where id = 'default' for update;

  v_s1 := least(greatest(coalesce(p_stage1_km, v_before.dispatch_stage1_radius_km), 2.0), 40.0);
  v_s2 := least(greatest(coalesce(p_stage2_km, v_before.dispatch_stage2_radius_km), v_s1), 40.0);
  v_s3 := least(greatest(coalesce(p_stage3_km, v_before.dispatch_stage3_radius_km), v_s2), 40.0);

  update public.ai_orchestration_config
  set smart_booking_enabled = coalesce(p_smart_booking_enabled, smart_booking_enabled),
      dispatch_stage1_radius_km = v_s1,
      dispatch_stage2_radius_km = v_s2,
      dispatch_stage3_radius_km = v_s3,
      dispatch_stage_delay_seconds = least(greatest(coalesce(p_stage_delay_sec, dispatch_stage_delay_seconds), 30), 1800),
      updated_by = v_admin.id,
      updated_at = now()
  where id = 'default'
  returning * into v_after;

  insert into public.admin_audit_logs (
    actor_id, actor_email, actor_role, action, target_table, target_id, reason, metadata
  ) values (
    v_admin.id,
    v_admin.email,
    v_admin.role,
    'marketplace.automation.update',
    'ai_orchestration_config',
    'default',
    coalesce(nullif(trim(coalesce(p_reason, '')), ''), 'Updated marketplace automation & dispatch controls'),
    jsonb_build_object(
      'previous_smart_booking_enabled', v_before.smart_booking_enabled,
      'new_smart_booking_enabled', v_after.smart_booking_enabled,
      'stage1_km', v_after.dispatch_stage1_radius_km,
      'stage2_km', v_after.dispatch_stage2_radius_km,
      'stage3_km', v_after.dispatch_stage3_radius_km,
      'stage_delay_seconds', v_after.dispatch_stage_delay_seconds
    )
  );

  return v_after;
end;
$$;

revoke all on function public.admin_set_marketplace_automation_config(boolean, numeric, numeric, numeric, int, text) from public, anon;
grant execute on function public.admin_set_marketplace_automation_config(boolean, numeric, numeric, numeric, int, text) to authenticated, service_role;

create or replace function public.admin_get_marketplace_intelligence()
returns jsonb
language plpgsql
stable
security definer
set search_path = public
as $$
declare
  v_admin public.admin_users%rowtype;
  v_cfg public.ai_orchestration_config%rowtype;
  v_searching_jobs int := 0;
  v_dispatch_stage1 int := 0;
  v_dispatch_stage2 int := 0;
  v_dispatch_stage3 int := 0;
  v_notified_total int := 0;
  v_policies_active int := 0;
  v_policies_executed int := 0;
  v_policies_cancelled int := 0;
  v_policies_expired int := 0;
  v_assign_manual int := 0;
  v_assign_fastest int := 0;
  v_assign_smart int := 0;
  v_recent_policies jsonb := '[]'::jsonb;
  v_recent_evals jsonb := '[]'::jsonb;
begin
  v_admin := public.require_active_admin(array['super_admin', 'admin', 'reviewer']);

  select * into v_cfg from public.ai_orchestration_config where id = 'default';

  select count(*)::int into v_searching_jobs
  from public.jobs
  where lower(coalesce(status, '')) = 'searching';

  select
    count(*) filter (where status = 'active' and current_stage = 1)::int,
    count(*) filter (where status = 'active' and current_stage = 2)::int,
    count(*) filter (where status = 'active' and current_stage = 3)::int,
    coalesce(sum(notified_count_total), 0)::int
  into v_dispatch_stage1, v_dispatch_stage2, v_dispatch_stage3, v_notified_total
  from public.dispatch_orchestration_runs
  where created_at >= (now() - interval '7 days');

  select
    count(*) filter (where status = 'active')::int,
    count(*) filter (where status = 'executed')::int,
    count(*) filter (where status = 'cancelled')::int,
    count(*) filter (where status = 'expired')::int
  into v_policies_active, v_policies_executed, v_policies_cancelled, v_policies_expired
  from public.smart_booking_policies;

  select
    count(*) filter (where assignment_source = 'manual')::int,
    count(*) filter (where assignment_source = 'fastest_available')::int,
    count(*) filter (where assignment_source = 'smart_booking')::int
  into v_assign_manual, v_assign_fastest, v_assign_smart
  from public.jobs
  where provider_id is not null
    and status_updated_at >= (now() - interval '7 days');

  select coalesce(jsonb_agg(row_data), '[]'::jsonb)
  into v_recent_policies
  from (
    select jsonb_build_object(
      'id', p.id,
      'job_id', p.job_id,
      'service_title', j.service_title,
      'category_id', j.category_id,
      'city_area', j.city_area,
      'status', p.status,
      'strategy', p.strategy,
      'max_price_rs', p.max_price_rs,
      'min_rating', p.min_rating,
      'version', p.version,
      'status_reason', p.status_reason,
      'created_by', p.created_by,
      'expires_at', p.expires_at,
      'created_at', p.created_at,
      'executed_at', p.executed_at,
      'offers_count', (select count(*)::int from public.job_offers o where o.job_id = p.job_id)
    ) as row_data
    from public.smart_booking_policies p
    left join public.jobs j on j.id = p.job_id
    order by p.created_at desc
    limit 20
  ) sub;

  select coalesce(jsonb_agg(row_data), '[]'::jsonb)
  into v_recent_evals
  from (
    select jsonb_build_object(
      'id', e.id,
      'policy_id', e.policy_id,
      'job_id', e.job_id,
      'outcome', e.outcome,
      'reason', e.reason,
      'offer_price_rs', e.offer_price_rs,
      'provider_rating', e.provider_rating,
      'distance_km', e.distance_km,
      'computed_score', e.computed_score,
      'created_at', e.created_at
    ) as row_data
    from public.smart_booking_evaluations e
    order by e.created_at desc
    limit 30
  ) sub;

  return jsonb_build_object(
    'config', jsonb_build_object(
      'smart_booking_enabled', coalesce(v_cfg.smart_booking_enabled, true),
      'dispatch_stage1_radius_km', coalesce(v_cfg.dispatch_stage1_radius_km, 10.0),
      'dispatch_stage2_radius_km', coalesce(v_cfg.dispatch_stage2_radius_km, 20.0),
      'dispatch_stage3_radius_km', coalesce(v_cfg.dispatch_stage3_radius_km, 40.0),
      'dispatch_stage_delay_seconds', coalesce(v_cfg.dispatch_stage_delay_seconds, 180)
    ),
    'dispatch_summary', jsonb_build_object(
      'open_searching_jobs', v_searching_jobs,
      'active_stage_1', v_dispatch_stage1,
      'active_stage_2', v_dispatch_stage2,
      'active_stage_3', v_dispatch_stage3,
      'notified_targets_7d', v_notified_total
    ),
    'policy_counts', jsonb_build_object(
      'active', v_policies_active,
      'executed', v_policies_executed,
      'cancelled', v_policies_cancelled,
      'expired', v_policies_expired
    ),
    'assignment_breakdown_7d', jsonb_build_object(
      'manual', v_assign_manual,
      'fastest_available', v_assign_fastest,
      'smart_booking', v_assign_smart
    ),
    'recent_policies', v_recent_policies,
    'recent_evaluations', v_recent_evals
  );
end;
$$;

revoke all on function public.admin_get_marketplace_intelligence() from public, anon;
grant execute on function public.admin_get_marketplace_intelligence() to authenticated, service_role;

-- Update admin_get_system_health fallback default for monthly_budget_cents -> 500 + expose smart_booking_enabled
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
  v_monthly public.ai_monthly_spend%rowtype;
  v_exec_stats record;
  v_outcomes jsonb := '{}'::jsonb;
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
      'per_user_daily_limit', coalesce(v_cfg.per_user_daily_limit, 30)
    ),
    'ai_intelligence', jsonb_build_object(
      'ai_enabled', coalesce(v_cfg.ai_enabled, true),
      'actions_enabled', coalesce(v_cfg.actions_enabled, true),
      'smart_booking_enabled', coalesce(v_cfg.smart_booking_enabled, true),
      'monthly_cost_cents', round(coalesce(v_monthly.estimated_cost_cents, 0)::numeric, 2),
      'monthly_budget_cents', coalesce(v_cfg.monthly_budget_cents, 500),
      'monthly_requests', coalesce(v_monthly.requests_count, 0),
      'monthly_request_limit', coalesce(v_cfg.monthly_request_limit, 8000),
      'successful_7d', coalesce(v_exec_stats.ok_7d, 0),
      'failed_7d', coalesce(v_exec_stats.fail_7d, 0),
      'rate_limited_7d', coalesce(v_exec_stats.quota_7d, 0),
      'kill_switched_7d', coalesce(v_exec_stats.kill_7d, 0),
      'confirmation_required_7d', coalesce(v_exec_stats.confirm_req_7d, 0),
      'auto_permitted_7d', coalesce(v_exec_stats.auto_ok_7d, 0),
      'level3_executed_7d', coalesce(v_exec_stats.level3_exec_7d, 0),
      'action_counts_7d', v_outcomes
    ),
    'active_theme', v_active_theme
  );
end;
$$;

-- Reconcile get_eligible_providers_for_job to accept 'approved' and legacy 'active' statuses consistently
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
  where lower(coalesce(sp.status, '')) in ('approved', 'active')
    and sp.is_online = true
    and elig.eligible = true
  order by
    case when elig.proximity_source = 'gps' then 0 else 1 end asc,
    coalesce(elig.distance_km, 9999.0) asc;
$$;
