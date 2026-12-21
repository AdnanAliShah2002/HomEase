import { serve } from "https://deno.land/std@0.168.0/http/server.ts"
import { createClient } from "https://esm.sh/@supabase/supabase-js@2"

const corsHeaders = {
  "Access-Control-Allow-Origin": "*",
  "Access-Control-Allow-Headers": "authorization, x-client-info, apikey, content-type",
}

const ANTHROPIC_MODEL = "claude-haiku-5-5"
const MAX_DESCRIPTION_CHARS = 600
const MAX_CLARIFICATION_CHARS = 250
const KARACHI_TZ = "Asia/Karachi"

const VERTICAL_TO_ID: Record<string, string> = {
  "Plumbing & Water": "plumbing",
  "Electrical & Power": "electrical",
  "AC & Climate": "ac_repair",
  "Appliance Repair": "appliance_repair",
}

const ID_TO_VERTICAL: Record<string, string> = {
  plumbing: "Plumbing & Water",
  electrical: "Electrical & Power",
  ac_repair: "AC & Climate",
  appliance_repair: "Appliance Repair",
}

const ALLOWED_BOOKING_TYPES = new Set(["instant", "diagnostic", "custom_quote"])
const ALLOWED_LANGUAGES = new Set(["en", "ur", "roman_ur"])
const ALLOWED_CONFIDENCE = new Set(["high", "medium", "low"])
const ALLOWED_URGENCY = new Set(["urgent", "standard", "flexible"])
const ALLOWED_FLEXIBILITY = new Set(["strict", "same_day", "flexible"])
const ALLOWED_WINDOWS = new Set(["asap", "morning", "afternoon", "evening", "night", "anytime"])
const ALLOWED_HAZARDS = new Set([
  "none",
  "electrical_arcing_or_shock",
  "gas_or_burning_smell",
  "active_water_flooding",
])

// Vetted, deterministic, hazard-specific safety advisories (never AI free-form; never emergency-response claims)
function getVettedHazardNotice(hazard: string, lang: string): string | null {
  const isUrdu = lang === "ur"
  switch (hazard) {
    case "electrical_arcing_or_shock":
      return isUrdu
        ? "احتیاط: ہوم ایز ہنگامی سروس نہیں ہے۔ چنگاری یا کرنٹ کی صورت میں متعلقہ آلے سے دور رہیں، اور صرف محفوظ فاصلے سے ڈسٹری بیوشن بورڈ پر بریکر بند کریں۔ آگ یا شدید خطرے کی صورت میں فوراً ریسکیو 1122 پر کال کریں۔"
        : "Safety guidance: HomEase schedules repairs and is not an emergency service. Stay clear of live sparking outlets or wires; if safe to access cleanly from a distance, switch off that breaker. For fire or active danger, call 1122 immediately."
    case "gas_or_burning_smell":
      return isUrdu
        ? "احتیاط: ہوم ایز ہنگامی سروس نہیں ہے۔ گیس یا جلنے کی بو آئے تو الیکٹرک سوئچ مت دبائیں، کھڑکیاں کھولیں، محفوظ ہو تو مین گیس والو بند کریں اور عمارت سے باہر نکل کر 1122 / گیس ایمرجنسی سے رابطہ کریں۔"
        : "Safety guidance: HomEase schedules repairs and is not an emergency service. Do not flip electrical switches near a gas leak; ventilate the room, evacuate, and contact emergency services (1122 / gas utility helpline) if odor persists."
    case "active_water_flooding":
      return isUrdu
        ? "احتیاط: ہوم ایز ہنگامی سروس نہیں ہے۔ اگر پانی تیزی سے بہہ رہا ہو تو محفوظ ہونے پر مقامی اسٹاپ والو بند کریں اور گیلی جگہ کے قریب موجود برقی سوئچز سے دور رہیں۔"
        : "Safety guidance: HomEase is a repair scheduling platform, not an emergency service. Keep electrical sockets near standing water untouched and shut off the local supply valve only if safely reachable."
    default:
      return null
  }
}

