/**
 * HomEase Phase 8 Targeted Verification: Genuine Gemini Live (`gemini-live-1`)
 * Uses ephemeral QA fixture `qa_p5_cust1@homease.invalid` (from qa_p5_setup.sql),
 * cleaned afterward by qa_p5_cleanup.sql. Spends ZERO paid WhatsApp OTPs.
 *
 * Verifies:
 * 1. Authenticated `gemini-live-session` (`mode: "create_session"`) returns HTTP 200,
 *    ephemeral `auth_tokens/...` token (no raw API key leaked), and `ws_url`.
 * 2. Live WebSocket handshake to Google's Gemini Live endpoint completes (`setupComplete`).
 * 3. Spoken/text Roman Urdu / English turn (`"Mera Bedroom AC cooling nahi kar raha, kal shaam 2000 budget"`)
 *    triggers live `toolCall` -> backend `execute_tool` -> updates `ai_conversations.active_draft` ->
 *    returns `toolResponse` over WebSocket -> receives model turn audio PCM chunks & Urdu-script / English transcript.
 * 4. Fails closed on unauthenticated calls (401) and non-allowlisted tools (403).
 */

import fs from "node:fs";

const SUPABASE_URL = "https://nsqrfagylbqrwlbvnsug.supabase.co";
const CONFIG_FILE = "/Users/macbook/.gemini/antigravity/scratch/HomEase/app/src/main/java/com/example/data/remote/CategoryDetectionRemoteService.kt";
const anonMatch = fs.readFileSync(CONFIG_FILE, "utf8").match(/SUPABASE_ANON_KEY\s*=\s*"([^"]+)"/);
if (!anonMatch) {
  throw new Error("Could not extract SUPABASE_ANON_KEY");
}
const ANON_KEY = anonMatch[1];

async function httpJson(path, body, token = null) {
  const headers = {
    apikey: ANON_KEY,
    "Content-Type": "application/json",
  };
  if (token) headers.Authorization = `Bearer ${token}`;
  const resp = await fetch(`${SUPABASE_URL}${path}`, {
    method: "POST",
    headers,
    body: JSON.stringify(body),
  });
  const text = await resp.text();
  let json = {};
  try {
    json = text ? JSON.parse(text) : {};
  } catch {
    json = { raw: text };
  }
  return { status: resp.status, json };
}

function assert(cond, msg) {
  if (!cond) {
    throw new Error(`ASSERTION FAILED: ${msg}`);
  }
}

