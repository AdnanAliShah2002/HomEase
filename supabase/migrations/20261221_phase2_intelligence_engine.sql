-- ============================================================================
-- HomEase — Phase 2: Intelligence Engine & Agentic Orchestration
-- Migration: 20261221_phase2_intelligence_engine.sql
--
-- Non-destructive, additive migration providing:
--   1. Operational AI configuration & kill switches (ai_orchestration_config)
--   2. Monthly AI spending & token budget accounting (ai_monthly_spend)
--   3. Customer-isolated multi-turn conversations & messages (ai_conversations, ai_messages)
--   4. Version-bound, hash-verified Level-3 action confirmations (ai_action_confirmations)
--   5. Redacted operational execution logs (ai_execution_logs)
--   6. Safe customer rescheduling RPC (reschedule_customer_booking_atomic)
--   7. Extended Admin telemetry & kill-switch RPCs (admin_get_system_health, admin_set_ai_orchestration_config)
-- ============================================================================

-- ----------------------------------------------------------------------------
-- 1. Operational AI Configuration & Global Monthly Budget
-- ----------------------------------------------------------------------------
create table if not exists public.ai_orchestration_config (
  id text primary key default 'default',
  ai_enabled boolean not null default true,
  actions_enabled boolean not null default true,
  per_user_daily_limit int not null default 30 check (per_user_daily_limit between 1 and 500),
  monthly_budget_cents int not null default 1500 check (monthly_budget_cents between 100 and 100000),
  monthly_request_limit int not null default 8000 check (monthly_request_limit between 10 and 500000),
  updated_by uuid,
  updated_at timestamptz not null default now()
);

insert into public.ai_orchestration_config (id, ai_enabled, actions_enabled, per_user_daily_limit, monthly_budget_cents, monthly_request_limit)
values ('default', true, true, 30, 1500, 8000)
on conflict (id) do nothing;

alter table public.ai_orchestration_config enable row level security;
-- Zero direct client policies; managed strictly by service_role / admin RPC.

create table if not exists public.ai_monthly_spend (
  month_key text primary key,
  requests_count int not null default 0 check (requests_count >= 0),
  successful_count int not null default 0 check (successful_count >= 0),
  failed_count int not null default 0 check (failed_count >= 0),
  rate_limited_count int not null default 0 check (rate_limited_count >= 0),
  input_tokens bigint not null default 0 check (input_tokens >= 0),
  output_tokens bigint not null default 0 check (output_tokens >= 0),
  estimated_cost_cents numeric(12,4) not null default 0 check (estimated_cost_cents >= 0),
  updated_at timestamptz not null default now()
);

alter table public.ai_monthly_spend enable row level security;
-- Zero direct client policies.

-- Atomic daily user + monthly budget check & reservation
create or replace function public.check_and_reserve_ai_budget(
  p_user_id uuid
)
returns table (
  allowed boolean,
  reason text,
  used_today int,
  daily_limit int,
  month_requests int,
  monthly_request_limit int,
  month_cost_cents numeric,
  monthly_budget_cents int,
  ai_enabled boolean,
  actions_enabled boolean
)
language plpgsql
security definer
set search_path = public
as $$
declare
  v_today date := (now() at time zone 'UTC')::date;
  v_month text := to_char(now() at time zone 'UTC', 'YYYY-MM');
  v_cfg public.ai_orchestration_config%rowtype;
  v_daily public.ai_intake_usage%rowtype;
  v_monthly public.ai_monthly_spend%rowtype;
