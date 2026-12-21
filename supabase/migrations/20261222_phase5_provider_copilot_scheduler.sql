-- ============================================================================
-- HomEase — Phase 5: Provider Copilot & Operational Automation
-- Migration: 20261222_phase5_provider_copilot_scheduler.sql
--
-- Non-destructive, additive migration providing:
--   1. Native pg_cron + pg_net marketplace reconciliation scheduler + run telemetry
--   2. Role-isolated Provider Copilot conversation, confirmation & log schema
--   3. Provider Copilot kill switches inside ai_orchestration_config (shared $5/mo cap)
--   4. Authoritative provider dashboard summary, ranked opportunity feed & atomic lifecycle RPCs
--   5. Admin Ops HQ governance RPCs & telemetry for Provider Copilot + Scheduler health
-- ============================================================================

-- ----------------------------------------------------------------------------
-- 1. Zero-Cost Scheduled Marketplace Reconciliation (pg_cron + pg_net)
-- ----------------------------------------------------------------------------
do $$
begin
  if not exists (select 1 from pg_extension where extname = 'pg_cron') then
    create extension pg_cron;
  end if;
exception when others then
  null;
end $$;

create table if not exists public.marketplace_scheduler_runs (
  id uuid primary key default gen_random_uuid(),
  job_name text not null default 'homease-marketplace-reconcile',
  trigger_source text not null default 'pg_cron' check (trigger_source in ('pg_cron', 'admin_manual', 'edge_reconcile')),
  status text not null default 'running' check (status in ('running', 'success', 'partial', 'failed')),
  expired_policies_count int not null default 0 check (expired_policies_count >= 0),
  executed_policies_count int not null default 0 check (executed_policies_count >= 0),
  escalated_jobs_count int not null default 0 check (escalated_jobs_count >= 0),
  retried_notifications_count int not null default 0 check (retried_notifications_count >= 0),
  http_dispatched boolean not null default false,
  http_request_id bigint,
  error_message text,
  duration_ms int not null default 0 check (duration_ms >= 0),
  started_at timestamptz not null default now(),
  finished_at timestamptz
);

create index if not exists idx_marketplace_scheduler_runs_started
  on public.marketplace_scheduler_runs(started_at desc);

alter table public.marketplace_scheduler_runs enable row level security;
-- Zero client direct policies: read strictly through admin RPCs / service_role.

create or replace function public.run_scheduled_marketplace_reconciliation(
  p_trigger_source text default 'pg_cron'
)
returns jsonb
language plpgsql
security definer
set search_path = public
as $$
declare
  v_t0 timestamptz := clock_timestamp();
  v_source text := case
    when p_trigger_source in ('pg_cron', 'admin_manual', 'edge_reconcile') then p_trigger_source
    else 'pg_cron'
  end;
  v_run_id uuid := gen_random_uuid();
  v_rec jsonb := '{}'::jsonb;
  v_expired int := 0;
  v_executed int := 0;
  v_escalate_count int := 0;
  v_retry_pending_count int := 0;
  v_http_dispatched boolean := false;
  v_http_req_id bigint := null;
  v_status text := 'success';
  v_err text := null;
  v_secret text := null;
  v_duration_ms int := 0;
begin
  insert into public.marketplace_scheduler_runs (id, job_name, trigger_source, status, started_at)
  values (v_run_id, 'homease-marketplace-reconcile', v_source, 'running', v_t0);

  begin
    v_rec := public.reconcile_marketplace_orchestration();
    v_expired := coalesce((v_rec ->> 'expired_policies')::int, 0);
    v_executed := coalesce((v_rec ->> 'executed_policies')::int, 0);
    v_escalate_count := coalesce(jsonb_array_length(coalesce(v_rec -> 'jobs_ready_for_escalation', '[]'::jsonb)), 0);

    select count(*)::int
    into v_retry_pending_count
    from public.notification_events
    where status in ('partial_failed', 'failed')
      and attempts < 3
      and updated_at <= (now() - interval '30 seconds');

    if (v_escalate_count > 0 or v_retry_pending_count > 0) and v_source <> 'edge_reconcile' then
      begin
        select decrypted_secret
        into v_secret
        from vault.decrypted_secrets
        where name = 'scheduler_reconcile_secret'
        order by created_at desc
        limit 1;
      exception when others then
        v_secret := null;
      end;

      if v_secret is not null and length(trim(v_secret)) >= 16 then
        begin
          select net.http_post(
            url := 'https://nsqrfagylbqrwlbvnsug.supabase.co/functions/v1/notify-job-event',
            headers := jsonb_build_object(
              'Content-Type', 'application/json',
              'x-internal-webhook-secret', trim(v_secret)
            ),
            body := jsonb_build_object(
              'action', 'reconcile',
              'source', v_source,
              'run_id', v_run_id
            ),
            timeout_milliseconds := 5000
          ) into v_http_req_id;
          v_http_dispatched := true;
        exception when others then
          v_status := 'partial';
          v_err := left('pg_net dispatch failed: ' || sqlerrm, 240);
        end;
      else
        v_status := 'partial';
        v_err := 'Escalation/retry due but scheduler_reconcile_secret is not configured in Vault; SQL policy expiry ran.';
      end if;
    end if;
  exception when others then
    v_status := 'failed';
    v_err := left(sqlerrm, 240);
  end;

  v_duration_ms := greatest(0, round(extract(epoch from (clock_timestamp() - v_t0)) * 1000)::int);

  update public.marketplace_scheduler_runs
  set status = v_status,
      expired_policies_count = v_expired,
      executed_policies_count = v_executed,
      escalated_jobs_count = v_escalate_count,
      retried_notifications_count = v_retry_pending_count,
      http_dispatched = v_http_dispatched,
      http_request_id = v_http_req_id,
      error_message = v_err,
      duration_ms = v_duration_ms,
      finished_at = clock_timestamp()
  where id = v_run_id;

  return jsonb_build_object(
    'run_id', v_run_id,
    'status', v_status,
    'trigger_source', v_source,
    'expired_policies', v_expired,
    'executed_policies', v_executed,
    'jobs_ready_for_escalation', v_escalate_count,
    'retry_pending_notifications', v_retry_pending_count,
    'http_dispatched', v_http_dispatched,
    'http_request_id', v_http_req_id,
    'duration_ms', v_duration_ms,
    'error_message', v_err
  );
