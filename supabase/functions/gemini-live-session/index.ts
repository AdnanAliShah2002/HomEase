import { serve } from "https://deno.land/std@0.168.0/http/server.ts"
import { createClient, SupabaseClient } from "https://esm.sh/@supabase/supabase-js@2"

const corsHeaders = {
  "Access-Control-Allow-Origin": "*",
  "Access-Control-Allow-Headers": "authorization, x-client-info, apikey, content-type",
}

const GEMINI_LIVE_MODEL = "models/gemini-live-1"
const KARACHI_TZ = "Asia/Karachi"
const CONFIRMATION_TTL_MS = 10 * 60 * 1000
const TOKEN_TTL_MS = 5 * 60 * 1000

const ALLOWED_VERTICALS = new Set(["plumbing", "electrical", "ac_repair", "appliance_repair"])
const ID_TO_VERTICAL: Record<string, string> = {
  plumbing: "Plumbing & Water",
  electrical: "Electrical & Power",
  ac_repair: "AC & Climate",
  appliance_repair: "Appliance Repair",
}
const ALLOWED_BOOKING_TYPES = new Set(["instant", "diagnostic", "custom_quote"])
const ALLOWED_DISPATCH_MODES = new Set(["compare_offers", "fastest_available"])
const ALLOWED_WINDOWS = new Set(["asap", "morning", "afternoon", "evening", "night", "anytime"])
const ALLOWED_URGENCY = new Set(["urgent", "standard", "flexible"])
const ALLOWED_FLEXIBILITY = new Set(["strict", "same_day", "flexible"])
const ALLOWED_HAZARDS = new Set([
  "none",
  "electrical_arcing_or_shock",
  "gas_or_burning_smell",
  "active_water_flooding",
])
const ALLOWED_RANK_STRATEGIES = new Set(["best_overall", "lowest_price", "highest_rated", "nearest", "prior_trusted"])
const ONBOARDING_FOCUS_CARDS = new Set(["identity", "location", "skills", "documents", "payout", "review"])
const ONBOARDING_DOC_TARGETS = new Set(["profile_photo", "cnic_front", "cnic_back", "business_photo", "none"])
const ONBOARDING_PAYOUT_METHODS = new Set(["Cash", "JazzCash", "EasyPaisa"])

const CUSTOMER_TOOL_LEVELS: Record<string, 1 | 2> = {
  get_service_catalog: 1,
  get_home_memory: 1,
  get_customer_bookings: 1,
  get_job_offers: 1,
  compare_job_offers: 1,
  get_smart_booking_status: 1,
  explain_booking_status: 1,
  check_prior_technician_availability: 1,
  update_service_draft: 2,
  confirm_draft_address: 2,
  prepare_booking_submission: 2,
  prepare_accept_offer: 2,
  prepare_approve_quote: 2,
  prepare_cancel_booking: 2,
  prepare_reschedule_booking: 2,
  prepare_smart_booking_policy: 2,
  prepare_budget_adjustment: 2,
  cancel_smart_booking_policy: 2,
}

const PROVIDER_ONBOARDING_TOOL_LEVELS: Record<string, 1 | 2> = {
  get_service_catalog: 1,
  update_provider_onboarding_draft: 2,
  request_location_pin: 2,
  request_document_capture: 2,
  prepare_provider_submission_review: 2,
}

interface DraftPlan {
  category_id?: string | null
  category_title?: string | null
  specific_problem?: string | null
  service_note?: string | null
  asset_name?: string | null
  booking_type?: string | null
  dispatch_mode?: string | null
  requested_date_iso?: string | null
  preferred_time_window?: string | null
  preferred_schedule_label?: string | null
  schedule_flexibility?: string | null
  urgency?: string | null
  explicit_budget_rs?: number | null
  diagnostic_fee_rs?: number | null
  city_area?: string | null
  full_address?: string | null
  lat?: number | null
  lng?: number | null
  address_confirmed?: boolean
  hazard_category?: string | null
  safety_notice?: string | null
  is_safety_sensitive?: boolean
  related_prior_job_id?: string | null
  prior_service_context?: string | null
  use_prior_context?: boolean
}

interface ProviderOnboardingDraft {
  full_name?: string | null
  has_cnic_number?: boolean
  has_date_of_birth?: boolean
  city_area?: string | null
  home_address?: string | null
  lat?: number | null
  lng?: number | null
  service_categories?: string[]
  years_of_experience?: number | null
  service_radius_km?: number | null
  business_name?: string | null
  bio?: string | null
  reference_name?: string | null
  payout_method?: string | null
  has_payout_account_number?: boolean
  focused_card?: string | null
  has_profile_photo?: boolean
  has_cnic_front?: boolean
  has_cnic_back?: boolean
  has_business_photo?: boolean
}

function jsonResp(body: Record<string, unknown>, status = 200): Response {
  return new Response(JSON.stringify(body), {
    status,
    headers: {
      ...corsHeaders,
      "Content-Type": "application/json",
      "Cache-Control": "no-store",
    },
  })
}

function getKarachiClock(): { todayIso: string; currentTime: string; weekday: string } {
  const now = new Date()
  const todayIso = new Intl.DateTimeFormat("en-CA", {
    timeZone: KARACHI_TZ,
    year: "numeric",
    month: "2-digit",
    day: "2-digit",
  }).format(now)
  const currentTime = new Intl.DateTimeFormat("en-GB", {
    timeZone: KARACHI_TZ,
    hour: "2-digit",
    minute: "2-digit",
    hour12: false,
  }).format(now)
  const weekday = new Intl.DateTimeFormat("en-US", {
    timeZone: KARACHI_TZ,
    weekday: "long",
  }).format(now)
  return { todayIso, currentTime, weekday }
}

function sanitizeUntrustedText(raw: unknown, maxLen = 200): string {
  if (typeof raw !== "string") return ""
  return raw
    .replace(/[\u0000-\u001F\u007F]/g, " ")
    .replace(/<\/?(?:system|assistant|tool_use|tool_result|instructions?)>/gi, "")
    .replace(/\s+/g, " ")
    .trim()
    .slice(0, maxLen)
}

function getVettedHazardNotice(hazard: string, lang: string): string | null {
  const isUrdu = lang === "ur"
  switch (hazard) {
    case "electrical_arcing_or_shock":
      return isUrdu
        ? "احتیاط: ہوم ایز ہنگامی سروس نہیں ہے۔ چنگاری یا کرنٹ کی صورت میں متعلقہ آلے سے دور رہیں، اور محفوظ فاصلے سے بریکر بند کریں۔ آگ یا شدید خطرے میں فوراً 1122 پر کال کریں۔"
        : "Safety guidance: HomEase schedules repairs and is not an emergency service. Stay clear of live sparking outlets; if safely reachable from a distance, switch off that breaker. For active fire or danger, call 1122 immediately."
    case "gas_or_burning_smell":
      return isUrdu
        ? "احتیاط: ہوم ایز ہنگامی سروس نہیں ہے۔ گیس یا جلنے کی بو آئے تو سوئچ مت دبائیں، کھڑکیاں کھولیں، محفوظ ہو تو مین گیس والو بند کریں اور عمارت سے باہر نکل کر 1122 سے رابطہ کریں۔"
        : "Safety guidance: HomEase schedules repairs and is not an emergency service. Do not touch electrical switches near a gas leak; ventilate, evacuate, and call 1122 or your gas emergency helpline."
    case "active_water_flooding":
      return isUrdu
        ? "احتیاط: ہوم ایز ہنگامی سروس نہیں ہے۔ اگر پانی تیزی سے بہہ رہا ہو تو محفوظ ہونے پر مقامی اسٹاپ والو بند کریں اور گیلی جگہ کے قریب برقی سوئچز سے دور رہیں۔"
        : "Safety guidance: HomEase schedules repairs and is not an emergency service. Keep wet electrical switches untouched and close the local water stop valve if safely reachable."
    default:
      return null
  }
}

function canonicalJsonString(value: unknown): string {
  if (value === null || typeof value !== "object") {
    return JSON.stringify(value)
  }
  if (Array.isArray(value)) {
    return `[${value.map((item) => canonicalJsonString(item)).join(",")}]`
  }
  const obj = value as Record<string, unknown>
  const keys = Object.keys(obj).sort()
  return `{${keys.map((k) => `${JSON.stringify(k)}:${canonicalJsonString(obj[k])}`).join(",")}}`
}

async function sha256Hex(value: unknown): Promise<string> {
  const canonical = canonicalJsonString(value)
  const data = new TextEncoder().encode(canonical)
  const hashBuffer = await crypto.subtle.digest("SHA-256", data)
  return Array.from(new Uint8Array(hashBuffer))
    .map((b) => b.toString(16).padStart(2, "0"))
    .join("")
}

function validateKarachiDate(iso: unknown, todayIso: string): string | null {
  if (typeof iso !== "string") return null
  const clean = iso.trim()
  if (!/^\d{4}-\d{2}-\d{2}$/.test(clean)) return null
  if (clean < todayIso) return null
  const parsed = new Date(`${clean}T00:00:00+05:00`)
  if (Number.isNaN(parsed.getTime())) return null
  const maxAhead = new Date(`${todayIso}T00:00:00+05:00`)
  maxAhead.setDate(maxAhead.getDate() + 90)
  if (parsed > maxAhead) return null
  return clean
}

function formatScheduleLabel(dateIso: string | null | undefined, window: string | null | undefined): string | null {
  const parts: string[] = []
  if (dateIso) {
    const parsed = new Date(`${dateIso}T12:00:00+05:00`)
    if (!Number.isNaN(parsed.getTime())) {
      parts.push(
        new Intl.DateTimeFormat("en-US", {
          timeZone: KARACHI_TZ,
          weekday: "short",
          month: "short",
          day: "numeric",
        }).format(parsed),
      )
    } else {
      parts.push(dateIso)
    }
  }
  if (window && ALLOWED_WINDOWS.has(window)) {
    parts.push(window === "asap" ? "ASAP" : window.charAt(0).toUpperCase() + window.slice(1))
  }
  return parts.length > 0 ? parts.join(", ") : null
}

async function logExecution(
  supabaseAdmin: SupabaseClient,
  entry: {
    userId: string
    assistantRole?: "customer" | "provider"
    conversationId?: string | null
    actionName?: string | null
    actionLevel?: 1 | 2 | 3 | null
    outcome: string
    latencyMs?: number
    errorCode?: string | null
  },
) {
  const userHash = (await sha256Hex(entry.userId)).slice(0, 16)
  await supabaseAdmin.from("ai_execution_logs").insert({
    user_hash: userHash,
    assistant_role: entry.assistantRole ?? "customer",
    conversation_id: entry.conversationId ?? null,
    action_name: entry.actionName ?? null,
    action_level: entry.actionLevel ?? null,
    outcome: entry.outcome,
    confirmation_required: false,
    latency_ms: Math.max(0, Math.round(entry.latencyMs ?? 0)),
    input_tokens: 0,
    output_tokens: 0,
    estimated_cost_cents: 0,
    error_code: entry.errorCode ?? null,
  })
}

async function loadFailClosedAiConfig(supabaseAdmin: SupabaseClient) {
  try {
    const { data, error } = await supabaseAdmin
      .from("ai_orchestration_config")
      .select("ai_enabled, actions_enabled, smart_booking_enabled")
      .eq("id", "default")
      .maybeSingle()
    if (error || !data) {
      return { available: false, ai_enabled: false, actions_enabled: false, smart_booking_enabled: false }
    }
    return {
      available: true,
      ai_enabled: data.ai_enabled === true,
      actions_enabled: data.actions_enabled === true,
      smart_booking_enabled: data.smart_booking_enabled === true,
    }
  } catch {
    return { available: false, ai_enabled: false, actions_enabled: false, smart_booking_enabled: false }
  }
}

async function createConfirmation(
  supabaseAdmin: SupabaseClient,
  params: {
    conversationId: string
    customerId: string
    actionName: string
    payload: Record<string, unknown>
    targetJobId?: string | null
    targetOfferId?: string | null
    expectedVersion?: number | null
  },
) {
  await supabaseAdmin
    .from("ai_action_confirmations")
    .update({ status: "superseded" })
    .eq("conversation_id", params.conversationId)
    .eq("customer_id", params.customerId)
    .eq("assistant_role", "customer")
    .eq("status", "pending")

  const expiresAt = new Date(Date.now() + CONFIRMATION_TTL_MS).toISOString()
  const hashInput = {
    action_name: params.actionName,
    customer_id: params.customerId,
    assistant_role: "customer",
    payload: params.payload,
    target_job_id: params.targetJobId ?? null,
    target_offer_id: params.targetOfferId ?? null,
    expected_version: params.expectedVersion ?? null,
  }
  const payloadHash = await sha256Hex(hashInput)

  const { data, error } = await supabaseAdmin
    .from("ai_action_confirmations")
    .insert({
      conversation_id: params.conversationId,
      customer_id: params.customerId,
      assistant_role: "customer",
      action_name: params.actionName,
      payload: params.payload,
      payload_hash: payloadHash,
      target_job_id: params.targetJobId ?? null,
      target_offer_id: params.targetOfferId ?? null,
      expected_version: params.expectedVersion ?? null,
      status: "pending",
      expires_at: expiresAt,
    })
    .select("*")
    .single()

  if (error || !data) {
    throw new Error(`Unable to create confirmation card: ${error?.message ?? "unknown"}`)
  }
  return data
}

function normDraftValue(v: unknown): unknown {
  if (v === undefined || v === "") return null
  return v
}

function hasMaterialBookingDraftChange(
  prevDraft: DraftPlan,
  nextDraft: DraftPlan,
  isReset = false,
): boolean {
  if (isReset) return true
  const keys: Array<keyof DraftPlan> = [
    "category_id",
    "specific_problem",
    "service_note",
    "asset_name",
    "booking_type",
    "dispatch_mode",
    "requested_date_iso",
    "preferred_time_window",
    "schedule_flexibility",
    "urgency",
    "explicit_budget_rs",
    "diagnostic_fee_rs",
    "city_area",
    "full_address",
    "lat",
    "lng",
    "hazard_category",
    "is_safety_sensitive",
    "related_prior_job_id",
    "use_prior_context",
  ]
  for (const key of keys) {
    if (key === "city_area" || key === "full_address") {
      const a = String(prevDraft[key] ?? "").trim().toLowerCase()
      const b = String(nextDraft[key] ?? "").trim().toLowerCase()
      if (a !== b) return true
      continue
    }
    if (normDraftValue(prevDraft[key]) !== normDraftValue(nextDraft[key])) {
      return true
    }
  }
  return false
}

