-- ============================================================================
-- HomEase — Phase 5.3 Audit Hardening:
--   1. Execution Fencing on AI Confirmation Leases (`lease_token`, `lease_version`)
--      so stale workers CANNOT overwrite or fail newer/executed confirmation outcomes.
--   2. Strict Offer ID & Version Enforcement inside `submit_job_offer_atomic` and
--      `withdraw_job_offer_atomic` (omitted ID/version fails closed when an
--      offer exists; concurrent initial submissions serialize & reject duplicates).
-- ============================================================================

-- ----------------------------------------------------------------------------
-- 1. AI Confirmation Execution Fencing (`lease_token` + monotonic `lease_version`)
-- ----------------------------------------------------------------------------
alter table public.ai_action_confirmations
  add column if not exists lease_token uuid,
  add column if not exists lease_version bigint not null default 0;

drop function if exists public.claim_ai_action_confirmation_atomic(uuid, uuid, text, text, text, text);

create or replace function public.claim_ai_action_confirmation_atomic(
  p_confirmation_id uuid,
  p_caller_id uuid,
  p_assistant_role text,
  p_idempotency_key text default null,
  p_supplied_hash text default null,
  p_legacy_hash text default null,
  p_lease_seconds int default 45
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
  v_lease_secs int := least(greatest(coalesce(p_lease_seconds, 45), 1), 300);
  v_new_token uuid := gen_random_uuid();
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

  -- Claim atomically with monotonic lease_version + fresh fencing lease_token
  update public.ai_action_confirmations
  set status = 'executing',
      idempotency_key = coalesce(v_idemp, idempotency_key, id::text),
      claim_expires_at = now() + make_interval(secs => v_lease_secs),
      lease_token = v_new_token,
      lease_version = coalesce(lease_version, 0) + 1,
      error_message = null
  where id = v_conf.id
  returning * into v_conf;

  return jsonb_build_object(
    'claim_status', 'claimed',
    'recovered_from_lease', v_recovered,
    'lease_token', v_conf.lease_token,
    'lease_version', v_conf.lease_version,
    'http_status', 200,
    'confirmation', row_to_json(v_conf)
  );
end;
$$;

revoke all on function public.claim_ai_action_confirmation_atomic(uuid, uuid, text, text, text, text, int) from public, anon, authenticated;
grant execute on function public.claim_ai_action_confirmation_atomic(uuid, uuid, text, text, text, text, int) to service_role;

drop function if exists public.finalize_ai_action_confirmation_atomic(uuid, text, jsonb, text);

create or replace function public.finalize_ai_action_confirmation_atomic(
  p_confirmation_id uuid,
  p_status text,
  p_result_summary jsonb default null,
  p_error_message text default null,
  p_expected_lease_token uuid default null,
  p_expected_lease_version bigint default null
)
returns jsonb
language plpgsql
security definer
set search_path = public
as $$
declare
  v_next text := lower(trim(coalesce(p_status, 'failed')));
  v_row public.ai_action_confirmations%rowtype;
begin
  if p_confirmation_id is null then
    return jsonb_build_object('finalized', false, 'reason', 'invalid_request');
  end if;

  if v_next not in ('pending', 'executed', 'expired', 'failed') then
    v_next := 'failed';
  end if;

  if p_expected_lease_token is null or p_expected_lease_version is null or p_expected_lease_version <= 0 then
    return jsonb_build_object('finalized', false, 'reason', 'missing_lease_fence');
  end if;

  select * into v_row
  from public.ai_action_confirmations
  where id = p_confirmation_id
  for update;

  if not found then
    return jsonb_build_object('finalized', false, 'reason', 'not_found');
  end if;

  -- Fencing guard: stale workers whose lease was reclaimed or already finalized CANNOT overwrite
  if v_row.status <> 'executing'
     or v_row.lease_token is distinct from p_expected_lease_token
     or v_row.lease_version is distinct from p_expected_lease_version then
    return jsonb_build_object(
      'finalized', false,
      'reason', 'stale_lease_fenced',
      'current_status', v_row.status,
      'current_lease_version', v_row.lease_version,
      'confirmation', row_to_json(v_row)
    );
  end if;

  update public.ai_action_confirmations
  set status = v_next,
      result_summary = case when v_next = 'executed' then p_result_summary else result_summary end,
      executed_at = case when v_next = 'executed' then coalesce(executed_at, now()) else executed_at end,
      error_message = nullif(left(trim(coalesce(p_error_message, '')), 240), ''),
      claim_expires_at = null
  where id = v_row.id
  returning * into v_row;

  return jsonb_build_object(
    'finalized', true,
    'reason', 'finalized',
    'current_status', v_row.status,
    'current_lease_version', v_row.lease_version,
    'confirmation', row_to_json(v_row)
  );
end;
$$;

revoke all on function public.finalize_ai_action_confirmation_atomic(uuid, text, jsonb, text, uuid, bigint) from public, anon, authenticated;
grant execute on function public.finalize_ai_action_confirmation_atomic(uuid, text, jsonb, text, uuid, bigint) to service_role;

-- ----------------------------------------------------------------------------
-- 2. Strict DB-Level Offer ID & Version Enforcement + Concurrent Initial Lock
-- ----------------------------------------------------------------------------
-- Ensure at most one pending offer per (job_id, provider_id) if no legacy duplicates exist
do $$
begin
  if not exists (
    select 1
    from public.job_offers
    where lower(coalesce(status, 'pending')) = 'pending'
    group by job_id, provider_id
    having count(*) > 1
  ) then
    create unique index if not exists uq_job_offers_one_pending_per_provider
      on public.job_offers (job_id, provider_id)
      where lower(coalesce(status, 'pending')) = 'pending';
  end if;
end $$;

drop function if exists public.submit_job_offer_atomic(uuid, int, text, text, uuid, int);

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
  v_has_pending boolean := false;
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

  -- Serialize all offer creations/revisions per job & provider under row locks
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

  -- Lock any existing pending offer by this provider for this job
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
  elsif v_has_pending then
    -- An active offer already exists: reject omitted offer ID or omitted version unconditionally!
    raise exception 'An active offer already exists (offer_id %, v%). Both p_expected_offer_id and p_expected_version are required to revise it.',
      v_existing.id, coalesce(v_existing.version, 1);
  elsif p_expected_version is not null then
    raise exception 'p_expected_offer_id is required alongside p_expected_version (no active pending offer matches).';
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

drop function if exists public.withdraw_job_offer_atomic(uuid, int);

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
  if p_expected_version is null or p_expected_version <= 0 then
    raise exception 'p_expected_version is required to withdraw an offer.';
  end if;

  select * into v_offer from public.job_offers where id = p_offer_id for update;
  if not found or v_offer.provider_id is distinct from v_caller then
    raise exception 'Not authorized to withdraw this offer';
  end if;

  if lower(coalesce(v_offer.status, '')) != 'pending' then
    raise exception 'Offer is no longer pending (status: %). Refresh offers before withdrawing.', v_offer.status;
  end if;

  if coalesce(v_offer.version, 1) is distinct from p_expected_version then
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
