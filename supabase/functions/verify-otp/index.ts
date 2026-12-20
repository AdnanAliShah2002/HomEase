import { serve } from "https://deno.land/std@0.168.0/http/server.ts"
import { createClient } from "https://esm.sh/@supabase/supabase-js@2"

const corsHeaders = {
  "Access-Control-Allow-Origin": "*",
  "Access-Control-Allow-Headers": "authorization, x-client-info, apikey, content-type",
}

const OTPCOM_VERIFY_URL = "https://api.otp.com/api/v1/otp/verify"
const UUID_RE = /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i

function jsonResp(body: Record<string, unknown>, status: number): Response {
  return new Response(JSON.stringify(body), {
    status,
    headers: { ...corsHeaders, "Content-Type": "application/json", "Cache-Control": "no-store" },
  })
}

function normalizePhoneE164(raw: string): string | null {
  const digits = raw.trim().replace(/\D/g, "")
  if (!digits) return null
  if (digits.startsWith("920") && digits.length === 13 && digits[3] === "3") return `+92${digits.slice(3)}`
  if (digits.startsWith("92") && digits.length === 12 && digits[2] === "3") return `+${digits}`
  if (digits.startsWith("03") && digits.length === 11) return `+92${digits.slice(1)}`
  if (digits.startsWith("3") && digits.length === 10) return `+92${digits}`
  if (digits.length >= 8 && digits.length <= 15 && !digits.startsWith("0")) return `+${digits}`
  return null
}

function randomNonceHex(byteLength = 32): string {
  const buf = crypto.getRandomValues(new Uint8Array(byteLength))
  return Array.from(buf).map((b) => b.toString(16).padStart(2, "0")).join("")
}

async function deriveBridgePassword(pepper: string, userId: string, nonceHex: string): Promise<string> {
  const key = await crypto.subtle.importKey(
    "raw",
    new TextEncoder().encode(pepper),
    { name: "HMAC", hash: "SHA-256" },
    false,
    ["sign"],
  )
  const sig = await crypto.subtle.sign(
    "HMAC",
    key,
    new TextEncoder().encode(`homease_otpcom_bridge_v1:${userId}:${nonceHex}`),
  )
  const hex = Array.from(new Uint8Array(sig)).map((b) => b.toString(16).padStart(2, "0")).join("")
  return `Hm$${hex}9!`
}

interface BridgeResolution {
  eligible: boolean
  block_reason: string | null
  auth_user_id: string | null
  profile_user_id: string | null
  has_existing_profile: boolean
  existing_phone: string | null
  existing_app_metadata: Record<string, unknown> | null
  existing_user_metadata: Record<string, unknown> | null
  credential_nonce: string | null
  needs_password_attach: boolean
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
  const anonKey = Deno.env.get("SUPABASE_ANON_KEY") ?? ""
  const otpComApiKey = (Deno.env.get("OTPCOM_API_KEY") ?? "").trim()
  const bridgePepper = (Deno.env.get("BRIDGE_CREDENTIAL_SECRET") ?? serviceRoleKey).trim()

  if (!supabaseUrl || !serviceRoleKey || !anonKey) {
    return jsonResp({ success: false, error: "Authentication service unavailable." }, 500)
  }
  if (!otpComApiKey || (otpComApiKey.startsWith("otp_test_") && Deno.env.get("OTPCOM_ALLOW_TEST_KEY") !== "true")) {
    return jsonResp({ success: false, error: "WhatsApp verification is temporarily unavailable." }, 503)
  }

  const supabaseAdmin = createClient(supabaseUrl, serviceRoleKey, {
    auth: { autoRefreshToken: false, persistSession: false },
  })
  const supabasePublic = createClient(supabaseUrl, anonKey, {
    auth: { autoRefreshToken: false, persistSession: false },
  })

