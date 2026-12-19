import { serve } from "https://deno.land/std@0.168.0/http/server.ts"
import { createClient } from "https://esm.sh/@supabase/supabase-js@2"

const corsHeaders = {
  "Access-Control-Allow-Origin": "*",
  "Access-Control-Allow-Headers": "authorization, x-client-info, apikey, content-type",
}

const ANTHROPIC_MODEL = "claude-haiku-5-5"
const MAX_DESCRIPTION_CHARS = 600
const MAX_CLARIFICATION_CHARS = 250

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

function sanitizeText(raw: unknown, maxLen: number): string {
  if (typeof raw !== "string") return ""
  return raw
    .replace(/[\r\n\t]+/g, " ")
    .replace(/\b(?:rs\.?|pkr)\s*\d[\d,]*/gi, "[rate TBD]")
    .replace(/\s{2,}/g, " ")
    .trim()
    .slice(0, maxLen)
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
    // 1. Require authenticated user JWT (never expose unrestricted paid AI to anonymous users)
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

    // 2. Parse & bound input sizes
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

    if (description.length < 3 || description.length > MAX_DESCRIPTION_CHARS) {
      return jsonResp(
        {
          success: false,
          error: `Problem description must be between 3 and ${MAX_DESCRIPTION_CHARS} characters.`,
        },
        400,
      )
    }

    // 3. Enforce per-user daily quota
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
          error: "Daily AI intake limit reached. Please choose a service category manually below.",
        },
        429,
      )
    }

    // 4. Call Claude Haiku 5.5 with strict structured schema instructions
    const systemPrompt = `You are HomEase's compact service-intake triage assistant for Pakistani households.
Understand English, Urdu (Arabic script), and Roman Urdu.

Supported verticals (ONLY these 4):
1. "Plumbing & Water" (id: "plumbing") — taps, pipes, leaks, drains, water tank/motor, flush, bathroom/kitchen plumbing, geysers.
2. "Electrical & Power" (id: "electrical") — fans, lights, switches, breakers, short circuits, home wiring, UPS/battery/inverter connections.
3. "AC & Climate" (id: "ac_repair") — split/window AC servicing/washing, cooling issues, gas refill, AC PCB/outdoor unit, room heaters/climate.
4. "Appliance Repair" (id: "appliance_repair") — fridge, freezer, washing machine, microwave, oven, water dispenser, kitchen appliances.

Booking types:
- "instant": predictable standard service (e.g., general AC service/wash, basic tap or ceiling fan replacement).
- "diagnostic": fault requires on-site technician inspection before repair quote (e.g., AC not cooling, fridge not freezing, MCB tripping, washing machine not spinning).
- "custom_quote": multi-point, installation, rewiring, or variable-scope job needing provider bids.

Hard safety rules:
- Output ONLY a single valid JSON object (no markdown, no explanation).
- NEVER invent prices, estimates, fees, or currency amounts.
- Keep "technician_summary", "clarification_question", and "unsupported_reason" concise (under 140 characters) so the complete JSON always fits cleanly.
- NEVER guarantee diagnoses or promise outcomes; keep summaries strictly factual for the technician.
- If the request is outside the 4 verticals (e.g., carpentry, painting, car wash, home cleaning, pest control, shifting, software, medical, etc.), set "supported": false, "category": null, "category_id": null, "booking_type": null, "needs_clarification": false, "clarification_question": null, and explain politely in "unsupported_reason" in the user's language.
- Ask AT MOST ONE concise clarification question ("needs_clarification": true, "clarification_question": "...") ONLY when essential fault/scope detail is genuinely missing (and NOT if clarification_answer was already provided). Match the user's language ("en", "ur", or "roman_ur").

Exact JSON schema:
{
  "supported": boolean,
  "category": "Plumbing & Water" | "Electrical & Power" | "AC & Climate" | "Appliance Repair" | null,
  "category_id": "plumbing" | "electrical" | "ac_repair" | "appliance_repair" | null,
  "booking_type": "instant" | "diagnostic" | "custom_quote" | null,
  "technician_summary": string,
  "needs_clarification": boolean,
  "clarification_question": string | null,
  "detected_language": "en" | "ur" | "roman_ur",
  "confidence": "high" | "medium" | "low",
  "unsupported_reason": string | null
}`

    const userMessage = clarificationAnswer
      ? `Customer problem: ${description}\nCustomer clarification answer: ${clarificationAnswer}\nReturn the final JSON intake assessment without further clarification questions.`
      : `Customer problem: ${description}`

    const anthropicRes = await fetch("https://api.anthropic.com/v1/messages", {
      method: "POST",
      headers: {
        "x-api-key": anthropicKey,
        "anthropic-version": "2023-06-01",
        "Content-Type": "application/json",
      },
      body: JSON.stringify({
        model: ANTHROPIC_MODEL,
        max_tokens: 450,
        system: systemPrompt,
        tools: [
          {
            name: "submit_intake",
            description: "Submit structured HomEase service intake classification.",
            input_schema: {
              type: "object",
              additionalProperties: false,
              required: [
                "supported",
                "category",
                "category_id",
                "booking_type",
                "technician_summary",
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
                booking_type: {
                  type: ["string", "null"],
                  enum: ["instant", "diagnostic", "custom_quote", null],
                },
                technician_summary: { type: "string" },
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
      signal: AbortSignal.timeout(10000),
    })

    const anthropicJson = await anthropicRes.json().catch(() => ({}))
    if (!anthropicRes.ok) {
      const errObj = (anthropicJson as Record<string, unknown>)?.error as Record<string, unknown> | undefined
      console.error("Anthropic API failed:", anthropicRes.status, errObj?.type ?? "", errObj?.message ?? "")
      return jsonResp(
        { success: false, error: "AI assistant unavailable right now. Please select a category manually." },
        502,
      )
    }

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

    // 5. Strict schema validation & clamping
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
      const unsupportedReason = sanitizeText(
        parsed.unsupported_reason,
        240,
      ) || "HomEase currently supports Plumbing & Water, Electrical & Power, AC & Climate, and Appliance Repair."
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

    const technicianSummary = sanitizeText(parsed.technician_summary, 240) || `${categoryName} service requested`
    const askClarification = !clarificationAnswer && parsed.needs_clarification === true
    const clarificationQuestion = askClarification
      ? sanitizeText(parsed.clarification_question, 220) || null
      : null

    return jsonResp(
      {
        success: true,
        supported: true,
        model: ANTHROPIC_MODEL,
        category: categoryName,
        category_id: categoryId,
        booking_type: bookingType,
        technician_summary: technicianSummary,
        service_note: technicianSummary,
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