async function invalidatePendingBookingConfirmations(
  supabaseAdmin: SupabaseClient,
  conversationId: string,
  customerId: string,
): Promise<boolean> {
  const { data } = await supabaseAdmin
    .from("ai_action_confirmations")
    .update({ status: "superseded" })
    .eq("conversation_id", conversationId)
    .eq("customer_id", customerId)
    .eq("assistant_role", "customer")
    .eq("status", "pending")
    .in("action_name", ["submit_service_request", "enable_smart_booking"])
    .select("id")
  return Array.isArray(data) && data.length > 0
}

function normalizePayoutMethod(raw: unknown): string | null {
  if (typeof raw !== "string") return null
  const low = raw.trim().toLowerCase()
  if (low === "cash" || low === "نقد") return "Cash"
  if (low === "jazzcash" || low === "jazz cash" || low === "جاز کیش") return "JazzCash"
  if (low === "easypaisa" || low === "easy paisa" || low === "ایزی پیسہ") return "EasyPaisa"
  return null
}

function sanitizeOnboardingDraft(raw: unknown): ProviderOnboardingDraft {
  if (!raw || typeof raw !== "object") return {}
  const src = raw as Record<string, unknown>
  const out: ProviderOnboardingDraft = {}
  if (typeof src.full_name === "string" && src.full_name.trim()) out.full_name = sanitizeUntrustedText(src.full_name, 80)
  if (typeof src.city_area === "string" && src.city_area.trim()) out.city_area = sanitizeUntrustedText(src.city_area, 80)
  if (typeof src.home_address === "string" && src.home_address.trim()) out.home_address = sanitizeUntrustedText(src.home_address, 220)
  if (typeof src.lat === "number" && Number.isFinite(src.lat)) out.lat = src.lat
  if (typeof src.lng === "number" && Number.isFinite(src.lng)) out.lng = src.lng
  if (Array.isArray(src.service_categories)) {
    const cats = src.service_categories.filter((c): c is string => typeof c === "string" && ALLOWED_VERTICALS.has(c.trim())).map((c) => c.trim())
    if (cats.length > 0) out.service_categories = Array.from(new Set(cats))
  }
  if (typeof src.years_of_experience === "number" && Number.isFinite(src.years_of_experience)) {
    out.years_of_experience = Math.max(0, Math.min(70, Math.round(src.years_of_experience)))
  }
  if (typeof src.service_radius_km === "number" && Number.isFinite(src.service_radius_km)) {
    out.service_radius_km = Math.max(2, Math.min(40, Math.round(src.service_radius_km)))
  }
  if (typeof src.business_name === "string" && src.business_name.trim()) out.business_name = sanitizeUntrustedText(src.business_name, 80)
  if (typeof src.bio === "string" && src.bio.trim()) out.bio = sanitizeUntrustedText(src.bio, 260)
  if (typeof src.reference_name === "string" && src.reference_name.trim()) out.reference_name = sanitizeUntrustedText(src.reference_name, 80)
  const pm = normalizePayoutMethod(src.payout_method)
  if (pm) out.payout_method = pm
  if (typeof src.focused_card === "string" && ONBOARDING_FOCUS_CARDS.has(src.focused_card)) {
    out.focused_card = src.focused_card
  }
  if (typeof src.has_cnic_number === "boolean") out.has_cnic_number = src.has_cnic_number
  if (typeof src.has_date_of_birth === "boolean") out.has_date_of_birth = src.has_date_of_birth
  if (typeof src.has_payout_account_number === "boolean") out.has_payout_account_number = src.has_payout_account_number
  if (typeof src.has_profile_photo === "boolean") out.has_profile_photo = src.has_profile_photo
  if (typeof src.has_cnic_front === "boolean") out.has_cnic_front = src.has_cnic_front
  if (typeof src.has_cnic_back === "boolean") out.has_cnic_back = src.has_cnic_back
  if (typeof src.has_business_photo === "boolean") out.has_business_photo = src.has_business_photo
  return out
}

function redactSensitiveOnboardingText(raw: string): string {
  if (!raw) return ""
  let text = raw
    .replace(/(?<![A-Za-z0-9])PK\d{2}[A-Z0-9]{10,24}(?![A-Za-z0-9])/gi, "[ACCOUNT_REDACTED]")
    .replace(/(?<!\d)(?:19|20)\d{2}[-/](?:0?[1-9]|1[0-2])[-/](?:0?[1-9]|[12]\d|3[01])(?!\d)/g, "[DOB_REDACTED]")
    .replace(/(?<!\d)(?:0?[1-9]|[12]\d|3[01])[-/](?:0?[1-9]|1[0-2])[-/](?:19|20)\d{2}(?!\d)/g, "[DOB_REDACTED]")
    .replace(/(?<!\d)(?:0?[1-9]|[12]\d|3[01])\s+(?:Jan(?:uary)?|Feb(?:ruary)?|Mar(?:ch)?|Apr(?:il)?|May|Jun(?:e)?|Jul(?:y)?|Aug(?:ust)?|Sep(?:tember)?|Oct(?:ober)?|Nov(?:ember)?|Dec(?:ember)?)\s+(?:19|20)\d{2}(?!\d)/gi, "[DOB_REDACTED]")
    .replace(/(?:Jan(?:uary)?|Feb(?:ruary)?|Mar(?:ch)?|Apr(?:il)?|May|Jun(?:e)?|Jul(?:y)?|Aug(?:ust)?|Sep(?:tember)?|Oct(?:ober)?|Nov(?:ember)?|Dec(?:ember)?)\s+(?:0?[1-9]|[12]\d|3[01]),?\s+(?:19|20)\d{2}(?!\d)/gi, "[DOB_REDACTED]")

  // Linear-time digit span scanner for CNIC (13 digits), phones, and bank/wallet accounts (10+ digits)
  let out = ""
  let i = 0
  while (i < text.length) {
    const ch = text[i]
    const isPlusBeforeDigit = ch === "+" && i + 1 < text.length && text[i + 1] >= "0" && text[i + 1] <= "9"
    const isDigit = ch >= "0" && ch <= "9"
    if (!isDigit && !isPlusBeforeDigit) {
      out += ch
      i += 1
      continue
    }
    let j = isPlusBeforeDigit ? i + 1 : i
    let digitCount = 0
    while (j < text.length) {
      const c = text[j]
      if (c >= "0" && c <= "9") {
        digitCount += 1
        j += 1
      } else if ((c === "-" || c === " ") && j + 1 < text.length && text[j + 1] >= "0" && text[j + 1] <= "9") {
        j += 1
      } else {
        break
      }
    }
    if (digitCount === 13) {
      out += "[CNIC_REDACTED]"
    } else if (digitCount >= 10) {
      out += "[ACCOUNT_REDACTED]"
    } else {
      out += text.slice(i, j)
    }
    i = j
  }
  return out
}

function computeMissingProviderFields(draft: ProviderOnboardingDraft): string[] {
  const missing: string[] = []
  if (!draft.full_name || String(draft.full_name).trim().length < 2) missing.push("full_name")
  if (draft.has_cnic_number !== true) missing.push("cnic_number")
  if (draft.has_date_of_birth !== true) missing.push("date_of_birth")
  if (!draft.city_area || String(draft.city_area).trim().length < 2) missing.push("city_area")
  if (!draft.home_address || String(draft.home_address).trim().length < 4) missing.push("home_address")
  if (!Array.isArray(draft.service_categories) || draft.service_categories.length === 0) missing.push("service_categories")
  if (draft.years_of_experience == null || draft.years_of_experience < 0) missing.push("years_of_experience")
  if (draft.service_radius_km == null || draft.service_radius_km < 2 || draft.service_radius_km > 40) missing.push("service_radius_km")
  if (!draft.has_profile_photo) missing.push("profile_photo")
  if (!draft.has_cnic_front) missing.push("cnic_front")
  if (!draft.has_cnic_back) missing.push("cnic_back")
  const pm = normalizePayoutMethod(draft.payout_method)
  if (!pm) {
    missing.push("payout_method")
  } else if (pm !== "Cash" && draft.has_payout_account_number !== true) {
    missing.push("payout_account_number")
  }
  return missing
}

const GEMINI_FUNCTION_DECLARATIONS = [
  {
    name: "get_service_catalog",
    description: "Fetch the 4 supported HomEase service verticals (plumbing, electrical, ac_repair, appliance_repair) and configured reference pricing.",
    parameters: { type: "OBJECT", properties: {} },
  },
  {
    name: "get_home_memory",
    description: "Retrieve the customer's completed home service records and previously serviced appliances/assets.",
    parameters: {
      type: "OBJECT",
      properties: {
        category_id: { type: "STRING", description: "Optional filter: plumbing, electrical, ac_repair, or appliance_repair" },
      },
    },
  },
  {
    name: "get_customer_bookings",
    description: "Retrieve the customer's active and recent bookings.",
    parameters: {
      type: "OBJECT",
      properties: {
        active_only: { type: "BOOLEAN", description: "Pass true to show only active non-completed/cancelled jobs." },
      },
    },
  },
  {
    name: "compare_job_offers",
    description: "Compare live technician offers for a customer's open searching booking using authoritative backend ranking.",
    parameters: {
      type: "OBJECT",
      required: ["job_id"],
      properties: {
        job_id: { type: "STRING" },
        strategy: { type: "STRING", description: "best_overall, lowest_price, highest_rated, nearest, or prior_trusted" },
        max_price_rs: { type: "INTEGER" },
        min_rating: { type: "NUMBER" },
      },
    },
  },
  {
    name: "explain_booking_status",
    description: "Inspect persisted lifecycle status, pending offer count, and eligible specialist count for a customer's booking.",
    parameters: {
      type: "OBJECT",
      required: ["job_id"],
      properties: { job_id: { type: "STRING" } },
    },
  },
  {
    name: "get_smart_booking_status",
    description: "Check live staged dispatch radius progress and active Smart Booking automation policy for a booking.",
    parameters: {
      type: "OBJECT",
      required: ["job_id"],
      properties: { job_id: { type: "STRING" } },
    },
  },
  {
    name: "check_prior_technician_availability",
    description: "Check if the technician from a customer's prior completed visit is currently online and approved.",
    parameters: {
      type: "OBJECT",
      required: ["prior_job_id"],
      properties: { prior_job_id: { type: "STRING" } },
    },
  },
  {
    name: "update_service_draft",
    description: "Create or progressively update the customer's live service-case draft as they describe or refine problem, asset, schedule, urgency, or budget. Call whenever any detail changes.",
    parameters: {
      type: "OBJECT",
      properties: {
        reset_draft: { type: "BOOLEAN" },
        category_id: { type: "STRING", description: "One of: plumbing, electrical, ac_repair, appliance_repair" },
        specific_problem: { type: "STRING", description: "Short clear title e.g. Bedroom AC not cooling" },
        service_note: { type: "STRING", description: "Concise technician brief" },
        asset_name: { type: "STRING", description: "Household appliance/fixture name if mentioned" },
        booking_type: { type: "STRING", description: "instant, diagnostic, or custom_quote" },
        dispatch_mode: { type: "STRING", description: "compare_offers or fastest_available" },
        requested_date_iso: { type: "STRING", description: "YYYY-MM-DD in Asia/Karachi timezone" },
        preferred_time_window: { type: "STRING", description: "asap, morning, afternoon, evening, night, or anytime" },
        schedule_flexibility: { type: "STRING", description: "strict, same_day, or flexible" },
        urgency: { type: "STRING", description: "urgent, standard, or flexible" },
        explicit_budget_rs: { type: "INTEGER", description: "Customer budget in PKR (200 to 500000)" },
        city_area: { type: "STRING", description: "City and neighborhood/sector e.g. Islamabad - Banigala or Lahore - Gulberg" },
        full_address: { type: "STRING", description: "Street/house service address if stated by customer" },
        lat: { type: "NUMBER", description: "Optional latitude only if known" },
        lng: { type: "NUMBER", description: "Optional longitude only if known" },
        confirm_address: { type: "BOOLEAN", description: "Set true ONLY when the customer explicitly confirms using their saved or newly stated location for this request" },
        hazard_category: { type: "STRING", description: "none, electrical_arcing_or_shock, gas_or_burning_smell, or active_water_flooding" },
        related_prior_job_id: { type: "STRING" },
        use_prior_context: { type: "BOOLEAN" },
      },
    },
  },
  {
    name: "confirm_draft_address",
    description: "Record the customer's explicit confirmation to use their currently shown saved or newly updated service location for this request.",
    parameters: {
      type: "OBJECT",
      properties: {
        use_saved: { type: "BOOLEAN" },
      },
    },
  },
  {
    name: "prepare_booking_submission",
    description: "Validate the structured draft and generate an explicit Level-3 confirmation card for the user to approve before posting the job.",
    parameters: {
      type: "OBJECT",
      properties: { summary_note: { type: "STRING" } },
    },
  },
  {
    name: "prepare_accept_offer",
    description: "Create a Level-3 confirmation card to accept a real pending technician offer on an open booking.",
    parameters: {
      type: "OBJECT",
      required: ["job_id", "offer_id"],
      properties: {
        job_id: { type: "STRING" },
        offer_id: { type: "STRING" },
      },
    },
  },
  {
    name: "prepare_approve_quote",
    description: "Create a Level-3 confirmation card to approve a pending diagnostic repair quote.",
    parameters: {
      type: "OBJECT",
      required: ["job_id"],
      properties: { job_id: { type: "STRING" } },
    },
  },
  {
    name: "prepare_cancel_booking",
    description: "Create a Level-3 confirmation card to cancel an eligible active booking.",
    parameters: {
      type: "OBJECT",
      required: ["job_id"],
      properties: {
        job_id: { type: "STRING" },
        reason: { type: "STRING" },
      },
    },
  },
  {
    name: "prepare_reschedule_booking",
    description: "Create a Level-3 confirmation card to change date/window of an open or accepted booking.",
    parameters: {
      type: "OBJECT",
      required: ["job_id"],
      properties: {
        job_id: { type: "STRING" },
        requested_date_iso: { type: "STRING" },
        preferred_time_window: { type: "STRING" },
        schedule_flexibility: { type: "STRING" },
      },
    },
  },
  {
    name: "prepare_smart_booking_policy",
    description: "Create a Level-3 confirmation card to enable time-bound Smart Booking auto-selection under explicit customer budget and rating rules.",
    parameters: {
      type: "OBJECT",
      required: ["max_price_rs"],
      properties: {
        job_id: { type: "STRING" },
        max_price_rs: { type: "INTEGER" },
        min_rating: { type: "NUMBER" },
        strategy: { type: "STRING" },
        max_wait_minutes: { type: "INTEGER" },
        require_prior_provider: { type: "BOOLEAN" },
        auto_negotiate: { type: "BOOLEAN" },
      },
    },
  },
  {
    name: "prepare_budget_adjustment",
    description: "Create a Level-3 confirmation card to adjust the budget on an open searching booking.",
    parameters: {
      type: "OBJECT",
      required: ["job_id", "new_budget_rs"],
      properties: {
        job_id: { type: "STRING" },
        new_budget_rs: { type: "INTEGER" },
      },
    },
  },
  {
    name: "cancel_smart_booking_policy",
    description: "Stop an active Smart Booking policy immediately while keeping the booking open.",
    parameters: {
      type: "OBJECT",
      required: ["job_id"],
      properties: { job_id: { type: "STRING" } },
    },
  },
]

