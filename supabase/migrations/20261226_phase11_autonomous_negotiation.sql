-- ============================================================================
-- HomEase — Phase 11: Autonomous Marketplace Negotiation (Additive, Idempotent)
-- Migration: 20261226_phase11_autonomous_negotiation.sql
--
-- Features & Guarantees:
--   1. Explicit customer opt-in via smart_booking_policies.auto_negotiate (default false).
--   2. Deterministic autonomous counteroffers capped at max_price_rs for eligible
--      offers above ceiling that meet all non-price constraints (min_rating, prior provider).
--   3. DB-level unique index preventing duplicate HomEase counteroffers per (policy_id, provider_id).
--   4. Provider response RPC respond_to_homease_counteroffer_atomic supporting Accept,
--      Decline (continues searching & expedites dispatch escalation), and Revise
--      (loop-guarded; auto-assigns if within ceiling, blocks duplicate counter loop if still above).
--   5. Genuine negotiation timeline table (job_offer_negotiation_events) exposed safely
--      to job owners & involved providers, surfaced via get_customer_dispatch_status().
--   6. Preserves selection strategy ranking via rank_job_offers_internal + try_execute_smart_booking_for_job.
-- ============================================================================

-- ----------------------------------------------------------------------------
-- 1. Schema Extensions
-- ----------------------------------------------------------------------------
alter table public.smart_booking_policies
  add column if not exists auto_negotiate boolean not null default false,
  add column if not exists negotiation_count int not null default 0,
  add column if not exists negotiation_state text not null default 'idle';

do $$
begin
  if not exists (
    select 1 from pg_constraint
    where conname = 'chk_sb_negotiation_count_nonneg'
      and conrelid = 'public.smart_booking_policies'::regclass
  ) then
    alter table public.smart_booking_policies
      add constraint chk_sb_negotiation_count_nonneg
      check (negotiation_count >= 0);
  end if;

  if not exists (
    select 1 from pg_constraint
    where conname = 'chk_sb_negotiation_state'
      and conrelid = 'public.smart_booking_policies'::regclass
  ) then
    alter table public.smart_booking_policies
      add constraint chk_sb_negotiation_state
      check (negotiation_state in (
        'idle', 'searching', 'negotiating', 'counteroffer_submitted', 'secured', 'expired', 'cancelled'
      ));
  end if;
end;
$$;

alter table public.job_offers
  add column if not exists initial_offer_price_rs int,
  add column if not exists homease_counter_price_rs int,
  add column if not exists homease_counter_policy_id uuid references public.smart_booking_policies(id) on delete set null,
  add column if not exists homease_countered_at timestamptz,
  add column if not exists negotiation_state text not null default 'none',
  add column if not exists negotiation_round int not null default 0;

do $$
begin
  if not exists (
    select 1 from pg_constraint
    where conname = 'chk_job_offers_negotiation_state'
      and conrelid = 'public.job_offers'::regclass
  ) then
    alter table public.job_offers
      add constraint chk_job_offers_negotiation_state
      check (negotiation_state in (
        'none',
        'homease_counter_sent',
        'counter_accepted',
        'counter_declined',
        'counter_superseded',
        'counter_expired',
        'provider_revised',
        'awaiting_customer_review'
      ));
  end if;
end;
$$;

-- Backfill initial_offer_price_rs safely for existing rows (honoring RPC-only trigger)
do $$
begin
  perform set_config('homease.allow_offer_mutation', 'true', true);
  update public.job_offers
  set initial_offer_price_rs = coalesce(nullif(counter_price_rs, 0), offer_price_rs)
  where initial_offer_price_rs is null;
end;
$$;

-- ----------------------------------------------------------------------------
-- 2. Negotiation Event Audit & Timeline Table
-- ----------------------------------------------------------------------------
create table if not exists public.job_offer_negotiation_events (
  id uuid primary key default gen_random_uuid(),
  job_id uuid not null references public.jobs(id) on delete cascade,
  policy_id uuid references public.smart_booking_policies(id) on delete set null,
  offer_id uuid references public.job_offers(id) on delete set null,
  provider_id uuid references public.service_providers(id) on delete set null,
  provider_name text,
  event_type text not null check (
    event_type in (
      'searching_started',
      'offer_received',
      'counteroffer_sent',
      'counteroffer_accepted',
      'counteroffer_declined',
      'provider_revised',
      'assigned_within_budget',
      'policy_expired',
      'policy_cancelled',
      'loop_prevented',
      'skipped_constraint'
    )
  ),
  actor text not null default 'system' check (
    actor in ('system', 'homease_auto', 'provider', 'customer')
  ),
  amount_rs int,
  previous_amount_rs int,
  summary text not null,
  metadata jsonb not null default '{}'::jsonb,
  created_at timestamptz not null default now()
);

-- Hard DB-level guard: at most ONE HomEase autonomous counteroffer per (policy_id, provider_id)
create unique index if not exists uq_negotiation_single_counter_per_provider
  on public.job_offer_negotiation_events(policy_id, provider_id)
  where event_type = 'counteroffer_sent' and policy_id is not null and provider_id is not null;

create index if not exists idx_neg_events_job_created
  on public.job_offer_negotiation_events(job_id, created_at desc);
create index if not exists idx_neg_events_offer
  on public.job_offer_negotiation_events(offer_id, created_at desc);

alter table public.job_offer_negotiation_events enable row level security;

drop policy if exists "Customers read negotiation events for own jobs" on public.job_offer_negotiation_events;
create policy "Customers read negotiation events for own jobs"
  on public.job_offer_negotiation_events for select
  using (
    exists (
      select 1 from public.jobs j
      where j.id = job_offer_negotiation_events.job_id
        and j.customer_id = auth.uid()
    )
  );

drop policy if exists "Providers read own offer negotiation events" on public.job_offer_negotiation_events;
create policy "Providers read own offer negotiation events"
  on public.job_offer_negotiation_events for select
  using (provider_id = auth.uid());

-- Add to Realtime publication safely
do $$
begin
  alter publication supabase_realtime add table public.job_offer_negotiation_events;
exception when duplicate_object or undefined_object then
  null;
end;
$$;

-- Helper: log negotiation event cleanly (service/definer only)
create or replace function public.log_negotiation_event(
  p_job_id uuid,
  p_policy_id uuid,
  p_offer_id uuid,
  p_provider_id uuid,
  p_provider_name text,
  p_event_type text,
  p_actor text,
  p_amount_rs int,
  p_previous_amount_rs int,
  p_summary text,
  p_metadata jsonb default '{}'::jsonb
)
returns uuid
language plpgsql
security definer
set search_path = public
as $$
declare
  v_id uuid;
begin
  insert into public.job_offer_negotiation_events (
    job_id, policy_id, offer_id, provider_id, provider_name,
    event_type, actor, amount_rs, previous_amount_rs, summary, metadata
  ) values (
    p_job_id,
    p_policy_id,
    p_offer_id,
    p_provider_id,
    nullif(left(trim(coalesce(p_provider_name, '')), 120), ''),
    p_event_type,
    coalesce(nullif(trim(coalesce(p_actor, '')), ''), 'system'),
    p_amount_rs,
    p_previous_amount_rs,
    left(coalesce(nullif(trim(p_summary), ''), p_event_type), 260),
    coalesce(p_metadata, '{}'::jsonb)
  )
  on conflict do nothing
  returning id into v_id;

  return v_id;
end;
$$;

revoke all on function public.log_negotiation_event(uuid, uuid, uuid, uuid, text, text, text, int, int, text, jsonb) from public, anon, authenticated;
grant execute on function public.log_negotiation_event(uuid, uuid, uuid, uuid, text, text, text, int, int, text, jsonb) to service_role;

