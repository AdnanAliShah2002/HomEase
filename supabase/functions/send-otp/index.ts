import { serve } from "https://deno.land/std@0.168.0/http/server.ts"
import { createClient } from "https://esm.sh/@supabase/supabase-js@2"

const corsHeaders = {
  "Access-Control-Allow-Origin": "*",
  "Access-Control-Allow-Headers": "authorization, x-client-info, apikey, content-type",
}

const OTPCOM_SEND_URL = "https://api.otp.com/api/v1/otp/send"
const CHALLENGE_TTL_SECONDS = 300
const COOLDOWN_SECONDS = 45
const MONTHLY_ATTEMPT_LIMIT = 120
const UNIT_COST_MILLICENTS = 2250 // $0.0225 per OTP -> 120 attempts = $2.70
const SPEND_LIMIT_MILLICENTS = 270000 // $2.70 hard ceiling

function jsonResp(body: Record<string, unknown>, status: number): Response {
  return new Response(JSON.stringify(body), {
    status,
    headers: { ...corsHeaders, "Content-Type": "application/json", "Cache-Control": "no-store" },
  })
}

function normalizePhoneE164(raw: string): string | null {
  const trimmed = raw.trim()
  const digits = trimmed.replace(/\D/g, "")
  if (!digits) return null

  // Pakistani mobile normalization: 9203XXXXXXXXX, 923XXXXXXXXX, 03XXXXXXXXX, 3XXXXXXXXX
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
  if (digits.length >= 8 && digits.length <= 15 && !digits.startsWith("0")) {
    return `+${digits}`
  }
  return null
}

function maskPhone(phoneE164: string): string {
  if (phoneE164.length <= 6) return phoneE164
  return `${phoneE164.slice(0, 4)}****${phoneE164.slice(-3)}`
}

function isPrivateOrReservedIp(ip: string): boolean {
  const lower = ip.toLowerCase()
  if (lower === "::1" || lower.startsWith("fe80:") || lower.startsWith("fc") || lower.startsWith("fd")) {
    return true
  }
  const v4 = ip.match(/^(\d{1,3})\.(\d{1,3})\.(\d{1,3})\.(\d{1,3})$/)
  if (v4) {
    const a = Number(v4[1])
    const b = Number(v4[2])
    if (a === 10 || a === 127 || a === 0) return true
    if (a === 169 && b === 254) return true
    if (a === 172 && b >= 16 && b <= 31) return true
    if (a === 192 && b === 168) return true
    if (a === 100 && b >= 64 && b <= 127) return true
    return false
  }
  return false
}

function extractClientIps(req: Request): { rateLimitIp: string | null; publicClientIp: string | null } {
  const xff = req.headers.get("x-forwarded-for") ?? ""
  const candidates = [
    ...xff.split(",").map((s) => s.trim()),
    req.headers.get("cf-connecting-ip")?.trim() ?? "",
    req.headers.get("x-real-ip")?.trim() ?? "",
  ].filter(Boolean)

  for (const cand of candidates) {
    const isIpv4 = /^(\d{1,3}\.){3}\d{1,3}$/.test(cand)
    const isIpv6 = cand.includes(":") && /^[0-9a-fA-F:]+$/.test(cand)
    if (!isIpv4 && !isIpv6) continue
    return {
      rateLimitIp: cand,
      publicClientIp: isPrivateOrReservedIp(cand) ? null : cand,
    }
  }
  return { rateLimitIp: null, publicClientIp: null }
}

function mapOtpComSendError(status: number, body: Record<string, unknown>): { httpStatus: number; message: string } {
  const errObj = (body.error ?? {}) as Record<string, unknown>
  const errType = String(errObj.type ?? "")

  if (status === 422 || errType === "InvalidRecipientError") {
    return { httpStatus: 422, message: "Please enter a valid Pakistani mobile number (+92 3XX XXXXXXX)." }
  }
  if (status === 429 || errType === "RateLimitExceededError") {
    return { httpStatus: 429, message: "Too many verification requests right now. Please wait a minute before trying again." }
  }
  if (errType === "IpReputationBlockedError" || errType === "SendPolicyBlockedError") {
    return { httpStatus: 403, message: "Verification request blocked by security policy. Please disable VPN or proxy and try again." }
  }
  if (
    status === 402 ||
    status === 403 ||
    status === 409 ||
    errType === "InsufficientFundsError" ||
    errType === "NoEnabledChannelError" ||
    errType === "GeoBlockedError" ||
    errType === "UnverifiedSendsPausedError"
  ) {
    return { httpStatus: 503, message: "WhatsApp verification is temporarily unavailable. Please try again later." }
  }
  return { httpStatus: 502, message: "Could not deliver WhatsApp verification code. Please try again shortly." }
}

