import { serve } from "https://deno.land/std@0.168.0/http/server.ts"
import { createClient } from "https://esm.sh/@supabase/supabase-js@2"

const corsHeaders = {
  "Access-Control-Allow-Origin": "*",
  "Access-Control-Allow-Headers": "authorization, x-client-info, apikey, content-type, x-internal-webhook-secret",
}

interface WebhookPayload {
  type?: "INSERT" | "UPDATE" | "DELETE"
  table?: string
  record?: Record<string, unknown>
  old_record?: Record<string, unknown>
  job_id?: string
  action?: "reconcile" | "escalate_dispatch" | "reconcile_job"
}

interface FcmSendResult {
  success: boolean
  permanentInvalid: boolean
  transientFailure: boolean
  errorCode?: string
  error?: string
}

interface TokenTarget {
  fcm_token: string
  user_id?: string | null
}

function normalizeCategoryId(raw: string | null | undefined): string {
  const clean = (raw ?? "").trim().toLowerCase()
  if (clean.includes("plumb") || clean.includes("water") || clean.includes("pipe") || clean.includes("geyser")) return "plumbing"
  if (clean.includes("electr") || clean.includes("power") || clean.includes("wiring")) return "electrical"
  if (clean.includes("ac") || clean.includes("climate") || clean.includes("air condition")) return "ac_repair"
  if (clean.includes("appliance") || clean.includes("fridge") || clean.includes("refrigerator") || clean.includes("microwave")) return "appliance_repair"
  return clean
}

function isLikelyGenuineFcmToken(token: string): boolean {
  const clean = token.trim()
  return clean.length >= 20 && !clean.toLowerCase().startsWith("dev_token_") && !/\s/.test(clean)
}

function timingSafeEqual(a: string, b: string): boolean {
  if (a.length !== b.length) return false
  let mismatch = 0
  for (let i = 0; i < a.length; i++) {
    mismatch |= a.charCodeAt(i) ^ b.charCodeAt(i)
  }
  return mismatch === 0
}

function pemToArrayBuffer(pem: string): ArrayBuffer {
  const b64 = pem
    .replace(/-----BEGIN[ A-Z0-9_-]+-----/g, "")
    .replace(/-----END[ A-Z0-9_-]+-----/g, "")
    .replace(/\s+/g, "")
  const binary = atob(b64)
  const bytes = new Uint8Array(binary.length)
  for (let i = 0; i < binary.length; i++) {
    bytes[i] = binary.charCodeAt(i)
  }
  return bytes.buffer
}

