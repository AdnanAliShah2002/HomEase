-- ============================================================================
-- HomEase — Phase 5.3 Database Fencing, Offer Enforcement & Notification Suite
-- Runs inside rolled-back sub-blocks so live production config stays untouched.
-- ============================================================================
CREATE OR REPLACE FUNCTION pg_temp.run_phase5_3_db_suite()
RETURNS jsonb
LANGUAGE plpgsql
AS $$
DECLARE
  v_cust1 uuid := '11111111-1111-4111-8111-111111110001';
  v_prov1 uuid := '22222222-2222-4222-8222-222222220001';
  v_month text := to_char(now() at time zone 'UTC', 'YYYY-MM');
  v_orig_cfg public.ai_orchestration_config%rowtype;
  v_conv_id uuid;
  v_conf_id uuid;
  v_claim1 jsonb;
  v_claim2 jsonb;
  v_tok1 uuid;
  v_ver1 bigint;
  v_tok2 uuid;
  v_ver2 bigint;
  v_fin_stale jsonb;
  v_fin_ok jsonb;
  v_fin_late jsonb;
  v_job_id uuid;
  v_offer_id uuid;
  v_raised boolean;
  v_notif1 record;
  v_notif2 record;
  v_budget record;
  v_sched jsonb;
  v_count int;