-- ----------------------------------------------------------------------------
-- 3. Update try_execute_smart_booking_for_job:
--    Pass 1: Evaluate all qualifying offers (ordered by v_policy.strategy) and assign atomically.
--    Pass 2: If none qualifies and auto_negotiate = true, issue deterministic single
--            counteroffer of max_price_rs to eligible over-budget candidates that pass
--            non-price constraints (rating / prior provider) & loop guards.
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
  v_cfg_found boolean := false;
  v_policy public.smart_booking_policies%rowtype;
  v_cand record;
  v_offer public.job_offers%rowtype;
  v_provider public.service_providers%rowtype;
  v_elig record;
  v_auth_price int;
  v_prior_ok boolean;
  v_rating_ok boolean;
  v_counter_evt_id uuid;
  v_counter_sent_count int := 0;
  v_already_countered boolean := false;
begin
  if p_job_id is null then
    return jsonb_build_object('executed', false, 'reason', 'invalid_job_id');
  end if;

  -- Canonical lock order: jobs -> smart_booking_policies -> job_offers -> service_providers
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
        negotiation_state = case when lower(coalesce(v_job.status, '')) = 'cancelled' then 'cancelled' else negotiation_state end,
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
        negotiation_state = 'expired',
        status_reason = 'Smart Booking wait window elapsed',
        updated_at = now()
    where id = v_policy.id;

    perform set_config('homease.allow_offer_mutation', 'true', true);
    update public.job_offers
    set negotiation_state = 'counter_expired',
        version = coalesce(version, 1) + 1,
        updated_at = now()
    where job_id = p_job_id
      and homease_counter_policy_id = v_policy.id
      and lower(coalesce(status, '')) = 'pending'
      and negotiation_state = 'homease_counter_sent';

    insert into public.smart_booking_evaluations (
      policy_id, job_id, outcome, reason
    ) values (
      v_policy.id, p_job_id, 'expired', 'Smart Booking policy time window elapsed'
    );

    perform public.log_negotiation_event(
      p_job_id, v_policy.id, null, null, null,
      'policy_expired', 'system', null, null,
      'Smart Booking window expired without an accepted match.',
      jsonb_build_object('max_price_rs', v_policy.max_price_rs)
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

  -- Pass 1: Look for any qualifying offer in exact strategy rank order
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
        negotiation_state = case
          when negotiation_state in ('none', 'provider_revised') then negotiation_state
          else 'counter_accepted'
        end,
        version = coalesce(version, 1) + 1,
        updated_at = now()
    where id = v_offer.id;

    update public.job_offers
    set status = 'rejected',
        negotiation_state = case
          when negotiation_state = 'homease_counter_sent' then 'counter_superseded'
          else negotiation_state
        end,
        version = coalesce(version, 1) + 1,
        updated_at = now()
    where job_id = p_job_id
      and id != v_offer.id
      and lower(coalesce(status, '')) = 'pending';

    update public.smart_booking_policies
    set status = 'executed',
        negotiation_state = 'secured',
        selected_offer_id = v_offer.id,
        executed_at = now(),
        status_reason = 'Technician secured within budget (Rs ' || v_auth_price || ')',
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
      jsonb_build_object('strategy', v_policy.strategy, 'offer_version', v_offer.version, 'auto_negotiate', v_policy.auto_negotiate)
    );

    perform public.log_negotiation_event(
      p_job_id, v_policy.id, v_offer.id, v_provider.id, v_provider.full_name,
      'assigned_within_budget', 'homease_auto', v_auth_price, v_offer.initial_offer_price_rs,
      coalesce(v_provider.full_name, 'Verified technician') || ' secured within budget at Rs ' || v_auth_price,
      jsonb_build_object('strategy', v_policy.strategy, 'score', v_cand.score)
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

  -- Pass 2: Autonomous Counteroffers (only when auto_negotiate is explicitly enabled)
  if coalesce(v_policy.auto_negotiate, false) then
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

      v_rating_ok := (v_policy.min_rating is null)
        or (coalesce(v_cand.rating_count, 0) > 0 and coalesce(v_cand.provider_rating, 0) >= v_policy.min_rating);

      if not coalesce(v_cand.eligible, false) or not v_prior_ok or not v_rating_ok then
        continue;
      end if;

      select * into v_offer
      from public.job_offers
      where id = v_cand.offer_id
        and job_id = p_job_id
      for update;

      if not found or lower(coalesce(v_offer.status, '')) != 'pending' then
        continue;
      end if;

      v_auth_price := coalesce(nullif(v_offer.counter_price_rs, 0), v_offer.offer_price_rs, 0);
      if v_auth_price <= v_policy.max_price_rs then
        continue;
      end if;

      -- Only counter fresh offers not already in active counter, declined, or awaiting manual review
      if coalesce(v_offer.negotiation_state, 'none') not in ('none') then
        continue;
      end if;

      select exists (
        select 1 from public.job_offer_negotiation_events e
        where e.policy_id = v_policy.id
          and e.provider_id = v_offer.provider_id
          and e.event_type = 'counteroffer_sent'
      ) into v_already_countered;

      if v_already_countered then
        perform public.log_negotiation_event(
          p_job_id, v_policy.id, v_offer.id, v_offer.provider_id, v_offer.provider_name,
          'loop_prevented', 'system', v_auth_price, v_policy.max_price_rs,
          'Counteroffer already sent to ' || coalesce(v_offer.provider_name, 'technician') || '; skipped duplicate counter.',
          jsonb_build_object('strategy', v_policy.strategy)
        );
        continue;
      end if;

      -- Insert counteroffer_sent with unique (policy_id, provider_id) protection first
      v_counter_evt_id := public.log_negotiation_event(
        p_job_id,
        v_policy.id,
        v_offer.id,
        v_offer.provider_id,
        v_offer.provider_name,
        'counteroffer_sent',
        'homease_auto',
        v_policy.max_price_rs,
        v_auth_price,
        'HomEase countered Rs ' || v_auth_price || ' offer from ' || coalesce(v_offer.provider_name, 'technician') || ' with Rs ' || v_policy.max_price_rs,
        jsonb_build_object('strategy', v_policy.strategy, 'offer_version', v_offer.version)
      );

      if v_counter_evt_id is not null then
        perform set_config('homease.allow_offer_mutation', 'true', true);
        perform set_config('homease.skip_offer_eval_trigger', 'true', true);
        update public.job_offers
        set initial_offer_price_rs = coalesce(initial_offer_price_rs, v_auth_price),
            homease_counter_price_rs = v_policy.max_price_rs,
            homease_counter_policy_id = v_policy.id,
            homease_countered_at = now(),
            negotiation_state = 'homease_counter_sent',
            negotiation_round = coalesce(negotiation_round, 0) + 1,
            version = coalesce(version, 1) + 1,
            updated_at = now()
        where id = v_offer.id;
        perform set_config('homease.skip_offer_eval_trigger', 'false', true);

        v_counter_sent_count := v_counter_sent_count + 1;
      end if;
    end loop;

    if v_counter_sent_count > 0 then
      update public.smart_booking_policies
      set negotiation_state = 'counteroffer_submitted',
          negotiation_count = coalesce(negotiation_count, 0) + v_counter_sent_count,
          status_reason = 'HomEase countered offer at max budget Rs ' || v_policy.max_price_rs || '. Waiting for technician reply.',
          updated_at = now()
      where id = v_policy.id;

      return jsonb_build_object(
        'executed', false,
        'negotiating', true,
        'counteroffers_sent', v_counter_sent_count,
        'counter_price_rs', v_policy.max_price_rs,
        'reason', 'counteroffer_submitted',
        'policy_id', v_policy.id
      );
    end if;
  end if;

  return jsonb_build_object('executed', false, 'reason', 'awaiting_qualifying_offer', 'policy_id', v_policy.id);
end;
$$;

revoke all on function public.try_execute_smart_booking_for_job(uuid) from public, anon, authenticated;
grant execute on function public.try_execute_smart_booking_for_job(uuid) to service_role;

-- ----------------------------------------------------------------------------
-- 4. Update enable_smart_booking_policy_atomic (Drop old 10-arg overload to avoid PGRST203)
-- ----------------------------------------------------------------------------
drop function if exists public.enable_smart_booking_policy_atomic(uuid, int, numeric, text, boolean, uuid, boolean, int, uuid, text);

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
  p_created_by text default 'manual_ui',
  p_auto_negotiate boolean default false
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
  v_auto_neg boolean := coalesce(p_auto_negotiate, false);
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

  -- Supersede any prior active policy & invalidate its unaccepted counteroffers
  perform set_config('homease.allow_offer_mutation', 'true', true);
  update public.job_offers
  set negotiation_state = 'counter_superseded',
      version = coalesce(version, 1) + 1,
      updated_at = now()
  where job_id = p_job_id
    and lower(coalesce(status, '')) = 'pending'
    and negotiation_state = 'homease_counter_sent';

  select coalesce(max(version), 0) + 1 into v_next_ver
  from public.smart_booking_policies
  where job_id = p_job_id;

  update public.smart_booking_policies
  set status = 'cancelled',
      negotiation_state = 'cancelled',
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
    created_by,
    auto_negotiate,
    negotiation_state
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
    case when v_auto_neg
      then 'Searching for suitable technicians (auto-negotiation up to Rs ' || p_max_price_rs || ' enabled)'
      else 'Active and evaluating qualifying offers'
    end,
    case when p_created_by = 'concierge' then 'concierge' else 'manual_ui' end,
    v_auto_neg,
    'searching'
  )
  returning * into v_policy;

  perform public.log_negotiation_event(
    p_job_id, v_policy.id, null, null, null,
    'searching_started', 'customer', p_max_price_rs, null,
    case when v_auto_neg
      then 'Smart Booking with autonomous negotiation activated (ceiling Rs ' || p_max_price_rs || ')'
      else 'Smart Booking activated (max Rs ' || p_max_price_rs || ')'
    end,
    jsonb_build_object('strategy', v_strategy, 'auto_negotiate', v_auto_neg)
  );

  v_exec := public.try_execute_smart_booking_for_job(p_job_id);
  select * into v_policy from public.smart_booking_policies where id = v_policy.id;

  return jsonb_build_object(
    'policy', row_to_json(v_policy),
    'execution', v_exec
  );
