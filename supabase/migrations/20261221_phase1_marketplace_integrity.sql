-- ============================================================================
-- Phase 1: Marketplace & Operational Integrity Migration (Non-Destructive)
-- Preserves OTP.com auth bridge, existing UUIDs, legacy approved providers,
-- and all historical booking records.
-- ============================================================================

-- ----------------------------------------------------------------------------
-- 1. Harden private provider-documents storage bucket limits & MIME types
-- ----------------------------------------------------------------------------
update storage.buckets
set public = false,
    file_size_limit = 10485760,
    allowed_mime_types = array['image/jpeg', 'image/png', 'image/webp']
where id = 'provider-documents';

-- ----------------------------------------------------------------------------
-- 2. Provider Application Validation Helpers
-- ----------------------------------------------------------------------------
create or replace function public.is_valid_cnic(p_cnic text)
returns boolean
language sql
immutable
as $$
  select trim(coalesce(p_cnic, '')) ~ '^[0-9]{5}-[0-9]{7}-[0-9]$';
$$;

create or replace function public.is_adult_dob(p_dob text)
returns boolean
language plpgsql
stable
as $$
declare
  v_clean text := trim(coalesce(p_dob, ''));
  v_date date;
  v_age int;
begin
  if v_clean = '' then
    return false;
  end if;

  begin
    if v_clean ~ '^[0-9]{4}-[0-9]{2}-[0-9]{2}$' then
      v_date := to_date(v_clean, 'YYYY-MM-DD');
    elsif v_clean ~ '^[0-9]{2}/[0-9]{2}/[0-9]{4}$' then
      v_date := to_date(v_clean, 'DD/MM/YYYY');
    else
      return false;
    end if;
  exception when others then
    return false;
  end;

  if v_date is null or v_date > current_date then
    return false;
  end if;

  v_age := extract(year from age(current_date, v_date))::int;
  return v_age >= 18 and v_age <= 100;
end;
$$;

create or replace function public.parse_experience_years(p_exp text)
returns int
language plpgsql
immutable
as $$
declare
  v_digits text := regexp_replace(coalesce(p_exp, ''), '\D', '', 'g');
  v_years int;
begin
  if v_digits = '' then
    return -1;
  end if;
  v_years := substring(v_digits from 1 for 2)::int;
  if v_years < 0 or v_years > 70 then
    return -1;
  end if;
  return v_years;
end;
$$;

create or replace function public.is_valid_provider_doc_path(p_url text, p_user_id uuid)
returns boolean
language plpgsql
immutable
as $$
declare
  v_clean text := trim(coalesce(p_url, ''));
  v_marker text := '/provider-documents/';
  v_pos int;
  v_rel text;
begin
  if v_clean = '' or p_user_id is null then
    return false;
  end if;

  if lower(v_clean) ~ '^(content://|file://|ph://|assets-library://|data:)' then
    return false;
  end if;

  v_pos := position(v_marker in v_clean);
  if v_pos > 0 then
    v_rel := substring(v_clean from (v_pos + char_length(v_marker)));
  elsif v_clean like 'provider-documents/%' then
    v_rel := substring(v_clean from char_length('provider-documents/') + 1);
  else
    v_rel := v_clean;
  end if;

  v_rel := split_part(v_rel, '?', 1);
  return v_rel like (p_user_id::text || '/%')
     and char_length(v_rel) > char_length(p_user_id::text) + 4;
end;
$$;

create or replace function public.is_valid_provider_payout(p_method text, p_account text)
returns boolean
language plpgsql
immutable
as $$
declare
  v_method text := lower(trim(coalesce(p_method, 'cash')));
  v_digits text := regexp_replace(coalesce(p_account, ''), '\D', '', 'g');
begin
  if v_method not in ('cash', 'jazzcash', 'easypaisa') then
    return false;
  end if;
  if v_method = 'cash' then
    return true;
  end if;
  -- Pakistani mobile wallet account (03XXXXXXXXX / 923XXXXXXXXX)
  return char_length(v_digits) between 10 and 15
     and (v_digits ~ '^03[0-9]{9}$' or v_digits ~ '^923[0-9]{9}$');
end;
$$;

-- ----------------------------------------------------------------------------
-- 3. Enforce Provider Onboarding & Resubmission Rules on Backend
-- ----------------------------------------------------------------------------
create or replace function public.enforce_provider_insert_defaults()
returns trigger
language plpgsql
security definer
set search_path = public
as $$
declare
  jwt_role text := coalesce(auth.jwt() ->> 'role', current_setting('role', true));
  v_caller uuid := auth.uid();
