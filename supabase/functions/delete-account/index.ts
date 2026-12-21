import { serve } from "https://deno.land/std@0.168.0/http/server.ts"
import { createClient } from "https://esm.sh/@supabase/supabase-js@2"

const corsHeaders = {
  "Access-Control-Allow-Origin": "*",
  "Access-Control-Allow-Headers": "authorization, x-client-info, apikey, content-type",
  "Access-Control-Allow-Methods": "POST, OPTIONS",
}

function jsonResp(payload: Record<string, unknown>, status = 200) {
  return new Response(JSON.stringify(payload), {
    status,
    headers: {
      ...corsHeaders,
      "Content-Type": "application/json",
      "Cache-Control": "no-store",
    },
  })
}

serve(async (req: Request) => {
  if (req.method === "OPTIONS") {
    return new Response("ok", { headers: corsHeaders })
  }
  if (req.method !== "POST") {
    return jsonResp({ success: false, error: "Method not allowed" }, 405)
  }

  try {
    const supabaseUrl = Deno.env.get("SUPABASE_URL") ?? ""
    const anonKey = Deno.env.get("SUPABASE_ANON_KEY") ?? ""
    const serviceRoleKey = Deno.env.get("SUPABASE_SERVICE_ROLE_KEY") ?? ""

    if (!supabaseUrl || !anonKey || !serviceRoleKey) {
      return jsonResp({ success: false, error: "Account deletion service is not configured." }, 500)
    }

    const authHeader = req.headers.get("Authorization") ?? ""
    const jwt = authHeader.replace(/^Bearer\s+/i, "").trim()
    if (!jwt) {
      return jsonResp({ success: false, error: "Authentication required" }, 401)
    }

    const supabaseUser = createClient(supabaseUrl, anonKey, {
      global: { headers: { Authorization: `Bearer ${jwt}` } },
      auth: { persistSession: false },
    })

    const { data: userData, error: userErr } = await supabaseUser.auth.getUser(jwt)
    const caller = userData?.user
    if (userErr || !caller?.id) {
      return jsonResp({ success: false, error: "Invalid or expired session." }, 401)
    }

    const supabaseAdmin = createClient(supabaseUrl, serviceRoleKey, {
      auth: { persistSession: false },
    })

    const { data: prepOut, error: prepErr } = await supabaseAdmin.rpc("prepare_account_deletion_atomic", {
      p_user_id: caller.id,
    })

    if (prepErr) {
      console.error("prepare_account_deletion_atomic error:", prepErr.message)
      return jsonResp({ success: false, error: "Could not prepare account deletion." }, 500)
    }

    const prep = (prepOut && typeof prepOut === "object" ? prepOut : {}) as Record<string, unknown>
    if (prep.ok !== true) {
      const status = prep.reason === "active_booking_in_progress" || prep.reason === "admin_offboard_required" ? 409 : 400
      return jsonResp(
        {
          success: false,
          reason: prep.reason ?? "deletion_blocked",
          error: String(prep.error ?? "Account deletion cannot proceed right now."),
        },
        status,
      )
    }

    // Purge private KYC / profile objects under provider-documents/<uid>/
    const prefix = String(prep.storage_prefix ?? caller.id)
    try {
      const { data: files } = await supabaseAdmin.storage
        .from("provider-documents")
        .list(prefix, { limit: 100 })
      if (Array.isArray(files) && files.length > 0) {
        const paths = files
          .map((f) => `${prefix}/${f.name}`)
          .filter((p) => !p.endsWith("/"))
        if (paths.length > 0) {
          await supabaseAdmin.storage.from("provider-documents").remove(paths)
        }
      }
    } catch {
      // Non-fatal storage cleanup fallback
    }

    // Permanently remove Supabase Auth identity (cascades sessions & remaining auth-owned tables)
    const { error: delAuthErr } = await supabaseAdmin.auth.admin.deleteUser(caller.id)
    if (delAuthErr) {
      console.error("auth.admin.deleteUser error:", delAuthErr.message)
      return jsonResp({ success: false, error: "Account data cleared, but identity removal failed. Please retry." }, 500)
    }

    return jsonResp({
      success: true,
      deleted_user_id: caller.id,
      message: "Your HomEase account and personal information have been permanently deleted.",
    })
  } catch (err) {
    console.error("delete-account error:", err instanceof Error ? err.message : String(err))
    return jsonResp({ success: false, error: "Unable to delete account right now." }, 500)
  }
})
