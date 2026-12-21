-- ============================================================================
-- HomEase — Phase 6 Pre-Mutation Execution Fencing for Consequential AI Actions
--
-- Eliminates the TOCTOU window between `claim_ai_action_confirmation_atomic`
-- and business execution: stale workers whose lease expired or was reclaimed
-- are blocked INSIDE the PostgreSQL transaction BEFORE mutating any table.
-- ============================================================================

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

  -- Lock confirmation row FIRST to serialize against concurrent reclamation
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

  -- Bind authenticated caller context for downstream RPCs running in this transaction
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
      'concierge'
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
      'concierge'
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

  -- Finalize inside the exact same transaction & row lock!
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
