-- ============================================================================
-- HomEase — Phase 6 Database Lease Fencing, Admin Review & Smart Reconciliation
-- Runs inside rolled-back sub-blocks so live production records stay untouched.
-- ============================================================================
CREATE OR REPLACE FUNCTION pg_temp.run_phase6_db_suite()
RETURNS jsonb
LANGUAGE plpgsql
AS $$
DECLARE
  v_cust1 uuid := '11111111-1111-4111-8111-111111110001';
  v_prov1 uuid := '22222222-2222-4222-8222-222222220001';
  v_prov_pend uuid := '22222222-2222-4222-8222-222222220004';
  v_prov_rej uuid := '22222222-2222-4222-8222-222222220005';
  v_admin_id uuid;
  v_conv_id uuid;
  v_conf_id uuid;
  v_claim1 jsonb;
  v_claim2 jsonb;
  v_tok1 uuid;
  v_ver1 bigint;
  v_tok2 uuid;
  v_ver2 bigint;
  v_fenced_pre jsonb;
  v_exec_ok jsonb;
  v_fenced_post jsonb;
  v_job_id uuid;
  v_cnt int;
  v_raised boolean;
  v_prov_row public.service_providers%rowtype;
  v_intel jsonb;
  v_health jsonb;
  v_sb_create jsonb;
  v_sb_job_id uuid;
  v_offer_id uuid;
  v_reconcile jsonb;
  v_sb_job public.jobs%rowtype;
  v_sb_pol public.smart_booking_policies%rowtype;
  v_otp_paid int := 0;
  v_month text := to_char(now() at time zone 'UTC', 'YYYY-MM');