begin
  if jwt_role not in ('service_role', 'postgres', 'supabase_admin') and v_caller is not null then
    if length(trim(coalesce(new.full_name, ''))) < 2 then
      raise exception 'Provider full name is required';
    end if;
    if not public.is_valid_cnic(new.cnic_number) then
      raise exception 'Valid 13-digit CNIC (XXXXX-XXXXXXX-X) is required';
    end if;
    if not public.is_adult_dob(new.date_of_birth) then
      raise exception 'Provider must be at least 18 years old with a valid date of birth';
    end if;
    if length(trim(coalesce(new.home_address, ''))) < 3 or length(trim(coalesce(new.city_area, ''))) < 2 then
      raise exception 'Home address and service area are required';
    end if;
    if coalesce(array_length(new.service_categories, 1), 0) = 0 then
      raise exception 'Select at least one service category';
    end if;
    if public.parse_experience_years(new.years_of_experience) < 0 then
      raise exception 'Valid years of experience is required';
    end if;
    if coalesce(new.consent_agreed, false) is not true then
      raise exception 'Provider verification consent is required';
    end if;
    if not public.is_valid_provider_payout(new.payout_method, new.payout_account_number) then
      raise exception 'Valid payout account number is required for JazzCash or EasyPaisa';
    end if;
    if not public.is_valid_provider_doc_path(new.profile_photo_url, new.id) then
      raise exception 'Profile photo upload is required before submitting';
    end if;
    if not public.is_valid_provider_doc_path(new.cnic_front_url, new.id)
       or not public.is_valid_provider_doc_path(new.cnic_back_url, new.id) then
      raise exception 'Both CNIC front and back photographs must be uploaded privately before submitting';
    end if;
    if nullif(trim(coalesce(new.business_photo_url, '')), '') is not null
       and not public.is_valid_provider_doc_path(new.business_photo_url, new.id) then
      raise exception 'Business photo must be stored in your private provider document folder';
    end if;

    new.service_radius_km := least(greatest(coalesce(new.service_radius_km, 10), 2), 40);
    new.status := 'pending';
    new.is_online := false;
    new.reviewed_by := null;
    new.reviewed_at := null;
    new.rejection_reason := null;
    new.avg_rating := 0;
    new.total_jobs := 0;
  end if;
  new.updated_at := now();
  return new;
end;
$$;

create or replace function public.prevent_provider_self_approval()
returns trigger
language plpgsql
security definer
set search_path = public
as $$
declare
  jwt_role text := coalesce(auth.jwt() ->> 'role', current_setting('role', true));
  is_admin boolean := exists (
    select 1 from public.admin_users where id = auth.uid() and is_active = true
  );
  allow_resubmit boolean := current_setting('homease.allow_provider_resubmit', true) = 'true';
begin
  if jwt_role not in ('service_role', 'postgres', 'supabase_admin') and not is_admin then
    new.id := old.id;
    if not allow_resubmit then
      new.status := old.status;
      new.reviewed_by := old.reviewed_by;
      new.reviewed_at := old.reviewed_at;
      new.rejection_reason := old.rejection_reason;
    end if;
    new.avg_rating := old.avg_rating;
    new.total_jobs := old.total_jobs;

    if lower(coalesce(new.status, '')) not in ('approved', 'active') then
      new.is_online := false;
    end if;

    if new.service_radius_km is distinct from old.service_radius_km then
      new.service_radius_km := least(greatest(coalesce(new.service_radius_km, 10), 2), 40);
    end if;

    if (new.payout_method is distinct from old.payout_method
        or new.payout_account_number is distinct from old.payout_account_number)
       and not public.is_valid_provider_payout(new.payout_method, new.payout_account_number) then
      raise exception 'Valid payout account number is required for JazzCash or EasyPaisa';
    end if;
  end if;
  new.updated_at := now();
  return new;
end;
$$;

drop function if exists public.resubmit_provider_application(
  text, text, text, text, text, text[], text, text, int, text, text, text, text, text, text, text, text, text, boolean
);

create or replace function public.resubmit_provider_application(
  p_full_name text,
  p_cnic_number text,
  p_date_of_birth text,
  p_home_address text,
  p_city_area text,
  p_service_categories text[],
  p_years_of_experience text,
  p_service_area text,
  p_service_radius_km int,
  p_business_name text default null,
  p_bio text default null,
  p_reference_name text default null,
  p_reference_phone text default null,
  p_payout_method text default 'Cash',
  p_payout_account_number text default null,
  p_profile_photo_url text default null,
  p_cnic_front_url text default null,
  p_cnic_back_url text default null,
  p_business_photo_url text default null,
  p_consent_agreed boolean default true
)
returns public.service_providers
language plpgsql
security definer
set search_path = public
as $$
declare
  v_caller uuid := auth.uid();
  v_existing public.service_providers%rowtype;
  v_updated public.service_providers%rowtype;
  v_profile_url text;
  v_front_url text;
  v_back_url text;
  v_biz_url text;