begin
  select * into v_cfg
  from public.ai_orchestration_config
  where id = 'default';

  if not found then
    insert into public.ai_orchestration_config (id) values ('default')
    on conflict (id) do nothing;
    select * into v_cfg from public.ai_orchestration_config where id = 'default';
  end if;

  insert into public.ai_monthly_spend (month_key)
  values (v_month)
  on conflict (month_key) do nothing;

  select * into v_monthly
  from public.ai_monthly_spend
  where month_key = v_month
  for update;

  if p_user_id is null then
    return query select false, 'unauthenticated', 0, v_cfg.per_user_daily_limit,
      v_monthly.requests_count, v_cfg.monthly_request_limit, v_monthly.estimated_cost_cents,
      v_cfg.monthly_budget_cents, v_cfg.ai_enabled, v_cfg.actions_enabled;
    return;
  end if;

  insert into public.ai_intake_usage (user_id, usage_date, request_count, updated_at)
  values (p_user_id, v_today, 0, now())
  on conflict (user_id, usage_date) do nothing;

  select * into v_daily
  from public.ai_intake_usage
  where user_id = p_user_id and usage_date = v_today
  for update;

  if not v_cfg.ai_enabled then
    return query select false, 'ai_disabled', v_daily.request_count, v_cfg.per_user_daily_limit,
      v_monthly.requests_count, v_cfg.monthly_request_limit, v_monthly.estimated_cost_cents,
      v_cfg.monthly_budget_cents, v_cfg.ai_enabled, v_cfg.actions_enabled;
    return;
  end if;

  if v_monthly.estimated_cost_cents >= v_cfg.monthly_budget_cents
     or v_monthly.requests_count >= v_cfg.monthly_request_limit then
    update public.ai_monthly_spend
    set rate_limited_count = rate_limited_count + 1,
        updated_at = now()
    where month_key = v_month;

    return query select false, 'monthly_budget_exhausted', v_daily.request_count, v_cfg.per_user_daily_limit,
      v_monthly.requests_count, v_cfg.monthly_request_limit, v_monthly.estimated_cost_cents,
      v_cfg.monthly_budget_cents, v_cfg.ai_enabled, v_cfg.actions_enabled;
    return;
  end if;

  if v_daily.request_count >= v_cfg.per_user_daily_limit then
    update public.ai_monthly_spend
    set rate_limited_count = rate_limited_count + 1,
        updated_at = now()
    where month_key = v_month;

    return query select false, 'daily_user_limit', v_daily.request_count, v_cfg.per_user_daily_limit,
      v_monthly.requests_count, v_cfg.monthly_request_limit, v_monthly.estimated_cost_cents,
      v_cfg.monthly_budget_cents, v_cfg.ai_enabled, v_cfg.actions_enabled;
    return;
  end if;

  update public.ai_intake_usage
  set request_count = request_count + 1,
      updated_at = now()
  where user_id = p_user_id and usage_date = v_today
  returning * into v_daily;

  update public.ai_monthly_spend
  set requests_count = requests_count + 1,
      updated_at = now()
  where month_key = v_month
  returning * into v_monthly;

  return query select true, 'allowed', v_daily.request_count, v_cfg.per_user_daily_limit,
    v_monthly.requests_count, v_cfg.monthly_request_limit, v_monthly.estimated_cost_cents,
    v_cfg.monthly_budget_cents, v_cfg.ai_enabled, v_cfg.actions_enabled;
end;
$$;

revoke all on function public.check_and_reserve_ai_budget(uuid) from public, anon, authenticated;
grant execute on function public.check_and_reserve_ai_budget(uuid) to service_role;

create or replace function public.record_ai_usage_metrics(
  p_success boolean,
  p_input_tokens int default 0,
  p_output_tokens int default 0,
  p_cost_cents numeric default 0
)
returns void
language plpgsql
security definer
set search_path = public
as $$
declare
  v_month text := to_char(now() at time zone 'UTC', 'YYYY-MM');
begin
  insert into public.ai_monthly_spend (month_key)
  values (v_month)
  on conflict (month_key) do nothing;

  update public.ai_monthly_spend
  set successful_count = successful_count + case when p_success then 1 else 0 end,
      failed_count = failed_count + case when not p_success then 1 else 0 end,
      input_tokens = input_tokens + greatest(coalesce(p_input_tokens, 0), 0),
      output_tokens = output_tokens + greatest(coalesce(p_output_tokens, 0), 0),
      estimated_cost_cents = estimated_cost_cents + greatest(coalesce(p_cost_cents, 0), 0),
      updated_at = now()
  where month_key = v_month;
end;
$$;

revoke all on function public.record_ai_usage_metrics(boolean, int, int, numeric) from public, anon, authenticated;
grant execute on function public.record_ai_usage_metrics(boolean, int, int, numeric) to service_role;

-- ----------------------------------------------------------------------------
-- 2. Customer-Scoped Multi-Turn Conversations & Messages
-- ----------------------------------------------------------------------------
create table if not exists public.ai_conversations (
  id uuid primary key default gen_random_uuid(),
  customer_id uuid not null references auth.users(id) on delete cascade,
  title text not null default 'Concierge Session',
  active_draft jsonb not null default '{}'::jsonb,
  active_focus text not null default 'general',
  last_intent text,
  status text not null default 'active' check (status in ('active', 'archived')),
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now()
);

create index if not exists idx_ai_conversations_customer_updated
  on public.ai_conversations(customer_id, updated_at desc);

alter table public.ai_conversations enable row level security;

drop policy if exists "Customers manage own AI conversations" on public.ai_conversations;
create policy "Customers manage own AI conversations"
  on public.ai_conversations for all
  using (customer_id = auth.uid())
  with check (customer_id = auth.uid());

create table if not exists public.ai_messages (
  id uuid primary key default gen_random_uuid(),
  conversation_id uuid not null references public.ai_conversations(id) on delete cascade,
  customer_id uuid not null references auth.users(id) on delete cascade,
  role text not null check (role in ('user', 'assistant')),
  content text not null,
  structured_cards jsonb,
  idempotency_key text,
  created_at timestamptz not null default now()
);

