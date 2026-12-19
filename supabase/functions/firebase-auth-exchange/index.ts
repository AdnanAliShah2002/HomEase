import { serve } from "https://deno.land/std@0.168.0/http/server.ts"
import { createClient } from "https://esm.sh/@supabase/supabase-js@2"
import { createRemoteJWKSet, jwtVerify } from "https://esm.sh/jose@5.9.6"

const corsHeaders = {
  "Access-Control-Allow-Origin": "*",
  "Access-Control-Allow-Headers": "authorization, x-client-info, apikey, content-type",
}

// Official Google public JWK set for Firebase Auth ID tokens
const FIREBASE_JWKS = createRemoteJWKSet(
  new URL("https://www.googleapis.com/service_accounts/v1/jwk/securetoken@system.gserviceaccount.com")
)

function normalizePakistanPhone(raw: string): string {
  const digits = raw.replace(/\D/g, "")
  if (digits.startsWith("920")) return `+92${digits.slice(3)}`
  if (digits.startsWith("92")) return `+${digits}`
  if (digits.startsWith("0")) return `+92${digits.slice(1)}`
  return raw.startsWith("+") ? raw : `+${digits}`
}

function getPhoneVariants(e164: string): string[] {
  const digits = e164.replace(/\D/g, "")
  const national = digits.startsWith("92") ? digits.slice(2) : digits
  return Array.from(new Set([e164, digits, `0${national}`, `+92${national}`, `92${national}`]))
}

function digitsOnly(phone: string | null | undefined): string {
  return (phone ?? "").replace(/\D/g, "")
}

async function deriveServerPassword(serviceRoleKey: string, seed: string): Promise<string> {
  const key = await crypto.subtle.importKey(
    "raw",
    new TextEncoder().encode(serviceRoleKey),
    { name: "HMAC", hash: "SHA-256" },
    false,
    ["sign"]
  )
  const sig = await crypto.subtle.sign(
    "HMAC",
    key,
    new TextEncoder().encode(`homease_firebase_auth_v1:${seed}`)
  )
  return Array.from(new Uint8Array(sig))
    .map((b) => b.toString(16).padStart(2, "0"))
    .join("")
}

async function findAuthUserByPhone(
  supabaseAdmin: ReturnType<typeof createClient>,
  verifiedPhone: string
): Promise<string | null> {
  const targetDigits = digitsOnly(verifiedPhone)
  const perPage = 200
  for (let page = 1; page <= 25; page++) {
    const { data, error } = await supabaseAdmin.auth.admin.listUsers({ page, perPage })
    if (error || !data?.users?.length) break
    const match = data.users.find((u) => digitsOnly(u.phone) === targetDigits)
    if (match?.id) return match.id
    if (data.users.length < perPage) break
  }
  return null
}

