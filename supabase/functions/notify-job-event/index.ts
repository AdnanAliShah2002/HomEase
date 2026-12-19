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
}

function normalizeCategoryId(raw: string | null | undefined): string {
  const clean = (raw ?? "").trim().toLowerCase()
  if (clean.includes("plumb") || clean.includes("water") || clean.includes("pipe") || clean.includes("geyser")) return "plumbing"
  if (clean.includes("electr") || clean.includes("power") || clean.includes("wiring")) return "electrical"
  if (clean.includes("ac") || clean.includes("climate") || clean.includes("air condition")) return "ac_repair"
  if (clean.includes("appliance") || clean.includes("fridge") || clean.includes("refrigerator") || clean.includes("microwave")) return "appliance_repair"
  return clean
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
  })
  if (!res.ok) {
    throw new Error(`Failed to obtain Google OAuth2 access token (HTTP ${res.status})`)
  }
  const tokenData = await res.json()
  return tokenData.access_token
}

async function sendFcmV1Message(
  token: string,
  title: string,
  body: string,
  dataPayload: Record<string, string>,
  channelId: string,
  serviceAccount: Record<string, string> | null,
  accessToken: string | null,
): Promise<{ success: boolean; error?: string }> {
  if (!serviceAccount?.project_id || !accessToken) {
    return { success: false, error: "FIREBASE_SERVICE_ACCOUNT is not configured" }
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
              notification: { channel_id: channelId, sound: "default" },
            },
          },
        }),
      },
    )
    if (!res.ok) {
      return { success: false, error: `FCM HTTP v1 error ${res.status}` }
    }
    return { success: true }
  } catch (err) {
    return { success: false, error: err instanceof Error ? err.message : String(err) }
  }
}

async function claimNotificationEvent(
  supabaseAdmin: ReturnType<typeof createClient>,
  dedupeKey: string,
  eventType: string,
  jobId: string,
): Promise<boolean> {
  const nowIso = new Date().toISOString()
  const { error } = await supabaseAdmin.from("notification_events").insert({
    dedupe_key: dedupeKey,
    event_type: eventType,
    job_id: jobId,
    status: "pending",
    attempts: 1,
    updated_at: nowIso,
  })
  if (!error) return true

  if (error.code !== "23505") {
    console.warn("notification_events insert warning:", error.code)
    return true
  }

  // Row already exists: permit retry ONLY if previously failed (or stale pending > 60s), max 3 attempts
  const { data: existing } = await supabaseAdmin
    .from("notification_events")
    .select("status, attempts, updated_at")
    .eq("dedupe_key", dedupeKey)
    .maybeSingle()

  if (!existing) return false
  if (existing.status === "sent") return false

  const updatedMs = existing.updated_at ? Date.parse(existing.updated_at) : 0
  const isStalePending = existing.status === "pending" && Number.isFinite(updatedMs) && (Date.now() - updatedMs > 60000)
  const canRetry = (existing.status === "failed" || isStalePending) && (existing.attempts ?? 1) < 3
  if (!canRetry) return false

  const { error: retryErr } = await supabaseAdmin
    .from("notification_events")
    .update({
      status: "pending",
      attempts: (existing.attempts ?? 1) + 1,
      updated_at: nowIso,
    })
    .eq("dedupe_key", dedupeKey)
    .eq("status", existing.status)

  return !retryErr
}

async function finalizeNotificationEvent(
  supabaseAdmin: ReturnType<typeof createClient>,
  dedupeKey: string,
  dispatchedCount: number,
  failedCount: number,
  totalTargets: number,
): Promise<void> {
  const nextStatus = failedCount > 0 && dispatchedCount === 0 && totalTargets > 0 ? "failed" : "sent"
  await supabaseAdmin
    .from("notification_events")
    .update({
      status: nextStatus,
      last_error: failedCount > 0 ? `${failedCount}/${totalTargets} FCM sends failed` : null,
      updated_at: new Date().toISOString(),
    })
    .eq("dedupe_key", dedupeKey)
}