end;
$$;

revoke all on function public.enable_smart_booking_policy_atomic(uuid, int, numeric, text, boolean, uuid, boolean, int, uuid, text, boolean) from public, anon;
grant execute on function public.enable_smart_booking_policy_atomic(uuid, int, numeric, text, boolean, uuid, boolean, int, uuid, text, boolean) to authenticated, service_role;

-- ----------------------------------------------------------------------------
-- 5. Update create_job_with_smart_booking_atomic (Drop old 34-arg overload)
-- ----------------------------------------------------------------------------
drop function if exists public.create_job_with_smart_booking_atomic(
  text, text, text, text, text, text, text, text, int, double precision, double precision,
  text, int, uuid, text, text, text, text, date, text, text, boolean, uuid, text,
  boolean, int, numeric, text, boolean, uuid, boolean, int, uuid, text
);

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
  p_sb_created_by text default 'manual_ui',
  p_sb_auto_negotiate boolean default false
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
      coalesce(p_sb_created_by, 'manual_ui'),
      coalesce(p_sb_auto_negotiate, false)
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
  boolean, int, numeric, text, boolean, uuid, boolean, int, uuid, text, boolean
) from public, anon;

grant execute on function public.create_job_with_smart_booking_atomic(
  text, text, text, text, text, text, text, text, int, double precision, double precision,
  text, int, uuid, text, text, text, text, date, text, text, boolean, uuid, text,
  boolean, int, numeric, text, boolean, uuid, boolean, int, uuid, text, boolean
) to authenticated, service_role;

-- ----------------------------------------------------------------------------
-- 6. Update cancel_smart_booking_policy_atomic to invalidate pending counteroffers cleanly
-- ----------------------------------------------------------------------------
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
  v_job public.jobs%rowtype;
  v_updated int := 0;
begin
  if p_job_id is null or v_caller is null then
    raise exception 'Authentication and job id required';
  end if;

  select * into v_job from public.jobs where id = p_job_id for update;
  if not found or v_job.customer_id is distinct from v_caller then
    raise exception 'Only the booking customer can stop Smart Booking';
  end if;

  perform set_config('homease.allow_offer_mutation', 'true', true);
  update public.job_offers
  set negotiation_state = 'counter_superseded',
      version = coalesce(version, 1) + 1,
      updated_at = now()
  where job_id = p_job_id
    and lower(coalesce(status, '')) = 'pending'
    and negotiation_state = 'homease_counter_sent';

  update public.smart_booking_policies
  set status = 'cancelled',
      negotiation_state = 'cancelled',
      cancelled_at = now(),
      status_reason = coalesce(nullif(left(trim(p_reason), 180), ''), 'Stopped by customer'),
      updated_at = now()
  where job_id = p_job_id
    and status = 'active'
    and (p_policy_id is null or id = p_policy_id);

  get diagnostics v_updated = row_count;

  if v_updated > 0 then
    perform public.log_negotiation_event(
      p_job_id, p_policy_id, null, null, null,
      'policy_cancelled', 'customer', null, null,
      coalesce(nullif(left(trim(p_reason), 180), ''), 'Smart Booking stopped by customer'),
      '{}'::jsonb
    );
  end if;

  return jsonb_build_object(
    'cancelled', v_updated > 0,
    'cancelled_count', v_updated,
    'job_id', p_job_id
  );
end;
$$;

revoke all on function public.cancel_smart_booking_policy_atomic(uuid, uuid, text) from public, anon;
grant execute on function public.cancel_smart_booking_policy_atomic(uuid, uuid, text) to authenticated, service_role;

