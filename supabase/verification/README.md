# HomEase Verification & Release-Hardening Scripts

Reproducible adversarial tests for database fencing, strict offer version locks, notification partial retry outcomes, booking idempotency, and cross-role authorization:

1. Seed isolated ephemeral QA fixtures (`0` real customer/provider impact, `0` paid OTPs) in Supabase SQL Editor:
   - `qa_p5_setup.sql`
2. Run database-level lease fencing, offer enforcement, fail-closed AI governance, and scheduler reconciliation checks in Supabase SQL Editor:
   - `qa_phase5_3_db_fencing_and_offers.sql`
3. Run live HTTP + multithreaded concurrency verification against Supabase:
   - `python3 supabase/verification/verify_phase5_3_adversarial.py`
4. Run notification partial-retry TypeScript behavioral suite (also wired into Admin `npm test`):
   - `npx tsx --test supabase/verification/notify_reconciliation.test.ts` (from `HomEase-Admin` or with `esbuild`+`tsx` installed)
5. Clean up all ephemeral QA fixtures in Supabase SQL Editor:
   - `qa_p5_cleanup.sql`