end;
$$;

revoke all on function public.run_scheduled_marketplace_reconciliation(text) from public, anon, authenticated;
grant execute on function public.run_scheduled_marketplace_reconciliation(text) to service_role;

-- Schedule pg_cron job idempotently (every 1 minute)
do $$
declare
  v_job_id bigint;
begin
  if exists (select 1 from pg_extension where extname = 'pg_cron') then
    for v_job_id in
      select jobid from cron.job where jobname = 'homease-marketplace-reconcile'
    loop
      perform cron.unschedule(v_job_id);
    end loop;

    perform cron.schedule(
      'homease-marketplace-reconcile',
      '* * * * *',
      $cron$SELECT public.run_scheduled_marketplace_reconciliation('pg_cron');$cron$
    );
  end if;
exception when others then
  null;
end $$;

-- Admin-accessible on-demand reconciliation trigger (audited)
create or replace function public.admin_trigger_marketplace_reconciliation(
  p_reason text default null
)
returns jsonb
language plpgsql
security definer
set search_path = public
as $$
declare
  v_admin public.admin_users%rowtype;
  v_out jsonb;
begin
  v_admin := public.require_active_admin(array['super_admin', 'admin']);
  v_out := public.run_scheduled_marketplace_reconciliation('admin_manual');

  insert into public.admin_audit_logs (
    actor_id, actor_email, actor_role, action, target_table, target_id, reason, metadata
  ) values (
    v_admin.id,
    v_admin.email,
    v_admin.role,
    'marketplace.scheduler.trigger',
    'marketplace_scheduler_runs',
    coalesce(v_out ->> 'run_id', 'manual'),
    coalesce(nullif(trim(coalesce(p_reason, '')), ''), 'Manual reconciliation triggered from Admin Ops HQ'),
    v_out
  );

  return v_out;
end;
$$;

revoke all on function public.admin_trigger_marketplace_reconciliation(text) from public, anon;
grant execute on function public.admin_trigger_marketplace_reconciliation(text) to authenticated, service_role;

-- ----------------------------------------------------------------------------
-- 2. Provider Copilot Kill Switches & Role-Isolated Conversation State
-- ----------------------------------------------------------------------------
alter table public.ai_orchestration_config
  add column if not exists provider_copilot_enabled boolean not null default true,
  add column if not exists provider_copilot_actions_enabled boolean not null default true;

update public.ai_orchestration_config
set provider_copilot_enabled = coalesce(provider_copilot_enabled, true),
    provider_copilot_actions_enabled = coalesce(provider_copilot_actions_enabled, true)
where id = 'default';

alter table public.ai_conversations
  add column if not exists assistant_role text not null default 'customer',
  add column if not exists provider_id uuid;

do $$
begin
  if not exists (select 1 from pg_constraint where conname = 'chk_ai_conversations_assistant_role') then
    alter table public.ai_conversations
      add constraint chk_ai_conversations_assistant_role
      check (assistant_role in ('customer', 'provider'));
  end if;
end $$;

create index if not exists idx_ai_conversations_role_updated
  on public.ai_conversations(customer_id, assistant_role, status, updated_at desc);

alter table public.ai_messages
  add column if not exists assistant_role text not null default 'customer';