create index if not exists idx_ai_messages_conv_created
  on public.ai_messages(conversation_id, created_at asc);

create unique index if not exists uq_ai_messages_conv_idemp
  on public.ai_messages(conversation_id, idempotency_key)
  where idempotency_key is not null;

alter table public.ai_messages enable row level security;

drop policy if exists "Customers view own AI messages" on public.ai_messages;
create policy "Customers view own AI messages"
  on public.ai_messages for select
  using (customer_id = auth.uid());

drop policy if exists "Customers insert own AI messages" on public.ai_messages;
create policy "Customers insert own AI messages"
  on public.ai_messages for insert
  with check (customer_id = auth.uid());

-- ----------------------------------------------------------------------------
-- 3. Level-3 Confirmation Contracts & Execution Logs
-- ----------------------------------------------------------------------------
create table if not exists public.ai_action_confirmations (
  id uuid primary key default gen_random_uuid(),
  conversation_id uuid not null references public.ai_conversations(id) on delete cascade,
  customer_id uuid not null references auth.users(id) on delete cascade,
  action_name text not null check (
    action_name in (
      'submit_service_request',
      'accept_job_offer',
      'approve_diagnostic_quote',
      'cancel_booking',
      'reschedule_booking'
    )
  ),
  payload jsonb not null,
  payload_hash text not null,
  target_job_id uuid,
  target_offer_id uuid,
  expected_version int,
  status text not null default 'pending' check (status in ('pending', 'executed', 'expired', 'superseded', 'failed')),
  idempotency_key text,
  result_summary jsonb,
  expires_at timestamptz not null,
  created_at timestamptz not null default now(),
  executed_at timestamptz
);

create index if not exists idx_ai_confirmations_customer_status
  on public.ai_action_confirmations(customer_id, status, expires_at desc);

create unique index if not exists uq_ai_confirmations_customer_idemp
  on public.ai_action_confirmations(customer_id, idempotency_key)
  where idempotency_key is not null;

alter table public.ai_action_confirmations enable row level security;

drop policy if exists "Customers read own AI confirmations" on public.ai_action_confirmations;
create policy "Customers read own AI confirmations"
  on public.ai_action_confirmations for select
  using (customer_id = auth.uid());
-- Zero client INSERT/UPDATE/DELETE policies: confirmation creation and execution run exclusively via authenticated backend orchestration.

create table if not exists public.ai_execution_logs (
  id uuid primary key default gen_random_uuid(),
  user_hash text not null,
  conversation_id uuid,
  intent text,
  language text,
  action_name text,
  action_level int check (action_level in (1, 2, 3)),
  outcome text not null check (
    outcome in (
      'success',
      'clarification',
      'confirmation_required',
      'blocked_quota',
      'blocked_kill_switch',
      'blocked_auth',
      'injection_blocked',
      'timeout',
      'failed'
    )
  ),
  confirmation_required boolean not null default false,
  latency_ms int not null default 0,
  input_tokens int not null default 0,
  output_tokens int not null default 0,
  estimated_cost_cents numeric(10,4) not null default 0,
  error_code text,
  created_at timestamptz not null default now()
);

create index if not exists idx_ai_execution_logs_created
  on public.ai_execution_logs(created_at desc);

alter table public.ai_execution_logs enable row level security;
-- Zero client policies: redacted operational telemetry read only in aggregate via admin_get_system_health().

-- ----------------------------------------------------------------------------
-- 4. Authorized Customer Reschedule RPC
-- ----------------------------------------------------------------------------
create or replace function public.reschedule_customer_booking_atomic(
  p_job_id uuid,
  p_requested_date date default null,
  p_preferred_time_window text default null,
  p_preferred_schedule text default null,
  p_schedule_flexibility text default 'same_day'
)
returns boolean
language plpgsql
security definer
set search_path = public
as $$
declare
  v_caller uuid := auth.uid();
  v_job public.jobs%rowtype;
  v_win text := lower(nullif(trim(coalesce(p_preferred_time_window, '')), ''));
  v_flex text := lower(nullif(trim(coalesce(p_schedule_flexibility, '')), ''));