serve(async (req) => {
  if (req.method === "OPTIONS") {
    return new Response("ok", { headers: corsHeaders })
  }

  try {
    const { idToken } = await req.json()
    if (!idToken || typeof idToken !== "string") {
      return new Response(
        JSON.stringify({ success: false, error: "Missing Firebase idToken" }),
        { headers: { ...corsHeaders, "Content-Type": "application/json" }, status: 400 }
      )
    }

    const firebaseProjectId = Deno.env.get("FIREBASE_PROJECT_ID")?.trim()
    if (!firebaseProjectId) {
      return new Response(
        JSON.stringify({
          success: false,
          error: "Server misconfiguration: FIREBASE_PROJECT_ID secret is not set in Supabase Edge Functions.",
        }),
        { headers: { ...corsHeaders, "Content-Type": "application/json" }, status: 500 }
      )
    }

    // 1. Cryptographically verify the Firebase ID token signature, issuer, audience, and expiry
    let payload: Record<string, unknown>
    try {
      const verified = await jwtVerify(idToken, FIREBASE_JWKS, {
        issuer: `https://securetoken.google.com/${firebaseProjectId}`,
        audience: firebaseProjectId,
        algorithms: ["RS256"],
      })
      payload = verified.payload as Record<string, unknown>
    } catch (_verifyErr) {
      return new Response(
        JSON.stringify({ success: false, error: "Invalid or expired Firebase authentication token." }),
        { headers: { ...corsHeaders, "Content-Type": "application/json" }, status: 401 }
      )
    }

    const firebaseUid = typeof payload.sub === "string" ? payload.sub : ""
    const rawFirebasePhone = typeof payload.phone_number === "string" ? payload.phone_number : ""
    if (!firebaseUid || !rawFirebasePhone) {
      return new Response(
        JSON.stringify({ success: false, error: "Firebase token is missing verified phone_number claim." }),
        { headers: { ...corsHeaders, "Content-Type": "application/json" }, status: 401 }
      )
    }

    const verifiedPhone = normalizePakistanPhone(rawFirebasePhone)
    const phoneVariants = getPhoneVariants(verifiedPhone)

    const supabaseUrl = Deno.env.get("SUPABASE_URL")!
    const serviceRoleKey = Deno.env.get("SUPABASE_SERVICE_ROLE_KEY")!
    const anonKey = Deno.env.get("SUPABASE_ANON_KEY")!

    const supabaseAdmin = createClient(supabaseUrl, serviceRoleKey, {
      auth: { autoRefreshToken: false, persistSession: false },
    })
    const supabasePublic = createClient(supabaseUrl, anonKey, {
      auth: { autoRefreshToken: false, persistSession: false },
    })

    // 2. Check whether this phone already has a profile in public.users / public.service_providers
    //    (preferring existing public.users.id, then service_providers.id, then auth.users lookup to avoid duplicates)
    let existingProfileId: string | null = null
    const { data: userRow } = await supabaseAdmin
      .from("users")
      .select("id")
      .in("phone", phoneVariants)
      .limit(1)
      .maybeSingle()

    if (userRow?.id) {
      existingProfileId = userRow.id
    } else {
      const { data: providerRow } = await supabaseAdmin
        .from("service_providers")
        .select("id")
        .in("phone", phoneVariants)
        .limit(1)
        .maybeSingle()
      if (providerRow?.id) {
        existingProfileId = providerRow.id
      }
    }

    // 3. Fast path: try signing in with the stable server-derived password first so multi-device
    //    logins for the same phone never rotate the password or revoke other active sessions.
    const stablePassword = await deriveServerPassword(serviceRoleKey, digitsOnly(verifiedPhone))
    let signInResult = await supabasePublic.auth.signInWithPassword({
      phone: verifiedPhone,
      password: stablePassword,
    })

    // 4. First-time Firebase login or migrating an existing Verifyway user: provision/sync password once
    if (signInResult.error || !signInResult.data?.session?.access_token) {
      let authUserId: string | null = existingProfileId
      let synced = false

      if (authUserId) {
        const { error: updateErr } = await supabaseAdmin.auth.admin.updateUserById(authUserId, {
          phone: verifiedPhone,
          phone_confirm: true,
          password: stablePassword,
          user_metadata: { phone: verifiedPhone, firebase_uid: firebaseUid },
        })
        if (!updateErr) synced = true
      }

      if (!synced) {
        const existingAuthId = await findAuthUserByPhone(supabaseAdmin, verifiedPhone)
        if (existingAuthId) {
          authUserId = existingAuthId
          const { error: updateErr } = await supabaseAdmin.auth.admin.updateUserById(authUserId, {
            phone: verifiedPhone,
            phone_confirm: true,
            password: stablePassword,
            user_metadata: { phone: verifiedPhone, firebase_uid: firebaseUid },
          })
          if (updateErr) {
            throw new Error(`Failed to update existing auth user: ${updateErr.message}`)
          }
        } else {
          const { data: created, error: createErr } = await supabaseAdmin.auth.admin.createUser({
            phone: verifiedPhone,
            phone_confirm: true,
            password: stablePassword,
            user_metadata: { phone: verifiedPhone, firebase_uid: firebaseUid },
          })
          if (createErr || !created?.user?.id) {
            throw new Error(`Failed to create Supabase auth user: ${createErr?.message ?? "unknown error"}`)
          }
          authUserId = created.user.id
        }
      }

      signInResult = await supabasePublic.auth.signInWithPassword({
        phone: verifiedPhone,
        password: stablePassword,
      })
    }

    if (signInResult.error || !signInResult.data?.session?.access_token) {
      throw new Error(`Failed to mint Supabase session: ${signInResult.error?.message ?? "no session returned"}`)
    }

    return new Response(
      JSON.stringify({
        success: true,
        isNewUser: !existingProfileId,
        userId: signInResult.data.user.id,
        accessToken: signInResult.data.session.access_token,
        refreshToken: signInResult.data.session.refresh_token,
        tokenType: "bearer",
        phone: verifiedPhone,
      }),
      { headers: { ...corsHeaders, "Content-Type": "application/json" }, status: 200 }
    )
  } catch (error) {
    const message = error instanceof Error ? error.message : String(error)
    return new Response(
      JSON.stringify({ success: false, error: message }),
      { headers: { ...corsHeaders, "Content-Type": "application/json" }, status: 500 }
    )
  }
})
