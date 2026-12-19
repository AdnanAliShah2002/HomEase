import { serve } from "https://deno.land/std@0.168.0/http/server.ts"
import { createClient } from "https://esm.sh/@supabase/supabase-js@2"
import { Webhook } from "https://esm.sh/standardwebhooks@1.0.0"

interface TemplateResolution {
  name: string
  language: string
  hasOtpButton: boolean
}

let cachedTemplate: { resolvedAtMs: number; template: TemplateResolution } | null = null
const TEMPLATE_CACHE_TTL_MS = 5 * 60 * 1000
const META_GRAPH_VERSION = "v21.0"

function hookError(httpCode: number, message: string): Response {
  return new Response(
    JSON.stringify({
      error: {
        http_code: httpCode,
        message,
      },
    }),
    {
      status: httpCode,
      headers: { "Content-Type": "application/json", "Cache-Control": "no-store" },
    },
  )
}

function normalizeToE164(raw: string): string | null {
  const trimmed = raw.trim()
  const digits = trimmed.replace(/\D/g, "")
  if (!digits) return null

  // Pakistani phone numbers: 03XXXXXXXXX, 3XXXXXXXXX, 9203XXXXXXXXX, 923XXXXXXXXX, +923XXXXXXXXX
  if (digits.startsWith("920") && digits.length === 13 && digits[3] === "3") {
    return `+92${digits.slice(3)}`
  }
  if (digits.startsWith("92") && digits.length === 12 && digits[2] === "3") {
    return `+${digits}`
  }
  if (digits.startsWith("03") && digits.length === 11) {
    return `+92${digits.slice(1)}`
  }
  if (digits.startsWith("3") && digits.length === 10) {
    return `+92${digits}`
  }

  // Fallback for valid international E.164 test numbers
  if (trimmed.startsWith("+") && digits.length >= 8 && digits.length <= 15 && !digits.startsWith("0")) {
    return `+${digits}`
  }
  if (digits.length >= 10 && digits.length <= 15 && !digits.startsWith("0")) {
    return `+${digits}`
  }
  return null
}

function parseTemplateComponentsHasButton(components: unknown): boolean {
  if (!Array.isArray(components)) return true
  return components.some((c) => {
    const obj = c as Record<string, unknown>
    const t = String(obj?.type ?? "").toUpperCase()
    return t === "BUTTONS" || t === "BUTTON"
  })
}

async function resolveApprovedAuthTemplate(
  wabaId: string,
  accessToken: string,
): Promise<{ ok: true; template: TemplateResolution } | { ok: false; reason: string; httpCode: number }> {
  const configuredName = Deno.env.get("WHATSAPP_OTP_TEMPLATE_NAME")?.trim()
  const configuredLang = Deno.env.get("WHATSAPP_OTP_TEMPLATE_LANG")?.trim() || "en_US"
  if (configuredName) {
    return {
      ok: true,
      template: {
        name: configuredName,
        language: configuredLang,
        hasOtpButton: Deno.env.get("WHATSAPP_OTP_TEMPLATE_HAS_BUTTON") !== "false",
      },
    }
  }

  if (cachedTemplate && Date.now() - cachedTemplate.resolvedAtMs < TEMPLATE_CACHE_TTL_MS) {
    return { ok: true, template: cachedTemplate.template }
  }

  const url =
    `https://graph.facebook.com/${META_GRAPH_VERSION}/${encodeURIComponent(wabaId)}` +
    `/message_templates?category=AUTHENTICATION&fields=name,status,language,components&limit=20`

  const res = await fetch(url, {
    method: "GET",
    headers: { Authorization: `Bearer ${accessToken}` },
    signal: AbortSignal.timeout(2500),
  })

  const json = await res.json().catch(() => ({}))
  if (!res.ok) {
    const metaErr = (json as Record<string, unknown>)?.error as Record<string, unknown> | undefined
    const msg = typeof metaErr?.message === "string" ? metaErr.message : `Meta API HTTP ${res.status}`
    console.error("Meta template lookup failed:", res.status, metaErr?.code ?? "")
    return { ok: false, reason: `WhatsApp delivery is temporarily unavailable (${msg}).`, httpCode: 502 }
  }

  const rows = Array.isArray((json as Record<string, unknown>).data)
    ? ((json as Record<string, unknown>).data as Array<Record<string, unknown>>)
    : []

  const approved = rows.find(
    (t) => String(t.status ?? "").toUpperCase() === "APPROVED",
  )

  if (!approved) {
    const statuses = rows.map((t) => `${t.name}:${t.status}`).join(", ")
    console.warn("No APPROVED AUTHENTICATION template on WABA. Found:", statuses || "none")
    const detail = rows.length > 0
      ? `WhatsApp template '${String(rows[0].name ?? "homease_otp_auth")}' is ${String(rows[0].status ?? "PENDING")} Meta approval.`
      : "No approved WhatsApp authentication template is configured on the WhatsApp Business Account."
    return { ok: false, reason: detail, httpCode: 503 }
  }

  const template: TemplateResolution = {
    name: String(approved.name),
    language: String(approved.language ?? "en_US"),
    hasOtpButton: parseTemplateComponentsHasButton(approved.components),
  }
  cachedTemplate = { resolvedAtMs: Date.now(), template }
  return { ok: true, template }
}