begin
  if v_caller is null then
    raise exception 'Authentication required';
  end if;
  if p_job_id is null then
    raise exception 'Invalid job identifier';
  end if;

  if v_win is not null and v_win not in ('asap', 'morning', 'afternoon', 'evening', 'night', 'anytime') then
    raise exception 'Invalid preferred time window';
  end if;
  if v_flex is not null and v_flex not in ('strict', 'same_day', 'flexible') then
    v_flex := 'same_day';
  end if;

  select * into v_job
  from public.jobs
  where id = p_job_id
  for update;

  if not found or v_job.customer_id is distinct from v_caller then
    raise exception 'You can only reschedule your own bookings';
  end if;

  if lower(coalesce(v_job.status, '')) not in ('searching', 'accepted') then
    raise exception 'Bookings can only be rescheduled before arrival (current state: %)', v_job.status;
  end if;

  if p_requested_date is not null and p_requested_date < ((now() at time zone 'Asia/Karachi')::date) then
    raise exception 'Requested date cannot be in the past';
  end if;

  update public.jobs
  set requested_date = coalesce(p_requested_date, requested_date),
      preferred_time_window = coalesce(v_win, preferred_time_window),
      preferred_schedule = coalesce(nullif(trim(coalesce(p_preferred_schedule, '')), ''), preferred_schedule),
      schedule_flexibility = coalesce(v_flex, schedule_flexibility),
      status_updated_at = now()
  where id = p_job_id;

  return true;
end;
$$;

revoke all on function public.reschedule_customer_booking_atomic(uuid, date, text, text, text) from public, anon;
grant execute on function public.reschedule_customer_booking_atomic(uuid, date, text, text, text) to authenticated, service_role;

-- ----------------------------------------------------------------------------
-- 5. Admin Intelligence Monitoring & Operational Kill Switch
-- ----------------------------------------------------------------------------
create or replace function public.admin_set_ai_orchestration_config(
  p_ai_enabled boolean default null,
  p_actions_enabled boolean default null,
  p_per_user_daily_limit int default null,
  p_monthly_budget_cents int default null,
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
  v_reason text := nullif(trim(coalesce(p_reason, '')), '');
begin
  v_admin := public.require_active_admin(array['super_admin', 'admin']);

  insert into public.ai_orchestration_config (id) values ('default')
  on conflict (id) do nothing;

  select * into v_before from public.ai_orchestration_config where id = 'default' for update;

  update public.ai_orchestration_config
  set ai_enabled = coalesce(p_ai_enabled, ai_enabled),
      actions_enabled = coalesce(p_actions_enabled, actions_enabled),
      per_user_daily_limit = case
        when p_per_user_daily_limit is not null then least(greatest(p_per_user_daily_limit, 1), 500)
        else per_user_daily_limit
      end,
      monthly_budget_cents = case
        when p_monthly_budget_cents is not null then least(greatest(p_monthly_budget_cents, 100), 100000)
        else monthly_budget_cents
      end,
      updated_by = v_admin.id,
      updated_at = now()
  where id = 'default'
  returning * into v_after;

  insert into public.admin_audit_logs (
    actor_id, actor_email, actor_role, action, target_table, target_id, reason, metadata
  )
  values (
    v_admin.id,
    v_admin.email,
    v_admin.role,
    'ai.config.update',
    'ai_orchestration_config',
    'default',
    coalesce(v_reason, 'Updated AI operational controls'),
    jsonb_build_object(
      'previous_ai_enabled', v_before.ai_enabled,
      'new_ai_enabled', v_after.ai_enabled,
      'previous_actions_enabled', v_before.actions_enabled,
      'new_actions_enabled', v_after.actions_enabled,
      'per_user_daily_limit', v_after.per_user_daily_limit,
      'monthly_budget_cents', v_after.monthly_budget_cents
    )
  );

  return v_after;
end;
$$;

revoke all on function public.admin_set_ai_orchestration_config(boolean, boolean, int, int, text) from public, anon;
grant execute on function public.admin_set_ai_orchestration_config(boolean, boolean, int, int, text) to authenticated, service_role;

-- Extend admin_get_system_health() with aggregate AI intelligence telemetry (ZERO customer PII or transcripts)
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
      'monthly_cost_cents', round(coalesce(v_monthly.estimated_cost_cents, 0)::numeric, 2),
      'monthly_budget_cents', coalesce(v_cfg.monthly_budget_cents, 1500),
      'monthly_requests', coalesce(v_monthly.requests_count, 0),
      'monthly_request_limit', coalesce(v_cfg.monthly_request_limit, 8000),
      'successful_7d', coalesce(v_exec_stats.ok_7d, 0),
      'failed_7d', coalesce(v_exec_stats.fail_7d, 0),
      'rate_limited_7d', coalesce(v_exec_stats.quota_7d, 0),
      'kill_switched_7d', coalesce(v_exec_stats.kill_7d, 0),
      'confirmation_required_7d', coalesce(v_exec_stats.confirm_req_7d, 0),
      'auto_permitted_7d', coalesce(v_exec_stats.auto_ok_7d, 0),
      'level3_executed_7d', coalesce(v_exec_stats.level3_exec_7d, 0),
      'action_counts_7d', v_outcomes
    ),
    'active_theme', v_active_theme
  );
end;
$$;

revoke all on function public.admin_get_system_health() from public, anon;
grant execute on function public.admin_get_system_health() to authenticated, service_role;