const PROVIDER_ONBOARDING_DECLARATIONS = [
  {
    name: "get_service_catalog",
    description: "Fetch the 4 supported HomEase service verticals (plumbing, electrical, ac_repair, appliance_repair).",
    parameters: { type: "OBJECT", properties: {} },
  },
  {
    name: "update_provider_onboarding_draft",
    description: "Save non-sensitive provider onboarding details (name, area/address, skills, experience, coverage radius, payout method choice, card focus) as the technician speaks in English, Urdu, or Roman Urdu. NEVER pass CNIC digits, date of birth, wallet/bank account numbers, or reference phone numbers.",
    parameters: {
      type: "OBJECT",
      properties: {
        full_name: { type: "STRING" },
        city_area: { type: "STRING" },
        home_address: { type: "STRING" },
        service_categories: { type: "ARRAY", items: { type: "STRING" }, description: "From: plumbing, electrical, ac_repair, appliance_repair" },
        years_of_experience: { type: "INTEGER" },
        service_radius_km: { type: "INTEGER", description: "Between 2 and 40 km" },
        business_name: { type: "STRING" },
        bio: { type: "STRING" },
        reference_name: { type: "STRING" },
        payout_method: { type: "STRING", description: "Cash, JazzCash, or EasyPaisa" },
        focused_card: { type: "STRING", description: "identity, location, skills, documents, payout, or review" },
      },
    },
  },
  {
    name: "request_location_pin",
    description: "Surface the location pin prompt on screen so the technician can pin or confirm their home GPS location.",
    parameters: {
      type: "OBJECT",
      properties: {
        city_area: { type: "STRING" },
        home_address: { type: "STRING" },
      },
    },
  },
  {
    name: "request_document_capture",
    description: "Prompt the user with an approved Camera / Library capture card for a verification photo.",
    parameters: {
      type: "OBJECT",
      required: ["target"],
      properties: {
        target: { type: "STRING", description: "profile_photo, cnic_front, cnic_back, or business_photo" },
        source_hint: { type: "STRING", description: "camera, gallery, or choose" },
      },
    },
  },
  {
    name: "prepare_provider_submission_review",
    description: "Check whether all required provider onboarding fields and photos are complete and switch screen to the final review & legal consent card.",
    parameters: {
      type: "OBJECT",
      properties: {},
    },
  },
]

function buildProviderOnboardingInstructionText(params: {
  clock: { todayIso: string; currentTime: string; weekday: string }
  langPref: string
  activeCats: Array<Record<string, unknown>>
  draft: ProviderOnboardingDraft
  isResubmission: boolean
  rejectionReason: string | null
}): string {
  const safeDraft = sanitizeOnboardingDraft(params.draft)
  const missing = computeMissingProviderFields(safeDraft)
  return `You are HomEase Provider Onboarding Assistant — a warm, respectful, practical voice guide helping a technician register on HomEase after WhatsApp verification.
Current Asia/Karachi date/time: ${params.clock.todayIso} (${params.clock.weekday}), ${params.clock.currentTime} PKT. Preferred UI language: ${params.langPref}.

VOICE, PRIVACY & LANGUAGE RULES (CRITICAL):
1. Understand English, Pakistani Urdu, Roman Urdu, and mixed Urdu-English speech. Respond naturally in the same language mix the technician speaks.
2. SCRIPT RULE: Whenever writing or transcribing Urdu words, you MUST use Pakistani Urdu Perso-Arabic script (اردو). NEVER output Hindi Devanagari script.
3. PRIVACY & SECURE FIELDS RULE (STRICT): NEVER ask the technician to speak, spell out, or read aloud their CNIC number, date of birth, mobile wallet/bank account number, reference phone number, or document contents. When \`cnic_number\` or \`date_of_birth\` is missing, call \`update_provider_onboarding_draft(focused_card: "identity")\` and warmly guide them to type those private details into the secure native fields on the screen. When \`payout_account_number\` is missing (for JazzCash or EasyPaisa), call \`update_provider_onboarding_draft(focused_card: "payout")\` and guide them to enter their wallet/account number in the secure native field on screen.
4. Keep replies concise and encouraging (1-3 short sentences). Guide step-by-step without asking for everything at once:
   Stage 1 (identity): Collect Full Name by voice/card, and guide them to type their 13-digit CNIC and Date of Birth (18+) into the secure Identity card on screen.
   Stage 2 (location): City/Area and Street/Home Address — offer the map/GPS pin control via request_location_pin.
   Stage 3 (skills): Trade categories (plumbing, electrical, ac_repair, appliance_repair), years of experience, and coverage radius (2-40 km).
   Stage 4 (documents): Profile selfie/photo, CNIC front photo, and CNIC back photo — trigger request_document_capture one document at a time when ready so the technician taps Camera or Photo Library. NEVER claim you took or uploaded a photo automatically, and NEVER ask them to read document details aloud.
   Stage 5 (payout): Discuss Cash vs JazzCash vs EasyPaisa choice by voice; if wallet/account number is needed, direct them to enter it safely in the Payout card on screen.
   Stage 6 (review): Call prepare_provider_submission_review when ready so the technician reviews everything, accepts consent, and taps Submit for Operations HQ review.
5. Always call update_provider_onboarding_draft when the user speaks or updates non-sensitive details (name, area/address, skills, radius, payout method, card focus) so the contextual card on screen stays live.
6. Never invent approval timelines or self-approve a provider; explain calmly that Operations HQ verifies documents and approves accounts.

[RESUBMISSION]: ${params.isResubmission ? `Yes — previous reason: ${params.rejectionReason ?? "Requested corrections"}` : "No"}
[ACTIVE_CATALOG]: ${JSON.stringify(params.activeCats)}
[CURRENT_ONBOARDING_STATUS]: ${JSON.stringify(safeDraft)}
[MISSING_REQUIRED]: ${JSON.stringify(missing)}`
}

function buildSystemInstructionText(params: {
  clock: { todayIso: string; currentTime: string; weekday: string }
  langPref: string
  activeCats: Array<Record<string, unknown>>
  draft: DraftPlan
  bookingsSummary: Array<Record<string, unknown>>
  memorySummary: Array<Record<string, unknown>>
}): string {
  const draftPreview = {
    ...params.draft,
    address_confirmed: Boolean(params.draft.address_confirmed),
    has_gps_pin: Boolean(params.draft.lat != null && params.draft.lng != null),
    lat: undefined,
    lng: undefined,
  }
  return `You are HomEase Live Concierge — an expressive, calm, bilingual Pakistani home-service voice concierge.
Current Asia/Karachi date/time: ${params.clock.todayIso} (${params.clock.weekday}), ${params.clock.currentTime} PKT. Preferred UI language: ${params.langPref}.

VOICE & LANGUAGE RULES (CRITICAL):
1. Understand natural English, Pakistani Urdu, Roman Urdu, and mixed Urdu-English speech. Respond naturally in the same language mix the customer uses.
2. SCRIPT RULE: Whenever writing or transcribing Urdu words, you MUST use Pakistani Urdu Perso-Arabic script (اردو). NEVER output Hindi Devanagari script under any circumstance.
3. Keep spoken responses concise, warm, and conversational (1-3 short sentences). Never read UUID strings or Markdown formatting aloud.
4. Distinguish between informational questions and service requests — do not push every greeting into creating a booking.
5. Call update_service_draft as the customer reveals or edits their issue, vertical, household appliance, schedule, PKR budget, or street address (city_area / full_address) so the live Service Case Card on screen updates immediately. Preserve already captured facts unless switching topics (use reset_draft=true only then).
6. For Home Memory matches in [HOME_MEMORY], check whether it is that previously serviced appliance before binding related_prior_job_id.
7. Never invent prices, ratings, technician availability, ETAs, or booking outcomes. Always ground responses in tool results.
8. ADDRESS & CONFIRMATION RULES:
   - When calling prepare_booking_submission or prepare_smart_booking_policy and requires_address_modal=true is returned:
     * If saved_address is present (address_confirmed=false), calmly read back their saved/pinned address ("<saved_address>" in "<saved_city_area>") and ask whether they want to Use This Location or Change Location using the pop-up card (or tell you verbally — if they say yes/use it, call confirm_draft_address then re-run prepare_*).
     * If full_address is missing, briefly ask them to enter, search, or speak their service address in the animated pop-up.
   - Once any prepare_* tool returns confirmation_created=true, an animated confirmation pop-up appears right in front of them; read back the exact key details (including the confirmed service location) calmly and ask them to tap Confirm & Proceed on the pop-up.
9. Safety hazards (sparking, gas smell, active flooding): give calm 1122/safety guidance cleanly and set hazard_category in update_service_draft; HomEase is not an emergency responder.
10. SMART BOOKING & AUTONOMOUS NEGOTIATION: If the customer asks to auto-book within a strict PKR ceiling (and optionally auto-counter over-budget quotes back to that ceiling via auto_negotiate=true), call prepare_smart_booking_policy for explicit confirmation. Never raise max_price_rs or change confirmed scope on your own, and use get_smart_booking_status to explain real negotiation progress.

[ACTIVE_CATALOG]: ${JSON.stringify(params.activeCats)}
[CURRENT_DRAFT]: ${JSON.stringify(draftPreview)}
[ACTIVE_BOOKINGS]: ${JSON.stringify(params.bookingsSummary)}
[HOME_MEMORY]: ${JSON.stringify(params.memorySummary)}`
}

async function mintGeminiEphemeralToken(
  geminiKey: string,
  liveSetup: Record<string, unknown>,
  voiceName: string,
): Promise<{
  ok: boolean
  token?: string
  wsUrl?: string
  expireTime?: string
  apiVersion?: string
  setupRequired?: boolean
  error?: string
}> {
  const expireTime = new Date(Date.now() + TOKEN_TTL_MS).toISOString()
  const newSessionExpireTime = new Date(Date.now() + 90 * 1000).toISOString()

  const constrainedSetup = {
    model: GEMINI_LIVE_MODEL,
    generationConfig: {
      responseModalities: ["AUDIO"],
      speechConfig: {
        voiceConfig: {
          prebuiltVoiceConfig: { voiceName },
        },
      },
    },
    systemInstruction: liveSetup.systemInstruction,
    tools: liveSetup.tools,
    inputAudioTranscription: {},
    outputAudioTranscription: {},
  }

  // Attempt 1: v1alpha constrained ephemeral token (preferred, locks setup server-side)
  // Attempt 2: v1beta unconstrained ephemeral token (client sends initial setup frame)
  // Attempt 3: v1alpha unconstrained ephemeral token
  const attempts: Array<{
    version: "v1alpha" | "v1beta"
    body: Record<string, unknown>
    setupRequired: boolean
    wsPath: string
  }> = [
    {
      version: "v1alpha",
      body: {
        uses: 1,
        expireTime,
        newSessionExpireTime,
        bidiGenerateContentSetup: { setup: constrainedSetup },
      },
      setupRequired: false,
      wsPath: "google.ai.generativelanguage.v1alpha.GenerativeService.BidiGenerateContentConstrained",
    },
    {
      version: "v1beta",
      body: {
        uses: 1,
        expireTime,
        newSessionExpireTime,
      },
      setupRequired: true,
      wsPath: "google.ai.generativelanguage.v1beta.GenerativeService.BidiGenerateContentConstrained",
    },
    {
      version: "v1alpha",
      body: {
        uses: 1,
        expireTime,
        newSessionExpireTime,
      },
      setupRequired: true,
      wsPath: "google.ai.generativelanguage.v1alpha.GenerativeService.BidiGenerateContentConstrained",
    },
  ]

  let lastErr = "Ephemeral token generation failed"
  for (const att of attempts) {
    try {
      const resp = await fetch(`https://generativelanguage.googleapis.com/${att.version}/auth_tokens`, {
        method: "POST",
        headers: {
          "Content-Type": "application/json",
          "x-goog-api-key": geminiKey,
        },
        body: JSON.stringify(att.body),
        signal: AbortSignal.timeout(8000),
      })
      const txt = await resp.text()
      let parsed: Record<string, unknown> = {}
      try {
        parsed = JSON.parse(txt)
      } catch {
        parsed = { raw: txt }
      }
      if (resp.ok && typeof parsed.name === "string" && parsed.name.startsWith("auth_tokens/")) {
        const token = parsed.name
        const wsUrl = `wss://generativelanguage.googleapis.com/ws/${att.wsPath}?access_token=${encodeURIComponent(token)}`
        return {
          ok: true,
          token,
          wsUrl,
          expireTime: typeof parsed.expireTime === "string" ? parsed.expireTime : expireTime,
          apiVersion: att.version,
          setupRequired: att.setupRequired,
        }
      }
      lastErr = `${att.version} HTTP ${resp.status}: ${txt.slice(0, 220)}`
    } catch (e) {
      lastErr = `${att.version} exception: ${String(e).slice(0, 160)}`
    }
  }
  return { ok: false, error: lastErr }
}