serve(async (req) => {
  if (req.method === "OPTIONS") {
    return new Response("ok", { headers: corsHeaders })
  }

  if (req.method !== "POST") {
    return jsonResp({ success: false, error: "Method not allowed" }, 405)
  }

  const supabaseUrl = Deno.env.get("SUPABASE_URL") ?? ""
  const serviceRoleKey = Deno.env.get("SUPABASE_SERVICE_ROLE_KEY") ?? ""
  const otpComApiKey = (Deno.env.get("OTPCOM_API_KEY") ?? "").trim()
  const otpProvider = (Deno.env.get("OTP_PROVIDER") ?? "otpcom").trim().toLowerCase()

  if (!supabaseUrl || !serviceRoleKey) {
    return jsonResp({ success: false, error: "Authentication service unavailable." }, 500)
  }

  if (otpProvider !== "otpcom") {
    return jsonResp({
      success: false,
      error: "Configured OTP provider requires native Supabase Phone Auth hook.",
    }, 409)
  }

  if (!otpComApiKey || (otpComApiKey.startsWith("otp_test_") && Deno.env.get("OTPCOM_ALLOW_TEST_KEY") !== "true")) {
    console.error("OTPCOM_API_KEY missing or sandbox key blocked in production")
    return jsonResp({ success: false, error: "WhatsApp verification is temporarily unavailable." }, 503)
  }

  let challengeId: string | null = null
  const supabaseAdmin = createClient(supabaseUrl, serviceRoleKey, {
    auth: { autoRefreshToken: false, persistSession: false },
  })

  try {
    const body = await req.json().catch(() => ({})) as Record<string, unknown>
    const rawPhone = typeof body.phone === "string" ? body.phone : ""
    const phoneE164 = normalizePhoneE164(rawPhone)
    if (!phoneE164) {
      return jsonResp({ success: false, error: "Please enter a valid Pakistani mobile number (+92 3XX XXXXXXX)." }, 422)
    }

    const rawLocale = typeof body.locale === "string" ? body.locale.trim().toLowerCase() : "en"
    const locale = rawLocale === "ur" ? "ur" : "en"
    const rawDeviceId = typeof body.device_id === "string" ? body.device_id.trim().slice(0, 96) : null
    const { rateLimitIp, publicClientIp } = extractClientIps(req)

    const monthlyLimitRaw = Number.parseInt(Deno.env.get("OTP_MONTHLY_LIMIT") ?? String(MONTHLY_ATTEMPT_LIMIT), 10)
    const monthlyLimit = Number.isFinite(monthlyLimitRaw) && monthlyLimitRaw > 0
      ? Math.min(monthlyLimitRaw, MONTHLY_ATTEMPT_LIMIT)
      : MONTHLY_ATTEMPT_LIMIT

    const spendLimitRaw = Number.parseInt(Deno.env.get("OTP_SPEND_LIMIT_MILLICENTS") ?? String(SPEND_LIMIT_MILLICENTS), 10)
    const spendLimit = Number.isFinite(spendLimitRaw) && spendLimitRaw > 0
      ? Math.min(spendLimitRaw, SPEND_LIMIT_MILLICENTS)
      : SPEND_LIMIT_MILLICENTS

    // 1. Atomically check & reserve phone cooldown, hourly limits, IP/device caps, and global $2.70 / 120 ceiling
    const { data: quotaRows, error: quotaErr } = await supabaseAdmin.rpc("reserve_otp_send_quota", {
      p_phone_e164: phoneE164,
      p_client_ip: rateLimitIp,
      p_device_id: rawDeviceId,
      p_cooldown_seconds: COOLDOWN_SECONDS,
      p_phone_hourly_max: 5,
      p_ip_hourly_max: 15,
      p_device_hourly_max: 10,
      p_monthly_limit: monthlyLimit,
      p_unit_cost_millicents: UNIT_COST_MILLICENTS,
      p_spend_limit_millicents: spendLimit,
    })

    if (quotaErr || !Array.isArray(quotaRows) || quotaRows.length === 0) {
      console.error("reserve_otp_send_quota failed:", quotaErr?.message ?? "empty")
      return jsonResp({ success: false, error: "Verification service unavailable right now. Please try again shortly." }, 503)
    }

    const quota = quotaRows[0] as {
      allowed: boolean
      reason: string
      retry_after_seconds: number
      monthly_used: number
      monthly_limit: number
    }

    if (!quota.allowed) {
      const waitSecs = Math.max(quota.retry_after_seconds ?? COOLDOWN_SECONDS, 1)
      if (quota.reason === "cooldown_active") {
        return jsonResp({
          success: false,
          error: `Please wait ${waitSecs} seconds before requesting another WhatsApp code.`,
          retryAfterSeconds: waitSecs,
        }, 429)
      }
      if (quota.reason === "hourly_rate_limited" || quota.reason === "ip_rate_limited" || quota.reason === "device_rate_limited") {
        return jsonResp({
          success: false,
          error: "Too many verification attempts. Please wait a few minutes and try again.",
          retryAfterSeconds: waitSecs,
        }, 429)
      }
      return jsonResp({
        success: false,
        error: "WhatsApp verification capacity reached for now. Please contact HomEase support.",
      }, 429)
    }

    // 2. Create server-side challenge bound strictly to normalized E.164 phone
    const { data: createdId, error: createErr } = await supabaseAdmin.rpc("create_otp_challenge", {
      p_phone_e164: phoneE164,
      p_provider: "otpcom",
      p_ttl_seconds: CHALLENGE_TTL_SECONDS,
      p_max_attempts: 5,
      p_client_ip: rateLimitIp,
      p_device_id: rawDeviceId,
      p_locale: locale,
    })

    if (createErr || !createdId) {
      console.error("create_otp_challenge error:", createErr?.message ?? "missing id")
      return jsonResp({ success: false, error: "Unable to start verification session. Please try again." }, 500)
    }
    challengeId = String(createdId)

    // 3. Call OTP.com /api/v1/otp/send once (single attempt, idempotency-key scoped to challengeId, never auto-retry paid sends)
    const sendPayload: Record<string, unknown> = {
      recipient: phoneE164,
      locale,
    }
    if (publicClientIp) {
      sendPayload.client_ip = publicClientIp
    }

    const otpRes = await fetch(OTPCOM_SEND_URL, {
      method: "POST",
      headers: {
        "Authorization": `Bearer ${otpComApiKey}`,
        "Content-Type": "application/json",
        "idempotency-key": challengeId,
      },
      body: JSON.stringify(sendPayload),
      signal: AbortSignal.timeout(8500),
    })

    const otpJson = await otpRes.json().catch(() => ({})) as Record<string, unknown>

    if (!otpRes.ok) {
      await supabaseAdmin.from("otp_challenges").update({ status: "send_failed", updated_at: new Date().toISOString() }).eq("id", challengeId)
      const mapped = mapOtpComSendError(otpRes.status, otpJson)
      console.warn(`OTP.com send rejected (${otpRes.status}) for ${maskPhone(phoneE164)}`)
      return jsonResp({ success: false, error: mapped.message }, mapped.httpStatus)
    }

    const providerOtpId = typeof otpJson.otp_id === "string" ? otpJson.otp_id.trim() : ""
    const providerChannel = typeof otpJson.channel === "string" ? otpJson.channel.trim().toLowerCase() : "whatsapp"
    const completionMode = typeof otpJson.completion === "string" ? otpJson.completion.trim().toLowerCase() : "code"
    const actionUrl = otpJson.action_url

    if (!providerOtpId || actionUrl !== null && actionUrl !== undefined || completionMode !== "code") {
      await supabaseAdmin.from("otp_challenges").update({ status: "send_failed", updated_at: new Date().toISOString() }).eq("id", challengeId)
      console.error(`Unexpected OTP.com send mode/response: channel=${providerChannel}, completion=${completionMode}, hasActionUrl=${Boolean(actionUrl)}`)
      return jsonResp({ success: false, error: "WhatsApp verification template mode is not active. Please try again later." }, 502)
    }

    const { data: activated, error: actErr } = await supabaseAdmin.rpc("activate_otp_challenge", {
      p_challenge_id: challengeId,
      p_provider_otp_id: providerOtpId,
      p_provider_channel: providerChannel,
      p_completion_mode: completionMode,
      p_ttl_seconds: CHALLENGE_TTL_SECONDS,
    })

    if (actErr || activated !== true) {
      console.error("activate_otp_challenge failed:", actErr?.message ?? activated)
      return jsonResp({ success: false, error: "Could not initialize verification challenge. Please try again." }, 500)
    }

    console.info(`WhatsApp OTP dispatched via OTP.com (${providerChannel}) to ${maskPhone(phoneE164)} [quota ${quota.monthly_used}/${quota.monthly_limit}]`)

    return jsonResp({
      success: true,
      challengeId,
      expiresInSeconds: CHALLENGE_TTL_SECONDS,
      cooldownSeconds: COOLDOWN_SECONDS,
      maskedPhone: maskPhone(phoneE164),
    }, 200)
  } catch (err) {
    if (challengeId) {
      await supabaseAdmin.from("otp_challenges").update({ status: "send_failed", updated_at: new Date().toISOString() }).eq("id", challengeId)
    }
    const isTimeout = err instanceof DOMException && err.name === "TimeoutError"
    console.error("send-otp error:", err instanceof Error ? err.message : String(err))
    return jsonResp({
      success: false,
      error: isTimeout
        ? "WhatsApp verification timed out. Please check your network and try again."
        : "Unable to send WhatsApp verification code. Please try again.",
    }, isTimeout ? 504 : 500)
  }
})