function base64UrlEncode(data: Uint8Array | string): string {
  let str: string
  if (typeof data === "string") {
    str = btoa(unescape(encodeURIComponent(data)))
  } else {
    let binary = ""
    for (let i = 0; i < data.byteLength; i++) {
      binary += String.fromCharCode(data[i])
    }
    str = btoa(binary)
  }
  return str.replace(/\+/g, "-").replace(/\//g, "_").replace(/=+$/, "")
}

async function getFirebaseAccessToken(serviceAccountJson: Record<string, string>): Promise<string> {
  const cryptoKey = await crypto.subtle.importKey(
    "pkcs8",
    pemToArrayBuffer(serviceAccountJson.private_key),
    { name: "RSASSA-PKCS1-v1_5", hash: "SHA-256" },
    false,
    ["sign"],
  )
  const now = Math.floor(Date.now() / 1000)
  const encodedHeader = base64UrlEncode(JSON.stringify({ alg: "RS256", typ: "JWT" }))
  const encodedClaim = base64UrlEncode(
    JSON.stringify({
      iss: serviceAccountJson.client_email,
      scope: "https://www.googleapis.com/auth/firebase.messaging",
      aud: "https://oauth2.googleapis.com/token",
      exp: now + 3600,
      iat: now,
    }),
  )
  const signingInput = `${encodedHeader}.${encodedClaim}`
  const signature = await crypto.subtle.sign("RSASSA-PKCS1-v1_5", cryptoKey, new TextEncoder().encode(signingInput))
  const jwt = `${signingInput}.${base64UrlEncode(new Uint8Array(signature))}`

  const res = await fetch("https://oauth2.googleapis.com/token", {
    method: "POST",
    headers: { "Content-Type": "application/x-www-form-urlencoded" },
    body: `grant_type=urn:ietf:params:oauth:grant-type:jwt-bearer&assertion=${jwt}`,
    signal: AbortSignal.timeout(4000),
  })
  if (!res.ok) {
    throw new Error(`Failed to obtain Google OAuth2 access token (HTTP ${res.status})`)
  }
  const tokenData = await res.json()
  return tokenData.access_token
}

function classifyFcmHttpError(status: number, bodyText: string): {
  permanentInvalid: boolean
  errorCode: string
  message: string
} {
  let parsedStatus = ""
  let fcmErrorCode = ""
  let message = `FCM HTTP v1 error ${status}`

  try {
    const parsed = JSON.parse(bodyText) as {
      error?: {
        status?: string
        message?: string
        details?: Array<{ errorCode?: string }>
      }
    }
    const errObj = parsed?.error
    if (errObj) {
      parsedStatus = String(errObj.status ?? "").toUpperCase()
      if (errObj.message) message = String(errObj.message)
      if (Array.isArray(errObj.details)) {
        for (const d of errObj.details) {
          if (d?.errorCode) {
            fcmErrorCode = String(d.errorCode).toUpperCase()
            break
          }
        }
      }
    }
  } catch {
    // non-JSON response
  }

  const code = fcmErrorCode || parsedStatus || `HTTP_${status}`
  const isUnregistered = code === "UNREGISTERED" || (status === 404 && parsedStatus === "NOT_FOUND")
  const isMismatch = code === "SENDER_ID_MISMATCH"
  const isInvalidTokenArg =
    status === 400 &&
    (parsedStatus === "INVALID_ARGUMENT" || code === "INVALID_ARGUMENT") &&
    /registration token|not a valid fcm|invalid registration/i.test(message)

  return {
    permanentInvalid: isUnregistered || isMismatch || isInvalidTokenArg,
    errorCode: code,
    message,
  }
}

async function sendFcmV1Message(
  token: string,
  title: string,
  body: string,
  dataPayload: Record<string, string>,
  channelId: string,
  serviceAccount: Record<string, string> | null,
  accessToken: string | null,
): Promise<FcmSendResult> {
  if (!isLikelyGenuineFcmToken(token)) {
    return {
      success: false,
      permanentInvalid: true,
      transientFailure: false,
      errorCode: "INVALID_SYNTHETIC_TOKEN",
      error: "Rejected synthetic or malformed FCM token",
    }
  }
  if (!serviceAccount?.project_id || !accessToken) {
    return {
      success: false,
      permanentInvalid: false,
      transientFailure: true,
      errorCode: "FCM_CREDENTIALS_UNAVAILABLE",
      error: "FIREBASE_SERVICE_ACCOUNT is not configured or OAuth token unavailable",
    }
  }
  try {
    const res = await fetch(
      `https://fcm.googleapis.com/v1/projects/${serviceAccount.project_id}/messages:send`,
      {
        method: "POST",
        headers: {
          Authorization: `Bearer ${accessToken}`,
          "Content-Type": "application/json",
        },
        body: JSON.stringify({
          message: {
            token,
            notification: { title, body },
            data: dataPayload,
            android: {
              priority: "high",
              notification: {
                channel_id: channelId,
                sound: "default",
                tag: dataPayload.event_id || undefined,
              },
            },
          },
        }),
        signal: AbortSignal.timeout(5000),
      },
    )
    if (!res.ok) {
      const errText = await res.text().catch(() => "")
      const classified = classifyFcmHttpError(res.status, errText)
      return {
        success: false,
        permanentInvalid: classified.permanentInvalid,
        transientFailure: !classified.permanentInvalid,
        errorCode: classified.errorCode,
        error: `${classified.errorCode}: ${classified.message}`,
      }
    }
    return { success: true, permanentInvalid: false, transientFailure: false }
  } catch (err) {
    return {
      success: false,
      permanentInvalid: false,
      transientFailure: true,
      errorCode: "NETWORK_OR_TIMEOUT",
      error: err instanceof Error ? err.message : String(err),
    }
  }
}

async function claimNotificationEventAtomic(
  supabaseAdmin: ReturnType<typeof createClient>,
  dedupeKey: string,
  eventType: string,
  jobId: string,
): Promise<{ claimed: boolean; attempts: number; error?: string }> {
  const { data, error } = await supabaseAdmin.rpc("claim_notification_event_atomic", {
    p_dedupe_key: dedupeKey,
    p_event_type: eventType,
    p_job_id: jobId,
    p_max_attempts: 3,
  })
  if (error || !Array.isArray(data) || data.length === 0) {
    return { claimed: false, attempts: 0, error: error?.message ?? "claim_rpc_failed" }
  }
  const row = data[0] as { claimed: boolean; status: string; attempts: number }
  return { claimed: row.claimed === true, attempts: row.attempts ?? 1 }
}

async function finalizeNotificationEvent(
  supabaseAdmin: ReturnType<typeof createClient>,
  dedupeKey: string,
  status: "sent" | "failed" | "partial_failed",
  errorMessage: string | null,
): Promise<void> {
  await supabaseAdmin
    .from("notification_events")
    .update({
      status,
      last_error: errorMessage,
      updated_at: new Date().toISOString(),
    })
    .eq("dedupe_key", dedupeKey)
}

async function pruneInvalidTokens(
  supabaseAdmin: ReturnType<typeof createClient>,
  invalidTokens: string[],
): Promise<void> {
  const unique = Array.from(new Set(invalidTokens.filter(Boolean)))
  if (unique.length === 0) return

  await supabaseAdmin.from("device_tokens").delete().in("fcm_token", unique)
  await supabaseAdmin.from("service_providers").update({ fcm_token: null }).in("fcm_token", unique)
  await supabaseAdmin.from("users").update({ fcm_token: null }).in("fcm_token", unique)
}

export interface NotificationOutcomeInput {
  dispatchedNow: number
  priorSent: number
  transientFailed: number
  invalidPruned: number
  lastError?: string | null
  totalAttemptedTargets?: number
}

export interface NotificationOutcomeResult {
  eventStatus: "sent" | "failed" | "partial_failed"
  retryable: boolean
  httpStatus: number
  summaryError: string | null
}

export function computeNotificationOutcome(input: NotificationOutcomeInput): NotificationOutcomeResult {
  const totalSent = Math.max(0, input.dispatchedNow) + Math.max(0, input.priorSent)
  const transientFailed = Math.max(0, input.transientFailed)
  const invalidPruned = Math.max(0, input.invalidPruned)
  const hasTransient = transientFailed > 0
  const hasInvalid = invalidPruned > 0
  const anyFailed = hasTransient || hasInvalid

  if (!anyFailed) {
    return { eventStatus: "sent", retryable: false, httpStatus: 200, summaryError: null }
  }
  if (totalSent > 0 && hasTransient) {
    return {
      eventStatus: "partial_failed",
      retryable: true,
      httpStatus: 207,
      summaryError: `${transientFailed} transient failure(s), ${invalidPruned} invalid pruned (${input.lastError ?? "partial"})`,
    }
  }
  if (totalSent > 0 && !hasTransient && hasInvalid) {
    return {
      eventStatus: "sent",
      retryable: false,
      httpStatus: 200,
      summaryError: `${invalidPruned} invalid token(s) removed`,
    }
  }
  return {
    eventStatus: "failed",
    retryable: hasTransient,
    httpStatus: 502,
    summaryError: hasTransient
      ? `${transientFailed} transient failure(s) (${input.lastError ?? "unknown"})`
      : `${invalidPruned} invalid token(s) pruned (${input.lastError ?? "invalid_tokens"})`,
  }
}

export interface ReceiptRetryItem {
  token: string
  userId?: string | null
  sendResult: FcmSendResult
}

export function evaluateRetryReceiptsBatch(
  priorSentTokens: number,
  retryResults: ReceiptRetryItem[],
): {
  sentInBatch: number
  transientFailedInBatch: number
  invalidTokensInBatch: string[]
  firstError: string | null
  outcome: NotificationOutcomeResult
} {
  let sentInBatch = 0
  let transientFailedInBatch = 0
  const invalidTokensInBatch: string[] = []
  let firstError: string | null = null

  for (const item of retryResults) {
    if (item.sendResult.success) {
      sentInBatch++
    } else if (item.sendResult.permanentInvalid) {
      invalidTokensInBatch.push(item.token)
      if (!firstError && item.sendResult.error) firstError = item.sendResult.error
    } else {
      transientFailedInBatch++
      if (!firstError && item.sendResult.error) firstError = item.sendResult.error
    }
  }

  const outcome = computeNotificationOutcome({
    dispatchedNow: sentInBatch,
    priorSent: priorSentTokens,
    transientFailed: transientFailedInBatch,
    invalidPruned: invalidTokensInBatch.length,
    lastError: firstError,
    totalAttemptedTargets: retryResults.length,
  })

  return {
    sentInBatch,
    transientFailedInBatch,
    invalidTokensInBatch,
    firstError,
    outcome,
  }
}

const isTestRuntime = Boolean((globalThis as Record<string, unknown>).__HOMEASE_NOTIFY_TEST__)

if (!isTestRuntime) {
serve(async (req) => {
  if (req.method === "OPTIONS") {
    return new Response("ok", { headers: corsHeaders })
  }

  try {
    const supabaseUrl = Deno.env.get("SUPABASE_URL")!
    const serviceRoleKey = Deno.env.get("SUPABASE_SERVICE_ROLE_KEY")!
    const webhookSecret = Deno.env.get("WEBHOOK_SECRET")?.trim() ?? ""
    const schedulerSecret = Deno.env.get("SCHEDULER_RECONCILE_SECRET")?.trim() ?? ""

    const supabaseAdmin = createClient(supabaseUrl, serviceRoleKey, {
      auth: { autoRefreshToken: false, persistSession: false },
    })

    const headerSecret = req.headers.get("x-internal-webhook-secret")?.trim() ?? ""
    const authHeader = req.headers.get("Authorization") ?? ""
    const bearerToken = authHeader.startsWith("Bearer ") ? authHeader.slice(7).trim() : ""

    let isTrustedInternal = false
    let callerUserId: string | null = null

    if (
      (webhookSecret && headerSecret && timingSafeEqual(headerSecret, webhookSecret)) ||
      (schedulerSecret && headerSecret && timingSafeEqual(headerSecret, schedulerSecret))
    ) {
      isTrustedInternal = true
    } else if (bearerToken && timingSafeEqual(bearerToken, serviceRoleKey)) {
      isTrustedInternal = true
    } else if (bearerToken) {
      const { data: userData, error: userErr } = await supabaseAdmin.auth.getUser(bearerToken)
      if (!userErr && userData?.user?.id) {
        callerUserId = userData.user.id
      }
    }

    if (!isTrustedInternal && !callerUserId) {
      return new Response(
        JSON.stringify({ success: false, error: "Unauthorized notification dispatch request" }),
        { headers: { ...corsHeaders, "Content-Type": "application/json" }, status: 401 },
      )
    }

    const payload: WebhookPayload = await req.json()
    const action = typeof payload.action === "string" ? payload.action.trim().toLowerCase() : ""

    // Initialize Firebase credentials lazily / once per invocation
    let serviceAccount: Record<string, string> | null = null
    let fcmAccessToken: string | null = null
    const saEnv = Deno.env.get("FIREBASE_SERVICE_ACCOUNT")
    if (saEnv) {
      try {
        serviceAccount = JSON.parse(saEnv)
        if (serviceAccount) {
          fcmAccessToken = await getFirebaseAccessToken(serviceAccount)
        }
      } catch (_e) {
        console.warn("Could not initialize Firebase HTTP v1 credentials")
      }
    }

    // Helper: fetch dispatch stage config
    const loadDispatchConfig = async () => {
      const { data: cfg } = await supabaseAdmin
        .from("ai_orchestration_config")
        .select("dispatch_stage1_radius_km, dispatch_stage2_radius_km, dispatch_stage3_radius_km, dispatch_stage_delay_seconds")
        .eq("id", "default")
        .maybeSingle()
      return {
        s1: Number(cfg?.dispatch_stage1_radius_km ?? 10),
        s2: Number(cfg?.dispatch_stage2_radius_km ?? 20),
        s3: Number(cfg?.dispatch_stage3_radius_km ?? 40),
        delaySec: Number(cfg?.dispatch_stage_delay_seconds ?? 180),
      }
    }

    // Internal background reconciler action: expires elapsed Smart Booking policies & expands waiting dispatch runs
    if (action === "reconcile") {
      if (!isTrustedInternal) {
        return new Response(
          JSON.stringify({ success: false, error: "Forbidden: internal reconciliation only" }),
          { headers: { ...corsHeaders, "Content-Type": "application/json" }, status: 403 },
        )
      }
      const { data: recOut, error: recErr } = await supabaseAdmin.rpc("reconcile_marketplace_orchestration")
      if (recErr) {
        return new Response(
          JSON.stringify({ success: false, error: recErr.message }),
          { headers: { ...corsHeaders, "Content-Type": "application/json" }, status: 500 },
        )
      }
      const escalations: string[] = Array.isArray((recOut as Record<string, unknown>)?.jobs_ready_for_escalation)
        ? ((recOut as Record<string, unknown>).jobs_ready_for_escalation as unknown[]).map(String)
        : []
      const cfg = await loadDispatchConfig()
      let escalatedCount = 0
      for (const escJobId of escalations) {
        const { data: run } = await supabaseAdmin
          .from("dispatch_orchestration_runs")
          .select("*")
          .eq("job_id", escJobId)
          .eq("status", "active")
          .maybeSingle()
        const { data: escJob } = await supabaseAdmin
          .from("jobs")
          .select("id, service_title, category_id, category, budget_rs, city_area, dispatch_mode, is_safety_sensitive, status")
          .eq("id", escJobId)
          .maybeSingle()
        if (!run || !escJob || String(escJob.status).toLowerCase() !== "searching") continue
        const nextStage = Math.min(Number(run.current_stage ?? 1) + 1, 3)
        const stageRadius = nextStage === 2 ? Number(run.stage_2_radius_km ?? cfg.s2) : Number(run.stage_3_radius_km ?? cfg.s3)
        const dedupeKey = `job_ping:${escJobId}:s${nextStage}`
        const claim = await claimNotificationEventAtomic(supabaseAdmin, dedupeKey, "job_ping", escJobId)
        if (!claim.claimed) continue

        const { data: eligibleRows } = await supabaseAdmin.rpc("get_eligible_providers_for_job", {
          p_job_id: escJobId,
          p_max_ceiling_km: stageRadius,
        })
        const matchingIds = Array.isArray(eligibleRows)
          ? eligibleRows.map((r: Record<string, unknown>) => String(r.provider_id ?? "")).filter(Boolean)
          : []

        let sentThisStage = 0
        let transientFailStage = 0
        let firstStageError: string | null = null
        const invalidTokensThisStage: string[] = []
        let priorSentThisStage = 0
        if (matchingIds.length > 0) {
          const { data: alreadyReceipts } = await supabaseAdmin
            .from("notification_delivery_receipts")
            .select("fcm_token, dedupe_key")
            .like("dedupe_key", `job_ping:${escJobId}%`)
            .eq("status", "sent")
          const alreadySet = new Set((alreadyReceipts ?? []).map((r) => String(r.fcm_token)))
          priorSentThisStage = (alreadyReceipts ?? []).filter((r) => String(r.dedupe_key) === dedupeKey).length
          const { data: tokRows } = await supabaseAdmin
            .from("device_tokens")
            .select("fcm_token, user_id")
            .eq("role", "provider")
            .eq("is_online", true)
            .in("user_id", matchingIds)
          const freshTargets = ((tokRows ?? []) as TokenTarget[]).filter((t) => !alreadySet.has(String(t.fcm_token).trim()))
          for (const target of freshTargets) {
            const res = await sendFcmV1Message(
              target.fcm_token,
              `New ${escJob.service_title || "Service"} Request`,
              `Rs. ${escJob.budget_rs ?? 0} · ${escJob.city_area ?? "Nearby area"} · Expanded search (${stageRadius} km).`,
              {
                type: "job_ping",
                event_id: dedupeKey,
                job_id: escJobId,
                category: normalizeCategoryId(String(escJob.category_id || escJob.category)),
                dispatch_mode: String(escJob.dispatch_mode ?? "compare_offers"),
              },
              "homease_job_pings",
              serviceAccount,
              fcmAccessToken,
            )
            const nowStageIso = new Date().toISOString()
            if (res.success) {
              sentThisStage++
              await supabaseAdmin.from("notification_delivery_receipts").upsert({
                dedupe_key: dedupeKey,
                fcm_token: target.fcm_token,
                user_id: target.user_id ?? null,
                status: "sent",
                attempts: claim.attempts,
                last_error: null,
                updated_at: nowStageIso,
              }, { onConflict: "dedupe_key,fcm_token" })
            } else if (res.permanentInvalid) {
              invalidTokensThisStage.push(target.fcm_token)
              if (!firstStageError) firstStageError = res.error ?? "invalid_token"
              await supabaseAdmin.from("notification_delivery_receipts").upsert({
                dedupe_key: dedupeKey,
                fcm_token: target.fcm_token,
                user_id: target.user_id ?? null,
                status: "invalid_token",
                last_error: res.error ?? "invalid_token",
                attempts: claim.attempts,
                updated_at: nowStageIso,
              }, { onConflict: "dedupe_key,fcm_token" })
            } else {
              transientFailStage++
              if (!firstStageError) firstStageError = res.error ?? "fcm_transient_error"
              await supabaseAdmin.from("notification_delivery_receipts").upsert({
                dedupe_key: dedupeKey,
                fcm_token: target.fcm_token,
                user_id: target.user_id ?? null,
                status: "failed_transient",
                last_error: res.error ?? "fcm_transient_error",
                attempts: claim.attempts,
                updated_at: nowStageIso,
              }, { onConflict: "dedupe_key,fcm_token" })
            }
          }
          if (invalidTokensThisStage.length > 0) {
            await pruneInvalidTokens(supabaseAdmin, invalidTokensThisStage)
          }
        }
        const stageOutcome = computeNotificationOutcome({
          dispatchedNow: sentThisStage,
          priorSent: priorSentThisStage,
          transientFailed: transientFailStage,
          invalidPruned: invalidTokensThisStage.length,
          lastError: firstStageError,
        })
        await finalizeNotificationEvent(
          supabaseAdmin,
          dedupeKey,
          stageOutcome.eventStatus,
          stageOutcome.summaryError,
        )
        await supabaseAdmin
          .from("dispatch_orchestration_runs")
          .update({
            current_stage: nextStage,
            eligible_count_last: matchingIds.length,
            notified_count_total: Number(run.notified_count_total ?? 0) + sentThisStage,
            status: nextStage >= 3 && matchingIds.length === 0 ? "exhausted_radius" : "active",
            next_escalation_at: nextStage < 3 ? new Date(Date.now() + cfg.delaySec * 1000).toISOString() : null,
            last_dispatched_at: new Date().toISOString(),
            updated_at: new Date().toISOString(),
          })
          .eq("job_id", escJobId)
        escalatedCount++
      }

      // Bounded recovery for transient partial/failed notification events (< 3 attempts, older than 30s)
      let retriedCount = 0
      const retryCutoffIso = new Date(Date.now() - 30_000).toISOString()
      const { data: retryCandidates } = await supabaseAdmin
        .from("notification_events")
        .select("dedupe_key, event_type, job_id, attempts")
        .in("status", ["partial_failed", "failed"])
        .lt("attempts", 3)
        .lt("updated_at", retryCutoffIso)
        .limit(5)

      for (const rc of (retryCandidates ?? []) as Array<Record<string, unknown>>) {
        const dKey = String(rc.dedupe_key ?? "")
        const jId = String(rc.job_id ?? "")
        const eType = String(rc.event_type ?? "")
        if (!dKey || !jId || !eType) continue
        const claim = await claimNotificationEventAtomic(supabaseAdmin, dKey, eType, jId)
        if (!claim.claimed) continue
        const { data: allReceipts } = await supabaseAdmin
          .from("notification_delivery_receipts")
          .select("fcm_token, user_id, status")
          .eq("dedupe_key", dKey)
        const priorSentForEvent = (allReceipts ?? []).filter((r) => String(r.status) === "sent").length
        const failedReceipts = (allReceipts ?? []).filter((r) => String(r.status) === "failed_transient") as TokenTarget[]

        const retryItems: ReceiptRetryItem[] = []
        for (const t of failedReceipts) {
          const res = await sendFcmV1Message(
            t.fcm_token,
            "HomEase Booking Update",
            "Tap to view the latest booking or offer update.",
            { type: eType, event_id: dKey, job_id: jId },
            eType === "job_ping" ? "homease_job_pings" : "homease_job_updates",
            serviceAccount,
            fcmAccessToken,
          )
          retryItems.push({ token: t.fcm_token, userId: t.user_id ?? null, sendResult: res })
          const nowRetryIso = new Date().toISOString()
          if (res.success) {
            await supabaseAdmin.from("notification_delivery_receipts").upsert({
              dedupe_key: dKey,
              fcm_token: t.fcm_token,
              user_id: t.user_id ?? null,
              status: "sent",
              attempts: claim.attempts,
              last_error: null,
              updated_at: nowRetryIso,
            }, { onConflict: "dedupe_key,fcm_token" })
          } else if (res.permanentInvalid) {
            await supabaseAdmin.from("notification_delivery_receipts").upsert({
              dedupe_key: dKey,
              fcm_token: t.fcm_token,
              user_id: t.user_id ?? null,
              status: "invalid_token",
              attempts: claim.attempts,
              last_error: res.error ?? "invalid_token",
              updated_at: nowRetryIso,
            }, { onConflict: "dedupe_key,fcm_token" })
          } else {
            await supabaseAdmin.from("notification_delivery_receipts").upsert({
              dedupe_key: dKey,
              fcm_token: t.fcm_token,
              user_id: t.user_id ?? null,
              status: "failed_transient",
              attempts: claim.attempts,
              last_error: res.error ?? "transient_failure",
              updated_at: nowRetryIso,
            }, { onConflict: "dedupe_key,fcm_token" })
          }
        }
        const batchEval = evaluateRetryReceiptsBatch(priorSentForEvent, retryItems)
        if (batchEval.invalidTokensInBatch.length > 0) {
          await pruneInvalidTokens(supabaseAdmin, batchEval.invalidTokensInBatch)
        }
        await finalizeNotificationEvent(
          supabaseAdmin,
          dKey,
          batchEval.outcome.eventStatus,
          batchEval.outcome.summaryError,
        )
        retriedCount++
      }

      const incomingRunId = typeof (payload as Record<string, unknown>).run_id === "string"
        ? String((payload as Record<string, unknown>).run_id)
        : null
      if (incomingRunId) {
        await supabaseAdmin
          .from("marketplace_scheduler_runs")
          .update({
            escalated_jobs_count: escalatedCount,
            retried_notifications_count: retriedCount,
            status: "success",
            error_message: null,
            finished_at: new Date().toISOString(),
          })
          .eq("id", incomingRunId)
      }

      return new Response(
        JSON.stringify({
          success: true,
          reconciliation: recOut,
          escalated_jobs: escalatedCount,
          retried_notifications: retriedCount,
        }),
        { headers: { ...corsHeaders, "Content-Type": "application/json" }, status: 200 },
      )
    }

    const table = payload.table ?? ""
    const type = payload.type ?? ""
    const record = (payload.record ?? {}) as Record<string, unknown>
    const oldRecord = (payload.old_record ?? {}) as Record<string, unknown>

    if (!["jobs", "job_offers"].includes(table) || !["INSERT", "UPDATE"].includes(type)) {
      return new Response(
        JSON.stringify({ success: false, error: "Unsupported event table or operation" }),
        { headers: { ...corsHeaders, "Content-Type": "application/json" }, status: 400 },
      )
    }

    const jobId = String((table === "jobs" ? record.id : record.job_id) ?? payload.job_id ?? "")
    if (!jobId) {
      return new Response(
        JSON.stringify({ success: false, error: "Missing job identifier" }),
        { headers: { ...corsHeaders, "Content-Type": "application/json" }, status: 400 },
      )
    }

    // Load strictly safe non-PII job metadata
    const { data: authoritativeJob, error: jobErr } = await supabaseAdmin
      .from("jobs")
      .select("id, customer_id, provider_id, provider_name, category_id, category, service_title, budget_rs, agreed_price_rs, city_area, status, dispatch_mode, assignment_source, is_safety_sensitive, booking_type, quoted_repair_price_rs, quote_approved_at")
      .eq("id", jobId)
      .maybeSingle()

    if (jobErr || !authoritativeJob) {
      return new Response(
        JSON.stringify({ success: false, error: "Referenced job not found" }),
        { headers: { ...corsHeaders, "Content-Type": "application/json" }, status: 404 },
      )
    }

    if (!isTrustedInternal) {
      const isCustomer = authoritativeJob.customer_id === callerUserId
      const isAssignedProvider = authoritativeJob.provider_id === callerUserId
      const isOfferProvider = table === "job_offers" && String(record.provider_id ?? "") === callerUserId
      if (!isCustomer && !isAssignedProvider && !isOfferProvider) {
        return new Response(
          JSON.stringify({ success: false, error: "Not authorized to dispatch notifications for this job" }),
          { headers: { ...corsHeaders, "Content-Type": "application/json" }, status: 403 },
        )
      }
    }

    let dispatchedCount = 0
    let priorSentCount = 0
    let transientFailedCount = 0
    let invalidRemovedCount = 0
    let skippedDuplicate = false
    let eligibleProvidersCount = 0
    let deliveryError: string | null = null
    const totalTargets = { count: 0 }
    const tokensToPrune: string[] = []

    const dispatchToTargets = async (
      eventDedupeKey: string,
      targets: TokenTarget[],
      title: string,
      body: string,
      dataPayload: Record<string, string>,
      channelId: string,
      attemptNumber: number,
    ) => {
      const dedupedByToken = new Map<string, string | null>()
      for (const row of targets) {
        const tok = String(row.fcm_token ?? "").trim()
        if (tok && !dedupedByToken.has(tok)) {
          dedupedByToken.set(tok, row.user_id ?? null)
        }
      }
      if (dedupedByToken.size === 0) return

      // Skip tokens that already succeeded for this dedupeKey on an earlier attempt (partial retry idempotency)
      const { data: priorReceipts } = await supabaseAdmin
        .from("notification_delivery_receipts")
        .select("fcm_token, status")
        .eq("dedupe_key", eventDedupeKey)
        .in("fcm_token", Array.from(dedupedByToken.keys()))

      const alreadySentTokens = new Set<string>()
      for (const rec of priorReceipts ?? []) {
        if (rec.status === "sent") {
          alreadySentTokens.add(String(rec.fcm_token))
        }
      }
      priorSentCount += alreadySentTokens.size

      const pendingTokens = Array.from(dedupedByToken.entries()).filter(([tok]) => !alreadySentTokens.has(tok))
      totalTargets.count += pendingTokens.length

      for (const [token, userId] of pendingTokens) {
        const res = await sendFcmV1Message(token, title, body, dataPayload, channelId, serviceAccount, fcmAccessToken)
        const nowIso = new Date().toISOString()
        if (res.success) {
          dispatchedCount++
          await supabaseAdmin
            .from("notification_delivery_receipts")
            .upsert(
              {
                dedupe_key: eventDedupeKey,
                fcm_token: token,
                user_id: userId,
                status: "sent",
                attempts: attemptNumber,
                last_error: null,
                updated_at: nowIso,
              },
              { onConflict: "dedupe_key,fcm_token" },
            )
        } else if (res.permanentInvalid) {
          invalidRemovedCount++
          tokensToPrune.push(token)
          if (!deliveryError && res.error) deliveryError = res.error
          await supabaseAdmin
            .from("notification_delivery_receipts")
            .upsert(
              {
                dedupe_key: eventDedupeKey,
                fcm_token: token,
                user_id: userId,
                status: "invalid_token",
                attempts: attemptNumber,
                last_error: res.error ?? "invalid_token",
                updated_at: nowIso,
              },
              { onConflict: "dedupe_key,fcm_token" },
            )
        } else {
          transientFailedCount++
          if (!deliveryError && res.error) deliveryError = res.error
          await supabaseAdmin
            .from("notification_delivery_receipts")
            .upsert(
              {
                dedupe_key: eventDedupeKey,
                fcm_token: token,
                user_id: userId,
                status: "failed_transient",
                attempts: attemptNumber,
                last_error: res.error ?? "transient_failure",
                updated_at: nowIso,
              },
              { onConflict: "dedupe_key,fcm_token" },
            )
        }
      }

      if (tokensToPrune.length > 0) {
        await pruneInvalidTokens(supabaseAdmin, tokensToPrune)
      }
    }

    const computeEventOutcome = (): NotificationOutcomeResult =>
      computeNotificationOutcome({
        dispatchedNow: dispatchedCount,
        priorSent: priorSentCount,
        transientFailed: transientFailedCount,
        invalidPruned: invalidRemovedCount,
        lastError: deliveryError,
        totalAttemptedTargets: totalTargets.count,
      })

    let finalOutcome = {
      eventStatus: "sent" as "sent" | "failed" | "partial_failed",
      retryable: false,
      httpStatus: 200,
      summaryError: null as string | null,
    }

    // 1. New searching job -> notify ONLY server-verified geographically eligible online providers (staged radius orchestration)
    if (table === "jobs" && type === "INSERT" && String(authoritativeJob.status).toLowerCase() === "searching") {
      const dedupeKey = `job_ping:${authoritativeJob.id}`
      const claim = await claimNotificationEventAtomic(supabaseAdmin, dedupeKey, "job_ping", authoritativeJob.id)
      if (claim.error) {
        return new Response(
          JSON.stringify({ success: false, error: "Could not claim notification event", retryable: true }),
          { headers: { ...corsHeaders, "Content-Type": "application/json" }, status: 503 },
        )
      }
      if (!claim.claimed) {
        skippedDuplicate = true
      } else {
        const cfg = await loadDispatchConfig()
        const jobCat = normalizeCategoryId(authoritativeJob.category_id || authoritativeJob.category)
        let activeStage = 1
        let activeRadius = cfg.s1
        let eligibleRows: Array<Record<string, unknown>> = []

        for (const candidate of [
          { stage: 1, radius: cfg.s1 },
          { stage: 2, radius: cfg.s2 },
          { stage: 3, radius: cfg.s3 },
        ]) {
          const { data: stageRows, error: eligErr } = await supabaseAdmin.rpc("get_eligible_providers_for_job", {
            p_job_id: authoritativeJob.id,
            p_max_ceiling_km: candidate.radius,
          })
          if (eligErr) {
            console.error("get_eligible_providers_for_job failed:", eligErr.message)
            await finalizeNotificationEvent(supabaseAdmin, dedupeKey, "failed", `eligibility_query_failed: ${eligErr.message}`)
            return new Response(
              JSON.stringify({ success: false, error: "Provider eligibility query failed", retryable: true }),
              { headers: { ...corsHeaders, "Content-Type": "application/json" }, status: 500 },
            )
          }
          activeStage = candidate.stage
          activeRadius = candidate.radius
          eligibleRows = Array.isArray(stageRows) ? (stageRows as Array<Record<string, unknown>>) : []
          if (eligibleRows.length > 0) break
        }

        const matchingProviderIds = eligibleRows
          .map((r) => String(r.provider_id ?? ""))
          .filter(Boolean)

        eligibleProvidersCount = matchingProviderIds.length
        if (matchingProviderIds.length > 0) {
          const { data: tokens, error: tokErr } = await supabaseAdmin
            .from("device_tokens")
            .select("fcm_token, user_id")
            .eq("role", "provider")
            .eq("is_online", true)
            .in("user_id", matchingProviderIds)

          if (tokErr) {
            await finalizeNotificationEvent(supabaseAdmin, dedupeKey, "failed", `token_query_failed: ${tokErr.message}`)
            return new Response(
              JSON.stringify({ success: false, error: "Device token lookup failed", retryable: true }),
              { headers: { ...corsHeaders, "Content-Type": "application/json" }, status: 500 },
            )
          }

          const modeTag = String(authoritativeJob.dispatch_mode ?? "compare_offers") === "fastest_available"
            ? "Fastest available"
            : "Compare offers"
          const safetyPrefix = authoritativeJob.is_safety_sensitive ? "[Priority Check] " : ""
          await dispatchToTargets(
            dedupeKey,
            (tokens ?? []) as TokenTarget[],
            `${safetyPrefix}New ${authoritativeJob.service_title || "Service"} Request`,
            `Rs. ${authoritativeJob.budget_rs ?? 0} · ${authoritativeJob.city_area ?? "Nearby area"} · ${modeTag}.`,
            {
              type: "job_ping",
              event_id: dedupeKey,
              job_id: String(authoritativeJob.id),
              category: jobCat,
              dispatch_mode: String(authoritativeJob.dispatch_mode ?? "compare_offers"),
            },
            "homease_job_pings",
            claim.attempts,
          )
        }

        await supabaseAdmin.from("dispatch_orchestration_runs").upsert({
          job_id: authoritativeJob.id,
          current_stage: activeStage,
          stage_1_radius_km: cfg.s1,
          stage_2_radius_km: cfg.s2,
          stage_3_radius_km: cfg.s3,
          max_radius_km: cfg.s3,
          eligible_count_last: eligibleProvidersCount,
          notified_count_total: dispatchedCount,
          status: eligibleProvidersCount === 0 && activeStage >= 3 ? "exhausted_radius" : "active",
          next_escalation_at: activeStage < 3 ? new Date(Date.now() + cfg.delaySec * 1000).toISOString() : null,
          last_dispatched_at: new Date().toISOString(),
          updated_at: new Date().toISOString(),
        }, { onConflict: "job_id" })

        finalOutcome = computeEventOutcome()
        await finalizeNotificationEvent(supabaseAdmin, dedupeKey, finalOutcome.eventStatus, finalOutcome.summaryError)
      }
    }

    // 2. New, revised, or HomEase-countered offer -> notify job customer or offering provider
    else if (table === "job_offers" && (type === "INSERT" || type === "UPDATE") && String(record.id ?? "")) {
      const offerId = String(record.id)
      const { data: offerRow } = await supabaseAdmin
        .from("job_offers")
        .select("provider_id, provider_name, offer_price_rs, counter_price_rs, initial_offer_price_rs, homease_counter_price_rs, negotiation_state, status, is_same_price, version")
        .eq("id", offerId)
        .maybeSingle()

      const offerNegState = String(offerRow?.negotiation_state ?? "").toLowerCase()
      const oldNegState = String(oldRecord.negotiation_state ?? "").toLowerCase()
      const counterRs = Number(offerRow?.homease_counter_price_rs ?? 0)

      if (
        offerRow &&
        String(offerRow.status ?? "").toLowerCase() === "pending" &&
        offerNegState === "homease_counter_sent" &&
        oldNegState !== "homease_counter_sent" &&
        counterRs > 0 &&
        offerRow.provider_id
      ) {
        const provId = String(offerRow.provider_id)
        const ver = offerRow.version ?? 1
        const origAsk = offerRow.initial_offer_price_rs ?? offerRow.counter_price_rs ?? offerRow.offer_price_rs ?? counterRs
        const dedupeKey = `homease_counter:${offerId}:v${ver}`
        const claim = await claimNotificationEventAtomic(supabaseAdmin, dedupeKey, "counteroffer_sent", authoritativeJob.id)
        if (claim.error) {
          return new Response(
            JSON.stringify({ success: false, error: "Could not claim notification event", retryable: true }),
            { headers: { ...corsHeaders, "Content-Type": "application/json" }, status: 503 },
          )
        }
        if (!claim.claimed) {
          skippedDuplicate = true
        } else {
          const { data: pTokens } = await supabaseAdmin
            .from("device_tokens")
            .select("fcm_token, user_id")
            .eq("user_id", provId)

          await dispatchToTargets(
            dedupeKey,
            (pTokens ?? []) as TokenTarget[],
            `HomEase Counteroffer: Rs. ${counterRs}`,
            `HomEase countered your Rs. ${origAsk} offer for ${authoritativeJob.service_title || "this job"} at Rs. ${counterRs}. Accept, Decline, or Revise.`,
            {
              type: "homease_counteroffer",
              event_id: dedupeKey,
              job_id: String(authoritativeJob.id),
              offer_id: offerId,
              counter_price_rs: String(counterRs),
            },
            "homease_offers",
            claim.attempts,
          )

          if (authoritativeJob.customer_id) {
            const { data: cTokens } = await supabaseAdmin
              .from("device_tokens")
              .select("fcm_token, user_id")
              .eq("user_id", authoritativeJob.customer_id)

            await dispatchToTargets(
              `cust_${dedupeKey}`,
              (cTokens ?? []) as TokenTarget[],
              "HomEase Sent a Counteroffer",
              `HomEase countered ${offerRow.provider_name || "a technician"}'s Rs. ${origAsk} offer with your Rs. ${counterRs} limit.`,
              {
                type: "negotiation_update",
                event_id: `cust_${dedupeKey}`,
                job_id: String(authoritativeJob.id),
                offer_id: offerId,
                counter_price_rs: String(counterRs),
              },
              "homease_offers",
              claim.attempts,
            )
          }

          finalOutcome = computeEventOutcome()
          await finalizeNotificationEvent(supabaseAdmin, dedupeKey, finalOutcome.eventStatus, finalOutcome.summaryError)
        }
      } else if (offerRow && String(offerRow.status ?? "").toLowerCase() === "pending" && authoritativeJob.customer_id) {
        const price = offerRow.counter_price_rs ?? offerRow.offer_price_rs ?? 0
        const ver = offerRow.version ?? 1
        const dedupeKey = `offer_received:${offerId}:v${ver}`
        const claim = await claimNotificationEventAtomic(supabaseAdmin, dedupeKey, "offer_received", authoritativeJob.id)
        if (claim.error) {
          return new Response(
            JSON.stringify({ success: false, error: "Could not claim notification event", retryable: true }),
            { headers: { ...corsHeaders, "Content-Type": "application/json" }, status: 503 },
          )
        }
        if (!claim.claimed) {
          skippedDuplicate = true
        } else {
          const { data: tokens, error: tokErr } = await supabaseAdmin
            .from("device_tokens")
            .select("fcm_token, user_id")
            .eq("user_id", authoritativeJob.customer_id)

          if (tokErr) {
            await finalizeNotificationEvent(supabaseAdmin, dedupeKey, "failed", `token_query_failed: ${tokErr.message}`)
            return new Response(
              JSON.stringify({ success: false, error: "Device token lookup failed", retryable: true }),
              { headers: { ...corsHeaders, "Content-Type": "application/json" }, status: 500 },
            )
          }

          const actionDesc = offerRow.is_same_price
            ? `Accepted your budget of Rs. ${price}`
            : `Quoted Rs. ${price}`
          await dispatchToTargets(
            dedupeKey,
            (tokens ?? []) as TokenTarget[],
            `New Offer: ${offerRow.provider_name || "A technician"}`,
            `${actionDesc} for ${authoritativeJob.service_title || "your request"}.`,
            {
              type: "offer_received",
              event_id: dedupeKey,
              job_id: String(authoritativeJob.id),
              offer_id: offerId,
              price_rs: String(price),
            },
            "homease_offers",
            claim.attempts,
          )

          finalOutcome = computeEventOutcome()
          await finalizeNotificationEvent(supabaseAdmin, dedupeKey, finalOutcome.eventStatus, finalOutcome.summaryError)
        }
      } else if (
        offerRow &&
        String(offerRow.status ?? "").toLowerCase() === "rejected" &&
        String(oldRecord.status ?? "").toLowerCase() === "pending" &&
        String(authoritativeJob.status ?? "").toLowerCase() === "searching" &&
        record.provider_id
      ) {
        const providerId = String(record.provider_id)
        const ver = offerRow.version ?? 1
        const dedupeKey = `offer_declined:${offerId}:v${ver}`
        const claim = await claimNotificationEventAtomic(supabaseAdmin, dedupeKey, "offer_rejected", authoritativeJob.id)
        if (claim.error) {
          return new Response(
            JSON.stringify({ success: false, error: "Could not claim notification event", retryable: true }),
            { headers: { ...corsHeaders, "Content-Type": "application/json" }, status: 503 },
          )
        }
        if (!claim.claimed) {
          skippedDuplicate = true
        } else {
          const { data: tokens } = await supabaseAdmin
            .from("device_tokens")
            .select("fcm_token, user_id")
            .eq("user_id", providerId)

          await dispatchToTargets(
            dedupeKey,
            (tokens ?? []) as TokenTarget[],
            "Offer Declined",
            `The customer declined your offer for ${authoritativeJob.service_title || "a service request"}.`,
            {
              type: "offer_rejected",
              event_id: dedupeKey,
              job_id: String(authoritativeJob.id),
              offer_id: offerId,
            },
            "homease_offers",
            claim.attempts,
          )
          finalOutcome = computeEventOutcome()
          await finalizeNotificationEvent(supabaseAdmin, dedupeKey, finalOutcome.eventStatus, finalOutcome.summaryError)
        }
      }
    }

    // 3. Job accepted -> notify winning provider + competing offer providers
    else if (
      table === "jobs" &&
      type === "UPDATE" &&
      String(authoritativeJob.status).toLowerCase() === "accepted" &&
      String(oldRecord.status ?? "").toLowerCase() !== "accepted"
    ) {
      const dedupeKey = `offer_accepted:${authoritativeJob.id}:${authoritativeJob.provider_id ?? ""}`
      const claim = await claimNotificationEventAtomic(supabaseAdmin, dedupeKey, "offer_accepted", authoritativeJob.id)
      if (claim.error) {
        return new Response(
          JSON.stringify({ success: false, error: "Could not claim notification event", retryable: true }),
          { headers: { ...corsHeaders, "Content-Type": "application/json" }, status: 503 },
        )
      }
      if (!claim.claimed) {
        skippedDuplicate = true
      } else if (authoritativeJob.provider_id) {
        const { data: winTokens } = await supabaseAdmin
          .from("device_tokens")
          .select("fcm_token, user_id")
          .eq("user_id", authoritativeJob.provider_id)

        await dispatchToTargets(
          dedupeKey,
          (winTokens ?? []) as TokenTarget[],
          "Offer Accepted!",
          `Your quote of Rs. ${authoritativeJob.agreed_price_rs ?? authoritativeJob.budget_rs ?? 0} was accepted.`,
          {
            type: "offer_accepted",
            event_id: dedupeKey,
            job_id: String(authoritativeJob.id),
          },
          "homease_status",
          claim.attempts,
        )

        const { data: competing } = await supabaseAdmin
          .from("job_offers")
          .select("provider_id")
          .eq("job_id", authoritativeJob.id)
          .neq("provider_id", authoritativeJob.provider_id)

        const competingIds = Array.from(new Set((competing ?? []).map((c) => c.provider_id).filter(Boolean)))
        if (competingIds.length > 0) {
          const { data: compTokens } = await supabaseAdmin
            .from("device_tokens")
            .select("fcm_token, user_id")
            .in("user_id", competingIds)

          await dispatchToTargets(
            `offer_rejected:${authoritativeJob.id}`,
            (compTokens ?? []) as TokenTarget[],
            "Job Filled",
            `Another technician was selected for ${authoritativeJob.service_title || "this job"}.`,
            {
              type: "offer_rejected",
              event_id: `offer_rejected:${authoritativeJob.id}`,
              job_id: String(authoritativeJob.id),
            },
            "homease_status",
            claim.attempts,
          )
        }

        if (String(authoritativeJob.assignment_source ?? "") === "smart_booking" && authoritativeJob.customer_id) {
          const { data: custTokens } = await supabaseAdmin
            .from("device_tokens")
            .select("fcm_token, user_id")
            .eq("user_id", authoritativeJob.customer_id)

          await dispatchToTargets(
            `smart_booking_confirmed:${authoritativeJob.id}`,
            (custTokens ?? []) as TokenTarget[],
            "Smart Booking Confirmed!",
            `${authoritativeJob.provider_name || "A verified specialist"} was automatically booked for Rs. ${authoritativeJob.agreed_price_rs ?? authoritativeJob.budget_rs ?? 0}.`,
            {
              type: "status_update",
              event_id: `smart_booking_confirmed:${authoritativeJob.id}`,
              job_id: String(authoritativeJob.id),
              status: "accepted",
            },
            "homease_status",
            claim.attempts,
          )
        }

        finalOutcome = computeEventOutcome()
        await finalizeNotificationEvent(supabaseAdmin, dedupeKey, finalOutcome.eventStatus, finalOutcome.summaryError)
      }
    }

    // 4. Job status progression -> notify customer (and provider on cancellation)
    else if (table === "jobs" && type === "UPDATE") {
      const newStatus = String(authoritativeJob.status ?? "").toLowerCase()
      const oldStatus = String(oldRecord.status ?? "").toLowerCase()
      const allowedStatuses = ["on_the_way", "arrived", "in_progress", "awaiting_customer_confirmation", "completed", "cancelled"]
      if (newStatus !== oldStatus && allowedStatuses.includes(newStatus)) {
        const dedupeKey = `status_update:${authoritativeJob.id}:${newStatus}`
        const claim = await claimNotificationEventAtomic(supabaseAdmin, dedupeKey, "status_update", authoritativeJob.id)
        if (claim.error) {
          return new Response(
            JSON.stringify({ success: false, error: "Could not claim notification event", retryable: true }),
            { headers: { ...corsHeaders, "Content-Type": "application/json" }, status: 503 },
          )
        }
        if (!claim.claimed) {
          skippedDuplicate = true
        } else {
          const pName = authoritativeJob.provider_name || "Technician"
          const statusCopy: Record<string, { title: string; body: string }> = {
            on_the_way: { title: "Technician On The Way", body: `${pName} has started traveling to your address.` },
            arrived: { title: "Technician Arrived", body: `${pName} has arrived at your location.` },
            in_progress: { title: "Work Started", body: `${pName} has started working on your request.` },
            awaiting_customer_confirmation: { title: "Service Completed", body: `${pName} marked the job complete. Please confirm.` },
            completed: { title: "Job Closed", body: "Thank you for using HomEase!" },
            cancelled: { title: "Booking Cancelled", body: "This booking has been cancelled." },
          }
          const copy = statusCopy[newStatus]
          const recipientIds = [authoritativeJob.customer_id, newStatus === "cancelled" ? authoritativeJob.provider_id : null]
            .filter((id): id is string => Boolean(id) && id !== callerUserId)

          if (copy && recipientIds.length > 0) {
            const { data: tokens } = await supabaseAdmin
              .from("device_tokens")
              .select("fcm_token, user_id")
              .in("user_id", Array.from(new Set(recipientIds)))

            await dispatchToTargets(
              dedupeKey,
              (tokens ?? []) as TokenTarget[],
              copy.title,
              copy.body,
              {
                type: "status_update",
                event_id: dedupeKey,
                job_id: String(authoritativeJob.id),
                status: newStatus,
              },
              "homease_status",
              claim.attempts,
            )
          }
          finalOutcome = computeEventOutcome()
          await finalizeNotificationEvent(supabaseAdmin, dedupeKey, finalOutcome.eventStatus, finalOutcome.summaryError)
        }
      } else if (
        authoritativeJob.quoted_repair_price_rs &&
        Number(authoritativeJob.quoted_repair_price_rs) !== Number(oldRecord.quoted_repair_price_rs ?? 0) &&
        !authoritativeJob.quote_approved_at &&
        authoritativeJob.customer_id
      ) {
        const quoted = Number(authoritativeJob.quoted_repair_price_rs)
        const dedupeKey = `quote_submitted:${authoritativeJob.id}:${quoted}`
        const claim = await claimNotificationEventAtomic(supabaseAdmin, dedupeKey, "quote_submitted", authoritativeJob.id)
        if (claim.error) {
          return new Response(
            JSON.stringify({ success: false, error: "Could not claim notification event", retryable: true }),
            { headers: { ...corsHeaders, "Content-Type": "application/json" }, status: 503 },
          )
        }
        if (!claim.claimed) {
          skippedDuplicate = true
        } else {
          const { data: tokens } = await supabaseAdmin
            .from("device_tokens")
            .select("fcm_token, user_id")
            .eq("user_id", authoritativeJob.customer_id)

          await dispatchToTargets(
            dedupeKey,
            (tokens ?? []) as TokenTarget[],
            "Repair Quote Ready",
            `${authoritativeJob.provider_name || "Your technician"} submitted a Rs. ${quoted} repair quote for your approval.`,
            {
              type: "quote_submitted",
              event_id: dedupeKey,
              job_id: String(authoritativeJob.id),
              price_rs: String(quoted),
            },
            "homease_status",
            claim.attempts,
          )
          finalOutcome = computeEventOutcome()
          await finalizeNotificationEvent(supabaseAdmin, dedupeKey, finalOutcome.eventStatus, finalOutcome.summaryError)
        }
      } else if (
        authoritativeJob.quote_approved_at &&
        !oldRecord.quote_approved_at &&
        authoritativeJob.provider_id
      ) {
        const dedupeKey = `quote_approved:${authoritativeJob.id}`
        const claim = await claimNotificationEventAtomic(supabaseAdmin, dedupeKey, "quote_approved", authoritativeJob.id)
        if (claim.error) {
          return new Response(
            JSON.stringify({ success: false, error: "Could not claim notification event", retryable: true }),
            { headers: { ...corsHeaders, "Content-Type": "application/json" }, status: 503 },
          )
        }
        if (!claim.claimed) {
          skippedDuplicate = true
        } else {
          const { data: tokens } = await supabaseAdmin
            .from("device_tokens")
            .select("fcm_token, user_id")
            .eq("user_id", authoritativeJob.provider_id)

          await dispatchToTargets(
            dedupeKey,
            (tokens ?? []) as TokenTarget[],
            "Repair Quote Approved",
            `Customer approved the Rs. ${authoritativeJob.agreed_price_rs ?? authoritativeJob.quoted_repair_price_rs ?? 0} repair quote. You can start work.`,
            {
              type: "quote_approved",
              event_id: dedupeKey,
              job_id: String(authoritativeJob.id),
            },
            "homease_status",
            claim.attempts,
          )
          finalOutcome = computeEventOutcome()
          await finalizeNotificationEvent(supabaseAdmin, dedupeKey, finalOutcome.eventStatus, finalOutcome.summaryError)
        }
      }
    }

    return new Response(
      JSON.stringify({
        success: finalOutcome.eventStatus === "sent",
        partial_failure: finalOutcome.eventStatus === "partial_failed",
        deduplicated: skippedDuplicate,
        eligible_providers: eligibleProvidersCount,
        dispatched_count: dispatchedCount,
        prior_sent_count: priorSentCount,
        failed_count: transientFailedCount + invalidRemovedCount,
        transient_failed_count: transientFailedCount,
        invalid_tokens_removed: invalidRemovedCount,
        total_targets: totalTargets.count,
        retryable: finalOutcome.retryable,
        error: finalOutcome.eventStatus === "sent" ? null : (deliveryError ?? finalOutcome.summaryError),
      }),
      { headers: { ...corsHeaders, "Content-Type": "application/json" }, status: finalOutcome.httpStatus },
    )
  } catch (err) {
    console.error("Unhandled error in notify-job-event:", err instanceof Error ? err.message : String(err))
    return new Response(
      JSON.stringify({ success: false, error: "Internal notification dispatch error", retryable: true }),
      { headers: { ...corsHeaders, "Content-Type": "application/json" }, status: 500 },
    )
  }
})
}