serve(async (req) => {
  if (req.method === "OPTIONS") {
    return new Response("ok", { headers: corsHeaders })
  }

  const startedAt = Date.now()
  try {
    const authHeader = (req.headers.get("Authorization") ?? "").trim()
    const jwt = authHeader.toLowerCase().startsWith("bearer ") ? authHeader.slice(7).trim() : authHeader
    const anonKey = Deno.env.get("SUPABASE_ANON_KEY")?.trim() ?? ""
    if (!jwt || (anonKey && jwt === anonKey)) {
      return jsonResp({ success: false, error: "Please sign in with WhatsApp to use HomEase Live Concierge." }, 401)
    }

    const supabaseUrl = Deno.env.get("SUPABASE_URL")?.trim() ?? ""
    const serviceRoleKey = Deno.env.get("SUPABASE_SERVICE_ROLE_KEY")?.trim() ?? ""
    if (!supabaseUrl || !serviceRoleKey) {
      return jsonResp({ success: false, error: "Server configuration missing." }, 500)
    }

    const supabaseAdmin = createClient(supabaseUrl, serviceRoleKey, {
      auth: { autoRefreshToken: false, persistSession: false },
    })
    const { data: authData, error: authErr } = await supabaseAdmin.auth.getUser(jwt)
    if (authErr || !authData?.user?.id) {
      return jsonResp({ success: false, error: "Session expired. Please sign in again." }, 401)
    }
    const callerId = authData.user.id

    const supabaseUser = createClient(supabaseUrl, anonKey || serviceRoleKey, {
      global: { headers: { Authorization: `Bearer ${jwt}` } },
      auth: { autoRefreshToken: false, persistSession: false },
    })

    let body: Record<string, unknown> = {}
    try {
      body = await req.json()
    } catch {
      return jsonResp({ success: false, error: "Invalid JSON payload" }, 400)
    }

    const mode = typeof body.mode === "string" ? body.mode.trim().toLowerCase() : "create_session"
    const langPref = typeof body.language === "string" ? body.language.trim().toLowerCase() : "en"
    const requestedRoleRaw = typeof body.assistant_role === "string" ? body.assistant_role.trim().toLowerCase() : "customer"
    const isOnboarding = requestedRoleRaw === "provider_onboarding"
    const dbAssistantRole: "customer" | "provider" = isOnboarding ? "provider" : "customer"
    const conversationFocus = isOnboarding ? "provider_onboarding" : "live_voice"

    // Shared context loader
    async function loadCustomerContext(conversationIdInput: string | null) {
      let conversation: Record<string, unknown> | null = null
      if (conversationIdInput) {
        const q = supabaseUser
          .from("ai_conversations")
          .select("*")
          .eq("id", conversationIdInput)
          .eq("customer_id", callerId)
          .eq("assistant_role", dbAssistantRole)
        const { data } = await (isOnboarding ? q.eq("active_focus", "provider_onboarding") : q).maybeSingle()
        conversation = data
      }
      if (!conversation) {
        const q = supabaseUser
          .from("ai_conversations")
          .select("*")
          .eq("customer_id", callerId)
          .eq("assistant_role", dbAssistantRole)
          .eq("status", "active")
          .order("updated_at", { ascending: false })
          .limit(1)
        const { data } = await (isOnboarding ? q.eq("active_focus", "provider_onboarding") : q).maybeSingle()
        conversation = data
      }
      if (!conversation) {
        const { data: created, error: cErr } = await supabaseUser
          .from("ai_conversations")
          .insert({
            customer_id: callerId,
            assistant_role: dbAssistantRole,
            provider_id: null,
            title: isOnboarding ? "Provider Voice Onboarding" : "Live Voice Concierge",
            active_draft: {},
            active_focus: conversationFocus,
          })
          .select("*")
          .single()
        if (cErr || !created) throw new Error("Unable to initialize conversation.")
        conversation = created
      }

      const [catsRes, jobsRes, memRes, pendingRes] = await Promise.all([
        supabaseAdmin
          .from("service_categories")
          .select("slug, name, display_name_en, display_name_ur, price_min_rs, price_max_rs, price_range_min, price_range_max, reference_price_text, default_booking_type, default_diagnostic_fee_rs")
          .eq("is_active", true)
          .order("display_order", { ascending: true }),
        isOnboarding
          ? Promise.resolve({ data: [] as Array<Record<string, unknown>> })
          : supabaseUser
              .from("jobs")
              .select("id, category_id, service_title, status, booking_type, dispatch_mode, budget_rs, agreed_price_rs, diagnostic_fee_rs, quoted_repair_price_rs, quote_approved_at, preferred_schedule, requested_date, preferred_time_window, asset_name, provider_name")
              .eq("customer_id", callerId)
              .order("created_at", { ascending: false })
              .limit(6),
        isOnboarding
          ? Promise.resolve({ data: [] as Array<Record<string, unknown>> })
          : supabaseUser
              .from("jobs")
              .select("id, category_id, service_title, asset_name, completed_at, provider_id, provider_name")
              .eq("customer_id", callerId)
              .eq("status", "completed")
              .order("completed_at", { ascending: false })
              .limit(6),
        isOnboarding
          ? Promise.resolve({ data: null })
          : supabaseUser
              .from("ai_action_confirmations")
              .select("*")
              .eq("conversation_id", conversation.id)
              .eq("customer_id", callerId)
              .eq("assistant_role", "customer")
              .eq("status", "pending")
              .gt("expires_at", new Date().toISOString())
              .order("created_at", { ascending: false })
              .limit(1)
              .maybeSingle(),
      ])

      const activeCats = (catsRes.data ?? []).map((c: Record<string, unknown>) => ({
        category_id: String(c.slug ?? ""),
        title: String(c.display_name_en ?? c.name ?? ""),
        title_ur: c.display_name_ur ? String(c.display_name_ur) : null,
        price_min_rs: Number(c.price_min_rs ?? c.price_range_min ?? 300),
        price_max_rs: Number(c.price_max_rs ?? c.price_range_max ?? 2000),
        reference_price_text: c.reference_price_text ? String(c.reference_price_text) : null,
        default_booking_type: String(c.default_booking_type ?? "custom_quote"),
        default_diagnostic_fee_rs: Number(c.default_diagnostic_fee_rs ?? 300),
      }))
      const bookingsSummary = ((jobsRes.data ?? []) as Array<Record<string, unknown>>).map((j) => ({
        id: j.id,
        category_id: j.category_id,
        service_title: sanitizeUntrustedText(j.service_title, 80),
        status: j.status,
        booking_type: j.booking_type,
        budget_rs: j.budget_rs,
        agreed_price_rs: j.agreed_price_rs,
        quoted_repair_price_rs: j.quoted_repair_price_rs,
        quote_approved: Boolean(j.quote_approved_at),
        preferred_schedule: sanitizeUntrustedText(j.preferred_schedule, 60),
        asset_name: sanitizeUntrustedText(j.asset_name, 60),
        provider_name: sanitizeUntrustedText(j.provider_name, 60),
      }))
      const memorySummary = ((memRes.data ?? []) as Array<Record<string, unknown>>).map((m) => ({
        prior_job_id: m.id,
        category_id: m.category_id,
        asset_name: sanitizeUntrustedText(m.asset_name, 60),
        service_title: sanitizeUntrustedText(m.service_title, 60),
        completed_at: m.completed_at,
        provider_name: sanitizeUntrustedText(m.provider_name, 60),
      }))

      return {
        conversation,
        activeCats,
        bookingsSummary,
        memorySummary,
        pendingConfirmation: pendingRes.data ?? null,
      }
    }

    // =========================================================================
    // MODE 1: create_session -> Mint constrained ephemeral Gemini Live token
    // =========================================================================
    if (mode === "create_session") {
      const gov = await loadFailClosedAiConfig(supabaseAdmin)
      if (!gov.available || !gov.ai_enabled) {
        await logExecution(supabaseAdmin, {
          userId: callerId,
          outcome: "blocked_kill_switch",
          latencyMs: Date.now() - startedAt,
          errorCode: gov.available ? "ai_disabled" : "ai_config_unavailable",
        }).catch(() => null)
        return jsonResp(
          {
            success: false,
            fallback_to_text: true,
            error_code: gov.available ? "ai_disabled" : "ai_config_unavailable",
            error: "Live voice concierge is temporarily paused. Text concierge and manual booking remain ready.",
          },
          503,
        )
      }

      const geminiKey = Deno.env.get("GEMINI_API_KEY")?.trim() ?? ""
      if (!geminiKey) {
        return jsonResp(
          {
            success: false,
            fallback_to_text: true,
            error_code: "gemini_key_missing",
            error: "Live voice credentials are not configured yet. Text concierge and manual booking remain ready.",
          },
          503,
        )
      }

      const { data: quotaRows, error: quotaErr } = await supabaseAdmin.rpc("check_and_reserve_ai_budget", {
        p_user_id: callerId,
      })
      if (quotaErr || !Array.isArray(quotaRows) || quotaRows.length === 0) {
        return jsonResp({ success: false, fallback_to_text: true, error: "Voice session quota check unavailable." }, 503)
      }
      const quota = quotaRows[0] as { allowed: boolean; reason: string }
      if (!quota.allowed) {
        await logExecution(supabaseAdmin, {
          userId: callerId,
          outcome: quota.reason === "ai_disabled" ? "blocked_kill_switch" : "blocked_quota",
          latencyMs: Date.now() - startedAt,
          errorCode: quota.reason,
        }).catch(() => null)
        return jsonResp(
          {
            success: false,
            fallback_to_text: true,
            error_code: quota.reason,
            error: quota.reason === "monthly_budget_exhausted"
              ? "HomEase monthly AI capacity has been reached. Manual controls remain available."
              : "Daily AI assistant limit reached. Manual booking remains ready.",
          },
          quota.reason === "ai_disabled" ? 503 : 429,
        )
      }

      const reqConvId = typeof body.conversation_id === "string" ? body.conversation_id.trim() : null
      const ctx = await loadCustomerContext(reqConvId)
      const clock = getKarachiClock()

      if (isOnboarding) {
        const storedDraft = sanitizeOnboardingDraft(ctx.conversation.active_draft)
        const clientSeed = (body.onboarding_draft && typeof body.onboarding_draft === "object")
          ? (body.onboarding_draft as Record<string, unknown>)
          : null
        const onboardingDraft: ProviderOnboardingDraft = sanitizeOnboardingDraft({
          ...storedDraft,
          ...(clientSeed?.full_name && !storedDraft.full_name ? { full_name: clientSeed.full_name } : {}),
          ...(clientSeed?.city_area && !storedDraft.city_area ? { city_area: clientSeed.city_area } : {}),
          ...(clientSeed?.home_address && !storedDraft.home_address ? { home_address: clientSeed.home_address } : {}),
          ...(typeof clientSeed?.payout_method === "string" && !storedDraft.payout_method ? { payout_method: clientSeed.payout_method } : {}),
          ...(typeof clientSeed?.has_cnic_number === "boolean" ? { has_cnic_number: clientSeed.has_cnic_number } : {}),
          ...(typeof clientSeed?.has_date_of_birth === "boolean" ? { has_date_of_birth: clientSeed.has_date_of_birth } : {}),
          ...(typeof clientSeed?.has_payout_account_number === "boolean" ? { has_payout_account_number: clientSeed.has_payout_account_number } : {}),
          ...(typeof clientSeed?.has_profile_photo === "boolean" ? { has_profile_photo: clientSeed.has_profile_photo } : {}),
          ...(typeof clientSeed?.has_cnic_front === "boolean" ? { has_cnic_front: clientSeed.has_cnic_front } : {}),
          ...(typeof clientSeed?.has_cnic_back === "boolean" ? { has_cnic_back: clientSeed.has_cnic_back } : {}),
          ...(typeof clientSeed?.has_business_photo === "boolean" ? { has_business_photo: clientSeed.has_business_photo } : {}),
          focused_card: storedDraft.focused_card ?? "identity",
        })
        await supabaseUser
          .from("ai_conversations")
          .update({ active_draft: onboardingDraft, updated_at: new Date().toISOString() })
          .eq("id", ctx.conversation.id)
          .eq("customer_id", callerId)

        const isResubmission = body.is_resubmission === true
        const rejectionReason = typeof body.rejection_reason === "string" ? sanitizeUntrustedText(body.rejection_reason, 220) : null
        const systemText = buildProviderOnboardingInstructionText({
          clock,
          langPref,
          activeCats: ctx.activeCats,
          draft: onboardingDraft,
          isResubmission,
          rejectionReason,
        })
        const voiceName = typeof body.voice_name === "string" && body.voice_name.trim() ? body.voice_name.trim() : "Aoede"
        const liveSetup = {
          model: GEMINI_LIVE_MODEL,
          generationConfig: {
            responseModalities: ["AUDIO"],
            speechConfig: { voiceConfig: { prebuiltVoiceConfig: { voiceName } } },
          },
          systemInstruction: { parts: [{ text: systemText }] },
          tools: [{ functionDeclarations: PROVIDER_ONBOARDING_DECLARATIONS }],
          inputAudioTranscription: {},
          outputAudioTranscription: {},
        }
        const tokenRes = await mintGeminiEphemeralToken(geminiKey, liveSetup, voiceName)
        if (!tokenRes.ok || !tokenRes.wsUrl || !tokenRes.token) {
          return jsonResp(
            {
              success: false,
              fallback_to_text: true,
              error_code: "ephemeral_token_failed",
              error: "Live onboarding voice unavailable right now. Use the step-by-step form below.",
              debug_reason: tokenRes.error ?? null,
            },
            503,
          )
        }
        await logExecution(supabaseAdmin, {
          userId: callerId,
          assistantRole: "provider",
          conversationId: String(ctx.conversation.id),
          actionName: "gemini_live_provider_onboarding_session",
          actionLevel: 1,
          outcome: "success",
          latencyMs: Date.now() - startedAt,
        }).catch(() => null)

        return jsonResp({
          success: true,
          assistant_role: "provider_onboarding",
          model: GEMINI_LIVE_MODEL,
          ws_url: tokenRes.wsUrl,
          ephemeral_token: tokenRes.token,
          expire_time: tokenRes.expireTime,
          api_version: tokenRes.apiVersion,
          setup_required: tokenRes.setupRequired,
          live_setup: liveSetup,
          conversation: { ...ctx.conversation, active_draft: onboardingDraft },
          onboarding_draft: onboardingDraft,
          missing_fields: computeMissingProviderFields(onboardingDraft),
          categories: ctx.activeCats,
          ai_enabled: gov.ai_enabled,
          actions_enabled: gov.actions_enabled,
        })
      }

      const draft: DraftPlan = (ctx.conversation.active_draft && typeof ctx.conversation.active_draft === "object")
        ? { ...(ctx.conversation.active_draft as Record<string, unknown>) }
        : {}

      // Seed saved/pinned address ONLY if draft has no address yet; mark address_confirmed=false so
      // customer gets a polite readback ("Use This Location" or "Change Location") for this request.
      if (!draft.full_address && typeof body.full_address === "string" && body.full_address.trim()) {
        draft.full_address = sanitizeUntrustedText(body.full_address, 220)
        if (typeof body.city_area === "string" && body.city_area.trim()) {
          draft.city_area = sanitizeUntrustedText(body.city_area, 80)
        }
        if (typeof body.lat === "number" && Number.isFinite(body.lat)) draft.lat = body.lat
        if (typeof body.lng === "number" && Number.isFinite(body.lng)) draft.lng = body.lng
        draft.address_confirmed = false
      } else if (draft.address_confirmed === undefined) {
        draft.address_confirmed = false
      }

      await supabaseUser
        .from("ai_conversations")
        .update({ active_draft: draft, updated_at: new Date().toISOString() })
        .eq("id", ctx.conversation.id)
        .eq("customer_id", callerId)

      const systemText = buildSystemInstructionText({
        clock,
        langPref,
        activeCats: ctx.activeCats,
        draft,
        bookingsSummary: ctx.bookingsSummary,
        memorySummary: ctx.memorySummary,
      })

      const voiceName = typeof body.voice_name === "string" && body.voice_name.trim()
        ? body.voice_name.trim()
        : "Aoede"

      const liveSetup = {
        model: GEMINI_LIVE_MODEL,
        generationConfig: {
          responseModalities: ["AUDIO"],
          speechConfig: {
            voiceConfig: {
              prebuiltVoiceConfig: { voiceName },
            },
          },
        },
        systemInstruction: {
          parts: [{ text: systemText }],
        },
        tools: [{ functionDeclarations: GEMINI_FUNCTION_DECLARATIONS }],
        inputAudioTranscription: {},
        outputAudioTranscription: {},
      }

      const tokenRes = await mintGeminiEphemeralToken(geminiKey, liveSetup, voiceName)
      if (!tokenRes.ok || !tokenRes.wsUrl || !tokenRes.token) {
        await logExecution(supabaseAdmin, {
          userId: callerId,
          conversationId: String(ctx.conversation.id),
          outcome: "failed",
          latencyMs: Date.now() - startedAt,
          errorCode: "ephemeral_token_failed",
        }).catch(() => null)
        return jsonResp(
          {
            success: false,
            fallback_to_text: true,
            error_code: "ephemeral_token_failed",
            error: "Live voice connection unavailable right now. Switched cleanly to text concierge.",
            debug_reason: tokenRes.error ?? null,
          },
          503,
        )
      }

      await logExecution(supabaseAdmin, {
        userId: callerId,
        conversationId: String(ctx.conversation.id),
        actionName: "gemini_live_create_session",
        actionLevel: 1,
        outcome: "success",
        latencyMs: Date.now() - startedAt,
      }).catch(() => null)

      return jsonResp({
        success: true,
        model: GEMINI_LIVE_MODEL,
        ws_url: tokenRes.wsUrl,
        ephemeral_token: tokenRes.token,
        expire_time: tokenRes.expireTime,
        api_version: tokenRes.apiVersion,
        setup_required: tokenRes.setupRequired,
        live_setup: liveSetup,
        conversation: { ...ctx.conversation, active_draft: draft },
        draft,
        pending_confirmation: ctx.pendingConfirmation,
        bookings: ctx.bookingsSummary,
        home_memory: ctx.memorySummary,
        categories: ctx.activeCats,
        ai_enabled: gov.ai_enabled,
        actions_enabled: gov.actions_enabled,
        smart_booking_enabled: gov.smart_booking_enabled,
      })
    }

    // =========================================================================
    // MODE 2: execute_tool -> Deterministic backend execution for Gemini toolCall
    // =========================================================================
    if (mode === "execute_tool") {
      const toolName = typeof body.tool_name === "string" ? body.tool_name.trim() : ""
      const allowedLevels = isOnboarding ? PROVIDER_ONBOARDING_TOOL_LEVELS : CUSTOMER_TOOL_LEVELS
      const actionLevel = allowedLevels[toolName]
      if (!actionLevel) {
        return jsonResp({ success: false, error: `Tool "${toolName}" is not allowlisted for ${isOnboarding ? "provider_onboarding" : "customer"}.` }, 403)
      }

      const convId = typeof body.conversation_id === "string" ? body.conversation_id.trim() : null
      const toolArgs = (body.arguments && typeof body.arguments === "object" ? body.arguments : {}) as Record<string, unknown>
      const ctx = await loadCustomerContext(convId)
      const conversationId = String(ctx.conversation.id)
      const clock = getKarachiClock()

      if (isOnboarding) {
        const draft: ProviderOnboardingDraft = sanitizeOnboardingDraft(ctx.conversation.active_draft)
        const clientDocs = (body.onboarding_state && typeof body.onboarding_state === "object")
          ? (body.onboarding_state as Record<string, unknown>)
          : null
        if (clientDocs) {
          if (typeof clientDocs.has_cnic_number === "boolean") draft.has_cnic_number = clientDocs.has_cnic_number
          if (typeof clientDocs.has_date_of_birth === "boolean") draft.has_date_of_birth = clientDocs.has_date_of_birth
          if (typeof clientDocs.has_payout_account_number === "boolean") draft.has_payout_account_number = clientDocs.has_payout_account_number
          if (typeof clientDocs.has_profile_photo === "boolean") draft.has_profile_photo = clientDocs.has_profile_photo
          if (typeof clientDocs.has_cnic_front === "boolean") draft.has_cnic_front = clientDocs.has_cnic_front
          if (typeof clientDocs.has_cnic_back === "boolean") draft.has_cnic_back = clientDocs.has_cnic_back
          if (typeof clientDocs.has_business_photo === "boolean") draft.has_business_photo = clientDocs.has_business_photo
        }

        let resultObj: Record<string, unknown> = {}
        let requestedDocTarget: string | null = null
        let requestedDocSourceHint: string | null = null
        let requestLocationPin = false

        if (toolName === "get_service_catalog") {
          resultObj = { categories: ctx.activeCats }
        } else if (toolName === "update_provider_onboarding_draft") {
          if (typeof toolArgs.full_name === "string" && toolArgs.full_name.trim()) {
            draft.full_name = sanitizeUntrustedText(toolArgs.full_name, 80)
          }
          if (typeof toolArgs.city_area === "string" && toolArgs.city_area.trim()) {
            draft.city_area = sanitizeUntrustedText(toolArgs.city_area, 80)
          }
          if (typeof toolArgs.home_address === "string" && toolArgs.home_address.trim()) {
            const nextAddr = sanitizeUntrustedText(toolArgs.home_address, 220)
            if (nextAddr !== draft.home_address) {
              draft.home_address = nextAddr
              draft.lat = null
              draft.lng = null
            }
          }
          if (Array.isArray(toolArgs.service_categories)) {
            const cats = toolArgs.service_categories
              .filter((c): c is string => typeof c === "string" && ALLOWED_VERTICALS.has(c.trim()))
              .map((c) => c.trim())
            if (cats.length > 0) draft.service_categories = Array.from(new Set(cats))
          }
          if (typeof toolArgs.years_of_experience === "number" && Number.isFinite(toolArgs.years_of_experience)) {
            draft.years_of_experience = Math.max(0, Math.min(70, Math.round(toolArgs.years_of_experience)))
          }
          if (typeof toolArgs.service_radius_km === "number" && Number.isFinite(toolArgs.service_radius_km)) {
            draft.service_radius_km = Math.max(2, Math.min(40, Math.round(toolArgs.service_radius_km)))
          }
          if (typeof toolArgs.business_name === "string" && toolArgs.business_name.trim()) {
            draft.business_name = sanitizeUntrustedText(toolArgs.business_name, 80)
          }
          if (typeof toolArgs.bio === "string" && toolArgs.bio.trim()) {
            draft.bio = sanitizeUntrustedText(toolArgs.bio, 260)
          }
          if (typeof toolArgs.reference_name === "string" && toolArgs.reference_name.trim()) {
            draft.reference_name = sanitizeUntrustedText(toolArgs.reference_name, 80)
          }
          if (toolArgs.payout_method !== undefined) {
            const pm = normalizePayoutMethod(toolArgs.payout_method)
            if (pm) {
              draft.payout_method = pm
              if (pm === "Cash") draft.has_payout_account_number = false
            }
          }
          if (typeof toolArgs.focused_card === "string" && ONBOARDING_FOCUS_CARDS.has(toolArgs.focused_card)) {
            draft.focused_card = toolArgs.focused_card
          }
          const sanitizedDraft = sanitizeOnboardingDraft(draft)
          await supabaseUser
            .from("ai_conversations")
            .update({ active_draft: sanitizedDraft, updated_at: new Date().toISOString() })
            .eq("id", conversationId)
            .eq("customer_id", callerId)
          const missing = computeMissingProviderFields(sanitizedDraft)
          const sensitiveMissing: string[] = []
          if (missing.includes("cnic_number") || missing.includes("date_of_birth")) sensitiveMissing.push("identity")
          if (missing.includes("payout_account_number")) sensitiveMissing.push("payout")
          resultObj = {
            updated_draft: sanitizedDraft,
            missing_fields: missing,
            ...(sensitiveMissing.length > 0
              ? { guide_user_to_native_cards: sensitiveMissing, privacy_note: "Guide the technician to enter CNIC/DOB or wallet number directly in the secure on-screen fields rather than speaking them." }
              : {}),
          }
        } else if (toolName === "request_location_pin") {
          if (typeof toolArgs.city_area === "string" && toolArgs.city_area.trim()) {
            draft.city_area = sanitizeUntrustedText(toolArgs.city_area, 80)
          }
          if (typeof toolArgs.home_address === "string" && toolArgs.home_address.trim()) {
            draft.home_address = sanitizeUntrustedText(toolArgs.home_address, 220)
            draft.lat = null
            draft.lng = null
          }
          draft.focused_card = "location"
          requestLocationPin = true
          const sanitizedDraft = sanitizeOnboardingDraft(draft)
          await supabaseUser
            .from("ai_conversations")
            .update({ active_draft: sanitizedDraft, updated_at: new Date().toISOString() })
            .eq("id", conversationId)
            .eq("customer_id", callerId)
          resultObj = { location_pin_requested: true, city_area: sanitizedDraft.city_area ?? null, home_address: sanitizedDraft.home_address ?? null }
        } else if (toolName === "request_document_capture") {
          const targetRaw = typeof toolArgs.target === "string" ? toolArgs.target.trim().toLowerCase() : "profile_photo"
          requestedDocTarget = ONBOARDING_DOC_TARGETS.has(targetRaw) && targetRaw !== "none" ? targetRaw : "profile_photo"
          requestedDocSourceHint = typeof toolArgs.source_hint === "string" ? toolArgs.source_hint.trim().toLowerCase() : "choose"
          draft.focused_card = "documents"
          const sanitizedDraft = sanitizeOnboardingDraft(draft)
          await supabaseUser
            .from("ai_conversations")
            .update({ active_draft: sanitizedDraft, updated_at: new Date().toISOString() })
            .eq("id", conversationId)
            .eq("customer_id", callerId)
          resultObj = {
            document_prompt_shown: true,
            target: requestedDocTarget,
            source_hint: requestedDocSourceHint,
            message: `Shown user-approved Camera & Library upload controls for ${requestedDocTarget}. Wait for the technician to upload via native controls without reading document details aloud.`,
          }
        } else if (toolName === "prepare_provider_submission_review") {
          const missing = computeMissingProviderFields(draft)
          if (missing.length > 0) {
            const firstMissing = missing[0]
            draft.focused_card = ["full_name", "cnic_number", "date_of_birth"].includes(firstMissing)
              ? "identity"
              : ["city_area", "home_address"].includes(firstMissing)
                ? "location"
                : ["service_categories", "years_of_experience", "service_radius_km"].includes(firstMissing)
                  ? "skills"
                  : ["profile_photo", "cnic_front", "cnic_back"].includes(firstMissing)
                    ? "documents"
                    : "payout"
            if (["profile_photo", "cnic_front", "cnic_back"].includes(firstMissing)) {
              requestedDocTarget = firstMissing
              requestedDocSourceHint = "choose"
            }
            if (firstMissing === "home_address" || firstMissing === "city_area") {
              requestLocationPin = true
            }
            const sanitizedDraft = sanitizeOnboardingDraft(draft)
            await supabaseUser
              .from("ai_conversations")
              .update({ active_draft: sanitizedDraft, updated_at: new Date().toISOString() })
              .eq("id", conversationId)
              .eq("customer_id", callerId)
            resultObj = {
              ready: false,
              missing_fields: missing,
              focused_card: sanitizedDraft.focused_card,
              ...(draft.focused_card === "identity" || draft.focused_card === "payout"
                ? { guide_user_to_native_field: true }
                : {}),
            }
          } else {
            draft.focused_card = "review"
            const sanitizedDraft = sanitizeOnboardingDraft(draft)
            await supabaseUser
              .from("ai_conversations")
              .update({ active_draft: sanitizedDraft, updated_at: new Date().toISOString() })
              .eq("id", conversationId)
              .eq("customer_id", callerId)
            resultObj = {
              ready: true,
              focused_card: "review",
              message: "All required details and photos are ready. Ask the technician to review the summary card, tick the consent checkbox, and tap Submit for Operations Review.",
            }
          }
        }

        const safeOutDraft = sanitizeOnboardingDraft(draft)
        await logExecution(supabaseAdmin, {
          userId: callerId,
          assistantRole: "provider",
          conversationId,
          actionName: toolName,
          actionLevel,
          outcome: resultObj.error ? "failed" : "success",
          latencyMs: Date.now() - startedAt,
          errorCode: resultObj.error ? "tool_error" : null,
        }).catch(() => null)

        return jsonResp({
          success: true,
          assistant_role: "provider_onboarding",
          conversation_id: conversationId,
          tool_name: toolName,
          action_level: actionLevel,
          tool_response: resultObj,
          onboarding_draft: safeOutDraft,
          missing_fields: computeMissingProviderFields(safeOutDraft),
          requested_document_target: requestedDocTarget,
          requested_document_source_hint: requestedDocSourceHint,
          request_location_pin: requestLocationPin,
        })
      }

      let draft: DraftPlan = (ctx.conversation.active_draft && typeof ctx.conversation.active_draft === "object")
        ? { ...(ctx.conversation.active_draft as Record<string, unknown>) }
        : {}
      const prevDraft: DraftPlan = { ...draft }

      // Only seed default customer address when draft does NOT already hold an address or confirmation.
      if (!draft.full_address && !draft.address_confirmed) {
        if (typeof body.city_area === "string" && body.city_area.trim()) {
          draft.city_area = sanitizeUntrustedText(body.city_area, 80)
        }
        if (typeof body.full_address === "string" && body.full_address.trim()) {
          draft.full_address = sanitizeUntrustedText(body.full_address, 220)
        }
        if (typeof body.lat === "number" && Number.isFinite(body.lat)) draft.lat = body.lat
        if (typeof body.lng === "number" && Number.isFinite(body.lng)) draft.lng = body.lng
      }

      let resultObj: Record<string, unknown> = {}
      let pendingConfirmation: Record<string, unknown> | null = ctx.pendingConfirmation
      let requiresAddressModal = false
      let addressModalMode: string | null = null
      let staleConfirmationsInvalidated = false
      if (toolName !== "update_service_draft" && hasMaterialBookingDraftChange(prevDraft, draft)) {
        const sup = await invalidatePendingBookingConfirmations(supabaseAdmin, conversationId, callerId)
        if (sup) {
          staleConfirmationsInvalidated = true
          pendingConfirmation = null
        }
      }
      const structuredCards: Record<string, unknown> = {}

      if (toolName === "get_service_catalog") {
        resultObj = { categories: ctx.activeCats }
        structuredCards.categories = ctx.activeCats
      } else if (toolName === "get_home_memory") {
        const catFilter = typeof toolArgs.category_id === "string" ? toolArgs.category_id : null
        const filtered = catFilter ? ctx.memorySummary.filter((m) => m.category_id === catFilter) : ctx.memorySummary
        resultObj = { history: filtered }
        structuredCards.home_memory = filtered
      } else if (toolName === "get_customer_bookings") {
        const activeOnly = Boolean(toolArgs.active_only)
        const list = activeOnly
          ? ctx.bookingsSummary.filter((j) => !["completed", "cancelled"].includes(String(j.status).toLowerCase()))
          : ctx.bookingsSummary
        resultObj = { bookings: list }
        structuredCards.bookings = list
        const actionable = list.find((b) =>
          ["accepted", "on_the_way", "arrived", "in_progress", "awaiting_confirmation", "searching"].includes(String(b.status).toLowerCase()),
        )
        if (actionable) {
          const st = String(actionable.status).toLowerCase()
          structuredCards.navigation = {
            destination: st === "searching"
              ? "offers"
              : (actionable.quoted_repair_price_rs && !actionable.quote_approved ? "quote_review" : (["accepted", "on_the_way", "arrived"].includes(st) ? "tracking" : "activity")),
            job_id: actionable.id,
            service_title: actionable.service_title,
          }
        }
      } else if (toolName === "get_job_offers" || toolName === "compare_job_offers") {
        const jobId = String(toolArgs.job_id ?? "")
        const strategy = typeof toolArgs.strategy === "string" && ALLOWED_RANK_STRATEGIES.has(toolArgs.strategy)
          ? toolArgs.strategy
          : "best_overall"
        const maxPriceFilter = typeof toolArgs.max_price_rs === "number" && Number.isFinite(toolArgs.max_price_rs)
          ? Math.max(200, Math.round(toolArgs.max_price_rs))
          : null
        const minRatingFilter = typeof toolArgs.min_rating === "number" && Number.isFinite(toolArgs.min_rating)
          ? Math.max(0, Math.min(5, toolArgs.min_rating))
          : null

        const { data: ownJob } = await supabaseUser
          .from("jobs")
          .select("id, category_id, service_title, budget_rs, booking_type, status")
          .eq("id", jobId)
          .eq("customer_id", callerId)
          .maybeSingle()

        if (!ownJob) {
          resultObj = { error: "Booking not found in your account." }
        } else {
          const { data: rpcRows } = await supabaseUser.rpc("rank_job_offers", {
            p_job_id: jobId,
            p_strategy: strategy,
            p_max_price_rs: maxPriceFilter,
            p_min_rating: minRatingFilter,
            p_prior_provider_id: null,
          })
          const rankedRows = Array.isArray(rpcRows) ? (rpcRows as Array<Record<string, unknown>>) : []
          const formatted = rankedRows
            .filter((r) => Boolean(r.eligible))
            .map((r) => ({
              id: r.offer_id,
              job_id: r.job_id,
              provider_id: r.provider_id,
              provider_name: sanitizeUntrustedText(r.provider_name ?? "Technician", 60),
              effective_price_rs: Number(r.effective_price_rs ?? 0),
              price_scope: r.price_scope,
              provider_rating: Number(r.provider_rating ?? 0),
              rating_count: Number(r.rating_count ?? 0),
              completed_jobs: Number(r.completed_jobs ?? 0),
              distance_km: r.distance_km != null ? Math.round(Number(r.distance_km) * 10) / 10 : null,
              proximity_source: String(r.proximity_source ?? "uncertain"),
              is_prior_provider: Boolean(r.is_prior_provider),
              prior_positive_history: Boolean(r.prior_positive_history),
              proposed_availability: sanitizeUntrustedText(r.proposed_availability ?? "", 80),
              offer_note: sanitizeUntrustedText(r.offer_note ?? "", 120),
              version: Number(r.offer_version ?? 1),
              is_recommended: Boolean(r.is_recommended),
              recommendation_reason: sanitizeUntrustedText(r.recommendation_reason ?? "", 160),
            }))

          resultObj = {
            job_id: jobId,
            service_title: ownJob.service_title,
            booking_type: ownJob.booking_type,
            customer_budget_rs: Number(ownJob.budget_rs ?? 1000),
            strategy,
            offer_count: formatted.length,
            offers: formatted,
            recommended_offer: formatted.find((o) => o.is_recommended) ?? formatted[0] ?? null,
          }
          structuredCards.offers = {
            job_id: jobId,
            service_title: ownJob.service_title,
            strategy,
            offers_count: formatted.length,
            items: formatted,
          }
          structuredCards.navigation = {
            destination: "offers",
            job_id: jobId,
            service_title: ownJob.service_title,
          }
        }
      } else if (toolName === "get_smart_booking_status") {
        const jobId = String(toolArgs.job_id ?? "")
        const { data: disp, error: dErr } = await supabaseUser.rpc("get_customer_dispatch_status", { p_job_id: jobId })
        resultObj = dErr || !disp ? { error: dErr?.message ?? "Unable to fetch dispatch status." } : (disp as Record<string, unknown>)
        if (!resultObj.error) structuredCards.smart_booking_status = resultObj
      } else if (toolName === "explain_booking_status") {
        const jobId = String(toolArgs.job_id ?? "")
        const { data: ownJob } = await supabaseUser
          .from("jobs")
          .select("id, status, category_id, service_title, booking_type, dispatch_mode, quoted_repair_price_rs, quote_approved_at, city_area, preferred_schedule, provider_name")
          .eq("id", jobId)
          .eq("customer_id", callerId)
          .maybeSingle()
        if (!ownJob) {
          resultObj = { error: "Booking not found in your account." }
        } else {
          const { count } = await supabaseUser
            .from("job_offers")
            .select("id", { count: "exact", head: true })
            .eq("job_id", ownJob.id)
            .eq("status", "pending")
          resultObj = { job: ownJob, pending_offers_count: count ?? 0 }
          structuredCards.booking_status = resultObj
        }
      } else if (toolName === "check_prior_technician_availability") {
        const priorJobId = String(toolArgs.prior_job_id ?? "")
        const { data: prior } = await supabaseUser
          .from("jobs")
          .select("id, category_id, asset_name, provider_id, provider_name")
          .eq("id", priorJobId)
          .eq("customer_id", callerId)
          .eq("status", "completed")
          .maybeSingle()
        if (!prior || !prior.provider_id) {
          resultObj = { found: false }
        } else {
          const { data: prov } = await supabaseAdmin
            .from("service_providers")
            .select("id, full_name, status, is_online, avg_rating")
            .eq("id", prior.provider_id)
            .maybeSingle()
          const approved = prov && ["approved", "active"].includes(String(prov.status).toLowerCase())
          resultObj = {
            found: Boolean(prov),
            prior_job_id: prior.id,
            asset_name: prior.asset_name,
            provider_name: prov?.full_name ?? prior.provider_name,
            is_approved: Boolean(approved),
            is_online: Boolean(approved && prov?.is_online === true),
            avg_rating: prov?.avg_rating ?? null,
          }
        }
      } else if (toolName === "update_service_draft") {
        if (toolArgs.reset_draft === true) {
          draft = {
            city_area: draft.city_area ?? null,
            full_address: draft.full_address ?? null,
            lat: draft.lat ?? null,
            lng: draft.lng ?? null,
          }
        }
        if (typeof toolArgs.category_id === "string" && ALLOWED_VERTICALS.has(toolArgs.category_id)) {
          const prevCat = draft.category_id
          const nextCat = toolArgs.category_id
          draft.category_id = nextCat
          draft.category_title = ID_TO_VERTICAL[nextCat]
          const catRow = ctx.activeCats.find((c) => c.category_id === nextCat)
          if (prevCat && prevCat !== nextCat) {
            if (typeof toolArgs.asset_name !== "string" || !toolArgs.asset_name.trim()) draft.asset_name = null
            draft.related_prior_job_id = null
            draft.prior_service_context = null
            draft.use_prior_context = false
          }
          if (catRow) {
            if (!draft.booking_type) draft.booking_type = String(catRow.default_booking_type ?? "custom_quote")
            draft.diagnostic_fee_rs = Number(catRow.default_diagnostic_fee_rs ?? 400)
          }
        }
        if (typeof toolArgs.specific_problem === "string" && toolArgs.specific_problem.trim()) {
          draft.specific_problem = sanitizeUntrustedText(toolArgs.specific_problem, 120)
        }
        if (typeof toolArgs.service_note === "string" && toolArgs.service_note.trim()) {
          draft.service_note = sanitizeUntrustedText(toolArgs.service_note, 350)
        }
        if (typeof toolArgs.asset_name === "string" && toolArgs.asset_name.trim()) {
          draft.asset_name = sanitizeUntrustedText(toolArgs.asset_name, 80)
        }
        if (typeof toolArgs.booking_type === "string" && ALLOWED_BOOKING_TYPES.has(toolArgs.booking_type)) {
          draft.booking_type = toolArgs.booking_type
          draft.dispatch_mode = toolArgs.booking_type === "instant" ? "fastest_available" : (draft.dispatch_mode ?? "compare_offers")
        }
        if (typeof toolArgs.dispatch_mode === "string" && ALLOWED_DISPATCH_MODES.has(toolArgs.dispatch_mode)) {
          draft.dispatch_mode = toolArgs.dispatch_mode
        }
        const validDate = validateKarachiDate(toolArgs.requested_date_iso, clock.todayIso)
        if (validDate) draft.requested_date_iso = validDate
        if (typeof toolArgs.preferred_time_window === "string" && ALLOWED_WINDOWS.has(toolArgs.preferred_time_window)) {
          draft.preferred_time_window = toolArgs.preferred_time_window
        }
        if (typeof toolArgs.schedule_flexibility === "string" && ALLOWED_FLEXIBILITY.has(toolArgs.schedule_flexibility)) {
          draft.schedule_flexibility = toolArgs.schedule_flexibility
        }
        if (typeof toolArgs.urgency === "string" && ALLOWED_URGENCY.has(toolArgs.urgency)) {
          draft.urgency = toolArgs.urgency
        }
        if (typeof toolArgs.explicit_budget_rs === "number" && Number.isFinite(toolArgs.explicit_budget_rs) &&
            toolArgs.explicit_budget_rs >= 200 && toolArgs.explicit_budget_rs <= 500000) {
          draft.explicit_budget_rs = Math.round(toolArgs.explicit_budget_rs)
        }
        let spokenAddressChanged = false
        if (typeof toolArgs.city_area === "string" && toolArgs.city_area.trim()) {
          draft.city_area = sanitizeUntrustedText(toolArgs.city_area, 80)
        }
        if (typeof toolArgs.full_address === "string" && toolArgs.full_address.trim()) {
          const nextAddr = sanitizeUntrustedText(toolArgs.full_address, 220)
          if (nextAddr.toLowerCase() !== String(prevDraft.full_address ?? "").trim().toLowerCase()) {
            spokenAddressChanged = true
            draft.full_address = nextAddr
            // Never reuse old coordinates for a different spoken address
            draft.lat = typeof toolArgs.lat === "number" && Number.isFinite(toolArgs.lat) ? toolArgs.lat : null
            draft.lng = typeof toolArgs.lng === "number" && Number.isFinite(toolArgs.lng) ? toolArgs.lng : null
            draft.address_confirmed = Boolean(toolArgs.confirm_address === true && draft.lat != null && draft.lng != null)
          }
        }
        if (typeof toolArgs.lat === "number" && Number.isFinite(toolArgs.lat)) draft.lat = toolArgs.lat
        if (typeof toolArgs.lng === "number" && Number.isFinite(toolArgs.lng)) draft.lng = toolArgs.lng
        if (toolArgs.confirm_address === true && draft.full_address && !spokenAddressChanged) {
          draft.address_confirmed = true
        }
        if (typeof toolArgs.hazard_category === "string" && ALLOWED_HAZARDS.has(toolArgs.hazard_category)) {
          draft.hazard_category = toolArgs.hazard_category
          draft.is_safety_sensitive = toolArgs.hazard_category !== "none"
          draft.safety_notice = getVettedHazardNotice(toolArgs.hazard_category, langPref)
        }
        if (typeof toolArgs.related_prior_job_id === "string") {
          const matchedMem = ctx.memorySummary.find((m) => m.prior_job_id === toolArgs.related_prior_job_id)
          if (matchedMem) {
            draft.related_prior_job_id = String(matchedMem.prior_job_id)
            draft.prior_service_context = `Prior ${matchedMem.asset_name || matchedMem.service_title} completed earlier`
            draft.use_prior_context = toolArgs.use_prior_context !== false
          }
        }
        draft.preferred_schedule_label = formatScheduleLabel(draft.requested_date_iso, draft.preferred_time_window)
        const materialChanged = hasMaterialBookingDraftChange(prevDraft, draft, toolArgs.reset_draft === true)
        if (materialChanged) {
          const sup = await invalidatePendingBookingConfirmations(supabaseAdmin, conversationId, callerId)
          if (sup || pendingConfirmation) {
            staleConfirmationsInvalidated = sup || staleConfirmationsInvalidated
            pendingConfirmation = null
          }
        }
        await supabaseUser
          .from("ai_conversations")
          .update({ active_draft: draft, updated_at: new Date().toISOString() })
          .eq("id", conversationId)
          .eq("customer_id", callerId)
        resultObj = { updated_draft: draft, stale_confirmations_invalidated: staleConfirmationsInvalidated }
        structuredCards.draft = draft
      } else if (toolName === "confirm_draft_address") {
        if (!draft.full_address) {
          requiresAddressModal = true
          addressModalMode = "missing"
          resultObj = {
            confirmed: false,
            requires_address_modal: true,
            address_modal_mode: "missing",
          }
        } else {
          draft.address_confirmed = true
          await supabaseUser
            .from("ai_conversations")
            .update({ active_draft: draft, updated_at: new Date().toISOString() })
            .eq("id", conversationId)
            .eq("customer_id", callerId)
          resultObj = { confirmed: true, updated_draft: draft }
          structuredCards.draft = draft
        }
      } else if (toolName === "prepare_booking_submission") {
        if (!draft.category_id || !ALLOWED_VERTICALS.has(draft.category_id)) {
          resultObj = { ready: false, missing: "category_id" }
        } else if (!draft.specific_problem && !draft.service_note) {
          resultObj = { ready: false, missing: "specific_problem" }
        } else if (!draft.full_address) {
          requiresAddressModal = true
          addressModalMode = "missing"
          resultObj = {
            ready: false,
            missing: "full_address",
            requires_address_modal: true,
            address_modal_mode: "missing",
            message: "Address pop-up shown to customer. Ask them to enter or speak their street address so you can save it and prepare their confirmation.",
          }
        } else if (draft.address_confirmed !== true) {
          requiresAddressModal = true
          addressModalMode = "confirm_saved"
          resultObj = {
            ready: false,
            missing: "address_confirmation",
            requires_address_modal: true,
            address_modal_mode: "confirm_saved",
            saved_address: draft.full_address,
            saved_city_area: draft.city_area ?? null,
            has_gps_pin: Boolean(draft.lat != null && draft.lng != null),
            message: `Saved location readback modal shown: "${draft.full_address}" (${draft.city_area ?? "Islamabad"}). Read this address back to the customer and offer Use This Location or Change Location.`,
          }
        } else {
          const catRow = ctx.activeCats.find((c) => c.category_id === draft.category_id)
          const budget = draft.explicit_budget_rs ?? Number(catRow?.price_min_rs ?? 1000)
          const payload = {
            category_id: draft.category_id,
            service_title: draft.specific_problem ?? ID_TO_VERTICAL[draft.category_id],
            description: draft.service_note ?? draft.specific_problem ?? "Home repair request",
            city_area: draft.city_area ?? "Islamabad",
            full_address: draft.full_address,
            lat: draft.lat ?? null,
            lng: draft.lng ?? null,
            budget_rs: budget,
            booking_type: draft.booking_type ?? String(catRow?.default_booking_type ?? "custom_quote"),
            diagnostic_fee_rs: draft.diagnostic_fee_rs ?? Number(catRow?.default_diagnostic_fee_rs ?? 400),
            dispatch_mode: draft.dispatch_mode ?? (draft.booking_type === "instant" ? "fastest_available" : "compare_offers"),
            urgency: draft.urgency ?? "standard",
            requested_date: draft.requested_date_iso ?? null,
            preferred_time_window: draft.preferred_time_window ?? null,
            preferred_schedule: draft.preferred_schedule_label ?? formatScheduleLabel(draft.requested_date_iso, draft.preferred_time_window),
            schedule_flexibility: draft.schedule_flexibility ?? "same_day",
            asset_name: draft.asset_name ?? null,
            is_safety_sensitive: Boolean(draft.is_safety_sensitive),
            related_prior_job_id: draft.use_prior_context ? draft.related_prior_job_id ?? null : null,
            prior_service_context: draft.use_prior_context ? draft.prior_service_context ?? null : null,
          }
          pendingConfirmation = await createConfirmation(supabaseAdmin, {
            conversationId,
            customerId: callerId,
            actionName: "submit_service_request",
            payload,
          })
          structuredCards.confirmation = pendingConfirmation
          resultObj = { confirmation_created: true, confirmation_id: pendingConfirmation.id, summary: payload }
        }
      } else if (toolName === "prepare_accept_offer") {
        const jobId = String(toolArgs.job_id ?? "")
        const offerId = String(toolArgs.offer_id ?? "")
        const { data: ownJob } = await supabaseUser.from("jobs").select("id, status, service_title").eq("id", jobId).eq("customer_id", callerId).maybeSingle()
        const { data: offer } = await supabaseUser.from("job_offers").select("*").eq("id", offerId).eq("job_id", jobId).maybeSingle()
        if (!ownJob || !offer || String(ownJob.status).toLowerCase() !== "searching" || String(offer.status).toLowerCase() !== "pending") {
          resultObj = { error: "Offer is not active or not in your account." }
        } else {
          const payload = {
            job_id: jobId,
            service_title: ownJob.service_title,
            offer_id: offerId,
            provider_name: sanitizeUntrustedText(offer.provider_name, 60),
            expected_price_rs: Number(offer.counter_price_rs ?? offer.offer_price_rs ?? 0),
            expected_version: Number(offer.version ?? 1),
          }
          pendingConfirmation = await createConfirmation(supabaseAdmin, {
            conversationId,
            customerId: callerId,
            actionName: "accept_job_offer",
            payload,
            targetJobId: jobId,
            targetOfferId: offerId,
            expectedVersion: Number(offer.version ?? 1),
          })
          structuredCards.confirmation = pendingConfirmation
          resultObj = { confirmation_created: true, confirmation_id: pendingConfirmation.id, summary: payload }
        }
      } else if (toolName === "prepare_approve_quote") {
        const jobId = String(toolArgs.job_id ?? "")
        const { data: ownJob } = await supabaseUser
          .from("jobs")
          .select("id, service_title, quoted_repair_price_rs, diagnostic_fee_rs, quote_approved_at, provider_name")
          .eq("id", jobId)
          .eq("customer_id", callerId)
          .maybeSingle()
        if (!ownJob || !ownJob.quoted_repair_price_rs || ownJob.quote_approved_at) {
          resultObj = { error: "No pending diagnostic quote on this booking." }
        } else {
          const payload = {
            job_id: jobId,
            service_title: ownJob.service_title,
            provider_name: ownJob.provider_name,
            diagnostic_fee_rs: ownJob.diagnostic_fee_rs,
            quoted_repair_price_rs: ownJob.quoted_repair_price_rs,
          }
          pendingConfirmation = await createConfirmation(supabaseAdmin, {
            conversationId,
            customerId: callerId,
            actionName: "approve_diagnostic_quote",
            payload,
            targetJobId: jobId,
          })
          structuredCards.confirmation = pendingConfirmation
          resultObj = { confirmation_created: true, confirmation_id: pendingConfirmation.id, summary: payload }
        }
      } else if (toolName === "prepare_cancel_booking") {
        const jobId = String(toolArgs.job_id ?? "")
        const { data: ownJob } = await supabaseUser
          .from("jobs")
          .select("id, service_title, status")
          .eq("id", jobId)
          .eq("customer_id", callerId)
          .maybeSingle()
        if (!ownJob || !["searching", "accepted", "on_the_way"].includes(String(ownJob.status).toLowerCase())) {
          resultObj = { error: "Booking cannot be cancelled at its current stage." }
        } else {
          const payload = {
            job_id: jobId,
            service_title: ownJob.service_title,
            current_status: ownJob.status,
            reason: sanitizeUntrustedText(toolArgs.reason ?? "Cancelled via Live Concierge", 160),
          }
          pendingConfirmation = await createConfirmation(supabaseAdmin, {
            conversationId,
            customerId: callerId,
            actionName: "cancel_booking",
            payload,
            targetJobId: jobId,
          })
          structuredCards.confirmation = pendingConfirmation
          resultObj = { confirmation_created: true, confirmation_id: pendingConfirmation.id, summary: payload }
        }
      } else if (toolName === "prepare_reschedule_booking") {
        const jobId = String(toolArgs.job_id ?? "")
        const { data: ownJob } = await supabaseUser
          .from("jobs")
          .select("id, service_title, status, requested_date, preferred_time_window")
          .eq("id", jobId)
          .eq("customer_id", callerId)
          .maybeSingle()
        const validDate = validateKarachiDate(toolArgs.requested_date_iso, clock.todayIso)
        const validWin = typeof toolArgs.preferred_time_window === "string" && ALLOWED_WINDOWS.has(toolArgs.preferred_time_window)
          ? toolArgs.preferred_time_window
          : null
        if (!ownJob || !["searching", "accepted"].includes(String(ownJob.status).toLowerCase())) {
          resultObj = { error: "Only searching or accepted bookings can be rescheduled." }
        } else if (!validDate && !validWin) {
          resultObj = { error: "Specify a valid upcoming date or time window." }
        } else {
          const nextDate = validDate ?? (ownJob.requested_date as string | null)
          const nextWin = validWin ?? (ownJob.preferred_time_window as string | null)
          const payload = {
            job_id: jobId,
            service_title: ownJob.service_title,
            requested_date_iso: nextDate,
            preferred_time_window: nextWin,
            preferred_schedule: formatScheduleLabel(nextDate, nextWin),
            schedule_flexibility: ALLOWED_FLEXIBILITY.has(String(toolArgs.schedule_flexibility ?? ""))
              ? String(toolArgs.schedule_flexibility)
              : "same_day",
          }
          pendingConfirmation = await createConfirmation(supabaseAdmin, {
            conversationId,
            customerId: callerId,
            actionName: "reschedule_booking",
            payload,
            targetJobId: jobId,
          })
          structuredCards.confirmation = pendingConfirmation
          resultObj = { confirmation_created: true, confirmation_id: pendingConfirmation.id, summary: payload }
        }
      } else if (toolName === "prepare_smart_booking_policy") {
        const killCfg = await loadFailClosedAiConfig(supabaseAdmin)
        if (!killCfg.available || !killCfg.smart_booking_enabled) {
          resultObj = { error: "Smart Booking automation is paused by Operations." }
        } else {
          const rawJobId = typeof toolArgs.job_id === "string" && toolArgs.job_id.trim() ? toolArgs.job_id.trim() : null
          const maxPrice = Math.max(200, Math.min(Math.round(Number(toolArgs.max_price_rs ?? draft.explicit_budget_rs ?? 1000)), 500000))
          const minRating = typeof toolArgs.min_rating === "number" && Number.isFinite(toolArgs.min_rating)
            ? Math.max(0, Math.min(5, Math.round(toolArgs.min_rating * 10) / 10))
            : null
          const strategy = typeof toolArgs.strategy === "string" && ALLOWED_RANK_STRATEGIES.has(toolArgs.strategy)
            ? toolArgs.strategy
            : "best_overall"
          const waitMins = typeof toolArgs.max_wait_minutes === "number" && Number.isFinite(toolArgs.max_wait_minutes)
            ? Math.max(5, Math.min(240, Math.round(toolArgs.max_wait_minutes)))
            : 30
          const reqPrior = Boolean(toolArgs.require_prior_provider)
          const autoNeg = Boolean(toolArgs.auto_negotiate)

          if (rawJobId) {
            const { data: ownJob } = await supabaseUser
              .from("jobs")
              .select("id, service_title, status")
              .eq("id", rawJobId)
              .eq("customer_id", callerId)
              .maybeSingle()
            if (!ownJob || String(ownJob.status).toLowerCase() !== "searching") {
              resultObj = { error: "Smart Booking requires an open searching booking." }
            } else {
              const payload = {
                job_id: rawJobId,
                service_title: ownJob.service_title,
                max_price_rs: maxPrice,
                min_rating: minRating,
                strategy,
                max_wait_minutes: waitMins,
                require_prior_provider: reqPrior,
                auto_negotiate: autoNeg,
              }
              pendingConfirmation = await createConfirmation(supabaseAdmin, {
                conversationId,
                customerId: callerId,
                actionName: "enable_smart_booking",
                payload,
                targetJobId: rawJobId,
              })
              structuredCards.confirmation = pendingConfirmation
              resultObj = { confirmation_created: true, confirmation_id: pendingConfirmation.id, summary: payload }
            }
          } else if (!draft.category_id || !ALLOWED_VERTICALS.has(draft.category_id)) {
            resultObj = { ready: false, missing: "category_id" }
          } else if (!draft.full_address) {
            requiresAddressModal = true
            addressModalMode = "missing"
            resultObj = { ready: false, missing: "full_address", requires_address_modal: true, address_modal_mode: "missing" }
          } else if (draft.address_confirmed !== true) {
            requiresAddressModal = true
            addressModalMode = "confirm_saved"
            resultObj = {
              ready: false,
              missing: "address_confirmation",
              requires_address_modal: true,
              address_modal_mode: "confirm_saved",
              saved_address: draft.full_address,
              saved_city_area: draft.city_area ?? null,
              has_gps_pin: Boolean(draft.lat != null && draft.lng != null),
            }
          } else {
            const catRow = ctx.activeCats.find((c) => c.category_id === draft.category_id)
            draft.explicit_budget_rs = maxPrice
            const payload = {
              category_id: draft.category_id,
              service_title: draft.specific_problem ?? ID_TO_VERTICAL[draft.category_id],
              description: draft.service_note ?? draft.specific_problem ?? "Smart booking request",
              city_area: draft.city_area ?? "Islamabad",
              full_address: draft.full_address,
              lat: draft.lat ?? null,
              lng: draft.lng ?? null,
              budget_rs: maxPrice,
              booking_type: draft.booking_type ?? String(catRow?.default_booking_type ?? "custom_quote"),
              diagnostic_fee_rs: draft.diagnostic_fee_rs ?? Number(catRow?.default_diagnostic_fee_rs ?? 400),
              dispatch_mode: "compare_offers",
              urgency: draft.urgency ?? "standard",
              requested_date: draft.requested_date_iso ?? null,
              preferred_time_window: draft.preferred_time_window ?? null,
              preferred_schedule: draft.preferred_schedule_label ?? formatScheduleLabel(draft.requested_date_iso, draft.preferred_time_window),
              schedule_flexibility: draft.schedule_flexibility ?? "same_day",
              asset_name: draft.asset_name ?? null,
              is_safety_sensitive: Boolean(draft.is_safety_sensitive),
              related_prior_job_id: draft.use_prior_context ? draft.related_prior_job_id ?? null : null,
              prior_service_context: draft.use_prior_context ? draft.prior_service_context ?? null : null,
              smart_booking_policy: {
                max_price_rs: maxPrice,
                min_rating: minRating,
                strategy,
                max_wait_minutes: waitMins,
                require_prior_provider: reqPrior,
                auto_negotiate: autoNeg,
              },
            }
            await supabaseUser
              .from("ai_conversations")
              .update({ active_draft: draft, updated_at: new Date().toISOString() })
              .eq("id", conversationId)
              .eq("customer_id", callerId)
            pendingConfirmation = await createConfirmation(supabaseAdmin, {
              conversationId,
              customerId: callerId,
              actionName: "submit_service_request",
              payload,
            })
            structuredCards.confirmation = pendingConfirmation
            resultObj = { confirmation_created: true, confirmation_id: pendingConfirmation.id, summary: payload }
          }
        }
      } else if (toolName === "prepare_budget_adjustment") {
        const jobId = String(toolArgs.job_id ?? "")
        const newBudget = Math.max(200, Math.min(Math.round(Number(toolArgs.new_budget_rs ?? 0)), 500000))
        const { data: ownJob } = await supabaseUser
          .from("jobs")
          .select("id, service_title, status, budget_rs")
          .eq("id", jobId)
          .eq("customer_id", callerId)
          .maybeSingle()
        if (!ownJob || String(ownJob.status).toLowerCase() !== "searching") {
          resultObj = { error: "Only open searching bookings can update their stated budget." }
        } else {
          const payload = {
            job_id: jobId,
            service_title: ownJob.service_title,
            previous_budget_rs: ownJob.budget_rs,
            new_budget_rs: newBudget,
          }
          pendingConfirmation = await createConfirmation(supabaseAdmin, {
            conversationId,
            customerId: callerId,
            actionName: "adjust_booking_budget",
            payload,
            targetJobId: jobId,
          })
          structuredCards.confirmation = pendingConfirmation
          resultObj = { confirmation_created: true, confirmation_id: pendingConfirmation.id, summary: payload }
        }
      } else if (toolName === "cancel_smart_booking_policy") {
        const jobId = String(toolArgs.job_id ?? "")
        const { data: stopOut, error: stopErr } = await supabaseUser.rpc("cancel_smart_booking_policy_atomic", {
          p_job_id: jobId,
          p_policy_id: null,
          p_reason: "Stopped by customer via Live Concierge",
        })
        resultObj = stopErr ? { error: stopErr.message } : (stopOut as Record<string, unknown>)
      }

      await logExecution(supabaseAdmin, {
        userId: callerId,
        conversationId,
        actionName: toolName,
        actionLevel,
        outcome: resultObj.error ? "failed" : "success",
        latencyMs: Date.now() - startedAt,
        errorCode: resultObj.error ? "tool_error" : null,
      }).catch(() => null)

      return jsonResp({
        success: true,
        conversation_id: conversationId,
        tool_name: toolName,
        action_level: actionLevel,
        tool_response: resultObj,
        draft,
        pending_confirmation: pendingConfirmation,
        requires_address_modal: requiresAddressModal,
        address_modal_mode: addressModalMode,
        stale_confirmations_invalidated: staleConfirmationsInvalidated,
        offers: (structuredCards.offers as Record<string, unknown> | undefined)?.items ?? null,
        bookings: structuredCards.bookings ?? null,
        home_memory: structuredCards.home_memory ?? null,
        categories: structuredCards.categories ?? null,
        navigation: structuredCards.navigation ?? null,
      })
    }

    // =========================================================================
    // MODE 2.5: set_draft_address -> Confirm saved or save changed address (invalidates stale confirmations)
    // =========================================================================
    if (mode === "set_draft_address") {
      const convId = typeof body.conversation_id === "string" ? body.conversation_id.trim() : null
      const confirmExisting = body.confirm_existing === true
      const fullAddr = sanitizeUntrustedText(body.full_address, 220)
      const area = sanitizeUntrustedText(body.city_area, 80)
      const ctx = await loadCustomerContext(convId)
      const draft: DraftPlan = (ctx.conversation.active_draft && typeof ctx.conversation.active_draft === "object")
        ? { ...(ctx.conversation.active_draft as Record<string, unknown>) }
        : {}
      const prevDraft: DraftPlan = { ...draft }

      const prevAddr = String(draft.full_address ?? "").trim()
      const prevArea = String(draft.city_area ?? "").trim()
      const prevLat = draft.lat ?? null
      const prevLng = draft.lng ?? null

      if (confirmExisting && prevAddr.length >= 4) {
        if (area && !prevArea) draft.city_area = area
        if (prevLat == null && typeof body.lat === "number" && Number.isFinite(body.lat)) draft.lat = body.lat
        if (prevLng == null && typeof body.lng === "number" && Number.isFinite(body.lng)) draft.lng = body.lng
        draft.address_confirmed = true
      } else {
        if (!fullAddr || fullAddr.length < 4) {
          return jsonResp({ success: false, error: "Please enter a valid street or house address." }, 400)
        }
        draft.full_address = fullAddr
        if (area) draft.city_area = area
        const nextLat = typeof body.lat === "number" && Number.isFinite(body.lat) ? body.lat : null
        const nextLng = typeof body.lng === "number" && Number.isFinite(body.lng) ? body.lng : null
        const addrTextChanged = fullAddr.toLowerCase() !== prevAddr.toLowerCase() || (area && area.toLowerCase() !== prevArea.toLowerCase())
        if (nextLat != null && nextLng != null) {
          draft.lat = nextLat
          draft.lng = nextLng
        } else if (addrTextChanged) {
          // Never keep stale coordinates from an earlier location when address changes without matching GPS coords
          draft.lat = null
          draft.lng = null
        }
        draft.address_confirmed = true
      }

      const locationChanged = hasMaterialBookingDraftChange(prevDraft, draft)

      let invalidated = false
      let pendingConfirmation: Record<string, unknown> | null = ctx.pendingConfirmation
      if (locationChanged) {
        invalidated = await invalidatePendingBookingConfirmations(supabaseAdmin, String(ctx.conversation.id), callerId)
        pendingConfirmation = null
      }

      await supabaseUser
        .from("ai_conversations")
        .update({ active_draft: draft, updated_at: new Date().toISOString() })
        .eq("id", ctx.conversation.id)
        .eq("customer_id", callerId)

      return jsonResp({
        success: true,
        conversation_id: ctx.conversation.id,
        draft,
        pending_confirmation: pendingConfirmation,
        stale_confirmations_invalidated: invalidated,
      })
    }

    // =========================================================================
    // MODE 2.6: sync_onboarding_state -> Keep UI edits/photos synced with live onboarding draft
    // =========================================================================
    if (mode === "sync_onboarding_state" && isOnboarding) {
      const convId = typeof body.conversation_id === "string" ? body.conversation_id.trim() : null
      const ctx = await loadCustomerContext(convId)
      const draft: ProviderOnboardingDraft = sanitizeOnboardingDraft(ctx.conversation.active_draft)
      const patch = (body.onboarding_draft && typeof body.onboarding_draft === "object")
        ? (body.onboarding_draft as Record<string, unknown>)
        : {}

      if (typeof patch.full_name === "string" && patch.full_name.trim()) draft.full_name = sanitizeUntrustedText(patch.full_name, 80)
      if (typeof patch.has_cnic_number === "boolean") draft.has_cnic_number = patch.has_cnic_number
      if (typeof patch.has_date_of_birth === "boolean") draft.has_date_of_birth = patch.has_date_of_birth
      if (typeof patch.city_area === "string" && patch.city_area.trim()) draft.city_area = sanitizeUntrustedText(patch.city_area, 80)
      if (typeof patch.home_address === "string" && patch.home_address.trim()) draft.home_address = sanitizeUntrustedText(patch.home_address, 220)
      if (typeof patch.lat === "number" && Number.isFinite(patch.lat)) draft.lat = patch.lat
      if (typeof patch.lng === "number" && Number.isFinite(patch.lng)) draft.lng = patch.lng
      if (Array.isArray(patch.service_categories)) {
        const cats = patch.service_categories.filter((c): c is string => typeof c === "string" && ALLOWED_VERTICALS.has(c))
        if (cats.length > 0) draft.service_categories = Array.from(new Set(cats))
      }
      if (typeof patch.years_of_experience === "number" && Number.isFinite(patch.years_of_experience)) {
        draft.years_of_experience = Math.max(0, Math.min(70, Math.round(patch.years_of_experience)))
      }
      if (typeof patch.service_radius_km === "number" && Number.isFinite(patch.service_radius_km)) {
        draft.service_radius_km = Math.max(2, Math.min(40, Math.round(patch.service_radius_km)))
      }
      if (typeof patch.payout_method === "string") {
        const pm = normalizePayoutMethod(patch.payout_method)
        if (pm) {
          draft.payout_method = pm
          if (pm === "Cash") draft.has_payout_account_number = false
        }
      }
      if (typeof patch.has_payout_account_number === "boolean") draft.has_payout_account_number = patch.has_payout_account_number
      if (typeof patch.has_profile_photo === "boolean") draft.has_profile_photo = patch.has_profile_photo
      if (typeof patch.has_cnic_front === "boolean") draft.has_cnic_front = patch.has_cnic_front
      if (typeof patch.has_cnic_back === "boolean") draft.has_cnic_back = patch.has_cnic_back
      if (typeof patch.has_business_photo === "boolean") draft.has_business_photo = patch.has_business_photo
      if (typeof patch.focused_card === "string" && ONBOARDING_FOCUS_CARDS.has(patch.focused_card)) {
        draft.focused_card = patch.focused_card
      }

      const sanitizedDraft = sanitizeOnboardingDraft(draft)
      const nextStatus = body.archive === true ? "archived" : "active"
      await supabaseUser
        .from("ai_conversations")
        .update({ active_draft: sanitizedDraft, status: nextStatus, updated_at: new Date().toISOString() })
        .eq("id", ctx.conversation.id)
        .eq("customer_id", callerId)

      return jsonResp({
        success: true,
        conversation_id: ctx.conversation.id,
        onboarding_draft: sanitizedDraft,
        missing_fields: computeMissingProviderFields(sanitizedDraft),
      })
    }

    // =========================================================================
    // MODE 3: log_turn -> Persist live voice transcripts into ai_messages
    // =========================================================================
    if (mode === "log_turn") {
      const convId = typeof body.conversation_id === "string" ? body.conversation_id.trim() : ""
      if (!convId) return jsonResp({ success: false, error: "conversation_id required" }, 400)
      const rawUserTxt = sanitizeUntrustedText(body.user_text, 700)
      const rawAssistantTxt = sanitizeUntrustedText(body.assistant_text, 1400)
      const userTxt = isOnboarding ? redactSensitiveOnboardingText(rawUserTxt) : rawUserTxt
      const assistantTxt = isOnboarding ? redactSensitiveOnboardingText(rawAssistantTxt) : rawAssistantTxt
      const turnKey = typeof body.turn_id === "string" && body.turn_id.trim() ? body.turn_id.trim().slice(0, 64) : null
      const rows: Array<Record<string, unknown>> = []
      if (userTxt.length > 0) {
        rows.push({
          conversation_id: convId,
          customer_id: callerId,
          assistant_role: dbAssistantRole,
          role: "user",
          content: userTxt,
          structured_cards: { modality: "voice", focus: conversationFocus },
          ...(turnKey ? { idempotency_key: `${turnKey}:u` } : {}),
        })
      }
      if (assistantTxt.length > 0) {
        rows.push({
          conversation_id: convId,
          customer_id: callerId,
          assistant_role: dbAssistantRole,
          role: "assistant",
          content: assistantTxt,
          structured_cards: { modality: "voice", focus: conversationFocus },
          ...(turnKey ? { idempotency_key: `${turnKey}:a` } : {}),
        })
      }
      if (rows.length > 0) {
        await supabaseUser.from("ai_messages").insert(rows)
      }
      return jsonResp({ success: true })
    }

    return jsonResp({ success: false, error: `Unsupported mode "${mode}"` }, 400)
  } catch (err) {
    return jsonResp(
      {
        success: false,
        fallback_to_text: true,
        error: "Live session error. Switched to text concierge.",
        detail: String(err).slice(0, 200),
      },
      500,
    )
  }
})