  try {
    const body = await req.json().catch(() => ({})) as Record<string, unknown>
    const challengeId = String(body.challengeId ?? body.challenge_id ?? "").trim()
    const rawCode = String(body.code ?? "").replace(/\D/g, "")
    const rawPhone = typeof body.phone === "string" ? body.phone : ""
    const clientPhone = rawPhone ? normalizePhoneE164(rawPhone) : null

    if (!UUID_RE.test(challengeId)) {
      return jsonResp({ success: false, error: "Your verification session expired. Please request a new WhatsApp code." }, 400)
    }
    if (rawCode.length < 4 || rawCode.length > 8) {
      return jsonResp({ success: false, error: "Please enter the 6-digit WhatsApp verification code." }, 400)
    }

    // 1. Atomically lock & transition pending -> verifying (blocks replay, expiry, exhausted, concurrent double-verify)
    const { data: beginRows, error: beginErr } = await supabaseAdmin.rpc("begin_otp_challenge_verification", {
      p_challenge_id: challengeId,
      p_phone_e164: clientPhone,
    })

    if (beginErr || !Array.isArray(beginRows) || beginRows.length === 0) {
      console.error("begin_otp_challenge_verification error:", beginErr?.message ?? "empty")
      return jsonResp({ success: false, error: "Could not validate verification session. Please try again." }, 500)
    }

    const begin = beginRows[0] as {
      allowed: boolean
      reason: string
      phone_e164: string | null
      provider_otp_id: string | null
      attempts: number
      max_attempts: number
    }

    if (!begin.allowed || !begin.provider_otp_id || !begin.phone_e164) {
      const reasonMessages: Record<string, { status: number; msg: string }> = {
        already_used: { status: 400, msg: "This verification code was already used. Please request a new code." },
        superseded: { status: 400, msg: "A newer code was sent. Please enter the latest WhatsApp code." },
        expired: { status: 400, msg: "Your verification code has expired. Tap Resend code to receive a fresh one." },
        attempts_exhausted: { status: 429, msg: "Too many incorrect attempts. Please request a new verification code." },
        verification_in_progress: { status: 409, msg: "Verification is already in progress. Please wait a moment." },
        phone_mismatch: { status: 400, msg: "Verification challenge does not match this phone number." },
        challenge_inactive: { status: 400, msg: "Verification session is no longer active. Please request a new code." },
        challenge_not_found: { status: 400, msg: "Verification session not found. Please request a new code." },
      }
      const mapped = reasonMessages[begin.reason] ?? { status: 400, msg: "Invalid or expired verification code." }
      return jsonResp({ success: false, error: mapped.msg }, mapped.status)
    }

    const verifiedPhone = begin.phone_e164
    const providerOtpId = begin.provider_otp_id

    // 2. Verify code directly with OTP.com server-side
    let verifyRes: Response
    try {
      verifyRes = await fetch(OTPCOM_VERIFY_URL, {
        method: "POST",
        headers: {
          "Authorization": `Bearer ${otpComApiKey}`,
          "Content-Type": "application/json",
        },
        body: JSON.stringify({
          otp_id: providerOtpId,
          code: rawCode,
        }),
        signal: AbortSignal.timeout(8500),
      })
    } catch (netErr) {
      await supabaseAdmin.rpc("complete_otp_challenge_verification", {
        p_challenge_id: challengeId,
        p_matched: false,
        p_provider_status: "transient_error",
      })
      console.error("OTP.com verify network error:", netErr instanceof Error ? netErr.message : String(netErr))
      return jsonResp({ success: false, error: "Could not reach verification server. Please try again." }, 503)
    }

    if (verifyRes.status >= 500) {
      await supabaseAdmin.rpc("complete_otp_challenge_verification", {
        p_challenge_id: challengeId,
        p_matched: false,
        p_provider_status: "transient_error",
      })
      return jsonResp({ success: false, error: "Verification service temporarily unavailable. Please try again." }, 503)
    }

    const verifyJson = await verifyRes.json().catch(() => ({})) as Record<string, unknown>
    const providerStatus = typeof verifyJson.status === "string" ? verifyJson.status.trim().toLowerCase() : ""
    const responseOtpId = typeof verifyJson.otp_id === "string" ? verifyJson.otp_id.trim() : ""
    const isApprovedMatch =
      verifyRes.ok &&
      verifyJson.matched === true &&
      providerStatus === "approved" &&
      responseOtpId === providerOtpId

    if (!isApprovedMatch) {
      const effectiveStatus = verifyRes.status === 404 ? "expired" : (providerStatus || "pending")
      const { data: completeRows } = await supabaseAdmin.rpc("complete_otp_challenge_verification", {
        p_challenge_id: challengeId,
        p_matched: false,
        p_provider_status: effectiveStatus,
      })
      const comp = Array.isArray(completeRows) && completeRows[0]
        ? (completeRows[0] as { status: string; attempts: number; remaining_attempts: number })
        : { status: "pending", attempts: begin.attempts + 1, remaining_attempts: Math.max(begin.max_attempts - begin.attempts - 1, 0) }

      if (comp.status === "expired") {
        return jsonResp({
          success: false,
          error: "Your verification code has expired. Tap Resend code to receive a fresh one.",
        }, 400)
      }
      if (comp.status === "exhausted") {
        return jsonResp({
          success: false,
          error: "Too many incorrect attempts. Please request a new verification code.",
        }, 429)
      }
      return jsonResp({
        success: false,
        error: "Incorrect WhatsApp verification code. Please check your message and try again.",
        remainingAttempts: comp.remaining_attempts,
      }, 400)
    }

    // 3. Consume challenge atomically immediately upon OTP.com approval
    const { data: consumedRows, error: consumeErr } = await supabaseAdmin.rpc("complete_otp_challenge_verification", {
      p_challenge_id: challengeId,
      p_matched: true,
      p_provider_status: "approved",
    })
    const consumedStatus = Array.isArray(consumedRows) && consumedRows[0]
      ? String((consumedRows[0] as { status: string }).status)
      : ""
    if (consumeErr || consumedStatus !== "consumed") {
      return jsonResp({ success: false, error: "Verification session already consumed. Please request a new code." }, 409)
    }

    // 4. Resolve existing account or provision new user via supported Supabase Auth APIs
    const resolveAccount = async (): Promise<BridgeResolution> => {
      const { data, error } = await supabaseAdmin.rpc("resolve_phone_auth_bridge_account", {
        p_phone_e164: verifiedPhone,
      })
      if (error || !Array.isArray(data) || data.length === 0) {
        throw new Error(`Bridge account resolution failed: ${error?.message ?? "empty"}`)
      }
      return data[0] as BridgeResolution
    }

    let bridge = await resolveAccount()
    if (!bridge.eligible) {
      const blockedMsg: Record<string, { status: number; msg: string }> = {
        account_suspended: { status: 403, msg: "This account is suspended. Please contact HomEase support." },
        admin_password_required: { status: 403, msg: "Admin accounts must sign in with email and password." },
        user_password_protected: { status: 403, msg: "This account uses password sign-in and cannot be overwritten by OTP." },
        bridge_disabled: { status: 403, msg: "Phone bridge sign-in is disabled for this account." },
      }
      const mapped = blockedMsg[bridge.block_reason ?? ""] ?? { status: 403, msg: "Account is not eligible for phone verification." }
      return jsonResp({ success: false, error: mapped.msg }, mapped.status)
    }

    let targetUserId = bridge.auth_user_id
    let nonceHex = bridge.credential_nonce
    let signInRes: Awaited<ReturnType<typeof supabasePublic.auth.signInWithPassword>> | null = null

    if (targetUserId && nonceHex && !bridge.needs_password_attach) {
      // Fast path for repeat logins: never mutate GoTrue user or revoke existing device sessions
      const fastPassword = await deriveBridgePassword(bridgePepper, targetUserId, nonceHex)
      const signInPhone = bridge.existing_phone?.trim() || verifiedPhone
      signInRes = await supabasePublic.auth.signInWithPassword({
        phone: signInPhone,
        password: fastPassword,
      })
    }

    if (!signInRes || signInRes.error || !signInRes.data?.session?.access_token || !signInRes.data?.session?.refresh_token) {
      let createdFreshly = false

      if (!targetUserId) {
        const candidateId = bridge.profile_user_id || crypto.randomUUID()
        nonceHex = randomNonceHex(32)
        const initialPassword = await deriveBridgePassword(bridgePepper, candidateId, nonceHex)

        const { data: created, error: createErr } = await supabaseAdmin.auth.admin.createUser({
          id: candidateId,
          phone: verifiedPhone,
          phone_confirm: true,
          password: initialPassword,
          app_metadata: { phone_bridge_managed: true },
          user_metadata: { phone: verifiedPhone },
        })

        if (createErr || !created?.user?.id) {
          // Concurrent creation protection: re-check if phone user appeared just now
          bridge = await resolveAccount()
          if (!bridge.eligible || !bridge.auth_user_id) {
            throw new Error(`Unable to provision user account cleanly: ${createErr?.message ?? "unknown"}`)
          }
          targetUserId = bridge.auth_user_id
          nonceHex = bridge.credential_nonce
        } else {
          targetUserId = created.user.id
          createdFreshly = true
          const { data: storedOk, error: storeErr } = await supabaseAdmin.rpc("upsert_phone_auth_bridge_credential", {
            p_user_id: targetUserId,
            p_phone_e164: verifiedPhone,
            p_credential_nonce: nonceHex,
          })
          if (storeErr || storedOk !== true) {
            throw new Error(`Failed to persist initial bridge credential metadata: ${storeErr?.message ?? "rejected"}`)
          }
          signInRes = await supabasePublic.auth.signInWithPassword({
            phone: verifiedPhone,
            password: initialPassword,
          })
        }
      }

      if (!createdFreshly && targetUserId && (!nonceHex || bridge.needs_password_attach || signInRes?.error)) {
        // Attach/sync per-account bridge credential on eligible phone account ONLY
        // Preserving all existing roles/app_metadata/user_metadata
        nonceHex = nonceHex || randomNonceHex(32)
        const bridgePassword = await deriveBridgePassword(bridgePepper, targetUserId, nonceHex)

        const mergedAppMeta: Record<string, unknown> = {
          ...(bridge.existing_app_metadata ?? {}),
          phone_bridge_managed: true,
        }
        const mergedUserMeta: Record<string, unknown> = {
          ...(bridge.existing_user_metadata ?? {}),
          phone: verifiedPhone,
        }

        const { error: updErr } = await supabaseAdmin.auth.admin.updateUserById(targetUserId, {
          phone: verifiedPhone,
          phone_confirm: true,
          password: bridgePassword,
          app_metadata: mergedAppMeta,
          user_metadata: mergedUserMeta,
        })
        if (updErr) {
          throw new Error(`Failed to establish auth credentials: ${updErr.message}`)
        }

        const { data: storedOk, error: storeErr } = await supabaseAdmin.rpc("upsert_phone_auth_bridge_credential", {
          p_user_id: targetUserId,
          p_phone_e164: verifiedPhone,
          p_credential_nonce: nonceHex,
        })
        if (storeErr || storedOk !== true) {
          throw new Error(`Failed to persist bridge credential metadata: ${storeErr?.message ?? "rejected"}`)
        }

        signInRes = await supabasePublic.auth.signInWithPassword({
          phone: verifiedPhone,
          password: bridgePassword,
        })
      }
    }

    if (
      !signInRes ||
      signInRes.error ||
      !signInRes.data?.session?.access_token ||
      !signInRes.data?.session?.refresh_token ||
      !signInRes.data?.user?.id
    ) {
      console.error("Failed to establish Supabase session after OTP verification:", signInRes?.error?.message ?? "no session")
      return jsonResp({ success: false, error: "Could not start authenticated session. Please try again." }, 500)
    }

    const session = signInRes.data.session
    const authedUserId = signInRes.data.user.id

    // Sync public.users.is_verified without touching provider approval status or roles
    await supabaseAdmin
      .from("users")
      .update({ is_verified: true, updated_at: new Date().toISOString() })
      .eq("id", authedUserId)

    return jsonResp({
      success: true,
      isNewUser: !bridge.has_existing_profile,
      userId: authedUserId,
      accessToken: session.access_token,
      refreshToken: session.refresh_token,
      expiresIn: session.expires_in ?? 3600,
      tokenType: "bearer",
      phone: verifiedPhone,
    }, 200)
  } catch (err) {
    console.error("verify-otp error:", err instanceof Error ? err.message : String(err))
    return jsonResp({ success: false, error: "Verification failed. Please try again." }, 500)
  }
})