do $$
begin
  if not exists (select 1 from pg_constraint where conname = 'chk_ai_messages_assistant_role') then
    alter table public.ai_messages
      add constraint chk_ai_messages_assistant_role
      check (assistant_role in ('customer', 'provider'));
  end if;
end $$;

alter table public.ai_execution_logs
  add column if not exists assistant_role text not null default 'customer';

do $$
begin
  if not exists (select 1 from pg_constraint where conname = 'chk_ai_execution_logs_assistant_role') then
    alter table public.ai_execution_logs
      add constraint chk_ai_execution_logs_assistant_role
      check (assistant_role in ('customer', 'provider'));
  end if;
end $$;

alter table public.ai_action_confirmations
  add column if not exists assistant_role text not null default 'customer';

do $$
declare
  v_conname text;
begin
  if not exists (select 1 from pg_constraint where conname = 'chk_ai_confirmations_assistant_role') then
    alter table public.ai_action_confirmations
      add constraint chk_ai_confirmations_assistant_role
      check (assistant_role in ('customer', 'provider'));
  end if;

  for v_conname in
    select conname
    from pg_constraint
    where conrelid = 'public.ai_action_confirmations'::regclass
      and contype = 'c'
      and pg_get_constraintdef(oid) like '%action_name%'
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
        'adjust_booking_budget',
        'provider_submit_offer',
        'provider_withdraw_offer',
        'provider_accept_instant_job',
        'provider_update_availability',
        'provider_advance_job_status',
        'provider_submit_diagnostic_quote',
        'provider_cancel_booking'
      )
    );
end $$;

-- Track optional provider-supplied arrival note separately from GPS proximity/ETA
alter table public.jobs
  add column if not exists provider_eta_note text,
  add column if not exists provider_eta_updated_at timestamptz;

-- ----------------------------------------------------------------------------
-- 3. Authoritative Provider Dashboard, Ranked Opportunity Feed & Lifecycle RPCs
-- ----------------------------------------------------------------------------
create or replace function public.get_provider_dashboard_summary()
returns jsonb
language plpgsql
stable
security definer
set search_path = public
as $$
declare
  v_caller uuid := auth.uid();
  v_prov public.service_providers%rowtype;
  v_today_karachi date := (now() at time zone 'Asia/Karachi')::date;
  v_today_assigned int := 0;
  v_upcoming_scheduled int := 0;
  v_active_assigned int := 0;
  v_awaiting_conf int := 0;
  v_completed_count int := 0;
  v_completed_agreed_rs bigint := 0;
  v_awaiting_value_rs bigint := 0;
  v_active_pipeline_rs bigint := 0;
  v_pending_offers int := 0;
  v_accepted_offers int := 0;
  v_rejected_offers int := 0;
  v_eligible_count int := 0;
  v_no_job_reasons text[] := array[]::text[];
  v_status text;
  v_is_approved boolean := false;