BEGIN
  SELECT * INTO v_orig_cfg FROM public.ai_orchestration_config WHERE id = 'default';
  IF NOT FOUND OR v_orig_cfg.monthly_budget_cents <> 500 THEN
    RAISE EXCEPTION 'Invalid production ai_orchestration_config state';
  END IF;

  -- 1. Execution Fencing on AI Confirmation Lease Reclamation & Finalization
  BEGIN
    INSERT INTO public.ai_conversations (id, customer_id, assistant_role, status)
    VALUES (gen_random_uuid(), v_cust1, 'customer', 'active') RETURNING id INTO v_conv_id;

    INSERT INTO public.ai_action_confirmations (
      id, conversation_id, customer_id, action_name, payload, payload_hash, status, expires_at
    ) VALUES (
      gen_random_uuid(), v_conv_id, v_cust1, 'submit_service_request',
      '{"budget_rs":1500}'::jsonb, 'hash_fence_test', 'pending', now() + interval '10 minutes'
    ) RETURNING id INTO v_conf_id;

    -- Worker A claims lease v1 with short 2s lease
    v_claim1 := public.claim_ai_action_confirmation_atomic(v_conf_id, v_cust1, 'customer', 'fence-k1', 'hash_fence_test', null, 2);
    IF (v_claim1 ->> 'claim_status') <> 'claimed' THEN
      RAISE EXCEPTION 'Worker A claim failed: %', v_claim1;
    END IF;
    v_tok1 := (v_claim1 ->> 'lease_token')::uuid;
    v_ver1 := (v_claim1 ->> 'lease_version')::bigint;

    -- Simulate lease expiration and Worker B reclaiming lease -> v2, new token!
    UPDATE public.ai_action_confirmations SET claim_expires_at = now() - interval '5 seconds' WHERE id = v_conf_id;
    v_claim2 := public.claim_ai_action_confirmation_atomic(v_conf_id, v_cust1, 'customer', 'fence-k2', 'hash_fence_test', null, 45);
    IF (v_claim2 ->> 'claim_status') <> 'claimed' OR (v_claim2 ->> 'recovered_from_lease')::boolean IS NOT TRUE THEN
      RAISE EXCEPTION 'Worker B lease recovery failed: %', v_claim2;
    END IF;
    v_tok2 := (v_claim2 ->> 'lease_token')::uuid;
    v_ver2 := (v_claim2 ->> 'lease_version')::bigint;
    IF v_ver2 <= v_ver1 OR v_tok2 = v_tok1 THEN
      RAISE EXCEPTION 'Lease version/token did not advance monotonically!';
    END IF;

    -- Stale Worker A attempts to mark 'failed' using old fence (tok1, v1) while Worker B is active -> REFUSED!
    v_fin_stale := public.finalize_ai_action_confirmation_atomic(v_conf_id, 'failed', null, 'stale worker timeout', v_tok1, v_ver1);
    IF (v_fin_stale ->> 'finalized')::boolean IS NOT FALSE OR (v_fin_stale ->> 'reason') <> 'stale_lease_fenced' THEN
      RAISE EXCEPTION 'Stale Worker A was NOT fenced before Worker B finished: %', v_fin_stale;
    END IF;

    -- Worker B succeeds using valid fence (tok2, v2) -> FINALIZED!
    v_fin_ok := public.finalize_ai_action_confirmation_atomic(v_conf_id, 'executed', '{"job_id":"ok"}'::jsonb, null, v_tok2, v_ver2);
    IF (v_fin_ok ->> 'finalized')::boolean IS NOT TRUE OR (v_fin_ok ->> 'current_status') <> 'executed' THEN
      RAISE EXCEPTION 'Valid Worker B finalization failed: %', v_fin_ok;
    END IF;

    -- Stale Worker A returns late and tries to overwrite Worker B's executed result -> REFUSED!
    v_fin_late := public.finalize_ai_action_confirmation_atomic(v_conf_id, 'failed', null, 'late overwrite', v_tok1, v_ver1);
    IF (v_fin_late ->> 'finalized')::boolean IS NOT FALSE OR (v_fin_late ->> 'reason') <> 'stale_lease_fenced'
       OR (v_fin_late ->> 'current_status') <> 'executed' THEN
      RAISE EXCEPTION 'Stale Worker A overwrote executed state: %', v_fin_late;
    END IF;

    RAISE EXCEPTION '__ROLLBACK_SUBTEST__';
  EXCEPTION WHEN OTHERS THEN
    IF SQLERRM <> '__ROLLBACK_SUBTEST__' THEN RAISE; END IF;
  END;

  -- 2. Strict Offer ID & Version Enforcement (Omitted ID/version rejected cleanly)
  BEGIN
    PERFORM set_config('request.jwt.claim.sub', v_cust1::text, true);
    PERFORM set_config('request.jwt.claim.role', 'authenticated', true);
    INSERT INTO public.jobs (
      id, customer_id, customer_phone, customer_name, category, category_id,
      service_title, description, city_area, full_address, budget_rs, lat, lng, status
    ) VALUES (
      gen_random_uuid(), v_cust1, '+923999000001', 'QA Customer One', 'Electrical & Power', 'electrical',
      'Offer Enforcement DB Test', 'Testing version locks', 'Banigala', 'House 9', 1500, 33.7115, 73.1510, 'searching'
    ) RETURNING id INTO v_job_id;

    PERFORM set_config('request.jwt.claim.sub', v_prov1::text, true);
    v_offer_id := public.submit_job_offer_atomic(v_job_id, 1500, 'Init v1', 'Now', null, null);

    -- Omitting both offer_id and version when offer exists -> MUST RAISE
    v_raised := false;
    BEGIN
      PERFORM public.submit_job_offer_atomic(v_job_id, 1450, 'Omit both', 'Now', null, null);
    EXCEPTION WHEN OTHERS THEN v_raised := true; END;
    IF NOT v_raised THEN RAISE EXCEPTION 'Omitted offer_id + version allowed revision!'; END IF;

    -- Providing offer_id but omitting version -> MUST RAISE
    v_raised := false;
    BEGIN
      PERFORM public.submit_job_offer_atomic(v_job_id, 1450, 'Omit version', 'Now', v_offer_id, null);
    EXCEPTION WHEN OTHERS THEN v_raised := true; END;
    IF NOT v_raised THEN RAISE EXCEPTION 'Omitted expected_version allowed revision!'; END IF;

    -- Withdrawing with omitted version -> MUST RAISE
    v_raised := false;
    BEGIN
      PERFORM public.withdraw_job_offer_atomic(v_offer_id, null);
    EXCEPTION WHEN OTHERS THEN v_raised := true; END;
    IF NOT v_raised THEN RAISE EXCEPTION 'Omitted expected_version allowed withdraw!'; END IF;

    -- Valid revision + valid withdraw succeed
    PERFORM public.submit_job_offer_atomic(v_job_id, 1400, 'Rev v2', 'Now', v_offer_id, 1);
    IF public.withdraw_job_offer_atomic(v_offer_id, 2) IS NOT TRUE THEN
      RAISE EXCEPTION 'Expected valid v2 withdraw to succeed';
    END IF;

    RAISE EXCEPTION '__ROLLBACK_SUBTEST__';
  EXCEPTION WHEN OTHERS THEN
    IF SQLERRM <> '__ROLLBACK_SUBTEST__' THEN RAISE; END IF;
  END;

  -- 3. Fail-Closed AI Config + Budget Exhaustion + Notification Dedupe + Scheduler
  BEGIN
    DELETE FROM public.ai_orchestration_config WHERE id = 'default';
    SELECT * INTO v_budget FROM public.check_and_reserve_ai_budget(v_cust1);
    IF v_budget.allowed IS NOT FALSE OR v_budget.reason <> 'ai_config_unavailable' THEN
      RAISE EXCEPTION 'Fail closed failed: %', v_budget;
    END IF;
    SELECT count(*) INTO v_count FROM public.ai_orchestration_config WHERE id = 'default';
    IF v_count <> 0 THEN RAISE EXCEPTION 'Missing config was auto-inserted!'; END IF;
    RAISE EXCEPTION '__ROLLBACK_SUBTEST__';
  EXCEPTION WHEN OTHERS THEN
    IF SQLERRM <> '__ROLLBACK_SUBTEST__' THEN RAISE; END IF;
  END;

  BEGIN
    INSERT INTO public.ai_monthly_spend (month_key) VALUES (v_month) ON CONFLICT DO NOTHING;
    UPDATE public.ai_monthly_spend SET estimated_cost_cents = 500 WHERE month_key = v_month;
    SELECT * INTO v_budget FROM public.check_and_reserve_ai_budget(v_cust1);
    IF v_budget.allowed IS NOT FALSE OR v_budget.reason <> 'monthly_budget_exhausted' THEN
      RAISE EXCEPTION 'Quota limit failed: %', v_budget;
    END IF;
    RAISE EXCEPTION '__ROLLBACK_SUBTEST__';
  EXCEPTION WHEN OTHERS THEN
    IF SQLERRM <> '__ROLLBACK_SUBTEST__' THEN RAISE; END IF;
  END;

  BEGIN
    SELECT * INTO v_notif1 FROM public.claim_notification_event_atomic('qa_p53_dedupe_' || gen_random_uuid()::text, 'job_ping', null, 5);
    IF v_notif1.claimed IS NOT TRUE THEN RAISE EXCEPTION 'Initial notif claim failed'; END IF;
    SELECT * INTO v_notif2 FROM public.claim_notification_event_atomic('qa_p53_dedupe_fixed', 'job_ping', null, 5);
    SELECT * INTO v_notif2 FROM public.claim_notification_event_atomic('qa_p53_dedupe_fixed', 'job_ping', null, 5);
    IF v_notif2.claimed IS NOT FALSE THEN RAISE EXCEPTION 'Duplicate notif claim succeeded'; END IF;
    RAISE EXCEPTION '__ROLLBACK_SUBTEST__';
  EXCEPTION WHEN OTHERS THEN
    IF SQLERRM <> '__ROLLBACK_SUBTEST__' THEN RAISE; END IF;
  END;

  v_sched := public.run_scheduled_marketplace_reconciliation();
  IF coalesce(v_sched ->> 'status', '') <> 'success' THEN
    RAISE EXCEPTION 'Scheduler failed: %', v_sched;
  END IF;

  RETURN jsonb_build_object(
    'status', 'ALL_PHASE5_3_DB_FENCING_AND_OFFER_CHECKS_PASSED',
    'monthly_budget_cents', v_orig_cfg.monthly_budget_cents,
    'scheduler', v_sched
  );
END;
$$;

SELECT pg_temp.run_phase5_3_db_suite() AS phase5_3_db_result;
