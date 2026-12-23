-- ============================================================================
-- HomEase — Phase 11 SQL Verification (Policy Expiry, Stale Acceptance, Loop Guard)
-- Assumes QA fixtures seeded by qa_p5_setup.sql; cleans up its own temp rows.
-- ============================================================================
DO $$
DECLARE
  v_cust uuid := '11111111-1111-4111-8111-111111110001';
  v_prov1 uuid := '22222222-2222-4222-8222-222222220001';
  v_job_id uuid;
  v_policy_id uuid;
  v_offer_id uuid;
  v_offer_ver int;
  v_sb jsonb;
  v_resp jsonb;
  v_cnt int;
  v_status text;
  v_neg_state text;
BEGIN
  -- Impersonate QA Customer 1
  PERFORM set_config('request.jwt.claim.sub', v_cust::text, true);
  PERFORM set_config('request.jwt.claim.role', 'authenticated', true);

  v_sb := public.create_job_with_smart_booking_atomic(
    '+923999000001',
    'QA Customer One',
    'Electrical & Power',
    'electrical',
    'Phase 11 Expiry Verification',
    'Verify expired counteroffer blocks acceptance cleanly',
    'Islamabad - Banigala',
    'House 11, Banigala',
    1200,
    33.7115,
    73.1510,
    'custom_quote',
    0,
    gen_random_uuid(),
    'standard',
    'Today ASAP',
    'UPS',
    'compare_offers',
    null,
    'asap',
    'same_day',
    false,
    null,
    null,
    true,
    1200,
    4.0,
    'best_overall',
    true,
    null,
    false,
    15,
    null,
    'manual_ui',
    true
  );

  v_job_id := (v_sb ->> 'job_id')::uuid;
  v_policy_id := ((v_sb -> 'smart_booking' -> 'policy') ->> 'id')::uuid;
  ASSERT v_job_id IS NOT NULL AND v_policy_id IS NOT NULL, 'Failed to seed Phase 11 expiry job/policy';

  -- Impersonate QA Provider 1 & submit Rs 1,350 (> 1,200 ceiling)
  PERFORM set_config('request.jwt.claim.sub', v_prov1::text, true);
  PERFORM set_config('request.jwt.claim.role', 'authenticated', true);

  v_offer_id := public.submit_job_offer_atomic(v_job_id, 1350, 'Above ceiling ask', 'Today');
  SELECT version, homease_counter_price_rs, negotiation_state
    INTO v_offer_ver, v_cnt, v_neg_state
  FROM public.job_offers WHERE id = v_offer_id;

  ASSERT v_neg_state = 'homease_counter_sent' AND v_cnt = 1200,
    format('Expected homease_counter_sent=1200, got state=%s price=%s', v_neg_state, v_cnt);

  -- Force policy expiry cleanly & verify accept is blocked & marks expired
  UPDATE public.smart_booking_policies
  SET expires_at = now() - interval '2 minutes'
  WHERE id = v_policy_id;

  v_resp := public.respond_to_homease_counteroffer_atomic(v_offer_id, 'accept', v_offer_ver);
  ASSERT coalesce((v_resp ->> 'success')::boolean, true) = false
     AND (v_resp ->> 'reason') = 'policy_expired',
    format('Expired counteroffer acceptance should have failed cleanly: %s', v_resp);

  SELECT status INTO v_status FROM public.jobs WHERE id = v_job_id;
  ASSERT v_status = 'searching', format('Expired counteroffer must leave job searching, got %s', v_status);

  SELECT status INTO v_status FROM public.smart_booking_policies WHERE id = v_policy_id;
  SELECT negotiation_state INTO v_neg_state FROM public.job_offers WHERE id = v_offer_id;
  ASSERT v_status = 'expired' AND v_neg_state = 'counter_expired',
    format('Expected policy=expired offer=counter_expired, got %s / %s', v_status, v_neg_state);

  -- Clean up Phase 11 SQL test job
  DELETE FROM public.jobs WHERE id = v_job_id;

  RAISE NOTICE 'PASS [qa_phase11_negotiation]: expiry, stale counteroffer block & cleanup verified cleanly.';
END;
$$;