begin
  if v_caller is null then
    raise exception 'Authentication required';
  end if;

  select * into v_prov
  from public.service_providers
  where id = v_caller;

  if not found then
    return jsonb_build_object(
      'has_provider_profile', false,
      'verification_status', 'unregistered',
      'is_approved', false,
      'is_online', false,
      'no_jobs_reasons', jsonb_build_array('provider_profile_incomplete'),
      'earnings', jsonb_build_object(
        'completed_agreed_value_rs', 0,
        'awaiting_confirmation_value_rs', 0,
        'active_pipeline_value_rs', 0,
        'recorded_in_app_payments_rs', 0,
        'payment_status_summary', 'agreed_value_only_no_inapp_settlement_ledger'
      )
    );
  end if;

  v_status := lower(coalesce(v_prov.status, 'pending'));
  v_is_approved := v_status in ('approved', 'active');

  select
    count(*) filter (
      where lower(coalesce(status, '')) in ('accepted', 'on_the_way', 'arrived', 'in_progress')
        and coalesce(requested_date, (created_at at time zone 'Asia/Karachi')::date) = v_today_karachi
    )::int,
    count(*) filter (
      where lower(coalesce(status, '')) in ('accepted', 'on_the_way', 'arrived', 'in_progress')
        and requested_date > v_today_karachi
    )::int,
    count(*) filter (
      where lower(coalesce(status, '')) in ('accepted', 'on_the_way', 'arrived', 'in_progress')
    )::int,
    count(*) filter (where lower(coalesce(status, '')) = 'awaiting_customer_confirmation')::int,
    count(*) filter (where lower(coalesce(status, '')) = 'completed')::int,
    coalesce(sum(coalesce(agreed_price_rs, 0)) filter (where lower(coalesce(status, '')) = 'completed'), 0)::bigint,
    coalesce(sum(coalesce(agreed_price_rs, 0)) filter (where lower(coalesce(status, '')) = 'awaiting_customer_confirmation'), 0)::bigint,
    coalesce(sum(coalesce(agreed_price_rs, 0)) filter (where lower(coalesce(status, '')) in ('accepted', 'on_the_way', 'arrived', 'in_progress')), 0)::bigint
  into
    v_today_assigned,
    v_upcoming_scheduled,
    v_active_assigned,
    v_awaiting_conf,
    v_completed_count,
    v_completed_agreed_rs,
    v_awaiting_value_rs,
    v_active_pipeline_rs
  from public.jobs
  where provider_id = v_caller;

  select
    count(*) filter (where lower(coalesce(status, '')) = 'pending')::int,
    count(*) filter (where lower(coalesce(status, '')) = 'accepted')::int,
    count(*) filter (where lower(coalesce(status, '')) in ('rejected', 'declined'))::int
  into v_pending_offers, v_accepted_offers, v_rejected_offers
  from public.job_offers
  where provider_id = v_caller;

  if not v_is_approved then
    if v_status = 'rejected' then
      v_no_job_reasons := array_append(v_no_job_reasons, 'application_rejected');
    elsif v_status = 'suspended' then
      v_no_job_reasons := array_append(v_no_job_reasons, 'account_suspended');
    else
      v_no_job_reasons := array_append(v_no_job_reasons, 'verification_pending_admin_review');
    end if;
  else
    if not coalesce(v_prov.is_online, false) then
      v_no_job_reasons := array_append(v_no_job_reasons, 'provider_offline');
    end if;
    if v_prov.last_lat is null or v_prov.last_lng is null or v_prov.location_updated_at is null or v_prov.location_updated_at < now() - interval '6 hours' then
      v_no_job_reasons := array_append(v_no_job_reasons, 'gps_missing_or_stale');
    end if;
    if coalesce(array_length(v_prov.service_categories, 1), 0) = 0 then
      v_no_job_reasons := array_append(v_no_job_reasons, 'no_service_categories_configured');
    end if;

    select count(*)::int into v_eligible_count
    from public.get_eligible_jobs_for_provider(null);

    if v_eligible_count = 0 and coalesce(array_length(v_no_job_reasons, 1), 0) = 0 then
      if v_active_assigned > 0 then
        v_no_job_reasons := array_append(v_no_job_reasons, 'active_job_schedule_conflict_or_no_open_jobs');
      else
        v_no_job_reasons := array_append(v_no_job_reasons, 'no_open_matching_requests_in_radius');
      end if;
    end if;
  end if;

  return jsonb_build_object(
    'has_provider_profile', true,
    'provider_id', v_prov.id,
    'full_name', v_prov.full_name,
    'verification_status', v_status,
    'is_approved', v_is_approved,
    'rejection_reason', case when v_status in ('rejected', 'suspended') then v_prov.rejection_reason else null end,
    'is_online', coalesce(v_prov.is_online, false),
    'availability_window', coalesce(v_prov.availability_window, 'all_day'),
    'service_radius_km', coalesce(v_prov.service_radius_km, 10),
    'categories', coalesce(to_jsonb(v_prov.service_categories), '[]'::jsonb),
    'city_area', v_prov.city_area,
    'years_of_experience', v_prov.years_of_experience,
    'payout_method', coalesce(v_prov.payout_method, 'Cash'),
    'has_gps_fix', (v_prov.last_lat is not null and v_prov.last_lng is not null and v_prov.location_updated_at >= now() - interval '6 hours'),
    'location_updated_at', v_prov.location_updated_at,
    'avg_rating', round(coalesce(v_prov.avg_rating, 0)::numeric, 2),
    'rating_count', coalesce(v_prov.rating_count, 0),
    'onboarding_checklist', jsonb_build_object(
      'has_profile_photo', nullif(trim(coalesce(v_prov.profile_photo_url, '')), '') is not null,
      'has_cnic_number', nullif(trim(coalesce(v_prov.cnic_number, '')), '') is not null,
      'has_cnic_front', nullif(trim(coalesce(v_prov.cnic_front_url, '')), '') is not null,
      'has_cnic_back', nullif(trim(coalesce(v_prov.cnic_back_url, '')), '') is not null,
      'has_home_address', nullif(trim(coalesce(v_prov.home_address, '')), '') is not null,
      'has_categories', coalesce(array_length(v_prov.service_categories, 1), 0) > 0,
      'has_payout_method', nullif(trim(coalesce(v_prov.payout_method, '')), '') is not null
    ),
    'schedule', jsonb_build_object(
      'today_assigned_count', v_today_assigned,
      'upcoming_scheduled_count', v_upcoming_scheduled,
      'active_assigned_count', v_active_assigned,
      'awaiting_confirmation_count', v_awaiting_conf,
      'completed_count', v_completed_count,
      'eligible_opportunities_count', v_eligible_count
    ),
    'offers', jsonb_build_object(
      'pending_count', v_pending_offers,
      'accepted_count', v_accepted_offers,
      'rejected_or_declined_count', v_rejected_offers
    ),
    'earnings', jsonb_build_object(
      'completed_agreed_value_rs', v_completed_agreed_rs,
      'awaiting_confirmation_value_rs', v_awaiting_value_rs,
      'active_pipeline_value_rs', v_active_pipeline_rs,
      'recorded_in_app_payments_rs', 0,
      'payment_status_summary', 'agreed_value_only_no_inapp_settlement_ledger'
    ),
    'no_jobs_reasons', to_jsonb(v_no_job_reasons)
  );