-- ----------------------------------------------------------------------------
-- 7. Update submit_job_offer_atomic to preserve initial_offer_price_rs, log negotiation
--    timeline entries, and prevent loop counteroffers on subsequent revisions
-- ----------------------------------------------------------------------------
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
  v_existing public.job_offers%rowtype;
  v_targeted public.job_offers%rowtype;
  v_policy public.smart_booking_policies%rowtype;
  v_has_pending boolean := false;
  v_offer_id uuid;
  v_is_same boolean;
  v_clean_note text := nullif(left(trim(coalesce(p_offer_note, '')), 240), '');
  v_clean_avail text := nullif(left(trim(coalesce(p_proposed_availability, '')), 80), '');
  v_prev_price int := null;
  v_next_neg_state text := 'none';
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

  select * into v_policy
  from public.smart_booking_policies
  where job_id = p_job_id
    and status = 'active'
  order by created_at desc
  limit 1;

  v_is_same := (p_offer_price_rs = v_job.budget_rs);
  perform set_config('homease.allow_offer_mutation', 'true', true);

  select * into v_existing
  from public.job_offers
  where job_id = p_job_id
    and provider_id = v_caller
    and lower(coalesce(status, 'pending')) = 'pending'
  for update;
  v_has_pending := found;

  if p_expected_offer_id is not null then
    select * into v_targeted
    from public.job_offers
    where id = p_expected_offer_id
      and job_id = p_job_id
      and provider_id = v_caller
    for update;

    if not found or lower(coalesce(v_targeted.status, '')) != 'pending' then
      raise exception 'Offer is no longer pending (accepted, withdrawn, or declined). Refresh offers and try again.';
    end if;

    if p_expected_version is null or p_expected_version <= 0 then
      raise exception 'p_expected_version is required when revising an existing offer.';
    end if;

    if coalesce(v_targeted.version, 1) is distinct from p_expected_version then
      raise exception 'Offer was updated concurrently (expected v%, found v%). Refresh offers and try again.',
        p_expected_version, coalesce(v_targeted.version, 1);
    end if;

    v_offer_id := v_targeted.id;
    v_prev_price := coalesce(nullif(v_targeted.counter_price_rs, 0), v_targeted.offer_price_rs);
    if v_targeted.negotiation_state = 'homease_counter_sent' then
      if v_targeted.homease_counter_price_rs is not null and p_offer_price_rs <= v_targeted.homease_counter_price_rs then
        v_next_neg_state := 'counter_accepted';
      else
        v_next_neg_state := 'provider_revised';
      end if;
    elsif v_targeted.negotiation_state != 'none' then
      v_next_neg_state := 'provider_revised';
    end if;
  elsif v_has_pending then
    raise exception 'An active offer already exists (offer_id %, v%). Both p_expected_offer_id and p_expected_version are required to revise it.',
      v_existing.id, coalesce(v_existing.version, 1);
  elsif p_expected_version is not null then
    raise exception 'p_expected_offer_id is required alongside p_expected_version (no active pending offer matches).';
  end if;

  if v_offer_id is not null then
    update public.job_offers
    set provider_phone = v_provider.phone,
        provider_name = v_provider.full_name,
        initial_offer_price_rs = coalesce(initial_offer_price_rs, v_prev_price, p_offer_price_rs),
        offer_price_rs = p_offer_price_rs,
        counter_price_rs = p_offer_price_rs,
        distance_km = v_elig.distance_km,
        proximity_source = v_elig.proximity_source,
        provider_rating = coalesce(v_provider.avg_rating, 0),
        offer_note = v_clean_note,
        proposed_availability = v_clean_avail,
        is_same_price = v_is_same,
        negotiation_state = v_next_neg_state,
        version = coalesce(version, 1) + 1,
        updated_at = now()
    where id = v_offer_id;

    perform public.log_negotiation_event(
      p_job_id,
      v_policy.id,
      v_offer_id,
      v_caller,
      v_provider.full_name,
      'provider_revised',
      'provider',
      p_offer_price_rs,
      v_prev_price,
      coalesce(v_provider.full_name, 'Technician') || ' revised offer to Rs ' || p_offer_price_rs,
      jsonb_build_object('is_same_price', v_is_same)
    );

    return v_offer_id;
  end if;

  insert into public.job_offers (
    job_id,
    provider_id,
    provider_phone,
    provider_name,
    initial_offer_price_rs,
    offer_price_rs,
    counter_price_rs,
    distance_km,
    proximity_source,
    provider_rating,
    offer_note,
    proposed_availability,
    is_same_price,
    negotiation_state,
    version,
    status
  ) values (
    p_job_id,
    v_provider.id,
    v_provider.phone,
    v_provider.full_name,
    p_offer_price_rs,
    p_offer_price_rs,
    p_offer_price_rs,
    v_elig.distance_km,
    v_elig.proximity_source,
    coalesce(v_provider.avg_rating, 0),
    v_clean_note,
    v_clean_avail,
    v_is_same,
    'none',
    1,
    'pending'
  )
  returning id into v_offer_id;

  perform public.log_negotiation_event(
    p_job_id,
    v_policy.id,
    v_offer_id,
    v_caller,
    v_provider.full_name,
    'offer_received',
    'provider',
    p_offer_price_rs,
    null,
    coalesce(v_provider.full_name, 'Technician') || ' offered Rs ' || p_offer_price_rs,
    jsonb_build_object('is_same_price', v_is_same)
  );

  return v_offer_id;
end;
$$;

revoke all on function public.submit_job_offer_atomic(uuid, int, text, text, uuid, int) from public, anon;
grant execute on function public.submit_job_offer_atomic(uuid, int, text, text, uuid, int) to authenticated, service_role;

-- ----------------------------------------------------------------------------
-- 8. Provider Counteroffer Response RPC: Accept / Decline / Revise
-- ----------------------------------------------------------------------------
create or replace function public.respond_to_homease_counteroffer_atomic(
  p_offer_id uuid,
  p_action text,
  p_expected_version int,
  p_revised_price_rs int default null,
  p_offer_note text default null
)
returns jsonb
language plpgsql
security definer
set search_path = public
as $$
declare
  v_caller uuid := auth.uid();
  v_action text := lower(trim(coalesce(p_action, '')));
  v_offer_lookup public.job_offers%rowtype;
  v_offer public.job_offers%rowtype;
  v_job public.jobs%rowtype;
  v_policy public.smart_booking_policies%rowtype;
  v_provider public.service_providers%rowtype;
  v_cfg public.ai_orchestration_config%rowtype;
  v_elig record;
  v_counter_rs int;
  v_remaining_counters int := 0;
  v_exec jsonb;
  v_clean_note text := nullif(left(trim(coalesce(p_offer_note, '')), 240), '');
  v_prev_price int;
  v_prior_ok boolean;