// Extract ONLY numbers paired with explicit monetary/budget context (never house numbers, street numbers, tonnage, or phone digits)
function extractExplicitBudgetCandidates(rawText: string): Set<number> {
  const out = new Set<number>()
  const cleaned = rawText.replace(/,/g, "")
  const patterns = [
    /(?:^|[\s(])(?:rs\.?|pkr|budget(?:\s*(?:is|of|:))?|around|under|max|بجٹ)\s*[:=-]?\s*(\d{3,6})(?=\b|$)/gi,
    /(\d{3,6})\s*(?:rs\.?|pkr|rupees|rupay|mein|tak|budget|روپے)(?=\b|$)/gi,
  ]
  for (const regex of patterns) {
    for (const match of cleaned.matchAll(regex)) {
      const val = Number.parseInt(match[1], 10)
      if (Number.isFinite(val) && val >= 200 && val <= 500000) {
        out.add(val)
      }
    }
  }
  return out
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
  const dateFmt = new Intl.DateTimeFormat("en-CA", {
    timeZone: KARACHI_TZ,
    year: "numeric",
    month: "2-digit",
    day: "2-digit",
  })
  const timeFmt = new Intl.DateTimeFormat("en-GB", {
    timeZone: KARACHI_TZ,
    hour: "2-digit",
    minute: "2-digit",
    hour12: false,
  })
  const weekdayFmt = new Intl.DateTimeFormat("en-US", {
    timeZone: KARACHI_TZ,
    weekday: "long",
  })
  return {
    todayIso: dateFmt.format(now),
    currentTime: timeFmt.format(now),
    weekday: weekdayFmt.format(now),
  }
}

function validateKarachiDate(rawDate: unknown, todayIso: string): string | null {
  if (typeof rawDate !== "string") return null
  const clean = rawDate.trim()
  if (!/^\d{4}-\d{2}-\d{2}$/.test(clean)) return null
  const parsedMs = Date.parse(`${clean}T00:00:00Z`)
  const todayMs = Date.parse(`${todayIso}T00:00:00Z`)
  if (!Number.isFinite(parsedMs) || !Number.isFinite(todayMs)) return null
  const diffDays = Math.round((parsedMs - todayMs) / 86400000)
  if (diffDays < 0 || diffDays > 90) return null
  return clean
}

function sanitizeText(raw: unknown, maxLen: number): string {
  if (typeof raw !== "string") return ""
  return raw
    .replace(/[\r\n\t]+/g, " ")
    .replace(/\b(?:rs\.?|pkr)\s*\d[\d,]*/gi, "[rate TBD]")
    .replace(/\s{2,}/g, " ")
    .trim()
    .slice(0, maxLen)
}

function sanitizeCleanNullable(raw: unknown, maxLen: number): string | null {
  const cleaned = sanitizeText(raw, maxLen)
  if (!cleaned || cleaned.toLowerCase() === "null") return null
  return cleaned
}

function sanitizeMemoryContext(raw: unknown): Array<Record<string, string>> {
  if (!Array.isArray(raw)) return []
  return raw.slice(0, 6).flatMap((item) => {
    if (!item || typeof item !== "object") return []
    const rec = item as Record<string, unknown>
    const assetName = sanitizeText(rec.asset_name, 60)
    const categoryId = sanitizeText(rec.category_id, 30).toLowerCase()
    const serviceTitle = sanitizeText(rec.service_title, 80)
    const lastDate = sanitizeText(rec.last_date, 24)
    if (!assetName && !serviceTitle) return []
    return [{ asset_name: assetName, category_id: categoryId, service_title: serviceTitle, last_date: lastDate }]
  })
}

function parseStrictJsonObject(rawText: string): Record<string, unknown> | null {
  const cleaned = rawText
    .replace(/^```json\s*/i, "")
    .replace(/^```\s*/i, "")
    .replace(/```\s*$/i, "")
    .trim()
  try {
    const parsed = JSON.parse(cleaned)
    return parsed && typeof parsed === "object" && !Array.isArray(parsed)
      ? (parsed as Record<string, unknown>)
      : null
  } catch {
    const firstBrace = cleaned.indexOf("{")
    const lastBrace = cleaned.lastIndexOf("}")
    if (firstBrace !== -1 && lastBrace > firstBrace) {
      try {
        const sliced = JSON.parse(cleaned.slice(firstBrace, lastBrace + 1))
        return sliced && typeof sliced === "object" && !Array.isArray(sliced)
          ? (sliced as Record<string, unknown>)
          : null
      } catch {
        return null
      }
    }
    return null
  }
}

serve(async (req) => {
  if (req.method === "OPTIONS") {
    return new Response("ok", { headers: corsHeaders })
  }
  if (req.method !== "POST") {
    return jsonResp({ success: false, error: "Method not allowed" }, 405)
  }

  try {
    const authHeader = req.headers.get("Authorization") ?? ""
    const jwt = authHeader.startsWith("Bearer ") ? authHeader.slice(7).trim() : ""
    if (!jwt) {
      return jsonResp(
        { success: false, error: "Sign in required for AI intake. Manual category selection remains available." },
        401,
      )
    }

    const supabaseUrl = Deno.env.get("SUPABASE_URL")!
    const serviceRoleKey = Deno.env.get("SUPABASE_SERVICE_ROLE_KEY")!
    const anthropicKey = Deno.env.get("ANTHROPIC_API_KEY")?.trim() ?? ""
    if (!anthropicKey) {
      console.error("ANTHROPIC_API_KEY is not configured")
      return jsonResp({ success: false, error: "AI intake service is temporarily unavailable." }, 503)
    }

    const supabaseAdmin = createClient(supabaseUrl, serviceRoleKey, {
      auth: { autoRefreshToken: false, persistSession: false },
    })

    const { data: userData, error: userErr } = await supabaseAdmin.auth.getUser(jwt)
    if (userErr || !userData?.user?.id) {
      return jsonResp(
        { success: false, error: "Invalid or expired session. Please sign in again." },
        401,
      )
    }
    const callerId = userData.user.id

    let body: Record<string, unknown>
    try {
      body = await req.json()
    } catch {
      return jsonResp({ success: false, error: "Invalid JSON body" }, 400)
    }

    const description = typeof body.description === "string" ? body.description.trim() : ""
    const clarificationAnswer = typeof body.clarification_answer === "string"
      ? body.clarification_answer.trim().slice(0, MAX_CLARIFICATION_CHARS)
      : ""
    const memoryContext = sanitizeMemoryContext(body.home_memory_context)

    if (description.length < 3 || description.length > MAX_DESCRIPTION_CHARS) {
      return jsonResp(
        {
          success: false,
          error: `Problem description must be between 3 and ${MAX_DESCRIPTION_CHARS} characters.`,
        },
        400,
      )
    }

    const dailyLimitRaw = Number.parseInt(Deno.env.get("AI_INTAKE_DAILY_LIMIT") ?? "30", 10)
    const dailyLimit = Number.isFinite(dailyLimitRaw) && dailyLimitRaw > 0 ? dailyLimitRaw : 30

    const { data: usageRows, error: usageErr } = await supabaseAdmin.rpc("check_and_increment_ai_usage", {
      p_user_id: callerId,
      p_daily_limit: dailyLimit,
    })

    if (usageErr || !Array.isArray(usageRows) || usageRows.length === 0) {
      console.error("AI usage quota RPC failed:", usageErr?.message ?? "empty")
      return jsonResp({ success: false, error: "AI intake service temporarily unavailable." }, 503)
    }

    const usage = usageRows[0] as { allowed: boolean; used_today: number; daily_limit: number }
    if (!usage.allowed) {
      return jsonResp(
        {
          success: false,
          error: "Daily AI intake limit or monthly budget reached. Please choose a service category manually below.",
        },
        429,
      )
    }

    const recordIntakeMetrics = async (success: boolean, inTokens = 0, outTokens = 0) => {
      const costCents = Math.round(((inTokens / 1_000_000) * 100 + (outTokens / 1_000_000) * 500) * 10000) / 10000
      try {
        await supabaseAdmin.rpc("record_ai_usage_metrics", {
          p_success: success,
          p_input_tokens: inTokens,
          p_output_tokens: outTokens,
          p_cost_cents: costCents,
        })
      } catch {
        // Non-fatal telemetry write
      }
    }

    const clock = getKarachiClock()
    const memoryBlock = memoryContext.length > 0
      ? `\nCustomer's non-private household asset list (use ONLY if the request refers to one of these assets or recurring issues):\n${JSON.stringify(memoryContext)}`
      : ""

    const systemPrompt = `You are HomEase's structured service-intake classifier for Pakistani households.
Current Asia/Karachi date: ${clock.todayIso} (${clock.weekday}), time: ${clock.currentTime} PKT.

Understand English, Urdu (Arabic script), and Roman Urdu.

Supported verticals (ONLY these 4):
1. "Plumbing & Water" (id: "plumbing") — taps, pipes, leaks, drains, water tank/motor, flush, bathroom/kitchen plumbing, geysers.
2. "Electrical & Power" (id: "electrical") — fans, lights, switches, breakers, short circuits, home wiring, UPS/battery/inverter connections.
3. "AC & Climate" (id: "ac_repair") — split/window AC servicing/washing, cooling issues, gas refill, AC PCB/outdoor unit, room heaters/climate.
4. "Appliance Repair" (id: "appliance_repair") — fridge, freezer, washing machine, microwave, oven, water dispenser, kitchen appliances.

Booking types:
- "instant": predictable standard task (routine AC wash, basic tap or ceiling fan replacement).
- "diagnostic": fault requiring on-site inspection before a repair quote.
- "custom_quote": multi-point, installation, rewiring, or variable scope needing provider bids.

Strict rules:
- Extract fields ONLY when genuinely indicated. Return null when omitted; NEVER invent dates, time windows, urgency, or budgets.
- Resolve relative dates into YYYY-MM-DD in Asia/Karachi relative to ${clock.todayIso}.
- "explicit_budget_rs": integer ONLY when customer explicitly specifies a budget amount; never convert appliance capacity (e.g. 1.5 ton) or house numbers into budget.
- For hazards, classify strictly into "hazard_category": "none" | "electrical_arcing_or_shock" | "gas_or_burning_smell" | "active_water_flooding". Do NOT generate free-form safety/medical/emergency instructions.
- "technician_summary": factual brief (<= 160 chars). Never invent prices, diagnoses, availability, or guarantees.
- Ask AT MOST ONE concise clarification question ONLY when essential fault or scope detail is genuinely missing (never if clarification_answer was already provided).`

    const userMessage = clarificationAnswer
      ? `Customer initial problem: ${description}\nCustomer clarification answer: ${clarificationAnswer}${memoryBlock}\nReturn the final structured service plan without another clarification question.`
      : `Customer request: ${description}${memoryBlock}`

    const anthropicRes = await fetch("https://api.anthropic.com/v1/messages", {
      method: "POST",
      headers: {
        "x-api-key": anthropicKey,
        "anthropic-version": "2023-06-01",
        "Content-Type": "application/json",
      },
      body: JSON.stringify({
        model: ANTHROPIC_MODEL,
        max_tokens: 620,
        system: systemPrompt,
        tools: [
          {
            name: "submit_intake",
            description: "Submit structured HomEase service-intelligence plan.",
            input_schema: {
              type: "object",
              additionalProperties: false,
              required: [
                "supported",
                "category",
                "category_id",
                "specific_problem",
                "booking_type",
                "technician_summary",
                "asset_name",
                "requested_date_iso",
                "preferred_time_window",
                "preferred_schedule_label",
                "urgency",
                "schedule_flexibility",
                "explicit_budget_rs",
                "hazard_category",
                "is_recurring_issue",
                "missing_essential_info",
                "needs_clarification",
                "clarification_question",
                "detected_language",
                "confidence",
                "unsupported_reason",
              ],
              properties: {
                supported: { type: "boolean" },
                category: {
                  type: ["string", "null"],
                  enum: ["Plumbing & Water", "Electrical & Power", "AC & Climate", "Appliance Repair", null],
                },
                category_id: {
                  type: ["string", "null"],
                  enum: ["plumbing", "electrical", "ac_repair", "appliance_repair", null],
                },
                specific_problem: { type: ["string", "null"] },
                booking_type: {
                  type: ["string", "null"],
                  enum: ["instant", "diagnostic", "custom_quote", null],
                },
                technician_summary: { type: "string" },
                asset_name: { type: ["string", "null"] },
                requested_date_iso: { type: ["string", "null"] },
                preferred_time_window: {
                  type: ["string", "null"],
                  enum: ["asap", "morning", "afternoon", "evening", "night", "anytime", null],
                },
                preferred_schedule_label: { type: ["string", "null"] },
                urgency: {
                  type: ["string", "null"],
                  enum: ["urgent", "standard", "flexible", null],
                },
                schedule_flexibility: {
                  type: ["string", "null"],
                  enum: ["strict", "same_day", "flexible", null],
                },
                explicit_budget_rs: { type: ["integer", "null"] },
                hazard_category: {
                  type: "string",
                  enum: ["none", "electrical_arcing_or_shock", "gas_or_burning_smell", "active_water_flooding"],
                },
                is_recurring_issue: { type: "boolean" },
                missing_essential_info: {
                  type: "array",
                  items: { type: "string" },
                },
                needs_clarification: { type: "boolean" },
                clarification_question: { type: ["string", "null"] },
                detected_language: { type: "string", enum: ["en", "ur", "roman_ur"] },
                confidence: { type: "string", enum: ["high", "medium", "low"] },
                unsupported_reason: { type: ["string", "null"] },
              },
            },
          },
        ],
        tool_choice: { type: "tool", name: "submit_intake" },
        messages: [{ role: "user", content: userMessage }],
      }),
      signal: AbortSignal.timeout(12000),
    })

    const anthropicJson = await anthropicRes.json().catch(() => ({}))
    const usageObj = ((anthropicJson as Record<string, unknown>)?.usage ?? {}) as Record<string, unknown>
    const inTokens = Number(usageObj.input_tokens ?? 0) || 0
    const outTokens = Number(usageObj.output_tokens ?? 0) || 0
    if (!anthropicRes.ok) {
      await recordIntakeMetrics(false, inTokens, outTokens)
      const errObj = (anthropicJson as Record<string, unknown>)?.error as Record<string, unknown> | undefined
      console.error("Anthropic API failed:", anthropicRes.status, errObj?.type ?? "", errObj?.message ?? "")
      return jsonResp(
        { success: false, error: "AI assistant unavailable right now. Please select a category manually." },
        502,
      )
    }
    await recordIntakeMetrics(true, inTokens, outTokens)

    const contentBlocks = Array.isArray((anthropicJson as Record<string, unknown>).content)
      ? ((anthropicJson as Record<string, unknown>).content as Array<Record<string, unknown>>)
      : []
    const toolBlock = contentBlocks.find(
      (b) => b.type === "tool_use" && b.name === "submit_intake" && b.input && typeof b.input === "object",
    )
    const textBlock = contentBlocks.find((b) => b.type === "text" && typeof b.text === "string")
    const parsed = toolBlock
      ? (toolBlock.input as Record<string, unknown>)
      : parseStrictJsonObject(String(textBlock?.text ?? ""))

    if (!parsed) {
      console.error("Claude output was not valid JSON object")
      return jsonResp(
        { success: false, error: "Could not interpret intake response. Please choose a category manually." },
        502,
      )
    }

    const detectedLanguage = ALLOWED_LANGUAGES.has(String(parsed.detected_language ?? ""))
      ? String(parsed.detected_language)
      : "en"
    const confidence = ALLOWED_CONFIDENCE.has(String(parsed.confidence ?? ""))
      ? String(parsed.confidence)
      : "medium"

    const rawSupported = parsed.supported === true
    let categoryId = typeof parsed.category_id === "string" ? parsed.category_id.trim().toLowerCase() : null
    let categoryName = typeof parsed.category === "string" ? parsed.category.trim() : null

    if (categoryId && ID_TO_VERTICAL[categoryId]) {
      categoryName = ID_TO_VERTICAL[categoryId]
    } else if (categoryName && VERTICAL_TO_ID[categoryName]) {
      categoryId = VERTICAL_TO_ID[categoryName]
    } else {
      categoryId = null
      categoryName = null
    }

    if (!rawSupported || !categoryId || !categoryName) {
      const unsupportedReason = sanitizeText(parsed.unsupported_reason, 240) ||
        "HomEase currently supports Plumbing & Water, Electrical & Power, AC & Climate, and Appliance Repair."
      return jsonResp(
        {
          success: false,
          supported: false,
          category: null,
          category_id: null,
          booking_type: null,
          technician_summary: "",
          service_note: "",
          needs_clarification: false,
          clarification_question: null,
          detected_language: detectedLanguage,
          confidence,
          unsupported_reason: unsupportedReason,
          error: unsupportedReason,
        },
        200,
      )
    }

    const bookingType = ALLOWED_BOOKING_TYPES.has(String(parsed.booking_type ?? ""))
      ? String(parsed.booking_type)
      : "diagnostic"

    const specificProblem = sanitizeCleanNullable(parsed.specific_problem, 100) || categoryName
    const technicianSummary = sanitizeText(parsed.technician_summary, 240) || `${categoryName} service requested`
    const assetName = sanitizeCleanNullable(parsed.asset_name, 80)

    const requestedDateIso = validateKarachiDate(parsed.requested_date_iso, clock.todayIso)
    const rawWindow = sanitizeCleanNullable(parsed.preferred_time_window, 24)?.toLowerCase() ?? null
    const preferredTimeWindow = rawWindow && ALLOWED_WINDOWS.has(rawWindow) ? rawWindow : null
    const preferredScheduleLabel = (requestedDateIso || preferredTimeWindow)
      ? sanitizeCleanNullable(parsed.preferred_schedule_label, 60)
      : null

    const rawUrgency = sanitizeCleanNullable(parsed.urgency, 20)?.toLowerCase() ?? null
    const urgency = rawUrgency && ALLOWED_URGENCY.has(rawUrgency) ? rawUrgency : null
    const rawFlex = sanitizeCleanNullable(parsed.schedule_flexibility, 20)?.toLowerCase() ?? null
    const scheduleFlexibility = rawFlex && ALLOWED_FLEXIBILITY.has(rawFlex) ? rawFlex : null

    // Strictly cross-check explicit budget against genuine currency/budget numbers in customer text
    const combinedInput = `${description} ${clarificationAnswer}`
    const explicitCandidates = extractExplicitBudgetCandidates(combinedInput)
    const rawBudget = typeof parsed.explicit_budget_rs === "number" && Number.isFinite(parsed.explicit_budget_rs)
      ? Math.round(parsed.explicit_budget_rs)
      : null
    const explicitBudgetRs = rawBudget !== null && explicitCandidates.has(rawBudget) ? rawBudget : null

    const rawHazard = sanitizeCleanNullable(parsed.hazard_category, 40) ?? "none"
    const hazardCategory = ALLOWED_HAZARDS.has(rawHazard) ? rawHazard : "none"
    const safetySensitive = hazardCategory !== "none"
    const safetyNotice = getVettedHazardNotice(hazardCategory, detectedLanguage)

    const isRecurringIssue = parsed.is_recurring_issue === true && Boolean(assetName)
    const missingInfo = Array.isArray(parsed.missing_essential_info)
      ? parsed.missing_essential_info.map((v) => sanitizeText(v, 30)).filter(Boolean).slice(0, 5)
      : []

    const askClarification = !clarificationAnswer && parsed.needs_clarification === true
    const clarificationQuestion = askClarification
      ? sanitizeCleanNullable(parsed.clarification_question, 220)
      : null

    return jsonResp(
      {
        success: true,
        supported: true,
        model: ANTHROPIC_MODEL,
        karachi_today_iso: clock.todayIso,
        category: categoryName,
        category_id: categoryId,
        specific_problem: specificProblem,
        booking_type: bookingType,
        technician_summary: technicianSummary,
        service_note: technicianSummary,
        asset_name: assetName,
        requested_date_iso: requestedDateIso,
        preferred_time_window: preferredTimeWindow,
        preferred_schedule_label: preferredScheduleLabel,
        urgency,
        schedule_flexibility: scheduleFlexibility,
        explicit_budget_rs: explicitBudgetRs,
        hazard_category: hazardCategory,
        safety_sensitive: safetySensitive,
        safety_notice: safetyNotice,
        is_recurring_issue: isRecurringIssue,
        missing_essential_info: missingInfo,
        needs_clarification: Boolean(clarificationQuestion),
        clarification_question: clarificationQuestion,
        detected_language: detectedLanguage,
        confidence,
        unsupported_reason: null,
      },
      200,
    )
  } catch (err) {
    const isTimeout = err instanceof DOMException && err.name === "TimeoutError"
    console.error("detect-category error:", err instanceof Error ? err.message : "unknown")
    return jsonResp(
      {
        success: false,
        error: isTimeout
          ? "AI analysis timed out. Please select your service category manually."
          : "AI intake unavailable right now. Please select a category manually.",
      },
      isTimeout ? 504 : 500,
    )
  }
})
