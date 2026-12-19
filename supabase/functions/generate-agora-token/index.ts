import { serve } from "https://deno.land/std@0.168.0/http/server.ts"
import { createClient } from "https://esm.sh/@supabase/supabase-js@2"

const corsHeaders = {
  "Access-Control-Allow-Origin": "*",
  "Access-Control-Allow-Headers": "authorization, x-client-info, apikey, content-type",
}

const VERSION = "006"

function crc32(bytes: Uint8Array): number {
  let crc = 0xffffffff
  for (let i = 0; i < bytes.length; i++) {
    crc ^= bytes[i]
    for (let j = 0; j < 8; j++) {
      crc = (crc >>> 1) ^ (crc & 1 ? 0xedb88320 : 0)
    }
  }
  return (crc ^ 0xffffffff) >>> 0
}

class LittleEndianBuf {
  private chunks: number[] = []
  putShort(v: number) {
    this.chunks.push(v & 0xff, (v >>> 8) & 0xff)
    return this
  }
  putInt(v: number) {
    const u = v >>> 0
    this.chunks.push(u & 0xff, (u >>> 8) & 0xff, (u >>> 16) & 0xff, (u >>> 24) & 0xff)
    return this
  }
  putBytes(b: Uint8Array) {
    this.putShort(b.length)
    for (let i = 0; i < b.length; i++) this.chunks.push(b[i])
    return this
  }
  putIntMap(entries: Array<[number, number]>) {
    entries.sort((a, b) => a[0] - b[0])
    this.putShort(entries.length)
    for (const [k, v] of entries) {
      this.putShort(k)
      this.putInt(v)
    }
    return this
  }
  asBytes(): Uint8Array {
    return new Uint8Array(this.chunks)
  }
}

async function hmacSha256(keyStr: string, msg: Uint8Array): Promise<Uint8Array> {
  const enc = new TextEncoder()
  const key = await crypto.subtle.importKey(
    "raw",
    enc.encode(keyStr),
    { name: "HMAC", hash: "SHA-256" },
    false,
    ["sign"],
  )
  const sig = await crypto.subtle.sign("HMAC", key, msg)
  return new Uint8Array(sig)
}

function concatBytes(...arrays: Uint8Array[]): Uint8Array {
  const total = arrays.reduce((s, a) => s + a.length, 0)
  const out = new Uint8Array(total)
  let offset = 0
  for (const a of arrays) {
    out.set(a, offset)
    offset += a.length
  }
  return out
}

function toBase64(bytes: Uint8Array): string {
  let binary = ""
  for (let i = 0; i < bytes.length; i++) {
    binary += String.fromCharCode(bytes[i])
  }
  return btoa(binary)
}

async function buildAgoraRtcToken(
  appId: string,
  appCertificate: string,
  channelName: string,
  uid: number,
  expireSeconds = 3600,
): Promise<string> {
  const enc = new TextEncoder()
  const uidStr = uid === 0 ? "" : String(uid)
  const nowTs = Math.floor(Date.now() / 1000)
  const privilegeTs = nowTs + expireSeconds
  const saltArr = new Uint32Array(1)
  crypto.getRandomValues(saltArr)
  const salt = saltArr[0]

  const privileges: Array<[number, number]> = [
    [1, privilegeTs], // kJoinChannel
    [2, privilegeTs], // kPublishAudioStream
  ]

  const msgRaw = new LittleEndianBuf()
    .putInt(salt)
    .putInt(privilegeTs)
    .putIntMap(privileges)
    .asBytes()

  const sigInput = concatBytes(
    enc.encode(appId),
    enc.encode(channelName),
    enc.encode(uidStr),
    msgRaw,
  )
  const signature = await hmacSha256(appCertificate, sigInput)
  const crcChannel = crc32(enc.encode(channelName))
  const crcUid = uidStr.length === 0 ? 0 : crc32(enc.encode(uidStr))

  const packed = new LittleEndianBuf()
    .putBytes(signature)
    .putInt(crcChannel)
    .putInt(crcUid)
    .putBytes(msgRaw)
    .asBytes()

  return VERSION + appId + toBase64(packed)
}