begin
  if v_caller is null then
    raise exception 'Authentication required';
  end if;
  if p_offer_id is null then
    raise exception 'Invalid offer identifier';
  end if;
  if v_action not in ('accept', 'decline', 'revise') then
    raise exception 'Invalid counteroffer action. Must be accept, decline, or revise.';
  end if;
  if p_expected_version is null or p_expected_version <= 0 then
    raise exception 'p_expected_version is required when responding to a counteroffer.';
  end if;

  select * into v_offer_lookup from public.job_offers where id = p_offer_id;
  if not found then
    raise exception 'Offer not found';
  end if;
  if v_offer_lookup.provider_id is distinct from v_caller then
    raise exception 'Only the offering technician can respond to this counteroffer';
  end if;

  -- Canonical lock order: jobs -> smart_booking_policies -> job_offers -> service_providers
  select * into v_job from public.jobs where id = v_offer_lookup.job_id for update;
  if not found or lower(coalesce(v_job.status, '')) != 'searching' or v_job.provider_id is not null then
    return jsonb_build_object(
      'success', false,
      'reason', 'job_closed',
      'message', 'This booking has already been assigned or closed.'
    );
  end if;

  select * into v_policy
  from public.smart_booking_policies
  where id = v_offer_lookup.homease_counter_policy_id
  for update;

  select * into v_offer from public.job_offers where id = p_offer_id for update;
  if not found or lower(coalesce(v_offer.status, '')) != 'pending' then
    raise exception 'This offer is no longer pending.';
  end if;
  if coalesce(v_offer.version, 1) is distinct from p_expected_version then
    raise exception 'Offer was updated concurrently (expected v%, found v%). Refresh and try again.',
      p_expected_version, coalesce(v_offer.version, 1);
  end if;
  if coalesce(v_offer.negotiation_state, 'none') != 'homease_counter_sent'
     or coalesce(v_offer.homease_counter_price_rs, 0) <= 0 then
    raise exception 'No active HomEase counteroffer awaits a response on this offer.';
  end if;

  v_counter_rs := v_offer.homease_counter_price_rs;
  v_prev_price := coalesce(nullif(v_offer.counter_price_rs, 0), v_offer.offer_price_rs, 0);

  select * into v_provider from public.service_providers where id = v_caller for update;
  if not found or lower(coalesce(v_provider.status, '')) not in ('approved', 'active') then
    raise exception 'Only approved technicians can respond to counteroffers';
  end if;

  perform set_config('homease.allow_offer_mutation', 'true', true);

  -- Check policy validity & expiry (persist expiry cleanly via structured false return on accept)
  if v_policy.id is null or v_policy.status != 'active' or not coalesce(v_policy.auto_negotiate, false) then
    update public.job_offers
    set negotiation_state = 'counter_superseded',
        version = coalesce(version, 1) + 1,
        updated_at = now()
    where id = v_offer.id;

    return jsonb_build_object(
      'success', false,
      'stale', true,
      'reason', 'policy_inactive',
      'offer_version', coalesce(v_offer.version, 1) + 1,
      'message', 'This Smart Booking negotiation policy is no longer active.'
    );
  end if;

  if v_policy.expires_at <= now() then
    update public.smart_booking_policies
    set status = 'expired',
        negotiation_state = 'expired',
        status_reason = 'Smart Booking wait window elapsed',
        updated_at = now()
    where id = v_policy.id;

    update public.job_offers
    set negotiation_state = 'counter_expired',
        version = coalesce(version, 1) + 1,
        updated_at = now()
    where job_id = v_job.id
      and homease_counter_policy_id = v_policy.id
      and lower(coalesce(status, '')) = 'pending'
      and negotiation_state = 'homease_counter_sent';

    perform public.log_negotiation_event(
      v_job.id, v_policy.id, v_offer.id, v_caller, v_provider.full_name,
      'policy_expired', 'system', v_counter_rs, v_prev_price,
      'Counteroffer of Rs ' || v_counter_rs || ' expired before acceptance.',
      '{}'::jsonb
    );

    return jsonb_build_object(
      'success', false,
      'expired', true,
      'reason', 'policy_expired',
      'message', 'This counteroffer window has expired and can no longer be auto-booked.'
    );
  end if;

  if v_action = 'accept' then
    -- Fail closed if admin kill switch is off
    select * into v_cfg from public.ai_orchestration_config where id = 'default';
    if not found or not coalesce(v_cfg.smart_booking_enabled, false) then
      return jsonb_build_object(
        'success', false,
        'reason', 'kill_switch_active',
        'message', 'Automated booking is temporarily paused. Please wait for manual customer confirmation.'
      );
    end if;

    if v_counter_rs > v_policy.max_price_rs then
      raise exception 'Counteroffer price Rs % exceeds authorized ceiling Rs %', v_counter_rs, v_policy.max_price_rs;
    end if;

    select * into v_elig
    from public.evaluate_provider_job_eligibility(v_caller, v_job.id, false, true, 40.0)
    limit 1;

    if not coalesce(v_elig.eligible, false) then
      raise exception 'Technician is no longer eligible or has a schedule conflict (%)', coalesce(v_elig.reason, 'ineligible');
    end if;

    v_prior_ok := (not v_policy.require_prior_provider)
      or (v_policy.preferred_prior_provider_id is not null and v_caller = v_policy.preferred_prior_provider_id)
      or (v_job.related_prior_job_id is not null and exists (
        select 1 from public.jobs pj
        where pj.id = v_job.related_prior_job_id and pj.provider_id = v_caller and lower(coalesce(pj.status, '')) = 'completed'
      ));

    if not v_prior_ok then
      raise exception 'Customer requires prior trusted technician for auto-booking';
    end if;

    if v_policy.min_rating is not null and (coalesce(v_provider.rating_count, 0) = 0 or coalesce(v_provider.avg_rating, 0) < v_policy.min_rating) then
      raise exception 'Technician rating no longer meets customer Smart Booking requirement';
    end if;

    -- Commit the agreed counter price onto the offer, then execute canonical Smart Booking ranking + assignment
    perform set_config('homease.skip_offer_eval_trigger', 'true', true);
    update public.job_offers
    set initial_offer_price_rs = coalesce(initial_offer_price_rs, v_prev_price),
        counter_price_rs = v_counter_rs,
        offer_price_rs = v_counter_rs,
        is_same_price = (v_counter_rs = v_job.budget_rs),
        distance_km = v_elig.distance_km,
        proximity_source = v_elig.proximity_source,
        provider_rating = coalesce(v_provider.avg_rating, 0),
        negotiation_state = 'counter_accepted',
        version = coalesce(version, 1) + 1,
        updated_at = now()
    where id = v_offer.id;
    perform set_config('homease.skip_offer_eval_trigger', 'false', true);

    perform public.log_negotiation_event(
      v_job.id, v_policy.id, v_offer.id, v_caller, v_provider.full_name,
      'counteroffer_accepted', 'provider', v_counter_rs, v_prev_price,
      coalesce(v_provider.full_name, 'Technician') || ' accepted HomEase counteroffer of Rs ' || v_counter_rs,
      jsonb_build_object('initial_price_rs', v_prev_price)
    );

    -- Re-evaluates all offers respecting v_policy.strategy & atomically locks jobs + smart_booking_policies
    v_exec := public.try_execute_smart_booking_for_job(v_job.id);

    select * into v_job from public.jobs where id = v_job.id;
    return jsonb_build_object(
      'success', true,
      'action', 'accept',
      'assigned', coalesce((v_exec ->> 'executed')::boolean, false),
      'assigned_to_caller', v_job.provider_id = v_caller,
      'job_status', v_job.status,
      'agreed_price_rs', v_job.agreed_price_rs,
      'execution', v_exec
    );

  elsif v_action = 'decline' then
    update public.job_offers
    set status = 'rejected',
        negotiation_state = 'counter_declined',
        offer_note = coalesce(v_clean_note, offer_note),
        version = coalesce(version, 1) + 1,
        updated_at = now()
    where id = v_offer.id;

    perform public.log_negotiation_event(
      v_job.id, v_policy.id, v_offer.id, v_caller, v_provider.full_name,
      'counteroffer_declined', 'provider', v_counter_rs, v_prev_price,
      coalesce(v_provider.full_name, 'Technician') || ' declined Rs ' || v_counter_rs || ' counteroffer · Continuing search',
      jsonb_build_object('initial_price_rs', v_prev_price)
    );

    select count(*)::int into v_remaining_counters
    from public.job_offers
    where job_id = v_job.id
      and homease_counter_policy_id = v_policy.id
      and lower(coalesce(status, '')) = 'pending'
      and negotiation_state = 'homease_counter_sent';

    if v_remaining_counters = 0 then
      update public.smart_booking_policies
      set negotiation_state = 'searching',
          status_reason = 'Counteroffer declined · Expanding search for specialists within Rs ' || v_policy.max_price_rs,
          updated_at = now()
      where id = v_policy.id;

      -- Expedite dispatch escalation check so radius expansion proceeds promptly
      update public.dispatch_orchestration_runs
      set next_escalation_at = least(coalesce(next_escalation_at, now()), now()),
          updated_at = now()
      where job_id = v_job.id
        and status = 'active'
        and current_stage < 3;
    end if;

    return jsonb_build_object(
      'success', true,
      'action', 'decline',
      'assigned', false,
      'searching_continued', true,
      'job_status', v_job.status,
      'offer_version', coalesce(v_offer.version, 1) + 1
    );

  else
    -- v_action = 'revise'
    if p_revised_price_rs is null or p_revised_price_rs <= 0 or p_revised_price_rs > 1000000 then
      raise exception 'Revised offer price must be positive and within allowed bounds';
    end if;

    select * into v_elig
    from public.evaluate_provider_job_eligibility(v_caller, v_job.id, false, true, 40.0)
    limit 1;

    if not coalesce(v_elig.eligible, false) then
      raise exception 'Provider is not eligible for this request (%)', coalesce(v_elig.reason, 'ineligible');
    end if;

    perform set_config('homease.skip_offer_eval_trigger', 'true', true);
    update public.job_offers
    set initial_offer_price_rs = coalesce(initial_offer_price_rs, v_prev_price),
        offer_price_rs = p_revised_price_rs,
        counter_price_rs = p_revised_price_rs,
        is_same_price = (p_revised_price_rs = v_job.budget_rs),
        distance_km = v_elig.distance_km,
        proximity_source = v_elig.proximity_source,
        provider_rating = coalesce(v_provider.avg_rating, 0),
        offer_note = coalesce(v_clean_note, offer_note),
        negotiation_state = case
          when p_revised_price_rs <= v_policy.max_price_rs then 'counter_accepted'
          else 'awaiting_customer_review'
        end,
        version = coalesce(version, 1) + 1,
        updated_at = now()
    where id = v_offer.id;
    perform set_config('homease.skip_offer_eval_trigger', 'false', true);

    perform public.log_negotiation_event(
      v_job.id, v_policy.id, v_offer.id, v_caller, v_provider.full_name,
      'provider_revised', 'provider', p_revised_price_rs, v_prev_price,
      coalesce(v_provider.full_name, 'Technician') || ' revised offer to Rs ' || p_revised_price_rs,
      jsonb_build_object('policy_max_price_rs', v_policy.max_price_rs)
    );

    if p_revised_price_rs <= v_policy.max_price_rs then
      v_exec := public.try_execute_smart_booking_for_job(v_job.id);
    else
      perform public.log_negotiation_event(
        v_job.id, v_policy.id, v_offer.id, v_caller, v_provider.full_name,
        'loop_prevented', 'system', p_revised_price_rs, v_policy.max_price_rs,
        'Revised quote Rs ' || p_revised_price_rs || ' remains above Rs ' || v_policy.max_price_rs || ' ceiling; awaiting customer review.',
        '{}'::jsonb
      );
      update public.smart_booking_policies
      set negotiation_state = 'negotiating',
          status_reason = 'Technician revised quote to Rs ' || p_revised_price_rs || ' (above Rs ' || v_policy.max_price_rs || ' cap).',
          updated_at = now()
      where id = v_policy.id;
      v_exec := jsonb_build_object('executed', false, 'reason', 'above_policy_cap');
    end if;

    select * into v_job from public.jobs where id = v_job.id;
    return jsonb_build_object(
      'success', true,
      'action', 'revise',
      'revised_price_rs', p_revised_price_rs,
      'assigned', coalesce((v_exec ->> 'executed')::boolean, false),
      'job_status', v_job.status,
      'offer_version', coalesce(v_offer.version, 1) + 1,
      'execution', v_exec
    );
  end if;