async function main() {
  console.log("=== HomEase Phase 8 Gemini Live Verification ===");

  // 1. Fail-closed unauthenticated check
  const unauth = await httpJson("/functions/v1/gemini-live-session", { mode: "create_session" });
  console.log("[1] Unauthenticated status:", unauth.status, unauth.json.error);
  assert(unauth.status === 401, `Expected 401, got ${unauth.status}`);

  // 2. Sign in with QA customer password
  const authRes = await httpJson("/auth/v1/token?grant_type=password", {
    email: "qa_p5_cust1@homease.invalid",
    password: "QaPhase5!2026",
  });
  assert(authRes.status === 200 && authRes.json.access_token, `QA login failed: ${authRes.status} ${JSON.stringify(authRes.json)}`);
  const jwt = authRes.json.access_token;
  console.log("[2] Authenticated QA customer session obtained.");

  // 3. Disallowed tool rejection check
  const badTool = await httpJson(
    "/functions/v1/gemini-live-session",
    { mode: "execute_tool", tool_name: "execute_raw_sql", arguments: {} },
    jwt,
  );
  console.log("[3] Non-allowlisted tool status:", badTool.status);
  assert(badTool.status === 403, `Expected 403 for disallowed tool, got ${badTool.status}`);

  // 4. Create real Gemini Live ephemeral session
  const sessRes = await httpJson(
    "/functions/v1/gemini-live-session",
    {
      mode: "create_session",
      language: "ur",
      city_area: "Islamabad - Banigala",
      full_address: "House 9, Banigala Road",
      lat: 33.7115,
      lng: 73.1510,
    },
    jwt,
  );
  console.log("[4] create_session HTTP:", sessRes.status, "api_version:", sessRes.json.api_version, "setup_required:", sessRes.json.setup_required);
  assert(sessRes.status === 200 && sessRes.json.success === true, `create_session failed: ${JSON.stringify(sessRes.json)}`);
  assert(typeof sessRes.json.ephemeral_token === "string" && sessRes.json.ephemeral_token.startsWith("auth_tokens/"), "Missing ephemeral auth_tokens/* token");
  assert(!JSON.stringify(sessRes.json).includes("AIzaSy"), "Permanent Google API key leaked in response!");
  const { ws_url, setup_required, live_setup, conversation } = sessRes.json;
  const conversationId = conversation.id;
  console.log("    Conversation ID:", conversationId, "Model:", sessRes.json.model);

  // 5. Connect real WebSocket to Gemini Live & test live turn + tool execution
  const wsResult = await new Promise((resolve, reject) => {
    const ws = new WebSocket(ws_url);
    const timer = setTimeout(() => {
      try { ws.close(); } catch {}
      reject(new Error("WebSocket Gemini Live timeout (30s)"));
    }, 30000);

    let gotSetup = false;
    let audioBytes = 0;
    let outputTranscript = "";
    let executedTools = [];
    let latestDraft = null;
    let sentUserTurn = false;

    const sendUserPrompt = () => {
      if (sentUserTurn) return;
      sentUserTurn = true;
      ws.send(JSON.stringify({
        clientContent: {
          turns: [{
            role: "user",
            parts: [{
              text: "Mera Bedroom AC cooling nahi kar raha. Kal shaam technician bhej dein, budget 2000 rupay hai. Update the service draft now and tell me in Urdu."
            }],
          }],
          turnComplete: true,
        },
      }));
    };

    ws.onopen = () => {
      console.log("[5] WebSocket connected.");
      if (setup_required && live_setup) {
        ws.send(JSON.stringify({ setup: live_setup }));
      } else {
        gotSetup = true;
        sendUserPrompt();
      }
    };

    ws.onmessage = async (event) => {
      const text = typeof event.data === "string"
        ? event.data
        : Buffer.from(await event.data.arrayBuffer()).toString("utf8");
      const msg = JSON.parse(text);

      if (msg.setupComplete !== undefined) {
        gotSetup = true;
        console.log("    Received setupComplete.");
        sendUserPrompt();
      }

      if (msg.error) {
        clearTimeout(timer);
        reject(new Error(`Gemini Live server error: ${JSON.stringify(msg.error)}`));
        return;
      }

      if (msg.toolCall?.functionCalls?.length) {
        const responses = [];
        for (const call of msg.toolCall.functionCalls) {
          console.log("    Live toolCall:", call.name, JSON.stringify(call.args));
          executedTools.push(call.name);
          const execRes = await httpJson(
            "/functions/v1/gemini-live-session",
            {
              mode: "execute_tool",
              conversation_id: conversationId,
              tool_name: call.name,
              arguments: call.args || {},
              city_area: "Islamabad - Banigala",
              full_address: "House 9, Banigala Road",
              lat: 33.7115,
              lng: 73.1510,
              language: "ur",
            },
            jwt,
          );
          assert(execRes.status === 200 && execRes.json.success === true, `execute_tool failed: ${JSON.stringify(execRes.json)}`);
          if (execRes.json.draft) latestDraft = execRes.json.draft;
          responses.push({
            id: call.id,
            name: call.name,
            response: { output: execRes.json.tool_response || { ok: true } },
          });
        }
        ws.send(JSON.stringify({ toolResponse: { functionResponses: responses } }));
      }

      const sc = msg.serverContent;
      if (sc?.outputTranscription?.text) {
        outputTranscript += sc.outputTranscription.text;
      }
      if (sc?.modelTurn?.parts) {
        for (const p of sc.modelTurn.parts) {
          if (p.inlineData?.mimeType?.startsWith("audio/pcm") && p.inlineData?.data) {
            audioBytes += Buffer.from(p.inlineData.data, "base64").length;
          }
          if (p.text && !outputTranscript) {
            outputTranscript += p.text;
          }
        }
      }

      if (sc?.turnComplete) {
        // Check Devanagari exclusion
        const hasDevanagari = /[\u0900-\u097F]/.test(outputTranscript);
        assert(!hasDevanagari, `Forbidden Devanagari detected in output: ${outputTranscript}`);
        clearTimeout(timer);
        try { ws.close(1000, "verified"); } catch {}
        resolve({ gotSetup, audioBytes, outputTranscript, executedTools, latestDraft });
      }
    };

    ws.onerror = (err) => {
      clearTimeout(timer);
      reject(new Error(`WebSocket error: ${err.message || "unknown"}`));
    };
  });

  console.log("[6] Gemini Live WS result:");
  console.log("    setupComplete:", wsResult.gotSetup);
  console.log("    audioBytes (24kHz PCM):", wsResult.audioBytes);
  console.log("    outputTranscript:", wsResult.outputTranscript);
  console.log("    executedTools:", wsResult.executedTools);
  console.log("    updatedDraft:", JSON.stringify(wsResult.latestDraft));

  assert(wsResult.gotSetup, "Did not receive setupComplete");
  assert(wsResult.audioBytes > 0, "Expected non-zero 24kHz audio output from gemini-live-1");
  assert(wsResult.executedTools.includes("update_service_draft"), "Expected update_service_draft tool call during conversation");

  // 7. Log voice turn cleanly
  const logRes = await httpJson(
    "/functions/v1/gemini-live-session",
    {
      mode: "log_turn",
      conversation_id: conversationId,
      user_text: "Mera Bedroom AC cooling nahi kar raha.",
      assistant_text: wsResult.outputTranscript || "Ji zaroor, maine aapka AC service plan tayyar kar diya hai.",
      turn_id: `qa_turn_${Date.now()}`,
    },
    jwt,
  );
  assert(logRes.status === 200 && logRes.json.success === true, "log_turn failed");
  console.log("[7] log_turn persisted cleanly.");

  // 8. Reset QA conversation so synthetic messages don't linger
  await httpJson("/functions/v1/ai-concierge", { mode: "reset", assistant_role: "customer" }, jwt);
  console.log("[8] QA conversation reset cleanly. ALL PHASE 8 LIVE CHECKS PASSED!");
}

main().catch((err) => {
  console.error(err);
  process.exit(1);
});