serve(async (req) => {
  if (req.method === "OPTIONS") {
    return new Response("ok", { headers: corsHeaders })
  }

  try {
    const authHeader = req.headers.get("Authorization") ?? ""
    const jwt = authHeader.startsWith("Bearer ") ? authHeader.slice(7).trim() : ""
    if (!jwt) {
      return new Response(
        JSON.stringify({ success: false, error: "Authentication required" }),
        { headers: { ...corsHeaders, "Content-Type": "application/json" }, status: 401 },
      )
    }

    const supabaseUrl = Deno.env.get("SUPABASE_URL")!
    const serviceRoleKey = Deno.env.get("SUPABASE_SERVICE_ROLE_KEY")!
    const agoraAppId = Deno.env.get("AGORA_APP_ID")?.trim() ?? ""
    const agoraCertificate = Deno.env.get("AGORA_APP_CERTIFICATE")?.trim() ?? ""

    if (agoraAppId.length !== 32 || agoraCertificate.length !== 32) {
      return new Response(
        JSON.stringify({
          success: false,
          error: "Server misconfiguration: AGORA_APP_ID / AGORA_APP_CERTIFICATE secrets are not configured.",
        }),
        { headers: { ...corsHeaders, "Content-Type": "application/json" }, status: 503 },
      )
    }

    const supabaseAdmin = createClient(supabaseUrl, serviceRoleKey, {
      auth: { autoRefreshToken: false, persistSession: false },
    })

    // 1. Validate caller identity from Supabase Auth JWT
    const { data: userData, error: userErr } = await supabaseAdmin.auth.getUser(jwt)
    if (userErr || !userData?.user?.id) {
      return new Response(
        JSON.stringify({ success: false, error: "Invalid or expired authentication token" }),
        { headers: { ...corsHeaders, "Content-Type": "application/json" }, status: 401 },
      )
    }
    const callerId = userData.user.id

    const body = await req.json()
    const channelName = typeof body.channelName === "string" ? body.channelName.trim() : ""
    const jobId = typeof body.jobId === "string" ? body.jobId.trim() : ""
    const uid = Number.isInteger(body.uid) && body.uid >= 0 ? body.uid : 0

    if (!channelName || !jobId) {
      return new Response(
        JSON.stringify({ success: false, error: "Missing channelName or jobId" }),
        { headers: { ...corsHeaders, "Content-Type": "application/json" }, status: 400 },
      )
    }

    const expectedChannel = `job_${jobId.replace(/-/g, "").slice(0, 16)}`
    if (channelName !== expectedChannel) {
      return new Response(
        JSON.stringify({ success: false, error: "Channel name does not match job" }),
        { headers: { ...corsHeaders, "Content-Type": "application/json" }, status: 403 },
      )
    }

    // 2. Authorize caller as customer or assigned provider of an active job
    const { data: job, error: jobErr } = await supabaseAdmin
      .from("jobs")
      .select("id, customer_id, provider_id, status")
      .eq("id", jobId)
      .maybeSingle()

    if (jobErr || !job) {
      return new Response(
        JSON.stringify({ success: false, error: "Job not found" }),
        { headers: { ...corsHeaders, "Content-Type": "application/json" }, status: 404 },
      )
    }

    const isParticipant = job.customer_id === callerId || job.provider_id === callerId
    if (!isParticipant) {
      return new Response(
        JSON.stringify({ success: false, error: "Not authorized for voice calls on this job" }),
        { headers: { ...corsHeaders, "Content-Type": "application/json" }, status: 403 },
      )
    }

    const activeStatuses = new Set(["accepted", "on_the_way", "arrived", "in_progress", "awaiting_customer_confirmation"])
    if (!activeStatuses.has(String(job.status ?? "").toLowerCase())) {
      return new Response(
        JSON.stringify({ success: false, error: "Voice calling is only available for active bookings" }),
        { headers: { ...corsHeaders, "Content-Type": "application/json" }, status: 409 },
      )
    }

    // 3. Mint short-lived (1 hour) audio-only RTC token
    const expireSeconds = 3600
    const token = await buildAgoraRtcToken(agoraAppId, agoraCertificate, channelName, uid, expireSeconds)

    return new Response(
      JSON.stringify({
        success: true,
        token,
        channelName,
        uid,
        expiresIn: expireSeconds,
      }),
      { headers: { ...corsHeaders, "Content-Type": "application/json" }, status: 200 },
    )
  } catch (err) {
    const message = err instanceof Error ? err.message : String(err)
    return new Response(
      JSON.stringify({ success: false, error: message }),
      { headers: { ...corsHeaders, "Content-Type": "application/json" }, status: 500 },
    )
  }
})