end;
$$;

revoke all on function public.respond_to_homease_counteroffer_atomic(uuid, text, int, int, text) from public, anon;
grant execute on function public.respond_to_homease_counteroffer_atomic(uuid, text, int, int, text) to authenticated, service_role;

-- ----------------------------------------------------------------------------
-- 9. Update get_customer_dispatch_status to return genuine negotiation stage & history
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
  v_active_counters int := 0;
  v_eligible_online int := 0;
  v_stage_radius numeric := 10.0;
  v_neg_events jsonb := '[]'::jsonb;
  v_neg_stage text := 'searching';
  v_job_status_low text;
begin
  if p_job_id is null or v_caller is null then
    raise exception 'Authentication and job id required';
  end if;

  select * into v_job from public.jobs where id = p_job_id;
  if not found or v_job.customer_id is distinct from v_caller then
    raise exception 'Booking not found in your account';
  end if;

  v_job_status_low := lower(coalesce(v_job.status, 'searching'));
  select * into v_run from public.dispatch_orchestration_runs where job_id = p_job_id;
  select * into v_policy
  from public.smart_booking_policies
  where job_id = p_job_id
  order by created_at desc
  limit 1;

  select count(*)::int into v_offers_count
  from public.job_offers
  where job_id = p_job_id and lower(coalesce(status, '')) = 'pending';

  select count(*)::int into v_active_counters
  from public.job_offers
  where job_id = p_job_id
    and lower(coalesce(status, '')) = 'pending'
    and negotiation_state = 'homease_counter_sent';

  select coalesce(
    jsonb_agg(row_to_json(ev) order by ev.created_at asc),
    '[]'::jsonb
  )
  into v_neg_events
  from (
    select id, job_id, policy_id, offer_id, provider_id, provider_name,
           event_type, actor, amount_rs, previous_amount_rs, summary, created_at
    from public.job_offer_negotiation_events
    where job_id = p_job_id
    order by created_at desc
    limit 25
  ) ev;

  if v_job_status_low in ('accepted', 'on_the_way', 'arrived', 'in_progress', 'awaiting_customer_confirmation', 'completed') then
    v_neg_stage := case
      when v_job_status_low = 'accepted' and v_job.assignment_source = 'smart_booking' then 'secured_within_budget'
      else 'booking_confirmed_tracking'
    end;
  elsif v_job_status_low = 'cancelled' then
    v_neg_stage := 'cancelled';
  elsif v_active_counters > 0 then
    v_neg_stage := 'counteroffer_submitted';
  elsif v_policy.id is not null and v_policy.status = 'active' and coalesce(v_policy.auto_negotiate, false)
        and jsonb_array_length(v_neg_events) > 1 then
    v_neg_stage := 'negotiating';
  else
    v_neg_stage := 'searching';
  end if;

  if v_run.job_id is not null then
    v_stage_radius := case v_run.current_stage
      when 1 then v_run.stage_1_radius_km
      when 2 then v_run.stage_2_radius_km
      else v_run.stage_3_radius_km
    end;
  end if;

  if v_job_status_low = 'searching' then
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
    'active_counteroffers_count', v_active_counters,
    'negotiation_stage', v_neg_stage,
    'negotiation_events', v_neg_events,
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

-- ----------------------------------------------------------------------------
-- 10. Guard offer evaluation trigger against internal counter/accept double-run
--     and update execute_fenced_ai_action_atomic to pass auto_negotiate flags.
-- ----------------------------------------------------------------------------
create or replace function public.trg_auto_evaluate_smart_booking()
returns trigger
language plpgsql
security definer
set search_path = public
as $$
begin
  if lower(coalesce(new.status, '')) = 'pending'
     and pg_trigger_depth() <= 1
     and current_setting('homease.skip_offer_eval_trigger', true) is distinct from 'true' then
    perform public.try_execute_smart_booking_for_job(new.job_id);
  end if;
  return new;
end;
$$;

create or replace function public.execute_fenced_ai_action_atomic(
  p_confirmation_id uuid,
  p_caller_id uuid,
  p_expected_lease_token uuid,
  p_expected_lease_version bigint,
  p_action_name text,
  p_params jsonb default '{}'::jsonb
)
returns jsonb
language plpgsql
security definer
set search_path = public
as $$
declare
  v_conf public.ai_action_confirmations%rowtype;
  v_params jsonb := coalesce(p_params, '{}'::jsonb);
  v_result jsonb := '{}'::jsonb;
  v_job public.jobs%rowtype;
  v_offer public.job_offers%rowtype;
  v_prov public.service_providers%rowtype;
  v_user public.users%rowtype;
  v_job_id uuid;
  v_offer_id uuid;
  v_exp_ver int;
  v_exp_price int;
  v_live_price int;
  v_ok boolean;
  v_tx jsonb;
  v_adv jsonb;
  v_sb jsonb;
  v_reason text;
  v_next_budget int;
  v_repair_price int;