end;
$$;

revoke all on function public.get_provider_dashboard_summary() from public, anon;
grant execute on function public.get_provider_dashboard_summary() to authenticated, service_role;

-- Deterministic personalized opportunity feed (zero LLM calls, inherits get_eligible_jobs_for_provider PII & eligibility gates)
create or replace function public.get_provider_ranked_opportunities(
  p_category text default null,
  p_filter text default 'all'
)
returns table (
  id uuid,
  category text,
  category_id text,
  service_title text,
  description text,
  city_area text,
  budget_rs int,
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
  prior_service_context text,
  created_at timestamptz,
  distance_km double precision,
  proximity_source text,
  match_score numeric,
  match_reason text,
  has_my_offer boolean,
  my_offer_id uuid,
  my_offer_price_rs int,
  my_offer_status text
)
language plpgsql
stable
security definer
set search_path = public
as $$
declare
  v_caller uuid := auth.uid();
  v_filter text := lower(coalesce(nullif(trim(p_filter), ''), 'all'));
  v_today date := (now() at time zone 'Asia/Karachi')::date;
  v_tomorrow date := ((now() at time zone 'Asia/Karachi')::date + 1);
  v_prov public.service_providers%rowtype;
begin
  if v_caller is null then
    raise exception 'Authentication required';
  end if;

  select * into v_prov from public.service_providers sp where sp.id = v_caller;

  return query
  with base as (
    select
      e.*,
      o.id as existing_offer_id,
      coalesce(o.counter_price_rs, o.offer_price_rs) as existing_offer_price,
      o.status as existing_offer_status,
      round((
        (case when e.distance_km is not null then greatest(0.0, 45.0 - least(e.distance_km, 40.0) * 1.1) else 15.0 end) +
        (case when coalesce(e.budget_rs, 0) > 0 then 20.0 else 5.0 end) +
        (case when lower(coalesce(e.urgency, '')) = 'urgent' then 15.0 when e.requested_date = v_today then 12.0 else 6.0 end) +
        (case when lower(coalesce(e.preferred_time_window, '')) = lower(coalesce(v_prov.availability_window, 'all_day'))
               or lower(coalesce(v_prov.availability_window, 'all_day')) in ('all_day', 'flexible') then 12.0 else 3.0 end) +
        (case when lower(coalesce(e.booking_type, '')) = 'instant' then 8.0 else 4.0 end)
      )::numeric, 2) as calc_score
    from public.get_eligible_jobs_for_provider(p_category) e
    left join public.job_offers o
      on o.job_id = e.id and o.provider_id = v_caller
  )
  select
    b.id,
    b.category,
    b.category_id,
    b.service_title,
    b.description,
    b.city_area,
    b.budget_rs,
    b.booking_type,
    b.diagnostic_fee_rs,
    b.urgency,
    b.preferred_schedule,
    b.requested_date,
    b.preferred_time_window,
    b.schedule_flexibility,
    b.asset_name,
    b.dispatch_mode,
    b.is_safety_sensitive,
    b.prior_service_context,
    b.created_at,
    b.distance_km,
    b.proximity_source,
    b.calc_score as match_score,
    trim(both ' · ' from concat_ws(' · ',
      case when b.distance_km is not null then round(b.distance_km::numeric, 1)::text || ' km straight-line' else nullif(b.city_area, '') end,
      case when coalesce(b.budget_rs, 0) > 0 then 'Budget Rs ' || b.budget_rs::text else null end,
      case when b.requested_date = v_today then 'Today'
           when b.requested_date = v_tomorrow then 'Tomorrow'
           when b.preferred_schedule is not null then b.preferred_schedule
           else null end,
      case when lower(coalesce(b.urgency, '')) = 'urgent' then 'Urgent' else null end
    )) as match_reason,
    (b.existing_offer_id is not null) as has_my_offer,
    b.existing_offer_id as my_offer_id,
    b.existing_offer_price as my_offer_price_rs,
    b.existing_offer_status as my_offer_status
  from base b
  where (
    v_filter = 'all'
    or (v_filter = 'nearest' and b.distance_km is not null)
    or (v_filter = 'today' and coalesce(b.requested_date, v_today) = v_today)
    or (v_filter = 'tomorrow' and b.requested_date = v_tomorrow)
    or (v_filter = 'urgent' and lower(coalesce(b.urgency, '')) = 'urgent')
  )
  order by
    case when v_filter = 'nearest' then coalesce(b.distance_km, 9999.0) else 0.0 end asc,
    b.calc_score desc,
    b.created_at desc;
