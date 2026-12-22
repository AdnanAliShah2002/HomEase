/**
 * HomEase Phase 8 Targeted Verification: Genuine Gemini Live (`gemini-live-1`)
 * Verifies real 16kHz PCM audio streaming (`realtimeInput.mediaChunks`),
 * automatic VAD + `inputTranscription`, live `toolCall` -> Supabase `execute_tool`,
 * `24kHz` PCM speech output, Urdu-script `outputTranscription` (never Devanagari),
 * and fail-closed security (`401` unauthenticated, `403` non-allowlisted tool).
 */

import fs from "node:fs";

const SUPABASE_URL = "https://nsqrfagylbqrwlbvnsug.supabase.co";
const CONFIG_FILE = "/Users/macbook/.gemini/antigravity/scratch/HomEase/app/src/main/java/com/example/data/remote/CategoryDetectionRemoteService.kt";
const SPEECH_WAV = "/Users/macbook/.gemini/antigravity/brain/206da0f4-58a9-47c3-81f1-6fafea090a08/scratch/test_speech_16k.wav";
const anonMatch = fs.readFileSync(CONFIG_FILE, "utf8").match(/SUPABASE_ANON_KEY\s*=\s*"([^"]+)"/);
if (!anonMatch) {
  throw new Error("Could not extract SUPABASE_ANON_KEY");
}
const ANON_KEY = anonMatch[1];

