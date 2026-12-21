"""HomEase Phase 5.3 Adversarial Live Verification Suite.

Reproducible HTTP + concurrency verification against live Supabase
(`nsqrfagylbqrwlbvnsug`) using isolated ephemeral `qa_p5_*` accounts
seeded by `qa_p5_setup.sql` and cleaned up by `qa_p5_cleanup.sql`.
Spends zero paid WhatsApp OTPs.
"""

import concurrent.futures
import json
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
PROV_SUSP_ID = "22222222-2222-4222-8222-222222220006"


def http_req(method, path, body=None, token=None, extra_headers=None):
    headers = {"apikey": ANON_KEY, "Content-Type": "application/json"}
    if token:
        headers["Authorization"] = f"Bearer {token}"
    if extra_headers:
        headers.update(extra_headers)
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


def sign_in_full(email, pw):
    code, res = http_req("POST", "/auth/v1/token?grant_type=password", {"email": email, "password": pw})
    assert code == 200 and "access_token" in res and "refresh_token" in res, f"Auth failed for {email}: {code} {res}"
    return res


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
            {"status": "cancelled", "cancellation_reason": "qa_p53_reset"},
            token,
        )


def main():
    print("=== 0. Session Auth, Refresh Rotation, Invalid JWT Rejection ===")
    s_cust1 = sign_in_full("qa_p5_cust1@homease.invalid", "QaPhase5!2026")
    s_cust2 = sign_in_full("qa_p5_cust2@homease.invalid", "QaPhase5!2026")
    s_prov1 = sign_in_full("qa_p5_prov1@homease.invalid", "QaPhase5!2026")
    s_prov2 = sign_in_full("qa_p5_prov2@homease.invalid", "QaPhase5!2026")
    s_susp = sign_in_full("qa_p5_prov_susp@homease.invalid", "QaPhase5!2026")

    for fn, payload in [
        ("/functions/v1/ai-concierge", {"mode": "history", "assistant_role": "customer"}),
        ("/functions/v1/detect-category", {"description": "Tap is leaking"}),
        ("/functions/v1/generate-agora-token", {"job_id": str(uuid.uuid4())}),
    ]:
        code, _ = http_req("POST", fn, payload, token="invalid.expired.jwt")
        assert code == 401, f"{fn} accepted invalid JWT: {code}"

    c_ref, refreshed = http_req("POST", "/auth/v1/token?grant_type=refresh_token", {"refresh_token": s_cust1["refresh_token"]})
    assert c_ref == 200 and refreshed.get("user", {}).get("id") == CUST1_ID
    t_cust1 = refreshed["access_token"]
    t_cust2 = s_cust2["access_token"]
    t_prov1 = s_prov1["access_token"]
    t_prov2 = s_prov2["access_token"]
    t_susp = s_susp["access_token"]

    cancel_qa_open_jobs(t_cust1, CUST1_ID)
    cancel_qa_open_jobs(t_cust2, CUST2_ID)

    assert http_req("POST", "/rest/v1/rpc/update_provider_presence", {"p_is_online": True, "p_lat": 33.7250, "p_lng": 73.1580, "p_availability_window": "all_day"}, t_prov1)[0] == 200
    assert http_req("POST", "/rest/v1/rpc/update_provider_presence", {"p_is_online": True, "p_lat": 33.7320, "p_lng": 73.1650, "p_availability_window": "all_day"}, t_prov2)[0] == 200
    print("PASS [Auth & Edge Security]: invalid JWT rejected (401); refresh_token preserves UUID")

    print("=== 1. Failed Policy Atomicity + Duplicate Booking Replay ===")
    req_uuid = str(uuid.uuid4())
    c_fail_sb, _ = http_req("POST", "/rest/v1/rpc/create_job_with_smart_booking_atomic", {
        "p_customer_phone": "+923999000001",
        "p_customer_name": "QA Customer One",
        "p_category": "Electrical & Power",
        "p_category_id": "electrical",
        "p_service_title": "Should Rollback",
        "p_description": "Invalid SB price test",
        "p_city_area": "Islamabad - Banigala",
        "p_full_address": "House 9, Banigala SECRET STREET 99",
        "p_budget_rs": 1500,
        "p_lat": 33.7115,
        "p_lng": 73.1510,
        "p_client_request_id": req_uuid,
        "p_enable_smart_booking": True,
        "p_sb_max_price_rs": 50,
    }, t_cust1)
    assert c_fail_sb >= 400
    _, orphan = http_req("GET", f"/rest/v1/jobs?customer_id=eq.{CUST1_ID}&client_request_id=eq.{req_uuid}&select=id", token=t_cust1)
    assert orphan == []

    def create_parallel(_):
        return http_req("POST", "/rest/v1/rpc/create_job_with_smart_booking_atomic", {
            "p_customer_phone": "+923999000001",
            "p_customer_name": "QA Customer One",
            "p_category": "Electrical & Power",
            "p_category_id": "electrical",
            "p_service_title": "Ceiling Fan Capacitor",
            "p_description": "Fan running slow",
            "p_city_area": "Islamabad - Banigala",
            "p_full_address": "House 9, Banigala SECRET STREET 99",
            "p_budget_rs": 1600,
            "p_lat": 33.7115,
            "p_lng": 73.1510,
            "p_booking_type": "custom_quote",
            "p_dispatch_mode": "compare_offers",
            "p_client_request_id": req_uuid,
            "p_enable_smart_booking": True,
            "p_sb_max_price_rs": 1600,
            "p_sb_min_rating": 4.5,
            "p_sb_strategy": "best_overall",
            "p_sb_max_wait_minutes": 30,
        }, t_cust1)

    with concurrent.futures.ThreadPoolExecutor(max_workers=4) as pool:
        dup_res = list(pool.map(create_parallel, range(4)))
    job_ids = {r[1]["job_id"] for r in dup_res if r[0] == 200 and isinstance(r[1], dict) and r[1].get("job_id")}
    assert len(job_ids) == 1, f"Concurrent creates produced !=1 job: {dup_res}"
    job1_id = next(iter(job_ids))
    assert http_req("POST", "/rest/v1/rpc/cancel_smart_booking_policy_atomic", {"p_job_id": job1_id, "p_reason": "qa_prep"}, t_cust1)[0] == 200
    print(f"PASS [Atomic Create & Idempotency]: 4 parallel replays -> 1 job ({job1_id})")

    print("=== 2. Strict Offer ID & Version Enforcement + Concurrent Initial Submission ===")
    assert http_req("POST", "/rest/v1/rpc/submit_job_offer_atomic", {"p_job_id": job1_id, "p_offer_price_rs": 1300}, t_susp)[0] >= 400

    # Concurrent initial submissions with omitted expected_offer_id / expected_version for SAME provider!
    # Strictly 1 MUST insert v1; the other 3 MUST be rejected cleanly!
    def parallel_initial_bid(idx):
        return http_req("POST", "/rest/v1/rpc/submit_job_offer_atomic", {
            "p_job_id": job1_id,
            "p_offer_price_rs": 1500 + idx * 10,
            "p_offer_note": f"Concurrent init {idx}",
        }, t_prov1)

    with concurrent.futures.ThreadPoolExecutor(max_workers=4) as pool:
        init_res = list(pool.map(parallel_initial_bid, range(4)))
    init_ok = [r for r in init_res if r[0] == 200 and isinstance(r[1], str)]
    init_err = [r for r in init_res if r[0] >= 400]
    assert len(init_ok) == 1 and len(init_err) == 3, f"Concurrent initial offers did not serialize to 1 win + 3 rejects: {init_res}"
    o1_id = init_ok[0][1]

    # Omitted p_expected_version and/or omitted p_expected_offer_id on EXISTING offer MUST FAIL!
    c_omit_both, _ = http_req("POST", "/rest/v1/rpc/submit_job_offer_atomic", {"p_job_id": job1_id, "p_offer_price_rs": 1450}, t_prov1)
    assert c_omit_both >= 400, f"Omitted both offer_id & version succeeded: {c_omit_both}"

    c_omit_ver, _ = http_req("POST", "/rest/v1/rpc/submit_job_offer_atomic", {
        "p_job_id": job1_id, "p_offer_price_rs": 1450, "p_expected_offer_id": o1_id
    }, t_prov1)
    assert c_omit_ver >= 400, f"Omitted p_expected_version with offer_id succeeded: {c_omit_ver}"

    c_omit_id, _ = http_req("POST", "/rest/v1/rpc/submit_job_offer_atomic", {
        "p_job_id": job1_id, "p_offer_price_rs": 1450, "p_expected_version": 1
    }, t_prov1)
    assert c_omit_id >= 400, f"Omitted p_expected_offer_id with version succeeded: {c_omit_id}"

    c_wd_omit, _ = http_req("POST", "/rest/v1/rpc/withdraw_job_offer_atomic", {"p_offer_id": o1_id}, t_prov1)
    assert c_wd_omit >= 400, f"Withdraw omitting p_expected_version succeeded: {c_wd_omit}"

    # Proper revision with BOTH expected_offer_id & expected_version succeeds (v1 -> v2)
    c_rev_ok, _ = http_req("POST", "/rest/v1/rpc/submit_job_offer_atomic", {
        "p_job_id": job1_id, "p_offer_price_rs": 1400, "p_expected_offer_id": o1_id, "p_expected_version": 1
    }, t_prov1)
    assert c_rev_ok == 200

    # Stale v1 revision & withdrawal still rejected
    assert http_req("POST", "/rest/v1/rpc/submit_job_offer_atomic", {
        "p_job_id": job1_id, "p_offer_price_rs": 1350, "p_expected_offer_id": o1_id, "p_expected_version": 1
    }, t_prov1)[0] >= 400
    assert http_req("POST", "/rest/v1/rpc/withdraw_job_offer_atomic", {"p_offer_id": o1_id, "p_expected_version": 1}, t_prov1)[0] >= 400

    # Concurrent acceptance race (o1 vs o2) -> 1 winner
    c_o2, o2_id = http_req("POST", "/rest/v1/rpc/submit_job_offer_atomic", {"p_job_id": job1_id, "p_offer_price_rs": 1450}, t_prov2)
    assert c_o2 == 200
    assert http_req("POST", "/rest/v1/rpc/accept_job_offer_atomic", {
        "p_job_id": job1_id, "p_offer_id": o1_id, "p_agreed_price_rs": 1400, "p_expected_version": 2
    }, t_cust2)[0] >= 400

    def race_accept(args):
        off_id, price, ver = args
        return http_req("POST", "/rest/v1/rpc/accept_job_offer_atomic", {
            "p_job_id": job1_id, "p_offer_id": off_id, "p_agreed_price_rs": price, "p_expected_version": ver
        }, t_cust1)

    with concurrent.futures.ThreadPoolExecutor(max_workers=2) as pool:
        acc_res = list(pool.map(race_accept, [(o1_id, 1400, 2), (o2_id, 1450, 1)]))
    assert len([r for r in acc_res if r[0] == 200 and r[1] is True]) == 1
    assert len([r for r in acc_res if (r[0] >= 400) or (r[0] == 200 and r[1] is False)]) == 1
    print("PASS [Strict Offer Enforcement]: concurrent initial bids (1 win / 3 reject), omitted ID/version blocked, accept race serialized")

    print("=== 3. Simultaneous AI Confirmation Race & Cross-Role Isolation ===")
    cancel_qa_open_jobs(t_cust1, CUST1_ID)
    http_req("POST", "/functions/v1/ai-concierge", {"mode": "reset", "assistant_role": "customer"}, t_cust1)
    turn_key = f"qa-p53-turn-{uuid.uuid4()}"
    c_turn, turn = http_req("POST", "/functions/v1/ai-concierge", {
        "mode": "turn",
        "assistant_role": "customer",
        "language": "en",
        "city_area": "Islamabad - Banigala",
        "full_address": "House 9, Banigala SECRET STREET 99",
        "lat": 33.7115,
        "lng": 73.1510,
        "idempotency_key": turn_key,
        "message": "Book a plumber for my leaking kitchen sink pipe for tomorrow morning, budget Rs 1800, prepare the booking confirmation now.",
    }, t_cust1)
    assert c_turn == 200 and turn.get("success") is True
    conf = turn.get("pending_confirmation")
    if not (conf and conf.get("id")):
        c_turn2, turn2 = http_req("POST", "/functions/v1/ai-concierge", {
            "mode": "turn",
            "assistant_role": "customer",
            "conversation_id": turn["conversation"]["id"],
            "language": "en",
            "city_area": "Islamabad - Banigala",
            "full_address": "House 9, Banigala SECRET STREET 99",
            "lat": 33.7115,
            "lng": 73.1510,
            "idempotency_key": f"{turn_key}-2",
            "message": "Tomorrow morning please, prepare the confirmation card.",
        }, t_cust1)
        assert c_turn2 == 200 and turn2.get("success") is True
        conf = turn2.get("pending_confirmation")
    assert conf and conf.get("id"), f"Expected confirmation card, got: {turn}"

    assert http_req("POST", "/functions/v1/ai-concierge", {
        "mode": "confirm", "assistant_role": "customer", "confirmation_id": conf["id"], "payload_hash": conf["payload_hash"]
    }, t_cust2)[0] == 403
    assert http_req("POST", "/functions/v1/ai-concierge", {
        "mode": "confirm", "assistant_role": "provider", "confirmation_id": conf["id"], "payload_hash": conf["payload_hash"]
    }, t_cust1)[0] == 403

    def race_confirm(i):
        return http_req("POST", "/functions/v1/ai-concierge", {
            "mode": "confirm",
            "assistant_role": "customer",
            "confirmation_id": conf["id"],
            "payload_hash": conf["payload_hash"],
            "idempotency_key": f"qa-p53-c-{i}-{conf['id']}",
        }, t_cust1)

    with concurrent.futures.ThreadPoolExecutor(max_workers=4) as pool:
        c_res = list(pool.map(race_confirm, range(4)))
    fresh_wins = [r for r in c_res if r[0] == 200 and isinstance(r[1], dict) and r[1].get("success") and not r[1].get("idempotent_replay")]
    safe_dups = [r for r in c_res if (r[0] == 409) or (r[0] == 200 and isinstance(r[1], dict) and r[1].get("idempotent_replay") is True)]
    assert len(fresh_wins) == 1 and len(safe_dups) == 3, f"AI confirm race failed: {c_res}"
    _, jobs_db = http_req("GET", f"/rest/v1/jobs?customer_id=eq.{CUST1_ID}&client_request_id=eq.{conf['id']}&select=id", token=t_cust1)
    assert len(jobs_db) == 1
    print(f"PASS [AI Confirmation Concurrency]: 4 parallel calls -> 1 fresh exec, 3 blocked/replayed, 1 DB job ({jobs_db[0]['id']})")

    print("=== 4. Zero-Spend OTP Validation ===")
    assert http_req("POST", "/functions/v1/send-otp", {"phone": "123"})[0] in (400, 422)
    assert http_req("POST", "/functions/v1/verify-otp", {"phone": "+923999000001", "code": "000000"})[0] in (400, 404, 422)
    print("PASS [Zero-Spend OTP Fail-Closed]")

    print("\nALL_PHASE5_3_ADVERSARIAL_HTTP_TESTS_PASSED")


if __name__ == "__main__":
    main()