end;
$$;

revoke all on function public.get_provider_ranked_opportunities(text, text) from public, anon;
grant execute on function public.get_provider_ranked_opportunities(text, text) to authenticated, service_role;

-- Atomic provider lifecycle transition (never bypasses customer confirmation or diagnostic quote approval)
create or replace function public.advance_provider_job_status_atomic(
  p_job_id uuid,
  p_next_status text,
  p_eta_note text default null
)
returns jsonb
language plpgsql
security definer
set search_path = public
as $$
declare
  v_caller uuid := auth.uid();
  v_job public.jobs%rowtype;
  v_prov public.service_providers%rowtype;
  v_curr text;
  v_next text := lower(trim(coalesce(p_next_status, '')));
  v_note text := nullif(trim(coalesce(p_eta_note, '')), '');
begin
  if v_caller is null then
    raise exception 'Authentication required';
  end if;

  select * into v_prov from public.service_providers sp where sp.id = v_caller;
  if not found or lower(coalesce(v_prov.status, '')) not in ('approved', 'active') then
    raise exception 'Only approved providers can update assigned job status';
  end if;

  select * into v_job from public.jobs where id = p_job_id for update;
  if not found or v_job.provider_id is distinct from v_caller then
    raise exception 'You are not assigned to this booking';
  end if;

  v_curr := lower(coalesce(v_job.status, ''));

  if v_next not in ('on_the_way', 'arrived', 'in_progress', 'awaiting_customer_confirmation') then
    raise exception 'Unsupported provider status transition target: %', v_next;
  end if;

  if (v_curr = 'accepted' and v_next <> 'on_the_way')
     or (v_curr = 'on_the_way' and v_next <> 'arrived')
     or (v_curr = 'arrived' and v_next <> 'in_progress')
     or (v_curr = 'in_progress' and v_next <> 'awaiting_customer_confirmation')
     or v_curr not in ('accepted', 'on_the_way', 'arrived', 'in_progress') then
    raise exception 'Cannot transition booking from % to %', v_curr, v_next;
  end if;

  if v_next = 'in_progress' and lower(coalesce(v_job.booking_type, '')) = 'diagnostic' then
    if coalesce(v_job.quoted_repair_price_rs, 0) <= 0 or v_job.quote_approved_at is null then
      raise exception 'Customer approval of your repair quote is required before starting repair work';
    end if;
  end if;

  update public.jobs
  set status = v_next,
      status_updated_at = now(),
      provider_eta_note = coalesce(left(v_note, 140), provider_eta_note),
      provider_eta_updated_at = case when v_note is not null then now() else provider_eta_updated_at end
  where id = p_job_id;

  return jsonb_build_object(
    'job_id', p_job_id,
    'previous_status', v_curr,
    'status', v_next,
    'provider_eta_note', coalesce(left(v_note, 140), v_job.provider_eta_note),
    'service_title', v_job.service_title
  );
end;
$$;

revoke all on function public.advance_provider_job_status_atomic(uuid, text, text) from public, anon;
grant execute on function public.advance_provider_job_status_atomic(uuid, text, text) to authenticated, service_role;

create or replace function public.update_provider_eta_note_atomic(
  p_job_id uuid,
  p_eta_note text
)
returns jsonb
language plpgsql
security definer
set search_path = public
as $$
declare
  v_caller uuid := auth.uid();
  v_job public.jobs%rowtype;
  v_note text := nullif(trim(coalesce(p_eta_note, '')), '');
begin
  if v_caller is null then
    raise exception 'Authentication required';
  end if;
  if v_note is null then
    raise exception 'Arrival estimate note cannot be empty';
  end if;

  select * into v_job from public.jobs where id = p_job_id for update;
  if not found or v_job.provider_id is distinct from v_caller then
    raise exception 'You are not assigned to this booking';
  end if;
  if lower(coalesce(v_job.status, '')) not in ('accepted', 'on_the_way') then
    raise exception 'Arrival estimate can only be updated while heading to or preparing for an assigned booking';
  end if;

  update public.jobs
  set provider_eta_note = left(v_note, 140),
      provider_eta_updated_at = now()
  where id = p_job_id;

  return jsonb_build_object(
    'job_id', p_job_id,
    'provider_eta_note', left(v_note, 140),
    'updated_at', now()
  );
end;
$$;

revoke all on function public.update_provider_eta_note_atomic(uuid, text) from public, anon;
grant execute on function public.update_provider_eta_note_atomic(uuid, text) to authenticated, service_role;