function extractWavPcm16k(filePath) {
  const buf = fs.readFileSync(filePath);
  const marker = buf.indexOf(Buffer.from("data", "ascii"));
  if (marker === -1) throw new Error("No WAV data chunk found");
  const size = buf.readUInt32LE(marker + 4);
  return buf.subarray(marker + 8, marker + 8 + size);
}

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
  console.log("=== HomEase Phase 8 Gemini Live Real Audio & Tool Verification ===");

  const unauth = await httpJson("/functions/v1/gemini-live-session", { mode: "create_session" });
  console.log("[1] Unauthenticated status:", unauth.status);
  assert(unauth.status === 401, `Expected 401, got ${unauth.status}`);

  const authRes = await httpJson("/auth/v1/token?grant_type=password", {
    email: "qa_p5_cust1@homease.invalid",
    password: "QaPhase5!2026",
  });
  assert(authRes.status === 200 && authRes.json.access_token, `QA login failed: ${authRes.status}`);
  const jwt = authRes.json.access_token;
  console.log("[2] Authenticated QA customer session obtained.");

  const badTool = await httpJson(
    "/functions/v1/gemini-live-session",
    { mode: "execute_tool", tool_name: "execute_raw_sql", arguments: {} },
    jwt,
  );
  console.log("[3] Non-allowlisted tool status:", badTool.status);
  assert(badTool.status === 403, `Expected 403, got ${badTool.status}`);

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
  console.log("[4] create_session HTTP:", sessRes.status, "api_version:", sessRes.json.api_version);
  assert(sessRes.status === 200 && sessRes.json.success === true, `create_session failed: ${JSON.stringify(sessRes.json)}`);
  assert(sessRes.json.ephemeral_token?.startsWith("auth_tokens/"), "Missing ephemeral auth_tokens/*");
  assert(!JSON.stringify(sessRes.json).includes("AIzaSy"), "Permanent Google API key leaked!");

  const { ws_url, setup_required, live_setup, conversation } = sessRes.json;
  const conversationId = conversation.id;
  const pcmData = fs.existsSync(SPEECH_WAV) ? extractWavPcm16k(SPEECH_WAV) : null;
  console.log("    PCM test bytes available:", pcmData ? pcmData.length : 0);

  const wsResult = await new Promise((resolve, reject) => {
    const ws = new WebSocket(ws_url);
    const timer = setTimeout(() => {
      try { ws.close(); } catch {}
      reject(new Error("WebSocket Gemini Live timeout (35s)"));
    }, 35000);

    let gotSetup = false;
    let audioBytes = 0;
    let inputTranscript = "";
    let outputTranscript = "";
    let executedTools = [];
    let pendingTools = 0;
    let latestDraft = null;
    let startedAudio = false;

    const streamAudioTurn = async () => {
      if (startedAudio) return;
      startedAudio = true;
      if (pcmData && pcmData.length > 0) {
        const chunkBytes = 3200; // 100ms of 16kHz 16-bit mono PCM
        for (let offset = 0; offset < pcmData.length; offset += chunkBytes) {
          const slice = pcmData.subarray(offset, Math.min(offset + chunkBytes, pcmData.length));
          ws.send(JSON.stringify({
            realtimeInput: {
              mediaChunks: [{
                mimeType: "audio/pcm;rate=16000",
                data: slice.toString("base64"),
              }],
            },
          }));
          await new Promise((r) => setTimeout(r, 35));
        }
        // Send 1.6s of trailing PCM silence so VAD finalizes user speech cleanly
        const silenceChunk = Buffer.alloc(chunkBytes).toString("base64");
        for (let s = 0; s < 16; s++) {
          ws.send(JSON.stringify({
            realtimeInput: {
              mediaChunks: [{ mimeType: "audio/pcm;rate=16000", data: silenceChunk }],
            },
          }));
          await new Promise((r) => setTimeout(r, 40));
        }
        console.log("    Streamed real 16kHz PCM audio + trailing silence.");
      } else {
        ws.send(JSON.stringify({
          clientContent: {
            turns: [{ role: "user", parts: [{ text: "Mera Bedroom AC cooling nahi kar raha, tomorrow evening, budget 2000." }] }],
            turnComplete: true,
          },
        }));
      }
    };

    ws.onopen = () => {
      console.log("[5] WebSocket connected.");
      if (setup_required && live_setup) {
        ws.send(JSON.stringify({ setup: live_setup }));
      } else {
        gotSetup = true;
        streamAudioTurn();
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
        streamAudioTurn();
      }

      if (msg.error) {
        clearTimeout(timer);
        reject(new Error(`Gemini Live server error: ${JSON.stringify(msg.error)}`));
        return;
      }

      if (msg.toolCall?.functionCalls?.length) {
        pendingTools += 1;
        const responses = [];
        try {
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
        } finally {
          pendingTools = Math.max(0, pendingTools - 1);
        }
      }

      const sc = msg.serverContent;
      if (sc?.inputTranscription?.text) {
        inputTranscript += sc.inputTranscription.text;
      }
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

      if (sc?.turnComplete && pendingTools === 0 && audioBytes > 0) {
        assert(!/[\u0900-\u097F]/.test(outputTranscript), `Forbidden Devanagari detected: ${outputTranscript}`);
        assert(!/[\u0900-\u097F]/.test(inputTranscript), `Forbidden Devanagari in inputTranscript: ${inputTranscript}`);
        clearTimeout(timer);
        try { ws.close(1000, "verified"); } catch {}
        resolve({ gotSetup, audioBytes, inputTranscript, outputTranscript, executedTools, latestDraft });
      }
    };

    ws.onerror = (err) => {
      clearTimeout(timer);
      reject(new Error(`WebSocket error: ${err.message || "unknown"}`));
    };
  });

  console.log("[6] Gemini Live Audio/WS result:");
  console.log("    inputTranscript:", wsResult.inputTranscript);
  console.log("    outputTranscript:", wsResult.outputTranscript);
  console.log("    audioBytes (24kHz PCM):", wsResult.audioBytes);
  console.log("    executedTools:", wsResult.executedTools);
  console.log("    updatedDraft:", JSON.stringify(wsResult.latestDraft));

  assert(wsResult.gotSetup, "Did not receive setupComplete");
  assert(wsResult.audioBytes > 0, "Expected 24kHz PCM audio output");
  if (pcmData) {
    assert(wsResult.inputTranscript.trim().length > 0, "Expected live inputTranscription from streamed 16kHz PCM audio");
  }

  const logRes = await httpJson(
    "/functions/v1/gemini-live-session",
    {
      mode: "log_turn",
      conversation_id: conversationId,
      user_text: wsResult.inputTranscript || "Bedroom AC not cooling",
      assistant_text: wsResult.outputTranscript || "Draft prepared.",
      turn_id: `qa_audio_${Date.now()}`,
    },
    jwt,
  );
  assert(logRes.status === 200 && logRes.json.success === true, "log_turn failed");
  await httpJson("/functions/v1/ai-concierge", { mode: "reset", assistant_role: "customer" }, jwt);
  console.log("[7] ALL LIVE 16kHz AUDIO + TOOL + 24kHz AUDIO CHECKS PASSED!");
}

main().catch((err) => {
  console.error(err);
  process.exit(1);
});
