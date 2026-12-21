-- Ephemeral Phase 5 QA fixture setup (cleaned completely by qa_p5_cleanup.sql)
DO $$
DECLARE
  v_pw text := crypt('QaPhase5!2026', gen_salt('bf'));
BEGIN
  INSERT INTO auth.users (
    id, instance_id, aud, role, email, encrypted_password, email_confirmed_at,
    raw_app_meta_data, raw_user_meta_data, created_at, updated_at,
    confirmation_token, email_change, email_change_token_new, recovery_token
  ) VALUES
    ('11111111-1111-4111-8111-111111110001', '00000000-0000-0000-0000-000000000000', 'authenticated', 'authenticated', 'qa_p5_cust1@homease.invalid', v_pw, now(), '{"provider":"email","providers":["email"]}', '{"role":"customer"}', now(), now(), '', '', '', ''),
    ('11111111-1111-4111-8111-111111110002', '00000000-0000-0000-0000-000000000000', 'authenticated', 'authenticated', 'qa_p5_cust2@homease.invalid', v_pw, now(), '{"provider":"email","providers":["email"]}', '{"role":"customer"}', now(), now(), '', '', '', ''),
    ('22222222-2222-4222-8222-222222220001', '00000000-0000-0000-0000-000000000000', 'authenticated', 'authenticated', 'qa_p5_prov1@homease.invalid', v_pw, now(), '{"provider":"email","providers":["email"]}', '{"role":"provider"}', now(), now(), '', '', '', ''),
    ('22222222-2222-4222-8222-222222220002', '00000000-0000-0000-0000-000000000000', 'authenticated', 'authenticated', 'qa_p5_prov2@homease.invalid', v_pw, now(), '{"provider":"email","providers":["email"]}', '{"role":"provider"}', now(), now(), '', '', '', ''),
    ('22222222-2222-4222-8222-222222220004', '00000000-0000-0000-0000-000000000000', 'authenticated', 'authenticated', 'qa_p5_prov_pend@homease.invalid', v_pw, now(), '{"provider":"email","providers":["email"]}', '{"role":"provider"}', now(), now(), '', '', '', ''),
    ('22222222-2222-4222-8222-222222220005', '00000000-0000-0000-0000-000000000000', 'authenticated', 'authenticated', 'qa_p5_prov_rej@homease.invalid', v_pw, now(), '{"provider":"email","providers":["email"]}', '{"role":"provider"}', now(), now(), '', '', '', ''),
    ('22222222-2222-4222-8222-222222220006', '00000000-0000-0000-0000-000000000000', 'authenticated', 'authenticated', 'qa_p5_prov_susp@homease.invalid', v_pw, now(), '{"provider":"email","providers":["email"]}', '{"role":"provider"}', now(), now(), '', '', '', '')
  ON CONFLICT (id) DO NOTHING;

  INSERT INTO auth.identities (
    id, user_id, provider_id, identity_data, provider, last_sign_in_at, created_at, updated_at
  ) VALUES
    ('11111111-1111-4111-8111-111111110001', '11111111-1111-4111-8111-111111110001', '11111111-1111-4111-8111-111111110001', '{"sub":"11111111-1111-4111-8111-111111110001","email":"qa_p5_cust1@homease.invalid"}', 'email', now(), now(), now()),
    ('11111111-1111-4111-8111-111111110002', '11111111-1111-4111-8111-111111110002', '11111111-1111-4111-8111-111111110002', '{"sub":"11111111-1111-4111-8111-111111110002","email":"qa_p5_cust2@homease.invalid"}', 'email', now(), now(), now()),
    ('22222222-2222-4222-8222-222222220001', '22222222-2222-4222-8222-222222220001', '22222222-2222-4222-8222-222222220001', '{"sub":"22222222-2222-4222-8222-222222220001","email":"qa_p5_prov1@homease.invalid"}', 'email', now(), now(), now()),
    ('22222222-2222-4222-8222-222222220002', '22222222-2222-4222-8222-222222220002', '22222222-2222-4222-8222-222222220002', '{"sub":"22222222-2222-4222-8222-222222220002","email":"qa_p5_prov2@homease.invalid"}', 'email', now(), now(), now()),
    ('22222222-2222-4222-8222-222222220004', '22222222-2222-4222-8222-222222220004', '22222222-2222-4222-8222-222222220004', '{"sub":"22222222-2222-4222-8222-222222220004","email":"qa_p5_prov_pend@homease.invalid"}', 'email', now(), now(), now()),
    ('22222222-2222-4222-8222-222222220005', '22222222-2222-4222-8222-222222220005', '22222222-2222-4222-8222-222222220005', '{"sub":"22222222-2222-4222-8222-222222220005","email":"qa_p5_prov_rej@homease.invalid"}', 'email', now(), now(), now()),
    ('22222222-2222-4222-8222-222222220006', '22222222-2222-4222-8222-222222220006', '22222222-2222-4222-8222-222222220006', '{"sub":"22222222-2222-4222-8222-222222220006","email":"qa_p5_prov_susp@homease.invalid"}', 'email', now(), now(), now())
  ON CONFLICT (id) DO NOTHING;

  INSERT INTO public.users (id, phone, full_name, city, role, is_verified)
  VALUES
    ('11111111-1111-4111-8111-111111110001', '+923999000001', 'QA Customer One', 'Islamabad - Banigala', 'customer', true),
    ('11111111-1111-4111-8111-111111110002', '+923999000002', 'QA Customer Two', 'Islamabad - Banigala', 'customer', true),
    ('22222222-2222-4222-8222-222222220001', '+923999000101', 'Tariq QA Pro', 'Islamabad - Banigala', 'provider', true),
    ('22222222-2222-4222-8222-222222220002', '+923999000102', 'Bilal QA Peer', 'Islamabad - Banigala', 'provider', true),
    ('22222222-2222-4222-8222-222222220004', '+923999000104', 'Pending QA Pro', 'Islamabad - Banigala', 'provider', true),
    ('22222222-2222-4222-8222-222222220005', '+923999000105', 'Rejected QA Pro', 'Islamabad - Banigala', 'provider', true),
    ('22222222-2222-4222-8222-222222220006', '+923999000106', 'Suspended QA Pro', 'Islamabad - Banigala', 'provider', true)
  ON CONFLICT (id) DO NOTHING;

  INSERT INTO public.service_providers (
    id, phone, full_name, cnic_number, date_of_birth, home_address, city_area,
    service_categories, years_of_experience, service_area, service_radius_km,
    payout_method, payout_account_number, status, rejection_reason, is_online,
    last_lat, last_lng, location_updated_at, avg_rating, total_jobs, rating_count
  ) VALUES
    ('22222222-2222-4222-8222-222222220001', '+923999000101', 'Tariq QA Pro', '35202-0000001-1', '1990-01-01', 'Private Lane 77 SECRET_PROV_ADDR', 'Islamabad - Banigala',
     ARRAY['electrical','ac_repair','plumbing'], '6 years', 'Banigala', 15,
     'JazzCash', '03009998881', 'approved', null, true, 33.7250, 73.1580, now(), 4.9, 12, 6),
    ('22222222-2222-4222-8222-222222220002', '+923999000102', 'Bilal QA Peer', '35202-0000002-2', '1992-01-01', 'Banigala', 'Islamabad - Banigala',
     ARRAY['electrical','ac_repair'], '4 years', 'Banigala', 15,
     'Cash', null, 'approved', null, true, 33.7320, 73.1650, now(), 4.6, 5, 3),
    ('22222222-2222-4222-8222-222222220004', '+923999000104', 'Pending QA Pro', '35202-0000004-4', '1994-01-01', 'Banigala', 'Islamabad - Banigala',
     ARRAY['electrical'], '2 years', 'Banigala', 10,
     'Cash', null, 'pending', null, false, 33.7200, 73.1520, now(), 0.0, 0, 0),
    ('22222222-2222-4222-8222-222222220005', '+923999000105', 'Rejected QA Pro', '35202-0000005-5', '1993-01-01', 'Banigala', 'Islamabad - Banigala',
     ARRAY['electrical'], '3 years', 'Banigala', 10,
     'EasyPaisa', '03459998885', 'rejected', 'Blurry CNIC back image', false, 33.7200, 73.1520, now(), 0.0, 0, 0),
    ('22222222-2222-4222-8222-222222220006', '+923999000106', 'Suspended QA Pro', '35202-0000006-6', '1991-01-01', 'Banigala', 'Islamabad - Banigala',
     ARRAY['electrical'], '5 years', 'Banigala', 10,
     'Cash', null, 'suspended', 'Policy violation', false, 33.7200, 73.1520, now(), 4.2, 3, 2)
  ON CONFLICT (id) DO NOTHING;

  -- Prior completed job for Prov 1 (authoritative agreed value = 2000 baseline)
  INSERT INTO public.jobs (
    id, customer_id, customer_phone, customer_name, category, category_id,
    service_title, description, city_area, full_address, budget_rs, agreed_price_rs,
    provider_id, provider_phone, provider_name, status, booking_type, dispatch_mode,
    asset_name, lat, lng, completed_at, status_updated_at
  ) VALUES (
    '33333333-3333-4333-8333-333333330001',
    '11111111-1111-4111-8111-111111110001', '+923999000001', 'QA Customer One',
    'AC & Climate', 'ac_repair', 'Bedroom AC Servicing', 'AC coil cleaning',
    'Islamabad - Banigala', 'House 9, Banigala Road', 2000, 2000,
    '22222222-2222-4222-8222-222222220001', '+923999000101', 'Tariq QA Pro',
    'completed', 'custom_quote', 'compare_offers',
    'Bedroom AC', 33.7115, 73.1510, now() - interval '14 days', now() - interval '14 days'
  ) ON CONFLICT (id) DO NOTHING;
END;
$$;