serve(async (req) => {
  if (req.method === "OPTIONS") {
    return new Response("ok", { headers: corsHeaders })
  }

  try {
    const supabaseUrl = Deno.env.get("SUPABASE_URL")!
    const serviceRoleKey = Deno.env.get("SUPABASE_SERVICE_ROLE_KEY")!
    const webhookSecret = Deno.env.get("WEBHOOK_SECRET")?.trim() ?? ""

    const supabaseAdmin = createClient(supabaseUrl, serviceRoleKey, {
      auth: { autoRefreshToken: false, persistSession: false },
    })

    // Authorize caller: internal DB webhook secret, service role key, OR authenticated job participant JWT
    const headerSecret = req.headers.get("x-internal-webhook-secret")?.trim() ?? ""
    const authHeader = req.headers.get("Authorization") ?? ""
    const bearerToken = authHeader.startsWith("Bearer ") ? authHeader.slice(7).trim() : ""

    let isTrustedInternal = false
    let callerUserId: string | null = null

    if (webhookSecret && headerSecret && timingSafeEqual(headerSecret, webhookSecret)) {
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

    // Load authoritative job row from DB so untrusted client payloads cannot spoof titles/budgets/recipients
    const { data: authoritativeJob, error: jobErr } = await supabaseAdmin
      .from("jobs")
      .select("id, customer_id, customer_phone, provider_id, provider_phone, provider_name, category_id, category, service_title, budget_rs, agreed_price_rs, city_area, status, dispatch_mode, is_safety_sensitive")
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

    let dispatchedCount = 0
    let failedCount = 0
    let skippedDuplicate = false
    let eligibleProvidersCount = 0
    const totalTargets = { count: 0 }

    const dispatchToTokens = async (
      tokens: string[],
      title: string,
      body: string,
      dataPayload: Record<string, string>,
      channelId: string,
    ) => {
      const uniqueTokens = Array.from(new Set(tokens.filter((t) => typeof t === "string" && t.length > 0)))
      totalTargets.count += uniqueTokens.length
      for (const token of uniqueTokens) {
        const res = await sendFcmV1Message(token, title, body, dataPayload, channelId, serviceAccount, fcmAccessToken)
        if (res.success) dispatchedCount++
        else failedCount++
      }
    }

    // 1. New searching job -> notify ONLY server-verified geographically eligible online providers
    if (table === "jobs" && type === "INSERT" && String(authoritativeJob.status).toLowerCase() === "searching") {
      const dedupeKey = `job_ping:${authoritativeJob.id}`
      if (!(await claimNotificationEvent(supabaseAdmin, dedupeKey, "job_ping", authoritativeJob.id))) {
        skippedDuplicate = true
      } else {
        const jobCat = normalizeCategoryId(authoritativeJob.category_id || authoritativeJob.category)
        const { data: eligibleRows, error: eligErr } = await supabaseAdmin.rpc("get_eligible_providers_for_job", {
          p_job_id: authoritativeJob.id,
          p_max_ceiling_km: 40.0,
        })

        let matchingProviderIds: string[] = []
        if (!eligErr && Array.isArray(eligibleRows)) {
          matchingProviderIds = eligibleRows
            .map((r: Record<string, unknown>) => String(r.provider_id ?? ""))
            .filter(Boolean)
        } else {
          console.error("get_eligible_providers_for_job failed:", eligErr?.message ?? "unknown")
        }

        eligibleProvidersCount = matchingProviderIds.length
        if (matchingProviderIds.length > 0) {
          const { data: tokens } = await supabaseAdmin
            .from("device_tokens")
            .select("fcm_token")
            .eq("role", "provider")
            .eq("is_online", true)
            .in("user_id", matchingProviderIds)

          const modeTag = String(authoritativeJob.dispatch_mode ?? "compare_offers") === "fastest_available"
            ? "Instant accept available"
            : "Submit an offer"
          const safetyPrefix = authoritativeJob.is_safety_sensitive ? "[Urgent Safety] " : ""
          await dispatchToTokens(
            (tokens ?? []).map((t) => t.fcm_token),
            `${safetyPrefix}New ${authoritativeJob.service_title || "Service"} Request`,
            `Rs. ${authoritativeJob.budget_rs ?? 0} in ${authoritativeJob.city_area ?? "nearby"} · ${modeTag}.`,
            {
              type: "job_ping",
              event_id: dedupeKey,
              job_id: String(authoritativeJob.id),
              category: jobCat,
              dispatch_mode: String(authoritativeJob.dispatch_mode ?? "compare_offers"),
            },
            "homease_job_pings",
          )
        }
        await finalizeNotificationEvent(supabaseAdmin, dedupeKey, dispatchedCount, failedCount, totalTargets.count)
      }
    }

    // 2. New or revised offer -> notify job customer
    else if (table === "job_offers" && (type === "INSERT" || type === "UPDATE") && String(record.id ?? "")) {
      const offerId = String(record.id)
      const { data: offerRow } = await supabaseAdmin
        .from("job_offers")
        .select("provider_name, offer_price_rs, counter_price_rs, status, is_same_price")
        .eq("id", offerId)
        .maybeSingle()

      if (offerRow && String(offerRow.status ?? "").toLowerCase() === "pending" && authoritativeJob.customer_id) {
        const price = offerRow.counter_price_rs ?? offerRow.offer_price_rs ?? 0
        const dedupeKey = type === "INSERT"
          ? `offer_received:${offerId}:${price}`
          : `offer_updated:${offerId}:${price}`
        if (!(await claimNotificationEvent(supabaseAdmin, dedupeKey, "offer_received", authoritativeJob.id))) {
          skippedDuplicate = true
        } else {
          const { data: tokens } = await supabaseAdmin
            .from("device_tokens")
            .select("fcm_token")
            .eq("user_id", authoritativeJob.customer_id)

          const actionDesc = offerRow.is_same_price
            ? `Accepted your budget of Rs. ${price}`
            : `Quoted Rs. ${price}`
          await dispatchToTokens(
            (tokens ?? []).map((t) => t.fcm_token),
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
          )
          await finalizeNotificationEvent(supabaseAdmin, dedupeKey, dispatchedCount, failedCount, totalTargets.count)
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
      if (!(await claimNotificationEvent(supabaseAdmin, dedupeKey, "offer_accepted", authoritativeJob.id))) {
        skippedDuplicate = true
      } else if (authoritativeJob.provider_id) {
        const { data: winTokens } = await supabaseAdmin
          .from("device_tokens")
          .select("fcm_token")
          .eq("user_id", authoritativeJob.provider_id)

        await dispatchToTokens(
          (winTokens ?? []).map((t) => t.fcm_token),
          "Offer Accepted!",
          `Your quote of Rs. ${authoritativeJob.agreed_price_rs ?? authoritativeJob.budget_rs ?? 0} was accepted.`,
          {
            type: "offer_accepted",
            event_id: dedupeKey,
            job_id: String(authoritativeJob.id),
          },
          "homease_status",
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
            .select("fcm_token")
            .in("user_id", competingIds)

          await dispatchToTokens(
            (compTokens ?? []).map((t) => t.fcm_token),
            "Job Filled",
            `Another technician was selected for ${authoritativeJob.service_title || "this job"}.`,
            {
              type: "offer_rejected",
              event_id: `offer_rejected:${authoritativeJob.id}`,
              job_id: String(authoritativeJob.id),
            },
            "homease_status",
          )
        }
        await finalizeNotificationEvent(supabaseAdmin, dedupeKey, dispatchedCount, failedCount, totalTargets.count)
      }
    }

    // 4. Job status progression -> notify customer (and provider on cancellation)
    else if (table === "jobs" && type === "UPDATE") {
      const newStatus = String(authoritativeJob.status ?? "").toLowerCase()
      const oldStatus = String(oldRecord.status ?? "").toLowerCase()
      const allowedStatuses = ["on_the_way", "arrived", "in_progress", "awaiting_customer_confirmation", "completed", "cancelled"]
      if (newStatus !== oldStatus && allowedStatuses.includes(newStatus)) {
        const dedupeKey = `status_update:${authoritativeJob.id}:${newStatus}`
        if (!(await claimNotificationEvent(supabaseAdmin, dedupeKey, "status_update", authoritativeJob.id))) {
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
              .select("fcm_token")
              .in("user_id", Array.from(new Set(recipientIds)))

            await dispatchToTokens(
              (tokens ?? []).map((t) => t.fcm_token),
              copy.title,
              copy.body,
              {
                type: "status_update",
                event_id: dedupeKey,
                job_id: String(authoritativeJob.id),
                status: newStatus,
              },
              "homease_status",
            )
          }
          await finalizeNotificationEvent(supabaseAdmin, dedupeKey, dispatchedCount, failedCount, totalTargets.count)
        }
      }
    }

    // NEVER expose raw FCM device tokens or recipient phone numbers in API responses
    return new Response(
      JSON.stringify({
        success: true,
        deduplicated: skippedDuplicate,
        eligible_providers: eligibleProvidersCount,
        dispatched_count: dispatchedCount,
        failed_count: failedCount,
        total_targets: totalTargets.count,
      }),
      { headers: { ...corsHeaders, "Content-Type": "application/json" }, status: 200 },
    )
  } catch (err) {
    console.error("Unhandled error in notify-job-event:", err instanceof Error ? err.message : String(err))
    return new Response(
      JSON.stringify({ success: false, error: "Internal notification dispatch error" }),
      { headers: { ...corsHeaders, "Content-Type": "application/json" }, status: 500 },
    )
  }
})
