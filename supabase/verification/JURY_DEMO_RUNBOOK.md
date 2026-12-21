# HomEase — Repeatable Jury Demonstration Runbook (Dec 23 Exhibition)

## 1. Pre-Demo Checklist (5 Minutes Before Presentation)
- **Live Backend:** Supabase project `nsqrfagylbqrwlbvnsug` active; `ai-concierge`, `detect-category`, `generate-agora-token`, `notify-job-event`, `send-otp`, `verify-otp`, and `send-whatsapp-otp-hook` deployed.
- **Hosted Operations HQ:** Open `https://homease-admin-phi.vercel.app/` in Chrome and sign in with an active `admin_users` administrator account.
- **Customer & Provider Mobile Devices:**
  - Keep **Device A (Customer)** signed into a pre-verified customer account (avoids spending live OTP quota during stage demo) with GPS set to Banigala (`33.7115, 73.1510`) or an address in Islamabad.
  - Keep **Device B (Provider)** signed into an approved provider account with online status **ON** and service verticals covering `AC & Climate`, `Electrical & Power`, and `Plumbing & Water`.
  - Have `iPhone 17` simulator or iOS device ready alongside Android to showcase native SwiftUI + Jetpack Compose parity.

## 2. Stage Demo Sequence (~6 Minutes)

### Part A — Bilingual Voice & AI Concierge (~90s)
1. On **Device A (Customer Home)**, show the language switcher (`English` / `اردو`) and warm-ivory Concierge prompt.
2. Tap **Open conversational HomEase Concierge** (or mic button) and submit a mixed Roman Urdu request:
   - *"Mera bedroom ka AC thanda nahi kar raha, kal shaam 5 bajay bhej dein, budget Rs 2,200 hai."*
3. Point out:
   - Multi-turn context resolution (if Bedroom AC exists in **My Home**, assistant asks whether it refers to that unit without asking for known fields twice).
   - Server-issued **Level-3 Action Confirmation Card** showing service vertical (`AC & Climate`), schedule (`Asia/Karachi`), budget (`Rs. 2,200`), and editable details.
4. Confirm the request.

### Part B — Two-Sided Marketplace, Provider Copilot & Competitive Bidding (~90s)
1. Switch to **Device B (Provider Dashboard)**:
   - Open **Provider Copilot** and tap voice/text: *"Mere aas paas kaun se eligible kaam hain?"*
   - Show that unassigned customer full street addresses/phone numbers remain masked until assignment.
2. Submit a counteroffer from **Device B** (e.g., `Rs. 2,400`), then revise it to `Rs. 2,000` (demonstrating optimistic version locking).
3. On **Device A (Customer)**, show live offer ranking (`Compare offers`), point out deterministic recommendation reasons (rating, distance, price vs budget), and tap **Accept Offer**.

### Part C — Active Job Lifecycle, Diagnostic Quote Approval & Agora Voice Call (~90s)
1. On **Device B (Provider)**, advance status: `On the way` -> `Arrived`.
2. Show **Diagnostic Inspection Gate** (if demonstrating a `diagnostic` job: provider submits repair quote `submit_job_quote_atomic`; `In Progress` stays blocked until Customer explicitly taps **Approve Quote**).
3. Open **In-App Chat** (`job_messages`) and initiate **Agora Voice Call** (`generate-agora-token`), demonstrating real-time call setup backed by server-side participant authorization.
4. Advance `In Progress` -> `Awaiting Confirmation`; on **Device A**, confirm completion and submit a 5-star review (`job_ratings`), showing the repaired item recorded automatically in **My Home**.

### Part D — Operations HQ Admin & Smart Booking Reconciliation (~60s)
1. Switch to `https://homease-admin-phi.vercel.app/`:
   - Show the **Provider Vetting Queue** (private signed CNIC inspection, approve/reject with audit log).
   - Show **Live Marketplace, Disputes & AI Governance** (`$5/month` AI cap, Smart Booking & Provider Copilot controls, scheduler health).

## 3. Fallback / Connectivity Contingency
- Guest browsing and manual category selection (`Plumbing`, `Electrical`, `AC repair`, `Appliances`) operate independently of Claude availability.
- Realtime subscriptions and pull-to-refresh converge booking state even if Google Play Services / FCM is unavailable on an emulator.
- To verify backend integrity programmatically before any presentation, run:
  - `qa_p5_setup.sql` -> `qa_phase6_db_fencing_and_admin.sql` -> `python3 supabase/verification/verify_phase6_live.py` -> `qa_p5_cleanup.sql`.
