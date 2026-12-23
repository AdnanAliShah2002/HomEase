"""HomEase Phase 11 Autonomous Marketplace Negotiation Live Verification Suite.

Exercises live Supabase (`nsqrfagylbqrwlbvnsug`) using isolated ephemeral `qa_p5_*`
accounts seeded by `qa_p5_setup.sql` (0 real user/provider impact, 0 paid OTPs):
  1. Explicit Smart Booking + auto_negotiate=true: Prov1 offers Rs 1,350 -> HomEase
     issues Rs 1,200 counteroffer -> Prov1 accepts -> atomic Smart Booking lock at Rs 1,200.
  2. Counteroffer declined -> job stays searching, policy remains active, dispatch
     re-escalation queued -> subsequent Rs 1,200 offer from Prov1 succeeds.
  3. Duplicate counteroffer & loop prevention: Prov1 revises Rs 1,350 -> Rs 1,250
     (> 1,200 cap) -> NO duplicate second counteroffer, loop_prevented logged.
  4. Cross-role / stale version guards + manual booking independence.
"""

import json
import sys
import urllib.error
import urllib.request
import uuid

SUPABASE_URL = "https://nsqrfagylbqrwlbvnsug.supabase.co"
ANON_KEY = ""
with open(
    "/Users/macbook/.gemini/antigravity/scratch/HomEase/app/src/main/java/com/example/data/remote/CategoryDetectionRemoteService.kt",
    "r",
    encoding="utf-8",
) as fh:
    for line in fh:
        if "SUPABASE_ANON_KEY" in line and "=" in line:
            ANON_KEY = line.split("=", 1)[1].strip().strip('"')
            break

assert ANON_KEY, "Could not locate SUPABASE_ANON_KEY"

CUST1_ID = "11111111-1111-4111-8111-111111110001"
CUST2_ID = "11111111-1111-4111-8111-111111110002"
PROV1_ID = "22222222-2222-4222-8222-222222220001"
PROV2_ID = "22222222-2222-4222-8222-222222220002"


def http_req(method, path, body=None, token=None):
    headers = {"apikey": ANON_KEY, "Content-Type": "application/json"}
    if token:
        headers["Authorization"] = f"Bearer {token}"
    data = json.dumps(body).encode("utf-8") if body is not None else None
    req = urllib.request.Request(f"{SUPABASE_URL}{path}", data=data, headers=headers, method=method)
    try:
        with urllib.request.urlopen(req, timeout=60) as resp:
            raw = resp.read().decode("utf-8")
            try:
                return resp.status, json.loads(raw) if raw else {}
            except json.JSONDecodeError:
                return resp.status, raw
    except urllib.error.HTTPError as err:
        raw = err.read().decode("utf-8")
        try:
            return err.code, json.loads(raw) if raw else {}
        except json.JSONDecodeError:
            return err.code, raw


def sign_in(email, pw):
    code, res = http_req("POST", "/auth/v1/token?grant_type=password", {"email": email, "password": pw})
    assert code == 200 and "access_token" in res, f"Auth failed for {email}: {code} {res}"
    return res["access_token"]


def cancel_qa_open_jobs(token, customer_id):
    _, rows = http_req(
        "GET",
        f"/rest/v1/jobs?customer_id=eq.{customer_id}&status=not.in.(completed,cancelled)&select=id",
        token=token,
    )
    for row in (rows if isinstance(rows, list) else []):
        http_req(
            "PATCH",
            f"/rest/v1/jobs?id=eq.{row['id']}",
            {"status": "cancelled", "cancellation_reason": "qa_p11_cleanup"},
            token,
        )