begin
  if p_confirmation_id is null or p_caller_id is null or p_expected_lease_token is null or coalesce(p_expected_lease_version, 0) <= 0 then
    return jsonb_build_object('ok', false, 'fenced', true, 'reason', 'missing_lease_fence');
  end if;

  select * into v_conf
  from public.ai_action_confirmations
  where id = p_confirmation_id
  for update;

  if not found then
    return jsonb_build_object('ok', false, 'fenced', true, 'reason', 'not_found');
  end if;

  if v_conf.customer_id is distinct from p_caller_id then
    return jsonb_build_object('ok', false, 'fenced', true, 'reason', 'ownership_mismatch');
  end if;

  if v_conf.status <> 'executing'
     or v_conf.lease_token is distinct from p_expected_lease_token
     or v_conf.lease_version is distinct from p_expected_lease_version
     or coalesce(v_conf.claim_expires_at, v_conf.created_at) <= now() - interval '1 second' then
    return jsonb_build_object(
      'ok', false,
      'fenced', true,
      'reason', 'stale_lease_fenced',
      'current_status', v_conf.status,
      'current_lease_version', v_conf.lease_version,
      'confirmation', row_to_json(v_conf)
    );
  end if;

  if coalesce(v_conf.action_name, '') <> coalesce(p_action_name, '') then
    return jsonb_build_object('ok', false, 'fenced', true, 'reason', 'action_mismatch');
  end if;

  perform set_config('request.jwt.claim.sub', p_caller_id::text, true);
  perform set_config('request.jwt.claim.role', 'authenticated', true);

  if p_action_name = 'submit_service_request' then
    select * into v_user from public.users where id = p_caller_id;
    v_tx := public.create_job_with_smart_booking_atomic(
      coalesce(nullif(v_params ->> 'customer_phone', ''), v_user.phone, ''),
      coalesce(nullif(v_params ->> 'customer_name', ''), v_user.full_name, 'Customer'),
      v_params ->> 'category',
      v_params ->> 'category_id',
      v_params ->> 'service_title',
      coalesce(v_params ->> 'description', ''),
      coalesce(v_params ->> 'city_area', v_user.city, 'Lahore'),
      v_params ->> 'full_address',
      (v_params ->> 'budget_rs')::int,
      case when v_params ? 'lat' and v_params ->> 'lat' is not null then (v_params ->> 'lat')::double precision else null end,
      case when v_params ? 'lng' and v_params ->> 'lng' is not null then (v_params ->> 'lng')::double precision else null end,
      coalesce(v_params ->> 'booking_type', 'custom_quote'),
      coalesce((v_params ->> 'diagnostic_fee_rs')::int, 0),
      p_confirmation_id,
      coalesce(v_params ->> 'urgency', 'standard'),
      nullif(v_params ->> 'preferred_schedule', ''),
      nullif(v_params ->> 'asset_name', ''),
      coalesce(v_params ->> 'dispatch_mode', 'compare_offers'),
      case when nullif(v_params ->> 'requested_date', '') is not null then (v_params ->> 'requested_date')::date else null end,
      nullif(v_params ->> 'preferred_time_window', ''),
      coalesce(v_params ->> 'schedule_flexibility', 'same_day'),
      coalesce((v_params ->> 'is_safety_sensitive')::boolean, false),
      case when nullif(v_params ->> 'related_prior_job_id', '') is not null then (v_params ->> 'related_prior_job_id')::uuid else null end,
      nullif(v_params ->> 'prior_service_context', ''),
      coalesce((v_params ->> 'enable_smart_booking')::boolean, false),
      case when v_params ? 'sb_max_price_rs' and v_params ->> 'sb_max_price_rs' is not null then (v_params ->> 'sb_max_price_rs')::int else null end,
      case when v_params ? 'sb_min_rating' and v_params ->> 'sb_min_rating' is not null then (v_params ->> 'sb_min_rating')::numeric else null end,
      coalesce(v_params ->> 'sb_strategy', 'best_overall'),
      true,
      case when nullif(v_params ->> 'sb_preferred_prior_provider_id', '') is not null then (v_params ->> 'sb_preferred_prior_provider_id')::uuid else null end,
      coalesce((v_params ->> 'sb_require_prior_provider')::boolean, false),
      coalesce((v_params ->> 'sb_max_wait_minutes')::int, 30),
      v_conf.conversation_id,
      'concierge',
      coalesce((v_params ->> 'sb_auto_negotiate')::boolean, false)
    );
    v_result := jsonb_build_object(
      'action', 'submit_service_request',
      'job', v_tx -> 'job',
      'smart_booking', v_tx -> 'smart_booking',
      'idempotent_replay', coalesce((v_tx ->> 'idempotent_replay')::boolean, false)
    );

  elsif p_action_name = 'accept_job_offer' then
    v_job_id := (v_params ->> 'job_id')::uuid;
    v_offer_id := (v_params ->> 'offer_id')::uuid;
    v_exp_ver := coalesce((v_params ->> 'expected_version')::int, 1);
    v_exp_price := coalesce((v_params ->> 'expected_price_rs')::int, 0);

    select * into v_offer from public.job_offers where id = v_offer_id and job_id = v_job_id for update;
    if not found then
      raise exception 'Offer not found';
    end if;
    v_live_price := coalesce(nullif(v_offer.counter_price_rs, 0), v_offer.offer_price_rs, 0);

    if lower(coalesce(v_offer.status, '')) = 'accepted' then
      select * into v_job from public.jobs where id = v_job_id;
      if v_job.accepted_offer_id = v_offer_id then
        v_result := jsonb_build_object(
          'action', 'accept_job_offer', 'job_id', v_job_id, 'offer_id', v_offer_id,
          'provider_name', v_offer.provider_name, 'agreed_price_rs', v_live_price, 'recovered', true
        );
      else
        raise exception 'Offer changed or was superseded';
      end if;
    else
      if lower(coalesce(v_offer.status, '')) <> 'pending' or coalesce(v_offer.version, 1) <> v_exp_ver or v_live_price <> v_exp_price then
        raise exception 'This offer changed while confirming. Please review the latest offers.';
      end if;
      v_ok := public.accept_job_offer_atomic(v_job_id, v_offer_id, v_offer.provider_id, v_offer.provider_phone, v_offer.provider_name, v_live_price, v_exp_ver);
      if v_ok is not true then
        raise exception 'Offer could not be accepted';
      end if;
      v_result := jsonb_build_object(
        'action', 'accept_job_offer', 'job_id', v_job_id, 'offer_id', v_offer_id,
        'provider_name', v_offer.provider_name, 'agreed_price_rs', v_live_price
      );
    end if;

  elsif p_action_name = 'approve_diagnostic_quote' then
    v_job_id := (v_params ->> 'job_id')::uuid;
    v_exp_price := coalesce((v_params ->> 'quoted_repair_price_rs')::int, 0);
    select * into v_job from public.jobs where id = v_job_id and customer_id = p_caller_id for update;
    if found and v_job.quote_approved_at is not null and coalesce(v_job.agreed_price_rs, 0) = v_exp_price then
      v_result := jsonb_build_object('action', 'approve_diagnostic_quote', 'job_id', v_job_id, 'agreed_price_rs', v_exp_price, 'recovered', true);
    else
      v_ok := public.approve_job_quote_atomic(v_job_id, v_exp_price);
      if v_ok is not true then raise exception 'Repair quote could not be approved'; end if;
      v_result := jsonb_build_object('action', 'approve_diagnostic_quote', 'job_id', v_job_id, 'agreed_price_rs', v_exp_price);
    end if;

  elsif p_action_name = 'cancel_booking' then
    v_job_id := (v_params ->> 'job_id')::uuid;
    v_reason := coalesce(nullif(left(trim(coalesce(v_params ->> 'reason', '')), 180), ''), 'Cancelled by customer via Concierge');
    select * into v_job from public.jobs where id = v_job_id and customer_id = p_caller_id for update;
    if not found then raise exception 'Booking not found'; end if;
    if lower(coalesce(v_job.status, '')) = 'cancelled' then
      v_result := jsonb_build_object('action', 'cancel_booking', 'job', jsonb_build_object('id', v_job.id, 'status', v_job.status, 'service_title', v_job.service_title), 'recovered', true);
    elsif lower(coalesce(v_job.status, '')) = 'completed' then
      raise exception 'Completed bookings cannot be cancelled';
    else
      update public.jobs
      set status = 'cancelled', status_updated_at = now(), cancelled_by = 'customer', cancellation_reason = v_reason, cancelled_at = now()
      where id = v_job_id and customer_id = p_caller_id
      returning * into v_job;
      v_result := jsonb_build_object('action', 'cancel_booking', 'job', jsonb_build_object('id', v_job.id, 'status', v_job.status, 'service_title', v_job.service_title));
    end if;

  elsif p_action_name = 'reschedule_booking' then
    v_job_id := (v_params ->> 'job_id')::uuid;
    v_ok := public.reschedule_customer_booking_atomic(
      v_job_id,
      case when nullif(v_params ->> 'requested_date_iso', '') is not null then (v_params ->> 'requested_date_iso')::date else null end,
      nullif(v_params ->> 'preferred_time_window', ''),
      nullif(v_params ->> 'preferred_schedule', ''),
      coalesce(nullif(v_params ->> 'schedule_flexibility', ''), 'same_day')
    );
    if v_ok is not true then raise exception 'Unable to reschedule booking'; end if;
    v_result := jsonb_build_object('action', 'reschedule_booking', 'job_id', v_job_id, 'preferred_schedule', coalesce(v_params ->> 'preferred_schedule', v_params ->> 'requested_date_iso'));

  elsif p_action_name = 'enable_smart_booking' then
    v_job_id := (v_params ->> 'job_id')::uuid;
    v_sb := public.enable_smart_booking_policy_atomic(
      v_job_id,
      coalesce((v_params ->> 'max_price_rs')::int, 1000),
      case when v_params ? 'min_rating' and v_params ->> 'min_rating' is not null then (v_params ->> 'min_rating')::numeric else null end,
      coalesce(nullif(v_params ->> 'strategy', ''), 'best_overall'),
      true,
      case when nullif(v_params ->> 'preferred_prior_provider_id', '') is not null then (v_params ->> 'preferred_prior_provider_id')::uuid else null end,
      coalesce((v_params ->> 'require_prior_provider')::boolean, false),
      coalesce((v_params ->> 'max_wait_minutes')::int, 30),
      v_conf.conversation_id,
      'concierge',
      coalesce((v_params ->> 'auto_negotiate')::boolean, false)
    );
    v_result := jsonb_build_object('action', 'enable_smart_booking', 'job_id', v_job_id, 'smart_booking', v_sb);

  elsif p_action_name = 'adjust_booking_budget' then
    v_job_id := (v_params ->> 'job_id')::uuid;
    v_next_budget := greatest(200, least(coalesce((v_params ->> 'new_budget_rs')::int, 0), 500000));
    select * into v_job from public.jobs where id = v_job_id and customer_id = p_caller_id for update;
    if not found then raise exception 'Booking not found'; end if;
    if lower(coalesce(v_job.status, '')) <> 'searching' then
      raise exception 'Only open searching bookings can update budget';
    end if;
    update public.jobs set budget_rs = v_next_budget, status_updated_at = now() where id = v_job_id returning * into v_job;
    v_result := jsonb_build_object('action', 'adjust_booking_budget', 'job', jsonb_build_object('id', v_job.id, 'service_title', v_job.service_title, 'budget_rs', v_job.budget_rs, 'status', v_job.status), 'budget_rs', v_next_budget);

  elsif p_action_name like 'provider\_%' escape '\' then
    select * into v_prov from public.service_providers where id = p_caller_id for update;
    if not found or lower(coalesce(v_prov.status, '')) not in ('approved', 'active') then
      raise exception 'Only approved providers can execute marketplace actions';
    end if;

    if p_action_name = 'provider_submit_offer' then
      v_job_id := (v_params ->> 'job_id')::uuid;
      v_exp_price := coalesce((v_params ->> 'offer_price_rs')::int, 0);
      v_offer_id := public.submit_job_offer_atomic(
        v_job_id,
        v_exp_price,
        nullif(v_params ->> 'offer_note', ''),
        nullif(v_params ->> 'proposed_availability', ''),
        v_conf.target_offer_id,
        v_conf.expected_version
      );
      v_result := jsonb_build_object('action', 'provider_submit_offer', 'job_id', v_job_id, 'offer_id', v_offer_id, 'offer_price_rs', v_exp_price, 'is_revision', (v_conf.target_offer_id is not null));

    elsif p_action_name = 'provider_withdraw_offer' then
      v_offer_id := coalesce(v_conf.target_offer_id, (v_params ->> 'offer_id')::uuid);
      v_ok := public.withdraw_job_offer_atomic(v_offer_id, v_conf.expected_version);
      if v_ok is not true then raise exception 'Offer could not be withdrawn'; end if;
      v_result := jsonb_build_object('action', 'provider_withdraw_offer', 'offer_id', v_offer_id, 'job_id', coalesce(v_conf.target_job_id, (v_params ->> 'job_id')::uuid));

    elsif p_action_name = 'provider_accept_instant_job' then
      v_job_id := coalesce(v_conf.target_job_id, (v_params ->> 'job_id')::uuid);
      v_ok := public.accept_job_direct_atomic(v_job_id);
      if v_ok is not true then raise exception 'Job is no longer available to accept'; end if;
      v_result := jsonb_build_object('action', 'provider_accept_instant_job', 'job_id', v_job_id, 'service_title', v_params ->> 'service_title', 'budget_rs', (v_params ->> 'budget_rs')::int);

    elsif p_action_name = 'provider_update_availability' then
      v_ok := public.update_provider_presence(
        coalesce((v_params ->> 'is_online')::boolean, false),
        null, null,
        nullif(v_params ->> 'availability_window', '')
      );
      if v_ok is not true then raise exception 'Could not update availability'; end if;
      v_result := jsonb_build_object('action', 'provider_update_availability', 'is_online', coalesce((v_params ->> 'is_online')::boolean, false), 'availability_window', nullif(v_params ->> 'availability_window', ''));

    elsif p_action_name = 'provider_advance_job_status' then
      v_job_id := coalesce(v_conf.target_job_id, (v_params ->> 'job_id')::uuid);
      v_adv := public.advance_provider_job_status_atomic(v_job_id, v_params ->> 'next_status', nullif(v_params ->> 'eta_note', ''));
      v_result := jsonb_build_object('action', 'provider_advance_job_status') || v_adv;

    elsif p_action_name = 'provider_submit_diagnostic_quote' then
      v_job_id := coalesce(v_conf.target_job_id, (v_params ->> 'job_id')::uuid);
      v_repair_price := coalesce((v_params ->> 'quoted_repair_price_rs')::int, 0);
      v_ok := public.submit_job_quote_atomic(v_job_id, v_repair_price);
      if v_ok is not true then raise exception 'Could not submit diagnostic repair quote'; end if;
      v_result := jsonb_build_object('action', 'provider_submit_diagnostic_quote', 'job_id', v_job_id, 'quoted_repair_price_rs', v_repair_price);

    elsif p_action_name = 'provider_cancel_booking' then
      v_job_id := coalesce(v_conf.target_job_id, (v_params ->> 'job_id')::uuid);
      v_reason := coalesce(nullif(left(trim(coalesce(v_params ->> 'reason', '')), 180), ''), 'Cancelled by provider via Copilot');
      select * into v_job from public.jobs where id = v_job_id and provider_id = p_caller_id for update;
      if not found or lower(coalesce(v_job.status, '')) not in ('accepted', 'on_the_way') then
        raise exception 'Booking could not be cancelled at its current stage';
      end if;
      update public.jobs
      set status = 'cancelled', status_updated_at = now(), cancelled_by = 'provider', cancellation_reason = v_reason, cancelled_at = now()
      where id = v_job_id and provider_id = p_caller_id
      returning * into v_job;
      v_result := jsonb_build_object('action', 'provider_cancel_booking', 'job', jsonb_build_object('id', v_job.id, 'status', v_job.status, 'service_title', v_job.service_title));
    else
      raise exception 'Unsupported fenced AI action: %', p_action_name;
    end if;
  else
    raise exception 'Unsupported fenced AI action: %', p_action_name;
  end if;

  update public.ai_action_confirmations
  set status = 'executed',
      result_summary = v_result,
      executed_at = coalesce(executed_at, now()),
      error_message = null,
      claim_expires_at = null
  where id = v_conf.id
  returning * into v_conf;

  return jsonb_build_object(
    'ok', true,
    'fenced', false,
    'finalized', true,
    'result', v_result,
    'confirmation', row_to_json(v_conf)
  );
end;
$$;

revoke all on function public.execute_fenced_ai_action_atomic(uuid, uuid, uuid, bigint, text, jsonb) from public, anon, authenticated;
grant execute on function public.execute_fenced_ai_action_atomic(uuid, uuid, uuid, bigint, text, jsonb) to service_role;
