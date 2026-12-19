import { serve } from "https://deno.land/std@0.168.0/http/server.ts"

const corsHeaders = {
  "Access-Control-Allow-Origin": "*",
  "Access-Control-Allow-Headers": "authorization, x-client-info, apikey, content-type",
}

// Phase 1 consolidated service verticals
const VERTICALS = [
  "Plumbing & Water",
  "Electrical & Power",
  "AC & Climate",
  "Appliance Repair",
] as const

const ALLOWED_BOOKING_TYPES = ["instant", "diagnostic", "custom_quote"] as const

serve(async (req) => {
  if (req.method === "OPTIONS") {
    return new Response("ok", { headers: corsHeaders })
  }

  try {
    const { description } = await req.json()
    if (typeof description !== "string" || description.trim().length === 0) {
      return new Response(
        JSON.stringify({ success: false, error: "Description cannot be empty" }),
        { headers: { ...corsHeaders, "Content-Type": "application/json" }, status: 400 },
      )
    }

    const GEMINI_API_KEY = Deno.env.get("GEMINI_API_KEY")
    if (!GEMINI_API_KEY) throw new Error("Missing GEMINI_API_KEY")

    const prompt = `You are a classifier for HomEase, a home services app with exactly 4 active verticals:
1. "Plumbing & Water" (leaking taps/pipes, drains, geysers, water motors/tanks, flush/bathroom fittings)
2. "Electrical & Power" (fans, switches, wiring, breakers, short circuits, UPS/battery/inverter power)
3. "AC & Climate" (split/window AC servicing, gas refill, AC cooling, AC PCB, air conditioning, heaters/climate)
4. "Appliance Repair" (refrigerator, freezer, washing machine, microwave, oven, water dispenser, kitchen appliances)

Given a customer's problem description, respond with ONLY a JSON object and no other text:
{"category": "<one of: ${VERTICALS.join(", ")} | Unsupported>", "service_note": "<short 5-10 word summary>", "booking_type": "<one of: instant | diagnostic | custom_quote>", "confidence": "<high|medium|low>"}

Booking type rules:
- "instant": standard predictable service with known pricing (e.g. AC general service, standard fan/tap swap)
- "diagnostic": issue needs technician inspection before repair quote (e.g. fridge not cooling, unknown electrical fault, AC not cooling)
- "custom_quote": multi-step or variable-scope repair requiring quotes/bidding

Customer description: "${description.trim()}"`

    const response = await fetch(
      `https://generativelanguage.googleapis.com/v1beta/models/gemini-2.5-flash:generateContent?key=${GEMINI_API_KEY}`,
      {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({
          contents: [{ parts: [{ text: prompt }] }],
        }),
      },
    )

    const data = await response.json()
    const rawText = data.candidates?.[0]?.content?.parts?.[0]?.text ?? "{}"
    const cleaned = rawText.replace(/```json|```/g, "").trim()
    const parsed = JSON.parse(cleaned)

    if (!VERTICALS.includes(parsed.category)) {
      return new Response(
        JSON.stringify({
          success: false,
          error: "This request does not match our 4 active verticals (Plumbing & Water, Electrical & Power, AC & Climate, Appliance Repair).",
        }),
        { headers: { ...corsHeaders, "Content-Type": "application/json" }, status: 200 },
      )
    }

    const bookingType = ALLOWED_BOOKING_TYPES.includes(parsed.booking_type)
      ? parsed.booking_type
      : "custom_quote"

    const categoryIdMap: Record<string, string> = {
      "Plumbing & Water": "plumbing",
      "Electrical & Power": "electrical",
      "AC & Climate": "ac_repair",
      "Appliance Repair": "appliance_repair",
    }

    return new Response(
      JSON.stringify({
        success: true,
        category: parsed.category,
        category_id: categoryIdMap[parsed.category],
        service_note: parsed.service_note ?? "",
        booking_type: bookingType,
        confidence: parsed.confidence ?? "medium",
      }),
      { headers: { ...corsHeaders, "Content-Type": "application/json" }, status: 200 },
    )
  } catch (error) {
    const message = error instanceof Error ? error.message : String(error)
    return new Response(
      JSON.stringify({ success: false, error: message }),
      { headers: { ...corsHeaders, "Content-Type": "application/json" }, status: 400 },
    )
  }
})