begin
  if v_caller is null then
    raise exception 'Authentication required';
  end if;

  select * into v_existing
  from public.service_providers
  where id = v_caller
  for update;

  if not found then
    raise exception 'Provider application not found';
  end if;

  if lower(coalesce(v_existing.status, '')) = 'suspended' then
    raise exception 'Suspended provider accounts require administrator reinstatement before resubmission';
  end if;

  if lower(coalesce(v_existing.status, '')) in ('approved', 'active') then
    raise exception 'Approved providers can update profile settings directly without re-applying';
  end if;

  v_profile_url := coalesce(nullif(trim(coalesce(p_profile_photo_url, '')), ''), v_existing.profile_photo_url);
  v_front_url := coalesce(nullif(trim(coalesce(p_cnic_front_url, '')), ''), v_existing.cnic_front_url);
  v_back_url := coalesce(nullif(trim(coalesce(p_cnic_back_url, '')), ''), v_existing.cnic_back_url);
  v_biz_url := coalesce(nullif(trim(coalesce(p_business_photo_url, '')), ''), v_existing.business_photo_url);

  if length(trim(coalesce(p_full_name, ''))) < 2 then
    raise exception 'Provider full name is required';
  end if;
  if not public.is_valid_cnic(p_cnic_number) then
    raise exception 'Valid 13-digit CNIC (XXXXX-XXXXXXX-X) is required';
  end if;
  if not public.is_adult_dob(p_date_of_birth) then
    raise exception 'Provider must be at least 18 years old with a valid date of birth';
  end if;
  if length(trim(coalesce(p_home_address, ''))) < 3 or length(trim(coalesce(p_city_area, ''))) < 2 then
    raise exception 'Home address and service area are required';
  end if;
  if coalesce(array_length(p_service_categories, 1), 0) = 0 then
    raise exception 'Select at least one service category';
  end if;
  if public.parse_experience_years(p_years_of_experience) < 0 then
    raise exception 'Valid years of experience is required';
  end if;
  if coalesce(p_consent_agreed, false) is not true then
    raise exception 'Provider verification consent is required';
  end if;
  if not public.is_valid_provider_payout(p_payout_method, p_payout_account_number) then
    raise exception 'Valid payout account number is required for JazzCash or EasyPaisa';
  end if;
  if not public.is_valid_provider_doc_path(v_profile_url, v_caller)
     or not public.is_valid_provider_doc_path(v_front_url, v_caller)
     or not public.is_valid_provider_doc_path(v_back_url, v_caller) then
    raise exception 'Profile photo and both CNIC front and back photographs must be uploaded privately';
  end if;
  if nullif(trim(coalesce(v_biz_url, '')), '') is not null
     and not public.is_valid_provider_doc_path(v_biz_url, v_caller) then
    raise exception 'Business photo must be stored in your private provider document folder';
  end if;

  perform set_config('homease.allow_provider_resubmit', 'true', true);

  update public.service_providers
  set full_name = trim(p_full_name),
      cnic_number = trim(p_cnic_number),
      date_of_birth = trim(p_date_of_birth),
      home_address = trim(p_home_address),
      city_area = trim(p_city_area),
      service_categories = p_service_categories,
      years_of_experience = trim(p_years_of_experience),
      service_area = coalesce(nullif(trim(coalesce(p_service_area, '')), ''), trim(p_city_area)),
      service_radius_km = least(greatest(coalesce(p_service_radius_km, 10), 2), 40),
      business_name = nullif(trim(coalesce(p_business_name, '')), ''),
      bio = nullif(trim(coalesce(p_bio, '')), ''),
      reference_name = nullif(trim(coalesce(p_reference_name, '')), ''),
      reference_phone = nullif(trim(coalesce(p_reference_phone, '')), ''),
      payout_method = coalesce(nullif(trim(coalesce(p_payout_method, '')), ''), 'Cash'),
      payout_account_number = nullif(trim(coalesce(p_payout_account_number, '')), ''),
      profile_photo_url = v_profile_url,
      cnic_front_url = v_front_url,
      cnic_back_url = v_back_url,
      business_photo_url = v_biz_url,
      consent_agreed = true,
      status = 'pending',
      is_online = false,
      rejection_reason = null,
      reviewed_by = null,
      reviewed_at = null,
      updated_at = now()
  where id = v_caller
  returning * into v_updated;

  return v_updated;
