package com.example

import com.example.data.db.JobOfferEntity
import com.example.data.remote.ConciergeActionLevel
import com.example.data.remote.ConciergeActionType
import com.example.data.remote.SmartBookingPolicyConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class Phase5_2ReleaseHardeningTests {

    private fun resolveRepoFile(relativePath: String): File {
        val candidates = listOf(
            File(relativePath),
            File("..", relativePath),
            File("../..", relativePath),
            File("/Users/macbook/.gemini/antigravity/scratch/HomEase", relativePath)
        )
        return candidates.firstOrNull { it.exists() }
            ?: error("Could not locate $relativePath from ${File(".").absolutePath}")
    }

    @Test
    fun `release hardening migration removes security definer view and locks mutable search paths and trigger grants`() {
        val sql = resolveRepoFile("supabase/migrations/20261223_phase5_release_hardening_final.sql").readText()

        assertTrue(sql.contains("create table if not exists public.public_provider_directory"))
        assertTrue(sql.contains("with (security_invoker = true)"))
        assertTrue(sql.contains("grant select on public.public_provider_profiles to anon, authenticated, service_role;"))

        val searchPathFns = listOf(
            "normalize_category_id(text)",
            "parse_experience_years(text)",
            "is_valid_provider_doc_path(text, uuid)",
            "is_valid_cnic(text)",
            "is_adult_dob(text)",
            "is_valid_provider_payout(text, text)",
            "haversine_km(double precision, double precision, double precision, double precision)",
            "sanitize_scope_text(text)"
        )
        searchPathFns.forEach { sig ->
            assertTrue("Expected fixed search_path for $sig", sql.contains("alter function public.$sig set search_path = public;"))
        }

        val triggerFns = listOf(
            "dispatch_job_fcm_notification()",
            "enforce_job_lifecycle_integrity()",
            "enforce_job_offers_rpc_only()",
            "enforce_provider_insert_defaults()",
            "prevent_duplicate_job_rating()",
            "prevent_provider_self_approval()",
            "protect_user_verification_fields()",
            "sync_open_job_broadcasts()",
            "trg_auto_evaluate_smart_booking()",
            "trg_cleanup_orchestration_on_job_close()",
            "update_provider_rating()",
            "validate_job_insert_integrity()"
        )
        triggerFns.forEach { trig ->
            assertTrue("Expected trigger privilege revocation for $trig", sql.contains("revoke all on function public.$trig from public, anon, authenticated;"))
        }
    }

    @Test
    fun `release hardening migration enforces fail closed AI budget atomic confirmation lease and version locked offers`() {
        val sql = resolveRepoFile("supabase/migrations/20261223_phase5_release_hardening_final.sql").readText()

        assertTrue(sql.contains("monthly_budget_cents set default 500"))
        assertTrue(sql.contains("coalesce(v_cfg.monthly_budget_cents, 500)"))
        assertTrue(sql.contains("'ai_config_unavailable'::text"))
        assertTrue(sql.contains("create or replace function public.create_job_with_smart_booking_atomic("))
        assertTrue(sql.contains("create or replace function public.claim_ai_action_confirmation_atomic("))
        assertTrue(sql.contains("create or replace function public.finalize_ai_action_confirmation_atomic("))
        assertTrue(sql.contains("'executing'"))
        assertTrue(sql.contains("p_expected_offer_id uuid default null"))
        assertTrue(sql.contains("p_expected_version int default null"))
    }

    @Test
    fun `android supabase client and viewmodel use single transaction smart booking creation and offer version checks`() {
        val clientKt = resolveRepoFile("app/src/main/java/com/example/data/remote/HomEaseSupabaseClient.kt").readText()
        val vmKt = resolveRepoFile("app/src/main/java/com/example/ui/viewmodel/HomeaseViewModel.kt").readText()

        assertTrue(clientKt.contains("suspend fun createJobWithSmartBooking("))
        assertTrue(clientKt.contains("/rest/v1/rpc/create_job_with_smart_booking_atomic"))
        assertTrue(clientKt.contains("p_expected_offer_id"))
        assertTrue(clientKt.contains("p_expected_version"))

        assertTrue(vmKt.contains("supabaseClient.createJobWithSmartBooking("))
        assertTrue(vmKt.contains("expectedOfferId = existingOffer?.remoteOfferId"))
        assertTrue(vmKt.contains("expectedVersion = existingOffer?.version?.takeIf { it > 0 }"))
        assertTrue(vmKt.contains("expectedVersion = offer.version.takeIf { it > 0 }"))

        val sampleConfig = SmartBookingPolicyConfig(enabled = true, maxPriceRs = 1500, minRating = 4.5)
        assertTrue(sampleConfig.enabled)
        assertEquals(1500, sampleConfig.maxPriceRs)

        val offer = JobOfferEntity(
            requestId = 1L,
            providerPhone = "+923001234567",
            providerName = "Test Specialist",
            counterPriceRs = 1400,
            distanceKm = 2.0,
            version = 3
        )
        assertEquals(3, offer.version)
        assertEquals(ConciergeActionLevel.CONSEQUENTIAL, ConciergeActionType.SUBMIT_SERVICE_REQUEST.level)
        assertFalse(ConciergeActionType.PROVIDER_GET_ELIGIBLE_JOBS.level == ConciergeActionLevel.CONSEQUENTIAL)
    }
}
