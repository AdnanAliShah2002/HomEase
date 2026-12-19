-- ============================================================================
-- HomEase — Phase 3: Orchestration & Persistent Home Memory (Non-Destructive)
-- Migration: 20261219_phase3_orchestration_memory.sql
--
-- Goals:
--   1. Preserve all historical jobs while supporting urgency, preferred schedule,
--      and optional named household asset linking (e.g. "Bedroom AC", "Kitchen Fridge")
--   2. Allow customers to link/rename an asset on their own bookings via secure RPC
--   3. Update app_themes active palette cleanly to Restrained Botanical Editorial
-- ============================================================================

alter table public.jobs add column if not exists urgency text not null default 'standard';
alter table public.jobs add column if not exists preferred_schedule text;
alter table public.jobs add column if not exists asset_name text;

do $$
begin
  if not exists (
    select 1 from pg_constraint
    where conname = 'jobs_urgency_check' and conrelid = 'public.jobs'::regclass
  ) then
    alter table public.jobs
      add constraint jobs_urgency_check
      check (lower(urgency) in ('urgent', 'standard', 'flexible'));
  end if;
end $$;

-- Secure customer-only RPC to associate/update a household asset name on own service records
create or replace function public.update_job_asset_name(
  p_job_id uuid,
  p_asset_name text
)
returns boolean
language plpgsql
security definer
set search_path = public
as $$
declare
  v_caller uuid := auth.uid();
  v_clean text := left(trim(coalesce(p_asset_name, '')), 80);
begin
  if v_caller is null then
    raise exception 'Authentication required';
  end if;
  if p_job_id is null then
    raise exception 'Invalid job identifier';
  end if;

  update public.jobs
  set asset_name = nullif(v_clean, '')
  where id = p_job_id
    and customer_id = v_caller;

  return found;
end;
$$;

revoke all on function public.update_job_asset_name(uuid, text) from public, anon;
grant execute on function public.update_job_asset_name(uuid, text) to authenticated, service_role;

-- Update active editorial palette row non-destructively
update public.app_themes set is_active = false where is_active = true;
insert into public.app_themes (name, primary_color, accent_color, background_color, text_color, is_active)
values ('Botanical Editorial', '#183E34', '#5C7C6B', '#F5F6F1', '#141E1A', true);