end;
$$;

revoke all on function public.resubmit_provider_application(
  text, text, text, text, text, text[], text, text, int, text, text, text, text, text, text, text, text, text, text, boolean
) from public, anon;
grant execute on function public.resubmit_provider_application(
  text, text, text, text, text, text[], text, text, int, text, text, text, text, text, text, text, text, text, text, boolean
) to authenticated, service_role;

-- ----------------------------------------------------------------------------
-- 4. Update update_provider_presence & admin_review_provider (support suspended)
-- ----------------------------------------------------------------------------
create or replace function public.update_provider_presence(
  p_is_online boolean,
  p_lat double precision default null,
  p_lng double precision default null,
  p_availability_window text default null
)
returns boolean
language plpgsql
security definer
set search_path = public
as $$
declare
  v_caller uuid := auth.uid();
  v_prov public.service_providers%rowtype;
  v_has_coords boolean := (
    p_lat is not null and p_lng is not null
    and p_lat between -90.0 and 90.0
    and p_lng between -180.0 and 180.0
    and not (p_lat = 0.0 and p_lng = 0.0)
  );
  v_window text := nullif(lower(trim(coalesce(p_availability_window, ''))), '');
  v_effective_online boolean;
begin
  if v_caller is null then
    raise exception 'Authentication required';
  end if;

  select * into v_prov
  from public.service_providers
  where id = v_caller
  for update;

  if not found then
    return false;
  end if;

  if coalesce(p_is_online, false) = true
     and lower(coalesce(v_prov.status, '')) not in ('approved', 'active') then
    raise exception 'Only approved providers can go online';
  end if;

  if v_window is not null and v_window not in ('all_day', 'morning', 'afternoon', 'evening', 'flexible') then
    v_window := 'all_day';
  end if;

  v_effective_online := case
    when lower(coalesce(v_prov.status, '')) not in ('approved', 'active') then false
    else coalesce(p_is_online, v_prov.is_online)
  end;

  update public.service_providers
  set is_online = v_effective_online,
      last_lat = case when v_has_coords then p_lat else last_lat end,
      last_lng = case when v_has_coords then p_lng else last_lng end,
      location_updated_at = case when v_has_coords then now() else location_updated_at end,
      availability_window = coalesce(v_window, availability_window),
      updated_at = now()
  where id = v_caller;

  update public.device_tokens
  set is_online = v_effective_online,
      updated_at = now()
  where user_id = v_caller
    and lower(coalesce(role, '')) = 'provider';

  return true;
end;
$$;

create or replace function public.admin_review_provider(
  p_provider_id uuid,
  p_decision text,
  p_reason text default null
)
returns public.service_providers
language plpgsql
security definer
set search_path = public
as $$
declare
  v_admin public.admin_users%rowtype;
  v_decision text := lower(trim(coalesce(p_decision, '')));
  v_reason text := nullif(trim(coalesce(p_reason, '')), '');
  v_before public.service_providers%rowtype;
  v_after public.service_providers%rowtype;
  v_action text;
begin
  v_admin := public.require_active_admin(array['super_admin', 'admin', 'reviewer']);

  if p_provider_id is null then
    raise exception 'Provider identifier is required';
  end if;
  if v_decision not in ('approved', 'rejected', 'suspended') then
    raise exception 'Invalid provider review decision: %', p_decision;
  end if;
  if v_decision in ('rejected', 'suspended') and (v_reason is null or length(v_reason) < 5) then
    raise exception 'Rejection or suspension requires a clear reason of at least 5 characters';
  end if;

  select * into v_before
  from public.service_providers
  where id = p_provider_id
  for update;

  if not found then
    raise exception 'Service provider % not found', p_provider_id;
  end if;

  update public.service_providers
  set status = v_decision,
      is_online = case when v_decision = 'approved' then is_online else false end,
      reviewed_by = v_admin.id::text,
      reviewed_at = now(),
      rejection_reason = case when v_decision in ('rejected', 'suspended') then v_reason else null end,
      updated_at = now()
  where id = p_provider_id
  returning * into v_after;

  if v_decision in ('rejected', 'suspended') then
    update public.device_tokens
    set is_online = false,
        updated_at = now()
    where user_id = p_provider_id;
  end if;

  v_action := case
    when v_decision = 'approved' then 'provider.approve'
    when v_decision = 'suspended' then 'provider.suspend'
    else 'provider.reject'
  end;

  insert into public.admin_audit_logs (
    actor_id, actor_email, actor_role, action, target_table, target_id, reason, metadata
  )
  values (
    v_admin.id,
    v_admin.email,
    v_admin.role,
    v_action,
    'service_providers',
    p_provider_id::text,
    v_reason,
    jsonb_build_object(
      'previous_status', v_before.status,
      'new_status', v_after.status,
      'provider_name', v_after.full_name,
      'reviewer_name', v_admin.full_name
    )
  );

  return v_after;