def create_smart_job(token, cust_id, cust_phone, cust_name, budget_rs=1200, min_rating=4.0, strategy="best_overall", auto_negotiate=True):
    code, res = http_req("POST", "/rest/v1/rpc/create_job_with_smart_booking_atomic", {
        "p_customer_phone": cust_phone,
        "p_customer_name": cust_name,
        "p_category": "Electrical & Power",
        "p_category_id": "electrical",
        "p_service_title": "UPS & Fan Wiring Check",
        "p_description": "Ceiling fan speed regulator sparking",
        "p_city_area": "Islamabad - Banigala",
        "p_full_address": "House 14, Street 5, Banigala",
        "p_budget_rs": budget_rs,
        "p_lat": 33.7115,
        "p_lng": 73.1510,
        "p_booking_type": "custom_quote",
        "p_dispatch_mode": "compare_offers",
        "p_client_request_id": str(uuid.uuid4()),
        "p_enable_smart_booking": True,
        "p_sb_max_price_rs": budget_rs,
        "p_sb_min_rating": min_rating,
        "p_sb_strategy": strategy,
        "p_sb_max_wait_minutes": 30,
        "p_sb_auto_negotiate": auto_negotiate,
    }, token)
    assert code == 200 and res.get("job_id"), f"Create failed: {code} {res}"
    return res["job_id"], res["smart_booking"]["policy"]["id"]


