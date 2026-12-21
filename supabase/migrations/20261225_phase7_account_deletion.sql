-- ============================================================================
-- HomEase — Phase 7 Store Compliance: Account Deletion & Data Purge RPC
--
-- Satisfies Apple App Store Guideline 5.1.1(v) and Google Play Account Deletion
-- requirements safely without breaking marketplace history or referential
-- integrity. Executed strictly via `service_role` from the `delete-account`
-- Edge Function after authenticating the caller's Supabase JWT.
-- ============================================================================

create or replace function public.prepare_account_deletion_atomic(
  p_user_id uuid
)
returns jsonb
language plpgsql
security definer
set search_path = public
as $$
declare
  v_active_jobs int := 0;
  v_is_admin boolean := false;
  v_user public.users%rowtype;
begin
  if p_user_id is null then
    return jsonb_build_object('ok', false, 'reason', 'invalid_user', 'error', 'Invalid user identifier.');
  end if;

  if to_regclass('public.admin_users') is not null then
    execute 'select exists(select 1 from public.admin_users where id = $1 and is_active = true)'
      into v_is_admin
      using p_user_id;
  end if;

  if v_is_admin then
    return jsonb_build_object(
      'ok', false,
      'reason', 'admin_offboard_required',
      'error', 'Operations HQ administrator accounts must be offboarded through an active super admin.'
    );
  end if;

  select * into v_user
  from public.users
  where id = p_user_id
  for update;

  select count(*)::int
  into v_active_jobs
  from public.jobs
  where (customer_id = p_user_id or provider_id = p_user_id)
    and lower(coalesce(status, '')) in (
      'accepted', 'on_the_way', 'arrived', 'in_progress', 'awaiting_customer_confirmation'
    );

  if v_active_jobs > 0 then
    return jsonb_build_object(
      'ok', false,
      'reason', 'active_booking_in_progress',
      'error', 'Please complete or cancel active bookings before deleting your account.'
    );
  end if;

  -- Authorize internal cleanup transitions across both PostgREST JWT and direct SQL contexts
  perform set_config('request.jwt.claims', jsonb_build_object('role', 'service_role', 'sub', p_user_id::text)::text, true);
  perform set_config('request.jwt.claim.sub', p_user_id::text, true);
  perform set_config('request.jwt.claim.role', 'service_role', true);

  -- Cancel open searching customer jobs
  update public.jobs
  set status = 'cancelled',
      cancelled_by = 'customer',
      cancellation_reason = 'Account deleted by user',
      cancelled_at = now(),
      status_updated_at = now()
  where customer_id = p_user_id
    and lower(coalesce(status, '')) = 'searching';

  -- Clean Smart Booking policies & evaluations owned by caller
  if to_regclass('public.smart_booking_evaluations') is not null then
    delete from public.smart_booking_evaluations
    where policy_id in (select id from public.smart_booking_policies where customer_id = p_user_id);
  end if;

  if to_regclass('public.smart_booking_policies') is not null then
    delete from public.smart_booking_policies where customer_id = p_user_id;
  end if;

  -- Remove ratings & disputes tied directly to this user (NOT NULL user FK on job_ratings)
  if to_regclass('public.job_ratings') is not null then
    delete from public.job_ratings where customer_id = p_user_id or provider_id = p_user_id;
  end if;

  if to_regclass('public.job_disputes') is not null then
    delete from public.job_disputes where reporter_id = p_user_id;
  end if;

  -- Remove offers submitted by this provider and detach any offer reference on historical jobs
  if to_regclass('public.job_offers') is not null then
    update public.jobs
    set accepted_offer_id = null
    where accepted_offer_id in (select id from public.job_offers where provider_id = p_user_id);

    delete from public.job_offers where provider_id = p_user_id;
  end if;

  -- Redact PII & detach FKs on historical jobs so other participants keep non-PII service history
  update public.jobs
  set customer_id = null,
      customer_phone = 'deleted',
      customer_name = 'Deleted User',
      full_address = 'Deleted',
      lat = null,
      lng = null,
      asset_name = null,
      prior_service_context = null
  where customer_id = p_user_id;

  update public.jobs
  set provider_id = null,
      provider_phone = 'deleted',
      provider_name = 'Deleted Provider'
  where provider_id = p_user_id;

  -- Purge device tokens, provider locations, AI state, auth credentials, provider & user profiles
  if to_regclass('public.device_tokens') is not null then
    delete from public.device_tokens where user_id = p_user_id;
  end if;

  if to_regclass('public.provider_locations') is not null then
    delete from public.provider_locations where provider_id = p_user_id;
  end if;

  if to_regclass('public.ai_action_confirmations') is not null then
    delete from public.ai_action_confirmations where customer_id = p_user_id;
  end if;

  if to_regclass('public.ai_messages') is not null then
    delete from public.ai_messages where customer_id = p_user_id;
  end if;

  if to_regclass('public.ai_conversations') is not null then
    delete from public.ai_conversations where customer_id = p_user_id;
  end if;

  if to_regclass('public.ai_intake_usage') is not null then
    delete from public.ai_intake_usage where user_id = p_user_id;
  end if;

  if to_regclass('public.auth_phone_credentials') is not null then
    delete from public.auth_phone_credentials where user_id = p_user_id;
  end if;

  if to_regclass('public.service_providers') is not null then
    delete from public.service_providers where id = p_user_id;
  end if;

  delete from public.users where id = p_user_id;

  return jsonb_build_object(
    'ok', true,
    'deleted_user_id', p_user_id,
    'storage_prefix', p_user_id::text
  );
end;
$$;

revoke all on function public.prepare_account_deletion_atomic(uuid) from public, anon, authenticated;
grant execute on function public.prepare_account_deletion_atomic(uuid) to service_role;