end;
$$;

-- ----------------------------------------------------------------------------
-- 5. Align Dispatch Eligibility, Online Requirement, Coarse Area & Bidding
-- ----------------------------------------------------------------------------
create or replace function public.evaluate_provider_job_eligibility(
  p_provider_id uuid,
  p_job_id uuid,
  p_require_online boolean default false,
  p_check_conflict boolean default true,
  p_max_ceiling_km double precision default 40.0
)
returns table (
  eligible boolean,
  reason text,
  distance_km double precision,
  proximity_source text
)
language plpgsql
stable
security definer
set search_path = public
as $$
declare
  v_provider public.service_providers%rowtype;
  v_job public.jobs%rowtype;
  v_effective_radius double precision;
  v_gps_fresh boolean;
  v_dist double precision;
  v_prov_area text;
  v_job_area text;
  v_prov_win text;
  v_job_win text;
  v_has_conflict boolean := false;
begin
  if p_provider_id is null or p_job_id is null then
    return query select false, 'invalid_parameters', null::double precision, 'none';
    return;
  end if;

  select * into v_provider from public.service_providers where id = p_provider_id;
  if not found or lower(coalesce(v_provider.status, '')) not in ('approved', 'active') then
    return query select false, 'provider_not_approved', null::double precision, 'none';
    return;
  end if;

  if p_require_online and not coalesce(v_provider.is_online, false) then
    return query select false, 'provider_offline', null::double precision, 'none';
    return;
  end if;

  select * into v_job from public.jobs where id = p_job_id;
  if not found then
    return query select false, 'job_not_found', null::double precision, 'none';
    return;
  end if;

  if lower(coalesce(v_job.status, '')) != 'searching' or v_job.provider_id is not null then
    return query select false, 'job_not_open', null::double precision, 'none';
    return;
  end if;

  -- Prevent self-booking across IDs and phone numbers
  if v_job.customer_id is not distinct from v_provider.id
     or (
       length(regexp_replace(coalesce(v_provider.phone, ''), '\D', '', 'g')) >= 10
       and right(regexp_replace(coalesce(v_provider.phone, ''), '\D', '', 'g'), 10)
           = right(regexp_replace(coalesce(v_job.customer_phone, ''), '\D', '', 'g'), 10)
     ) then
    return query select false, 'self_booking', null::double precision, 'none';
    return;
  end if;

  -- Category vertical match
  if not exists (
    select 1
    from unnest(coalesce(v_provider.service_categories, array[]::text[])) sc
    where public.normalize_category_id(sc) = public.normalize_category_id(v_job.category_id)
       or public.normalize_category_id(sc) = public.normalize_category_id(v_job.category)
  ) then
    return query select false, 'category_mismatch', null::double precision, 'none';
    return;
  end if;

  -- Availability window compatibility (when both sides constrain a window)
  v_prov_win := lower(trim(coalesce(v_provider.availability_window, 'all_day')));
  v_job_win := lower(trim(coalesce(v_job.preferred_time_window, '')));
  if v_prov_win not in ('', 'all_day', 'any', 'flexible')
     and v_job_win not in ('', 'any', 'anytime', 'flexible', 'asap')
     and lower(coalesce(v_job.schedule_flexibility, '')) != 'flexible' then
    if position(v_prov_win in v_job_win) = 0 and position(v_job_win in v_prov_win) = 0 then
      return query select false, 'window_mismatch', null::double precision, 'none';
      return;
    end if;
  end if;

  -- Conflicting confirmed booking guard
  if p_check_conflict then
    select exists (
      select 1
      from public.jobs active_j
      where active_j.provider_id = v_provider.id
        and active_j.id != v_job.id
        and (
          lower(coalesce(active_j.status, '')) in ('on_the_way', 'arrived', 'in_progress')
          or (
            lower(coalesce(active_j.status, '')) = 'accepted'
            and (
              (active_j.requested_date is null and coalesce(active_j.status_updated_at, active_j.created_at) >= (now() - interval '24 hours'))
              or (active_j.requested_date is not null and active_j.requested_date >= ((now() at time zone 'Asia/Karachi')::date - 1))
            )
            and (
              v_job.requested_date is null
              or active_j.requested_date is null
              or active_j.requested_date = v_job.requested_date
            )
            and (
              lower(coalesce(v_job.preferred_time_window, '')) in ('', 'asap', 'anytime')
              or lower(coalesce(active_j.preferred_time_window, '')) in ('', 'asap', 'anytime')
              or lower(active_j.preferred_time_window) = lower(v_job.preferred_time_window)
            )
          )
        )
    ) into v_has_conflict;

    if v_has_conflict then
      return query select false, 'conflicting_booking', null::double precision, 'none';
      return;
    end if;
  end if;

  -- Geographical proximity: fresh GPS (<= 6h) vs legitimate service_area fallback
  v_effective_radius := least(
    greatest(coalesce(v_provider.service_radius_km, 10)::double precision, 1.0),
    greatest(coalesce(p_max_ceiling_km, 40.0), 1.0)
  );

  v_gps_fresh := (
    v_provider.last_lat is not null
    and v_provider.last_lng is not null
    and v_provider.last_lat between -90.0 and 90.0
    and v_provider.last_lng between -180.0 and 180.0
    and not (v_provider.last_lat = 0.0 and v_provider.last_lng = 0.0)
    and v_provider.location_updated_at is not null
    and v_provider.location_updated_at >= (now() - interval '6 hours')
  );

  if v_gps_fresh
     and v_job.lat is not null and v_job.lng is not null
     and not (v_job.lat = 0.0 and v_job.lng = 0.0) then
    v_dist := round(public.haversine_km(v_provider.last_lat, v_provider.last_lng, v_job.lat, v_job.lng)::numeric, 2)::double precision;
    if v_dist <= v_effective_radius then
      return query select true, 'eligible', v_dist, 'gps';
    else
      return query select false, 'out_of_radius', v_dist, 'gps';
    end if;
    return;
  end if;

  v_prov_area := lower(trim(coalesce(nullif(v_provider.service_area, ''), v_provider.city_area, '')));
  v_job_area := lower(trim(coalesce(v_job.city_area, '')));

  if v_prov_area != '' and v_job_area != '' then
    if v_job_area like ('%' || v_prov_area || '%')
       or v_prov_area like ('%' || v_job_area || '%')
       or (
         split_part(regexp_replace(v_job_area, '[-,]', ' ', 'g'), ' ', 1) != ''
         and split_part(regexp_replace(v_job_area, '[-,]', ' ', 'g'), ' ', 1)
             = split_part(regexp_replace(v_prov_area, '[-,]', ' ', 'g'), ' ', 1)
       ) then
      return query select true, 'eligible_area_fallback', null::double precision, 'service_area_fallback';
      return;
    else
      return query select false, 'area_mismatch', null::double precision, 'uncertain';
      return;
    end if;
  end if;

  return query select false, 'location_unavailable', null::double precision, 'uncertain';
