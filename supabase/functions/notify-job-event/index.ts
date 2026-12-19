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

    // Load strictly safe non-PII job metadata (no customer_phone, full_address, or household history)
    const { data: authoritativeJob, error: jobErr } = await supabaseAdmin
      .from("jobs")
      .select("id, customer_id, provider_id, provider_name, category_id, category, service_title, budget_rs, agreed_price_rs, city_area, status, dispatch_mode, is_safety_sensitive")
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
    let deliveryError: string | null = null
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
        else {
          failedCount++
          if (!deliveryError && res.error) deliveryError = res.error
        }
      }
    }

    // 1. New searching job -> notify ONLY server-verified geographically eligible online providers
    //    Payload contains approximate city_area, category, service_title & budget only (no address/phone PII).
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
        const jobCat = normalizeCategoryId(authoritativeJob.category_id || authoritativeJob.category)
        const { data: eligibleRows, error: eligErr } = await supabaseAdmin.rpc("get_eligible_providers_for_job", {
          p_job_id: authoritativeJob.id,
          p_max_ceiling_km: 40.0,
        })

        if (eligErr) {
          console.error("get_eligible_providers_for_job failed:", eligErr.message)
          await finalizeNotificationEvent(supabaseAdmin, dedupeKey, "failed", `eligibility_query_failed: ${eligErr.message}`)
          return new Response(
            JSON.stringify({ success: false, error: "Provider eligibility query failed", retryable: true }),
            { headers: { ...corsHeaders, "Content-Type": "application/json" }, status: 500 },
          )
        }

        const matchingProviderIds = Array.isArray(eligibleRows)
          ? eligibleRows.map((r: Record<string, unknown>) => String(r.provider_id ?? "")).filter(Boolean)
          : []

        eligibleProvidersCount = matchingProviderIds.length
        if (matchingProviderIds.length > 0) {
          const { data: tokens, error: tokErr } = await supabaseAdmin
            .from("device_tokens")
            .select("fcm_token")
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
          await dispatchToTokens(
            (tokens ?? []).map((t) => t.fcm_token),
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
          )
        }

        const eventStatus: "sent" | "failed" | "partial_failed" =
          totalTargets.count > 0 && dispatchedCount === 0
            ? "failed"
            : failedCount > 0 && dispatchedCount > 0
              ? "partial_failed"
              : "sent"
        await finalizeNotificationEvent(
          supabaseAdmin,
          dedupeKey,
          eventStatus,
          failedCount > 0 ? `${failedCount}/${totalTargets.count} failed (${deliveryError ?? "unknown"})` : null,
        )

        if (eventStatus === "failed" || eventStatus === "partial_failed") {
          return new Response(
            JSON.stringify({
              success: false,
              partial_failure: eventStatus === "partial_failed",
              eligible_providers: eligibleProvidersCount,
              dispatched_count: dispatchedCount,
              failed_count: failedCount,
              total_targets: totalTargets.count,
              error: deliveryError ?? "Notification delivery incomplete",
              retryable: true,
            }),
            {
              headers: { ...corsHeaders, "Content-Type": "application/json" },
              status: eventStatus === "failed" ? 502 : 207,
            },
          )
        }
      }
    }

    // 2. New or revised offer -> notify job customer
    else if (table === "job_offers" && (type === "INSERT" || type === "UPDATE") && String(record.id ?? "")) {
      const offerId = String(record.id)
      const { data: offerRow } = await supabaseAdmin
        .from("job_offers")
        .select("provider_name, offer_price_rs, counter_price_rs, status, is_same_price, version")
        .eq("id", offerId)
        .maybeSingle()

      if (offerRow && String(offerRow.status ?? "").toLowerCase() === "pending" && authoritativeJob.customer_id) {
        const price = offerRow.counter_price_rs ?? offerRow.offer_price_rs ?? 0
        const ver = offerRow.version ?? 1
        const dedupeKey = `offer_received:${offerId}:v${ver}`
        const claim = await claimNotificationEventAtomic(supabaseAdmin, dedupeKey, "offer_received", authoritativeJob.id)
        if (!claim.claimed) {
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

          const eventStatus: "sent" | "failed" | "partial_failed" =
            totalTargets.count > 0 && dispatchedCount === 0
              ? "failed"
              : failedCount > 0 && dispatchedCount > 0
                ? "partial_failed"
                : "sent"
          await finalizeNotificationEvent(
            supabaseAdmin,
            dedupeKey,
            eventStatus,
            failedCount > 0 ? `${failedCount}/${totalTargets.count} failed` : null,
          )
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
      if (!claim.claimed) {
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
        const eventStatus: "sent" | "failed" | "partial_failed" =
          totalTargets.count > 0 && dispatchedCount === 0
            ? "failed"
            : failedCount > 0 && dispatchedCount > 0
              ? "partial_failed"
              : "sent"
        await finalizeNotificationEvent(
          supabaseAdmin,
          dedupeKey,
          eventStatus,
          failedCount > 0 ? `${failedCount}/${totalTargets.count} failed` : null,
        )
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
          const eventStatus: "sent" | "failed" | "partial_failed" =
            totalTargets.count > 0 && dispatchedCount === 0
              ? "failed"
              : failedCount > 0 && dispatchedCount > 0
                ? "partial_failed"
                : "sent"
          await finalizeNotificationEvent(
            supabaseAdmin,
            dedupeKey,
            eventStatus,
            failedCount > 0 ? `${failedCount}/${totalTargets.count} failed` : null,
          )
        }
      }
    }

    const anyFailed = totalTargets.count > 0 && dispatchedCount === 0
    return new Response(
      JSON.stringify({
        success: !anyFailed && failedCount === 0,
        partial_failure: failedCount > 0 && dispatchedCount > 0,
        deduplicated: skippedDuplicate,
        eligible_providers: eligibleProvidersCount,
        dispatched_count: dispatchedCount,
        failed_count: failedCount,
        total_targets: totalTargets.count,
      }),
      { headers: { ...corsHeaders, "Content-Type": "application/json" }, status: anyFailed ? 502 : 200 },
    )
  } catch (err) {
    console.error("Unhandled error in notify-job-event:", err instanceof Error ? err.message : String(err))
    return new Response(
      JSON.stringify({ success: false, error: "Internal notification dispatch error" }),
      { headers: { ...corsHeaders, "Content-Type": "application/json" }, status: 500 },
    )
  }
})