-- ----------------------------------------------------------------------------
-- 4. Admin Ops HQ Controls & Extended Telemetry (Provider Copilot + Scheduler)
-- ----------------------------------------------------------------------------
create or replace function public.admin_set_provider_copilot_config(
  p_copilot_enabled boolean default null,
  p_copilot_actions_enabled boolean default null,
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
begin
  v_admin := public.require_active_admin(array['super_admin', 'admin']);

  insert into public.ai_orchestration_config (id) values ('default')
  on conflict (id) do nothing;

  select * into v_before from public.ai_orchestration_config where id = 'default' for update;

  update public.ai_orchestration_config
  set provider_copilot_enabled = coalesce(p_copilot_enabled, provider_copilot_enabled),
      provider_copilot_actions_enabled = coalesce(p_copilot_actions_enabled, provider_copilot_actions_enabled),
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
    'provider_copilot.config.update',
    'ai_orchestration_config',
    'default',
    coalesce(nullif(trim(coalesce(p_reason, '')), ''), 'Updated Provider Copilot operational controls'),
    jsonb_build_object(
      'previous_copilot_enabled', v_before.provider_copilot_enabled,
      'new_copilot_enabled', v_after.provider_copilot_enabled,
      'previous_copilot_actions_enabled', v_before.provider_copilot_actions_enabled,
      'new_copilot_actions_enabled', v_after.provider_copilot_actions_enabled
    )
  );

  return v_after;
end;
$$;

revoke all on function public.admin_set_provider_copilot_config(boolean, boolean, text) from public, anon;
grant execute on function public.admin_set_provider_copilot_config(boolean, boolean, text) to authenticated, service_role;