end;
$$;

-- Require provider to be online for discovery, offer submission, and direct acceptance;
-- expose only coarse ~1.1km rounded coordinates pre-assignment while keeping exact coords hidden.
create or replace function public.get_eligible_jobs_for_provider(
  p_category text default null
)
returns table (
  id uuid,
  customer_id uuid,
  customer_phone text,
  customer_name text,
  category text,
  category_id text,
  service_title text,
  description text,
  city_area text,
  full_address text,
  budget_rs int,
  agreed_price_rs int,
  status text,
  booking_type text,
  diagnostic_fee_rs int,
  urgency text,
  preferred_schedule text,
  requested_date date,
  preferred_time_window text,
  schedule_flexibility text,
  asset_name text,
  dispatch_mode text,
  is_safety_sensitive boolean,
  related_prior_job_id uuid,
  prior_service_context text,
  lat double precision,
  lng double precision,
  created_at timestamptz,
  distance_km double precision,
  proximity_source text
)
language sql
stable
security definer
set search_path = public
as $$
  select
    j.id,
    null::uuid as customer_id,
    ''::text as customer_phone,
    'Customer'::text as customer_name,
    j.category,
    j.category_id,
    j.service_title,
    public.sanitize_scope_text(j.description) as description,
    j.city_area,
    j.city_area as full_address,
    j.budget_rs,
    0::int as agreed_price_rs,
    j.status,
    j.booking_type,
    j.diagnostic_fee_rs,
    j.urgency,
    j.preferred_schedule,
    j.requested_date,
    j.preferred_time_window,
    j.schedule_flexibility,
    nullif(left(trim(coalesce(j.asset_name, '')), 60), '') as asset_name,
    j.dispatch_mode,
    j.is_safety_sensitive,
    null::uuid as related_prior_job_id,
    case
      when j.related_prior_job_id is not null or nullif(trim(coalesce(j.prior_service_context, '')), '') is not null
      then 'Repeat visit on equipment (full history unlocked upon assignment)'
      else null
    end as prior_service_context,
    case when j.lat is not null then round(j.lat::numeric, 2)::double precision else null::double precision end as lat,
    case when j.lng is not null then round(j.lng::numeric, 2)::double precision else null::double precision end as lng,
    j.created_at,
    elig.distance_km,
    elig.proximity_source
  from public.jobs j
  cross join lateral public.evaluate_provider_job_eligibility(auth.uid(), j.id, true, true, 40.0) elig
  where auth.uid() is not null
    and elig.eligible = true
    and (
      p_category is null
      or trim(p_category) = ''
      or lower(trim(p_category)) = 'all'
      or public.normalize_category_id(j.category_id) = public.normalize_category_id(p_category)
      or public.normalize_category_id(j.category) = public.normalize_category_id(p_category)
    )
  order by
    case when elig.proximity_source = 'gps' then 0 else 1 end asc,
    coalesce(elig.distance_km, 9999.0) asc,
    j.created_at desc
  limit 40;