BEGIN
  -- ========================================================================
  -- 1. Stale AI Worker Pre-Mutation Fencing (`execute_fenced_ai_action_atomic`)
  -- ========================================================================
  BEGIN
    INSERT INTO public.ai_conversations (id, customer_id, assistant_role, status)
    VALUES (gen_random_uuid(), v_cust1, 'customer', 'active')
    RETURNING id INTO v_conv_id;

    INSERT INTO public.ai_action_confirmations (
      id, conversation_id, customer_id, action_name, payload, payload_hash, status, expires_at
    ) VALUES (
      gen_random_uuid(), v_conv_id, v_cust1, 'submit_service_request',
      '{"category":"Plumbing & Water","category_id":"plumbing","service_title":"Fenced Sink Repair","description":"Tap dripping","city_area":"Islamabad - Banigala","full_address":"House 9, Banigala SECRET STREET 99","lat":33.7115,"lng":73.1510,"budget_rs":1400}'::jsonb,
      'hash_p6_fence', 'pending', now() + interval '10 minutes'
    ) RETURNING id INTO v_conf_id;

    -- Worker A claims lease v1
    v_claim1 := public.claim_ai_action_confirmation_atomic(v_conf_id, v_cust1, 'customer', 'p6-k1', 'hash_p6_fence', null, 2);
    IF (v_claim1 ->> 'claim_status') <> 'claimed' THEN
      RAISE EXCEPTION 'Worker A claim failed: %', v_claim1;
    END IF;
    v_tok1 := (v_claim1 ->> 'lease_token')::uuid;
    v_ver1 := (v_claim1 ->> 'lease_version')::bigint;

    -- Lease expires; Worker B reclaims -> (tok2, v2)
    UPDATE public.ai_action_confirmations
    SET claim_expires_at = now() - interval '5 seconds'
    WHERE id = v_conf_id;

    v_claim2 := public.claim_ai_action_confirmation_atomic(v_conf_id, v_cust1, 'customer', 'p6-k2', 'hash_p6_fence', null, 45);
    IF (v_claim2 ->> 'claim_status') <> 'claimed' OR (v_claim2 ->> 'recovered_from_lease')::boolean IS NOT TRUE THEN
      RAISE EXCEPTION 'Worker B lease reclaim failed: %', v_claim2;
    END IF;
    v_tok2 := (v_claim2 ->> 'lease_token')::uuid;
    v_ver2 := (v_claim2 ->> 'lease_version')::bigint;

    -- Stale Worker A tries consequential business mutation BEFORE Worker B executes -> MUST BE FENCED BEFORE ANY INSERT
    v_fenced_pre := public.execute_fenced_ai_action_atomic(
      v_conf_id, v_cust1, v_tok1, v_ver1, 'submit_service_request',
      '{"category":"Plumbing & Water","category_id":"plumbing","service_title":"Fenced Sink Repair","description":"Tap dripping","city_area":"Islamabad - Banigala","full_address":"House 9, Banigala SECRET STREET 99","lat":33.7115,"lng":73.1510,"budget_rs":1400}'::jsonb
    );
    IF (v_fenced_pre ->> 'ok')::boolean IS NOT FALSE
       OR (v_fenced_pre ->> 'fenced')::boolean IS NOT TRUE
       OR (v_fenced_pre ->> 'reason') <> 'stale_lease_fenced' THEN
      RAISE EXCEPTION 'Stale Worker A was NOT fenced pre-mutation: %', v_fenced_pre;
    END IF;

    SELECT count(*)::int INTO v_cnt FROM public.jobs WHERE client_request_id = v_conf_id OR (customer_id = v_cust1 AND service_title = 'Fenced Sink Repair');
    IF v_cnt <> 0 THEN
      RAISE EXCEPTION 'Stale Worker A mutated jobs table despite fencing! count=%', v_cnt;
    END IF;

    -- Active Worker B executes with valid fence (tok2, v2) -> creates exactly 1 job and marks executed atomically
    v_exec_ok := public.execute_fenced_ai_action_atomic(
      v_conf_id, v_cust1, v_tok2, v_ver2, 'submit_service_request',
      '{"category":"Plumbing & Water","category_id":"plumbing","service_title":"Fenced Sink Repair","description":"Tap dripping","city_area":"Islamabad - Banigala","full_address":"House 9, Banigala SECRET STREET 99","lat":33.7115,"lng":73.1510,"budget_rs":1400}'::jsonb
    );
    IF (v_exec_ok ->> 'ok')::boolean IS NOT TRUE OR (v_exec_ok ->> 'finalized')::boolean IS NOT TRUE THEN
      RAISE EXCEPTION 'Active Worker B fenced execution failed: %', v_exec_ok;
    END IF;
    v_job_id := ((v_exec_ok -> 'result' -> 'job' ->> 'id'))::uuid;

    -- Stale Worker A wakes up AFTER Worker B executed and tries again -> MUST BE FENCED, still 1 job
    v_fenced_post := public.execute_fenced_ai_action_atomic(
      v_conf_id, v_cust1, v_tok1, v_ver1, 'submit_service_request',
      '{"category":"Plumbing & Water","category_id":"plumbing","service_title":"Fenced Sink Repair","description":"Tap dripping","city_area":"Islamabad - Banigala","full_address":"House 9, Banigala SECRET STREET 99","lat":33.7115,"lng":73.1510,"budget_rs":1400}'::jsonb
    );
    IF (v_fenced_post ->> 'ok')::boolean IS NOT FALSE OR (v_fenced_post ->> 'fenced')::boolean IS NOT TRUE THEN
      RAISE EXCEPTION 'Late Stale Worker A was NOT fenced post-execution: %', v_fenced_post;
    END IF;

    SELECT count(*)::int INTO v_cnt FROM public.jobs WHERE id = v_job_id;
    IF v_cnt <> 1 THEN
      RAISE EXCEPTION 'Expected exactly 1 fenced job, got %', v_cnt;
    END IF;

    -- Also verify stale lease blocks cancel_booking before mutating jobs
    INSERT INTO public.ai_action_confirmations (
      id, conversation_id, customer_id, action_name, target_job_id, payload, payload_hash, status, expires_at
    ) VALUES (
      gen_random_uuid(), v_conv_id, v_cust1, 'cancel_booking', v_job_id,
      jsonb_build_object('job_id', v_job_id, 'reason', 'fenced test'), 'hash_p6_cancel', 'pending', now() + interval '10 minutes'
    ) RETURNING id INTO v_conf_id;
    v_claim1 := public.claim_ai_action_confirmation_atomic(v_conf_id, v_cust1, 'customer', 'p6-c1', 'hash_p6_cancel', null, 2);
    UPDATE public.ai_action_confirmations SET claim_expires_at = now() - interval '5 seconds' WHERE id = v_conf_id;
    v_claim2 := public.claim_ai_action_confirmation_atomic(v_conf_id, v_cust1, 'customer', 'p6-c2', 'hash_p6_cancel', null, 45);
    v_fenced_pre := public.execute_fenced_ai_action_atomic(
      v_conf_id, v_cust1, (v_claim1 ->> 'lease_token')::uuid, (v_claim1 ->> 'lease_version')::bigint,
      'cancel_booking', jsonb_build_object('job_id', v_job_id, 'reason', 'stale cancel')
    );
    IF (v_fenced_pre ->> 'fenced')::boolean IS NOT TRUE THEN
      RAISE EXCEPTION 'Stale cancel_booking was not fenced: %', v_fenced_pre;
    END IF;
    PERFORM 1 FROM public.jobs WHERE id = v_job_id AND status = 'searching';
    IF NOT FOUND THEN
      RAISE EXCEPTION 'Job status was modified despite cancel_booking fencing!';
    END IF;

    RAISE EXCEPTION '__ROLLBACK_SUBTEST__';
  EXCEPTION WHEN OTHERS THEN
    IF SQLERRM <> '__ROLLBACK_SUBTEST__' THEN RAISE; END IF;
  END;

  -- ========================================================================
  -- 2. Provider Resubmission, CNIC Validation & Admin Review / Intelligence
  -- ========================================================================
  BEGIN
    -- Rejected provider missing CNIC back fails cleanly
    PERFORM set_config('request.jwt.claim.sub', v_prov_rej::text, true);
    PERFORM set_config('request.jwt.claim.role', 'authenticated', true);
    UPDATE public.service_providers SET profile_photo_url = null, cnic_front_url = null, cnic_back_url = null WHERE id = v_prov_rej;

    v_raised := false;
    BEGIN
      PERFORM public.resubmit_provider_application(
        'Rejected QA Pro', '35202-0000005-5', '1993-01-01', 'Banigala', 'Islamabad - Banigala',
        ARRAY['electrical'], '3 years', 'Banigala', 10,
        null, null, null, null, 'Cash', null,
        'provider-documents/' || v_prov_rej::text || '/profile.jpg',
        'provider-documents/' || v_prov_rej::text || '/cnic_front.jpg', null, null, true
      );
    EXCEPTION WHEN OTHERS THEN
      v_raised := true;
    END;
    IF NOT v_raised THEN
      RAISE EXCEPTION 'resubmit_provider_application accepted missing CNIC back image!';
    END IF;

    -- Valid profile + both CNIC paths -> transitions rejected -> pending
    v_prov_row := public.resubmit_provider_application(
      'Rejected QA Pro', '35202-0000005-5', '1993-01-01', 'Banigala', 'Islamabad - Banigala',
      ARRAY['electrical'], '3 years', 'Banigala', 10,
      null, null, null, null, 'Cash', null,
      'provider-documents/' || v_prov_rej::text || '/profile.jpg',
      'provider-documents/' || v_prov_rej::text || '/cnic_front.jpg',
      'provider-documents/' || v_prov_rej::text || '/cnic_back.jpg',
      null, true
    );
    IF lower(v_prov_row.status) <> 'pending' THEN
      RAISE EXCEPTION 'Expected pending after valid resubmission, got %', v_prov_row.status;
    END IF;

    -- Non-admin caller blocked from admin_review_provider
    v_raised := false;
    BEGIN
      PERFORM public.admin_review_provider(v_prov_pend, 'approved', null);
    EXCEPTION WHEN OTHERS THEN
      v_raised := true;
    END;
    IF NOT v_raised THEN
      RAISE EXCEPTION 'Non-admin was allowed to call admin_review_provider!';
    END IF;

    -- Active admin approves pending provider & checks analytics RPCs
    SELECT id INTO v_admin_id
    FROM public.admin_users
    WHERE is_active = true AND role IN ('super_admin', 'admin', 'reviewer')
    LIMIT 1;
    IF v_admin_id IS NULL THEN
      RAISE EXCEPTION 'No active admin found in public.admin_users for admin verification';
    END IF;

    PERFORM set_config('request.jwt.claim.sub', v_admin_id::text, true);
    PERFORM set_config('request.jwt.claim.role', 'authenticated', true);

    v_prov_row := public.admin_review_provider(v_prov_pend, 'approved', null);
    IF lower(v_prov_row.status) <> 'approved' THEN
      RAISE EXCEPTION 'Admin approval failed, got status %', v_prov_row.status;
    END IF;

    -- Rejection requires >=5 char reason
    v_raised := false;
    BEGIN
      PERFORM public.admin_review_provider(v_prov_pend, 'rejected', 'bad');
    EXCEPTION WHEN OTHERS THEN
      v_raised := true;
    END;
    IF NOT v_raised THEN
      RAISE EXCEPTION 'Admin rejection succeeded with <5 char reason!';
    END IF;

    v_prov_row := public.admin_review_provider(v_prov_pend, 'rejected', 'Clear mismatch on CNIC front photo');
    IF lower(v_prov_row.status) <> 'rejected' OR v_prov_row.rejection_reason <> 'Clear mismatch on CNIC front photo' THEN
      RAISE EXCEPTION 'Admin rejection with reason did not persist';
    END IF;

    v_intel := public.admin_get_marketplace_intelligence();
    v_health := public.admin_get_system_health();
    IF v_intel IS NULL OR v_health IS NULL OR NOT (v_intel ? 'scheduler') OR NOT (v_health ? 'scheduler_summary') THEN
      RAISE EXCEPTION 'Admin intelligence/health RPCs returned incomplete data';
    END IF;

    RAISE EXCEPTION '__ROLLBACK_SUBTEST__';
  EXCEPTION WHEN OTHERS THEN
    IF SQLERRM <> '__ROLLBACK_SUBTEST__' THEN RAISE; END IF;
  END;

  -- ========================================================================
  -- 3. Smart Booking Scheduled Auto-Reconciliation (`run_scheduled_marketplace_reconciliation`)
  -- ========================================================================
  BEGIN
    PERFORM set_config('request.jwt.claim.sub', v_cust1::text, true);
    PERFORM set_config('request.jwt.claim.role', 'authenticated', true);

    v_sb_create := public.create_job_with_smart_booking_atomic(
      '+923999000001', 'QA Customer One', 'Electrical & Power', 'electrical',
      'Circuit Breaker Smart Book', 'Breaker trips under AC load',
      'Islamabad - Banigala', 'House 9, Banigala SECRET STREET 99',
      1600, 33.7115, 73.1510, 'custom_quote', 0, gen_random_uuid(),
      'standard', null, 'Main DB Panel', 'compare_offers',
      null, null, 'same_day', false, null, null,
      true, 1600, 4.5, 'best_overall', true, null, false, 30, null, 'concierge'
    );
    v_sb_job_id := (v_sb_create ->> 'job_id')::uuid;

    -- Approved Prov1 (rating 4.9, Banigala online) offers 1450 (<= 1600)
    PERFORM set_config('request.jwt.claim.sub', v_prov1::text, true);
    v_offer_id := public.submit_job_offer_atomic(v_sb_job_id, 1450, 'Can arrive in 45 min', 'Today afternoon');

    -- Clear user claim so scheduler runs as service/postgres reconciliation
    PERFORM set_config('request.jwt.claim.sub', '', true);
    PERFORM set_config('request.jwt.claim.role', 'service_role', true);
    v_reconcile := public.run_scheduled_marketplace_reconciliation('edge_reconcile');

    SELECT * INTO v_sb_job FROM public.jobs WHERE id = v_sb_job_id;
    SELECT * INTO v_sb_pol FROM public.smart_booking_policies WHERE job_id = v_sb_job_id;
    IF lower(v_sb_job.status) <> 'accepted'
       OR v_sb_job.provider_id IS DISTINCT FROM v_prov1
       OR coalesce(v_sb_job.agreed_price_rs, 0) <> 1450
       OR lower(v_sb_pol.status) <> 'executed' THEN
      RAISE EXCEPTION 'Smart Booking reconciliation did not auto-assign expected offer: job=%, policy=%, reconcile=%',
        row_to_json(v_sb_job), row_to_json(v_sb_pol), v_reconcile;
    END IF;

    RAISE EXCEPTION '__ROLLBACK_SUBTEST__';
  EXCEPTION WHEN OTHERS THEN
    IF SQLERRM <> '__ROLLBACK_SUBTEST__' THEN RAISE; END IF;
  END;

  SELECT coalesce(paid_attempts, 0) INTO v_otp_paid
  FROM public.otp_monthly_spend
  WHERE month_key = v_month;

  RETURN jsonb_build_object(
    'status', 'ALL_PHASE6_DB_TESTS_PASSED',
    'fenced_pre_mutation_blocked', true,
    'fenced_post_execution_blocked', true,
    'admin_review_and_cnic_enforced', true,
    'smart_booking_reconcile_auto_assigned', true,
    'otp_paid_attempts_month', v_otp_paid
  );
END;
$$;

SELECT pg_temp.run_phase6_db_suite();