serve(async (req) => {
  if (req.method !== "POST") {
    return hookError(405, "Method not allowed")
  }

  try {
    const rawSecret = Deno.env.get("SEND_SMS_HOOK_SECRET")?.trim() ?? ""
    if (!rawSecret) {
      console.error("SEND_SMS_HOOK_SECRET is not configured")
      return hookError(500, "SMS hook signing secret is not configured.")
    }

    const webhookId = req.headers.get("webhook-id") ?? ""
    const webhookTimestamp = req.headers.get("webhook-timestamp") ?? ""
    const webhookSignature = req.headers.get("webhook-signature") ?? ""

    if (!webhookId || !webhookTimestamp || !webhookSignature) {
      return hookError(401, "Missing Standard Webhooks signature headers.")
    }

    const rawBody = await req.text()
    const cleanBase64Secret = rawSecret.replace(/^v1,whsec_/, "").replace(/^whsec_/, "")

    let event: Record<string, unknown>
    try {
      const wh = new Webhook(cleanBase64Secret)
      event = wh.verify(rawBody, {
        "webhook-id": webhookId,
        "webhook-timestamp": webhookTimestamp,
        "webhook-signature": webhookSignature,
      }) as Record<string, unknown>
    } catch {
      console.warn("Rejected Send SMS Hook request with invalid signature")
      return hookError(401, "Invalid Send SMS Hook signature.")
    }

    const userObj = (event.user ?? {}) as Record<string, unknown>
    const smsObj = (event.sms ?? {}) as Record<string, unknown>
    const rawPhone = typeof userObj.phone === "string" ? userObj.phone : ""
    const otpCode = typeof smsObj.otp === "string" ? smsObj.otp.trim() : ""

    const phoneE164 = normalizeToE164(rawPhone)
    if (!phoneE164 || !/^\d{4,8}$/.test(otpCode)) {
      return hookError(400, "Invalid phone number or OTP payload.")
    }

    const metaToken = Deno.env.get("WHATSAPP_ACCESS_TOKEN")?.trim() ?? ""
    const phoneNumberId = Deno.env.get("WHATSAPP_PHONE_NUMBER_ID")?.trim() ?? ""
    const wabaId = Deno.env.get("WHATSAPP_BUSINESS_ACCOUNT_ID")?.trim() ?? ""
    if (!metaToken || !phoneNumberId || !wabaId) {
      console.error("WhatsApp Cloud API credentials are missing")
      return hookError(503, "WhatsApp Cloud API is not configured on the server.")
    }

    // Resolve Meta authentication template first so unapproved/missing template errors do not consume quota
    const templateRes = await resolveApprovedAuthTemplate(wabaId, metaToken)
    if (!templateRes.ok) {
      return hookError(templateRes.httpCode, templateRes.reason)
    }

    const monthlyLimitRaw = Number.parseInt(Deno.env.get("WHATSAPP_MONTHLY_OTP_LIMIT") ?? "200", 10)
    const monthlyLimit = Number.isFinite(monthlyLimitRaw) && monthlyLimitRaw > 0 ? monthlyLimitRaw : 200

    const supabaseUrl = Deno.env.get("SUPABASE_URL")!
    const serviceRoleKey = Deno.env.get("SUPABASE_SERVICE_ROLE_KEY")!
    const supabaseAdmin = createClient(supabaseUrl, serviceRoleKey, {
      auth: { autoRefreshToken: false, persistSession: false },
    })

    // Enforce per-phone cooldown (45s), hourly cap (5), and global monthly spend cap (default 200) atomically
    const { data: quotaRows, error: quotaErr } = await supabaseAdmin.rpc("enforce_and_record_whatsapp_otp", {
      p_phone_e164: phoneE164,
      p_cooldown_seconds: 45,
      p_hourly_max: 5,
      p_monthly_limit: monthlyLimit,
    })

    if (quotaErr || !Array.isArray(quotaRows) || quotaRows.length === 0) {
      console.error("OTP quota RPC error:", quotaErr?.message ?? "empty")
      return hookError(503, "Verification service unavailable. Please try again shortly.")
    }

    const quota = quotaRows[0] as {
      allowed: boolean
      reason: string
      retry_after_seconds: number
      monthly_used: number
      monthly_limit: number
    }

    if (!quota.allowed) {
      const waitSecs = Math.max(quota.retry_after_seconds ?? 45, 1)
      const msg =
        quota.reason === "cooldown_active"
          ? `Please wait ${waitSecs} seconds before requesting another WhatsApp code.`
          : quota.reason === "hourly_rate_limited"
            ? `Too many WhatsApp verification attempts. Try again in ${Math.ceil(waitSecs / 60)} minute(s).`
            : quota.reason === "monthly_quota_exhausted"
              ? "WhatsApp verification service monthly limit reached. Please contact support."
              : "Verification request rejected. Please check your phone number."
      return hookError(429, msg)
    }

    const template = templateRes.template
    const recipientDigits = phoneE164.replace(/^\+/, "")
    const components: Array<Record<string, unknown>> = [
      {
        type: "body",
        parameters: [{ type: "text", text: otpCode }],
      },
    ]
    if (template.hasOtpButton) {
      components.push({
        type: "button",
        sub_type: "url",
        index: "0",
        parameters: [{ type: "text", text: otpCode }],
      })
    }

    const metaRes = await fetch(
      `https://graph.facebook.com/${META_GRAPH_VERSION}/${encodeURIComponent(phoneNumberId)}/messages`,
      {
        method: "POST",
        headers: {
          Authorization: `Bearer ${metaToken}`,
          "Content-Type": "application/json",
        },
        body: JSON.stringify({
          messaging_product: "whatsapp",
          to: recipientDigits,
          type: "template",
          template: {
            name: template.name,
            language: { code: template.language },
            components,
          },
        }),
        signal: AbortSignal.timeout(3200),
      },
    )

    const metaJson = await metaRes.json().catch(() => ({}))
    if (!metaRes.ok) {
      const metaErr = (metaJson as Record<string, unknown>)?.error as Record<string, unknown> | undefined
      const errCode = metaErr?.code ?? metaRes.status
      const errMsg = typeof metaErr?.message === "string" ? metaErr.message : "Meta WhatsApp delivery failed"
      console.error(`Meta WhatsApp send failed for ***${phoneE164.slice(-4)}: code=${errCode} msg=${errMsg}`)
      return hookError(502, `Could not deliver WhatsApp OTP (${errMsg}).`)
    }

    console.info(
      `WhatsApp OTP dispatched to ***${phoneE164.slice(-4)} (monthly ${quota.monthly_used}/${quota.monthly_limit})`,
    )
    return new Response(JSON.stringify({ success: true }), {
      status: 200,
      headers: { "Content-Type": "application/json", "Cache-Control": "no-store" },
    })
  } catch (err) {
    console.error("send-whatsapp-otp-hook error:", err instanceof Error ? err.message : "unknown")
    return hookError(500, "Failed to dispatch WhatsApp verification code.")
  }
})