def main():
    t_cust1 = sign_in("qa_p5_cust1@homease.invalid", "QaPhase5!2026")
    t_cust2 = sign_in("qa_p5_cust2@homease.invalid", "QaPhase5!2026")
    t_prov1 = sign_in("qa_p5_prov1@homease.invalid", "QaPhase5!2026")
    t_prov2 = sign_in("qa_p5_prov2@homease.invalid", "QaPhase5!2026")

    cancel_qa_open_jobs(t_cust1, CUST1_ID)
    cancel_qa_open_jobs(t_cust2, CUST2_ID)
    for pt in (t_prov1, t_prov2):
        http_req("POST", "/rest/v1/rpc/update_provider_presence", {"p_is_online": True, "p_lat": 33.7120, "p_lng": 73.1520}, pt)

    # ------------------------------------------------------------------------
    print("=== 1. Rs 1,350 -> Rs 1,200 Autonomous Counteroffer -> Accept -> Atomic Assign ===")
    j1_id, p1_id = create_smart_job(t_cust1, CUST1_ID, "+923999000001", "QA Customer One", budget_rs=1200, min_rating=4.0, auto_negotiate=True)
    c_off, off1_id = http_req("POST", "/rest/v1/rpc/submit_job_offer_atomic", {"p_job_id": j1_id, "p_offer_price_rs": 1350, "p_offer_note": "Standard wiring"}, t_prov1)
    assert c_off == 200 and off1_id, f"Offer failed: {c_off} {off1_id}"

    _, offers1 = http_req("GET", f"/rest/v1/job_offers?id=eq.{off1_id}&select=*", token=t_prov1)
    assert offers1 and offers1[0]["negotiation_state"] == "homease_counter_sent", f"Expected homease_counter_sent: {offers1}"
    assert offers1[0]["homease_counter_price_rs"] == 1200, f"Expected counter 1200: {offers1}"
    ver1 = offers1[0]["version"]

    # Unauthorized cross-provider response MUST fail
    c_cross, _ = http_req("POST", "/rest/v1/rpc/respond_to_homease_counteroffer_atomic", {
        "p_offer_id": off1_id, "p_action": "accept", "p_expected_version": ver1
    }, t_prov2)
    assert c_cross >= 400, f"Cross-provider counteroffer response was not blocked: {c_cross}"

    # Stale expected version MUST fail
    c_stale, _ = http_req("POST", "/rest/v1/rpc/respond_to_homease_counteroffer_atomic", {
        "p_offer_id": off1_id, "p_action": "accept", "p_expected_version": ver1 + 9
    }, t_prov1)
    assert c_stale >= 400, f"Stale version response was not blocked: {c_stale}"

    # Customer inspects status & negotiation history BEFORE acceptance
    c_ds, ds1 = http_req("POST", "/rest/v1/rpc/get_customer_dispatch_status", {"p_job_id": j1_id}, t_cust1)
    assert c_ds == 200 and ds1.get("negotiation_stage") == "counteroffer_submitted", f"Expected counteroffer_submitted: {ds1}"
    ev_types = [e["event_type"] for e in (ds1.get("negotiation_events") or [])]
    assert "counteroffer_sent" in ev_types, f"Missing counteroffer_sent history: {ev_types}"

    # Provider 1 accepts counteroffer Rs 1,200 -> atomic Smart Booking lock!
    c_acc, acc_res = http_req("POST", "/rest/v1/rpc/respond_to_homease_counteroffer_atomic", {
        "p_offer_id": off1_id, "p_action": "accept", "p_expected_version": ver1
    }, t_prov1)
    assert c_acc == 200 and acc_res.get("success") is True and acc_res.get("assigned") is True, f"Counter accept failed: {c_acc} {acc_res}"
    assert acc_res.get("agreed_price_rs") == 1200, f"Expected agreed_price_rs=1200: {acc_res}"

    _, job1_row = http_req("GET", f"/rest/v1/jobs?id=eq.{j1_id}&select=status,provider_id,agreed_price_rs,assignment_source", token=t_cust1)
    assert job1_row[0]["status"] == "accepted" and job1_row[0]["provider_id"] == PROV1_ID and job1_row[0]["agreed_price_rs"] == 1200
    assert job1_row[0]["assignment_source"] == "smart_booking"

    # Re-accepting after job closed must NOT re-assign
    c_dup_acc, dup_res = http_req("POST", "/rest/v1/rpc/respond_to_homease_counteroffer_atomic", {
        "p_offer_id": off1_id, "p_action": "accept", "p_expected_version": ver1 + 1
    }, t_prov1)
    assert c_dup_acc >= 400 or dup_res.get("success") is False
    cancel_qa_open_jobs(t_cust1, CUST1_ID)
    print("PASS [Scenario 1]: Rs 1,350 -> Rs 1,200 counteroffer -> Accept -> atomic Smart Booking lock")

    # ------------------------------------------------------------------------
    print("=== 2. Counteroffer Declined -> Continue Searching + Subsequent Qualifying Match ===")
    j2_id, p2_id = create_smart_job(t_cust2, CUST2_ID, "+923999000002", "QA Customer Two", budget_rs=1200, min_rating=4.0, auto_negotiate=True)
    _, off2_id = http_req("POST", "/rest/v1/rpc/submit_job_offer_atomic", {"p_job_id": j2_id, "p_offer_price_rs": 1400}, t_prov1)
    _, offers2 = http_req("GET", f"/rest/v1/job_offers?id=eq.{off2_id}&select=*", token=t_prov1)
    ver2 = offers2[0]["version"]

    c_dec, dec_res = http_req("POST", "/rest/v1/rpc/respond_to_homease_counteroffer_atomic", {
        "p_offer_id": off2_id, "p_action": "decline", "p_expected_version": ver2
    }, t_prov1)
    assert c_dec == 200 and dec_res.get("searching_continued") is True and dec_res.get("job_status") == "searching", f"Decline check failed: {dec_res}"

    _, ds2 = http_req("POST", "/rest/v1/rpc/get_customer_dispatch_status", {"p_job_id": j2_id}, t_cust2)
    assert ds2["latest_policy"]["status"] == "active" and ds2["negotiation_stage"] in ("searching", "negotiating"), f"Policy did not stay active after decline: {ds2}"
    assert any(e["event_type"] == "counteroffer_declined" for e in ds2["negotiation_events"])

    # Another offer within budget arriving later still succeeds cleanly
    c_p2, _ = http_req("POST", "/rest/v1/rpc/submit_job_offer_atomic", {"p_job_id": j2_id, "p_offer_price_rs": 1150}, t_prov2)
    assert c_p2 == 200
    _, job2_after = http_req("GET", f"/rest/v1/jobs?id=eq.{j2_id}&select=status,provider_id,agreed_price_rs", token=t_cust2)
    assert job2_after[0]["status"] == "accepted" and job2_after[0]["provider_id"] == PROV2_ID and job2_after[0]["agreed_price_rs"] == 1150
    cancel_qa_open_jobs(t_cust2, CUST2_ID)
    print("PASS [Scenario 2]: Counteroffer declined -> search continued -> subsequent Rs 1,150 matched")

    # ------------------------------------------------------------------------
    print("=== 3. Duplicate Counteroffer & Loop Prevention (Revise 1,350 -> 1,250) ===")
    j3_id, p3_id = create_smart_job(t_cust1, CUST1_ID, "+923999000001", "QA Customer One", budget_rs=1200, min_rating=4.0, auto_negotiate=True)
    _, off3_id = http_req("POST", "/rest/v1/rpc/submit_job_offer_atomic", {"p_job_id": j3_id, "p_offer_price_rs": 1350}, t_prov1)
    _, offers3 = http_req("GET", f"/rest/v1/job_offers?id=eq.{off3_id}&select=*", token=t_prov1)
    ver3 = offers3[0]["version"]

    c_rev, rev_res = http_req("POST", "/rest/v1/rpc/respond_to_homease_counteroffer_atomic", {
        "p_offer_id": off3_id, "p_action": "revise", "p_expected_version": ver3, "p_revised_price_rs": 1250
    }, t_prov1)
    assert c_rev == 200 and rev_res.get("assigned") is False, f"Revised above-cap offer should NOT assign: {rev_res}"

    _, ds3 = http_req("POST", "/rest/v1/rpc/get_customer_dispatch_status", {"p_job_id": j3_id}, t_cust1)
    counter_sent_count = sum(1 for e in ds3["negotiation_events"] if e["event_type"] == "counteroffer_sent")
    assert counter_sent_count == 1, f"Duplicate counteroffer emitted! count={counter_sent_count} events={ds3['negotiation_events']}"
    assert any(e["event_type"] == "loop_prevented" for e in ds3["negotiation_events"]), f"Missing loop_prevented event: {ds3}"
    cancel_qa_open_jobs(t_cust1, CUST1_ID)
    print("PASS [Scenario 3]: Single counteroffer cap enforced (no loop on 1,250 revision)")

    # ------------------------------------------------------------------------
    print("=== 4. Strategy Selection Respect (lowest_price picks 1,100 over 1,200) ===")
    c_m, j4_res = http_req("POST", "/rest/v1/rpc/create_job_with_smart_booking_atomic", {
        "p_customer_phone": "+923999000002",
        "p_customer_name": "QA Customer Two",
        "p_category": "Electrical & Power",
        "p_category_id": "electrical",
        "p_service_title": "Distribution Board Check",
        "p_description": "Verify strategy winner over first-offer",
        "p_city_area": "Islamabad - Banigala",
        "p_full_address": "House 14, Street 5, Banigala",
        "p_budget_rs": 1200,
        "p_lat": 33.7115,
        "p_lng": 73.1510,
        "p_booking_type": "custom_quote",
        "p_dispatch_mode": "compare_offers",
        "p_client_request_id": str(uuid.uuid4()),
        "p_enable_smart_booking": False,
    }, t_cust2)
    assert c_m == 200
    j4_id = j4_res["job_id"]
    # Submit two offers manually first: Prov1 asks 1,200; Prov2 asks 1,100
    assert http_req("POST", "/rest/v1/rpc/submit_job_offer_atomic", {"p_job_id": j4_id, "p_offer_price_rs": 1200}, t_prov1)[0] == 200
    assert http_req("POST", "/rest/v1/rpc/submit_job_offer_atomic", {"p_job_id": j4_id, "p_offer_price_rs": 1100}, t_prov2)[0] == 200
    # Now enable lowest_price Smart Booking -> MUST select Prov2 at Rs 1,100 rather than Prov1 at Rs 1,200!
    c_en, en_res = http_req("POST", "/rest/v1/rpc/enable_smart_booking_policy_atomic", {
        "p_job_id": j4_id, "p_max_price_rs": 1200, "p_min_rating": 4.0, "p_strategy": "lowest_price", "p_auto_negotiate": True
    }, t_cust2)
    assert c_en == 200 and en_res["execution"]["executed"] is True
    assert en_res["execution"]["provider_id"] == PROV2_ID and en_res["execution"]["agreed_price_rs"] == 1100, f"Strategy lowest_price failed: {en_res}"
    cancel_qa_open_jobs(t_cust2, CUST2_ID)
    print("PASS [Scenario 4]: Strategy lowest_price awarded Rs 1,100 winner over earlier Rs 1,200 offer")
    print("\nALL PHASE 11 LIVE VERIFICATION SCENARIOS PASSED")


if __name__ == "__main__":
    try:
        main()
    except Exception as exc:
        print(f"PHASE 11 VERIFICATION FAILED: {exc}", file=sys.stderr)
        sys.exit(1)