-- Update admin_get_marketplace_intelligence() to include Scheduler + Provider Copilot governance metrics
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
  v_pg_cron_installed boolean := false;
  v_cron_active boolean := false;
  v_cron_schedule text := null;
  v_last_sched record;
  v_sched_expired_7d int := 0;
  v_sched_escalated_7d int := 0;
  v_sched_failures_7d int := 0;
  v_recent_sched_runs jsonb := '[]'::jsonb;
  v_copilot_stats record;
  v_copilot_convs_7d int := 0;
  v_copilot_actions jsonb := '{}'::jsonb;
  v_prov_offers_7d int := 0;
  v_prov_completed_7d int := 0;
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

  -- Scheduler status & runs
  select exists (select 1 from pg_extension where extname = 'pg_cron') into v_pg_cron_installed;
  if v_pg_cron_installed then
    begin
      select active, schedule into v_cron_active, v_cron_schedule
      from cron.job
      where jobname = 'homease-marketplace-reconcile'
      limit 1;
    exception when others then
      v_cron_active := false;
      v_cron_schedule := null;
    end;
  end if;

  select status, started_at, finished_at, error_message, duration_ms
  into v_last_sched
  from public.marketplace_scheduler_runs
  order by started_at desc
  limit 1;

  select
    coalesce(sum(expired_policies_count), 0)::int,
    coalesce(sum(escalated_jobs_count), 0)::int,
    count(*) filter (where status in ('failed', 'partial'))::int
  into v_sched_expired_7d, v_sched_escalated_7d, v_sched_failures_7d
  from public.marketplace_scheduler_runs
  where started_at >= (now() - interval '7 days');

  select coalesce(jsonb_agg(row_data), '[]'::jsonb)
  into v_recent_sched_runs
  from (
    select jsonb_build_object(
      'id', r.id,
      'trigger_source', r.trigger_source,
      'status', r.status,
      'expired_policies_count', r.expired_policies_count,
      'executed_policies_count', r.executed_policies_count,
      'escalated_jobs_count', r.escalated_jobs_count,
      'retried_notifications_count', r.retried_notifications_count,
      'http_dispatched', r.http_dispatched,
      'error_message', r.error_message,
      'duration_ms', r.duration_ms,
      'started_at', r.started_at,
      'finished_at', r.finished_at
    ) as row_data
    from public.marketplace_scheduler_runs r
    order by r.started_at desc
    limit 12
  ) sub;

  -- Provider Copilot usage & governance metrics
  select count(*)::int into v_copilot_convs_7d
  from public.ai_conversations
  where assistant_role = 'provider'
    and updated_at >= (now() - interval '7 days');

  select
    count(*) filter (where outcome in ('success', 'clarification', 'confirmation_required'))::int as turns_ok_7d,
    count(*) filter (where outcome in ('failed', 'timeout', 'blocked_auth', 'injection_blocked'))::int as failures_7d,
    count(*) filter (where confirmation_required = true)::int as confirm_req_7d,
    count(*) filter (where action_level = 3 and outcome = 'success')::int as level3_exec_7d
  into v_copilot_stats
  from public.ai_execution_logs
  where assistant_role = 'provider'
    and created_at >= (now() - interval '7 days');

  select coalesce(jsonb_object_agg(action_name, cnt), '{}'::jsonb)
  into v_copilot_actions
  from (
    select coalesce(action_name, 'conversation') as action_name, count(*) as cnt
    from public.ai_execution_logs
    where assistant_role = 'provider'
      and created_at >= (now() - interval '7 days')
    group by 1
  ) sub;

  select count(*)::int into v_prov_offers_7d
  from public.job_offers
  where created_at >= (now() - interval '7 days');

  select count(*)::int into v_prov_completed_7d
  from public.jobs
  where lower(coalesce(status, '')) = 'completed'
    and status_updated_at >= (now() - interval '7 days');

  return jsonb_build_object(
    'config', jsonb_build_object(
      'smart_booking_enabled', coalesce(v_cfg.smart_booking_enabled, true),
      'provider_copilot_enabled', coalesce(v_cfg.provider_copilot_enabled, true),
      'provider_copilot_actions_enabled', coalesce(v_cfg.provider_copilot_actions_enabled, true),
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
    'recent_evaluations', v_recent_evals,
    'scheduler', jsonb_build_object(
      'pg_cron_installed', v_pg_cron_installed,
      'cron_active', coalesce(v_cron_active, false),
      'cron_schedule', v_cron_schedule,
      'last_run_at', v_last_sched.started_at,
      'last_finished_at', v_last_sched.finished_at,
      'last_status', v_last_sched.status,
      'last_error', v_last_sched.error_message,
      'last_duration_ms', v_last_sched.duration_ms,
      'expired_policies_7d', v_sched_expired_7d,
      'escalated_jobs_7d', v_sched_escalated_7d,
      'failures_7d', v_sched_failures_7d,
      'recent_runs', v_recent_sched_runs
    ),
    'provider_copilot', jsonb_build_object(
      'enabled', coalesce(v_cfg.provider_copilot_enabled, true),
      'actions_enabled', coalesce(v_cfg.provider_copilot_actions_enabled, true),
      'conversations_7d', v_copilot_convs_7d,
      'turns_ok_7d', coalesce(v_copilot_stats.turns_ok_7d, 0),
      'failures_7d', coalesce(v_copilot_stats.failures_7d, 0),
      'confirmation_required_7d', coalesce(v_copilot_stats.confirm_req_7d, 0),
      'level3_executed_7d', coalesce(v_copilot_stats.level3_exec_7d, 0),
      'action_counts_7d', v_copilot_actions,
      'provider_offers_7d', v_prov_offers_7d,
      'provider_completed_7d', v_prov_completed_7d
    )
  );
end;
$$;

revoke all on function public.admin_get_marketplace_intelligence() from public, anon;
grant execute on function public.admin_get_marketplace_intelligence() to authenticated, service_role;

-- Update admin_get_system_health() to surface provider_copilot flags as well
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
  v_last_sched_at timestamptz := null;
  v_last_sched_status text := null;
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

  select started_at, status into v_last_sched_at, v_last_sched_status
  from public.marketplace_scheduler_runs
  order by started_at desc
  limit 1;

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
      'provider_copilot_enabled', coalesce(v_cfg.provider_copilot_enabled, true),
      'provider_copilot_actions_enabled', coalesce(v_cfg.provider_copilot_actions_enabled, true),
      'monthly_cost_cents', round(coalesce(v_monthly.estimated_cost_cents, 0)::numeric, 2),
      'monthly_budget_cents', coalesce(v_cfg.monthly_budget_cents, 500),
      'monthly_requests', coalesce(v_monthly.requests_count, 0),
      'monthly_request_limit', coalesce(v_cfg.monthly_request_limit, 8000),
      'requests_ok_7d', coalesce(v_exec_stats.ok_7d, 0),
      'requests_failed_7d', coalesce(v_exec_stats.fail_7d, 0),
      'requests_quota_blocked_7d', coalesce(v_exec_stats.quota_7d, 0),
      'requests_kill_blocked_7d', coalesce(v_exec_stats.kill_7d, 0),
      'confirmation_required_7d', coalesce(v_exec_stats.confirm_req_7d, 0),
      'auto_permitted_7d', coalesce(v_exec_stats.auto_ok_7d, 0),
      'level3_executed_7d', coalesce(v_exec_stats.level3_exec_7d, 0),
      'action_counts_7d', v_outcomes
    ),
    'scheduler_summary', jsonb_build_object(
      'last_run_at', v_last_sched_at,
      'last_status', v_last_sched_status
    ),
    'active_theme', v_active_theme
  );
end;
$$;

revoke all on function public.admin_get_system_health() from public, anon;
grant execute on function public.admin_get_system_health() to authenticated, service_role;