$$;

create or replace function public.submit_job_offer_atomic(
  p_job_id uuid,
  p_offer_price_rs int,
  p_offer_note text default null,
  p_proposed_availability text default null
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
  from public.evaluate_provider_job_eligibility(v_caller, p_job_id, true, true, 40.0)
  limit 1;

  if not coalesce(v_elig.eligible, false) then
    raise exception 'Provider is not eligible for this request (%)', coalesce(v_elig.reason, 'ineligible');
  end if;

  v_is_same := (p_offer_price_rs = v_job.budget_rs);
  perform set_config('homease.allow_offer_mutation', 'true', true);

  select id into v_offer_id
  from public.job_offers
  where job_id = p_job_id
    and provider_id = v_caller
    and lower(coalesce(status, 'pending')) = 'pending'
  for update;

  if found then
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

  return true;
end;
$$;

-- ----------------------------------------------------------------------------
-- 6. Strict Booking Lifecycle Transitions & Diagnostic Quote Gating
-- ----------------------------------------------------------------------------
create or replace function public.enforce_job_lifecycle_integrity()
returns trigger
language plpgsql
security definer
set search_path = public
as $$
declare
  jwt_role text := coalesce(auth.jwt() ->> 'role', current_setting('role', true));
  caller_id uuid := auth.uid();
  old_s text := lower(coalesce(old.status, ''));
  new_s text := lower(coalesce(new.status, ''));
  transition_ok boolean := false;
begin
  if jwt_role = 'service_role' then
    new.status := new_s;
    new.status_updated_at := now();
    return new;
  end if;

  -- Immutable identity, pricing model & dispatch metadata columns on direct UPDATE
  new.id := old.id;
  new.customer_id := old.customer_id;
  new.client_request_id := old.client_request_id;
  new.booking_type := old.booking_type;
  new.diagnostic_fee_rs := old.diagnostic_fee_rs;
  new.dispatch_mode := old.dispatch_mode;
  new.related_prior_job_id := old.related_prior_job_id;
  new.prior_service_context := old.prior_service_context;

  -- Quote columns can ONLY change via submit_job_quote_atomic / approve_job_quote_atomic
  if new.quoted_repair_price_rs is distinct from old.quoted_repair_price_rs
     or new.quote_approved_at is distinct from old.quote_approved_at then
    if current_setting('homease.allow_quote_submission', true) is distinct from 'true'
       and current_setting('homease.allow_quote_approval', true) is distinct from 'true' then
      raise exception 'Repair quotes must be submitted and approved via authorized quote RPCs.';
    end if;
  end if;

  -- Assignment & price immutability outside atomic acceptance / quote approval RPCs
  if old_s != 'searching' then
    new.budget_rs := old.budget_rs;
    new.provider_id := old.provider_id;
    new.provider_phone := old.provider_phone;
    new.provider_name := old.provider_name;
    new.accepted_offer_id := old.accepted_offer_id;

    if new.agreed_price_rs is distinct from old.agreed_price_rs then
      if not (
        caller_id is not null
        and caller_id = old.customer_id
        and current_setting('homease.allow_quote_approval', true) = 'true'
      ) then
        raise exception 'Agreed price cannot be modified without customer quote approval.';
      end if;
    end if;
  end if;

  if new.agreed_price_rs is not null and new.agreed_price_rs < 0 then
    raise exception 'Agreed price cannot be negative.';
  end if;

  if new_s = old_s then
    return new;
  end if;

  if old_s in ('completed', 'cancelled') then
    raise exception 'Booking is already in terminal state: %', old_s;
  end if;

  if old_s = 'searching' and new_s = 'accepted' then
    if current_setting('homease.allow_job_acceptance', true) is distinct from 'true' then
      raise exception 'Jobs must be accepted via atomic acceptance RPC.';
    end if;
    if new.provider_id is null or new.agreed_price_rs is null or new.agreed_price_rs <= 0 then
      raise exception 'Accepted job must have a valid provider and positive agreed price.';
    end if;
    transition_ok := true;
  elsif old_s = 'searching' and new_s = 'cancelled' then
    transition_ok := (caller_id is not null and caller_id = old.customer_id);
  elsif old_s = 'accepted' and new_s = 'on_the_way' then
    transition_ok := (caller_id is not null and caller_id = old.provider_id);
  elsif old_s = 'on_the_way' and new_s = 'arrived' then
    transition_ok := (caller_id is not null and caller_id = old.provider_id);
  elsif old_s = 'arrived' and new_s = 'in_progress' then
    if caller_id is null or caller_id != old.provider_id then
      transition_ok := false;
    elsif lower(coalesce(old.booking_type, '')) = 'diagnostic'
          and coalesce(new.quote_approved_at, old.quote_approved_at) is null then
      raise exception 'Diagnostic jobs require customer approval of the repair quote before starting work.';
    else
      transition_ok := true;
    end if;
  elsif old_s = 'in_progress' and new_s = 'awaiting_customer_confirmation' then
    transition_ok := (caller_id is not null and caller_id = old.provider_id);
  elsif old_s = 'awaiting_customer_confirmation' and new_s = 'completed' then
    transition_ok := (caller_id is not null and caller_id = old.customer_id);
  elsif new_s = 'cancelled' then
    transition_ok := (
      caller_id is not null
      and (caller_id = old.customer_id or caller_id = old.provider_id)
    );
  end if;

  if not transition_ok then
    raise exception 'Unauthorized or invalid booking transition: % -> %', old_s, new_s;
  end if;

  new.status := new_s;
  new.status_updated_at := now();
  if new_s = 'completed' then
    new.completed_at := coalesce(new.completed_at, now());
  elsif new_s = 'cancelled' then
    new.cancelled_at := coalesce(new.cancelled_at, now());
    if new.cancelled_by is null then
      new.cancelled_by := case when caller_id = old.provider_id then 'provider' else 'customer' end;
    end if;
  end if;

  return new;
end;
$$;

-- ----------------------------------------------------------------------------
-- 7. Trigger Notification on Quote Submission & Approval as well as Status
-- ----------------------------------------------------------------------------
create or replace function public.dispatch_job_fcm_notification()
returns trigger
language plpgsql
security definer
set search_path = public
as $$
declare
  payload jsonb;
  target_url text;
  webhook_secret text;
  headers_json jsonb;
begin
  -- Fire on job inserts, status changes, or diagnostic quote updates
  if tg_table_name = 'jobs'
     and tg_op = 'UPDATE'
     and new.status is not distinct from old.status
     and new.quoted_repair_price_rs is not distinct from old.quoted_repair_price_rs
     and new.quote_approved_at is not distinct from old.quote_approved_at then
    return new;
  end if;

  payload := jsonb_build_object(
    'type', tg_op,
    'table', tg_table_name,
    'record', row_to_json(new),
    'old_record', case when tg_op = 'UPDATE' then row_to_json(old) else null end
  );

  target_url := current_setting('app.settings.supabase_url', true);
  if target_url is null or target_url = '' then
    target_url := 'https://nsqrfagylbqrwlbvnsug.supabase.co';
  end if;

  webhook_secret := current_setting('app.settings.webhook_secret', true);
  headers_json := jsonb_build_object('Content-Type', 'application/json');
  if webhook_secret is not null and webhook_secret != '' then
    headers_json := headers_json || jsonb_build_object('x-internal-webhook-secret', webhook_secret);
  end if;

  if exists (select 1 from pg_extension where extname = 'pg_net') then
    perform net.http_post(
      url := target_url || '/functions/v1/notify-job-event',
      headers := headers_json,
      body := payload
    );
  end if;

  return new;
exception when others then
  return new;
end;
$$;
