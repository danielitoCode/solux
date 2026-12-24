// Supabase Edge Function: notificaciones WhatsApp vía CallMeBot.
// Deploy: supabase functions deploy notify-whatsapp --no-verify-jwt
// Secrets obligatorios: CALLMEBOT_PHONE, CALLMEBOT_APIKEY, NOTIFY_WEBHOOK_SECRET.
// Entrada exclusiva: Database Webhook autenticado por HMAC-SHA256 y timestamp.

import "jsr:@supabase/functions-js/edge-runtime.d.ts";

const CALLMEBOT_URL = "https://api.callmebot.com/whatsapp.php";
const MAX_FIELD_LENGTH = 240;

type NotifyType = "reservation" | "ticket" | "contact" | "catalog";

interface NotifyBody {
  type: NotifyType;
  payload: Record<string, unknown>;
}

const TABLE_TO_TYPE: Record<string, NotifyType> = {
  reservations: "reservation",
  support_tickets: "ticket",
  contact_messages: "contact",
  catalog_items: "catalog",
};

function json(status: number, body: unknown) {
  return new Response(JSON.stringify(body), {
    status,
    headers: { "Content-Type": "application/json", "Cache-Control": "no-store" },
  });
}

function field(value: unknown, fallback = "—"): string {
  if (value == null || value === "") return fallback;
  return String(value).replace(/[\r\n\t]+/g, " ").slice(0, MAX_FIELD_LENGTH);
}

function normalizeBody(raw: Record<string, unknown>): NotifyBody | null {
  const table = typeof raw.table === "string" ? raw.table : "";
  const event = typeof raw.type === "string" ? raw.type.toUpperCase() : "";
  const record = raw.record;
  if (event !== "INSERT" || !record || typeof record !== "object" || Array.isArray(record)) return null;
  const type = TABLE_TO_TYPE[table];
  return type ? { type, payload: record as Record<string, unknown> } : null;
}

function formatMessage(body: NotifyBody): string {
  const p = body.payload;
  switch (body.type) {
    case "reservation":
      return [
        "*SOLUX — Nueva reserva / montaje*",
        `Código: ${field(p.tracking_code)}`,
        `Cliente: ${field(p.customer_name)}`,
        `Servicio: ${field(p.service_category)}`,
        `Fecha preferida: ${field(p.preferred_date)}`,
      ].join("\n");
    case "ticket":
      return [
        "*SOLUX — Ticket de soporte*",
        `Código: ${field(p.tracking_code)}`,
        `Cliente: ${field(p.customer_name)}`,
        `Asunto: ${field(p.subject)}`,
        `Prioridad: ${field(p.priority)}`,
      ].join("\n");
    case "contact":
      return [
        "*SOLUX — Mensaje de contacto*",
        `Nombre: ${field(p.name)}`,
        `Asunto: ${field(p.subject)}`,
      ].join("\n");
    case "catalog":
      return [
        "*SOLUX — Catálogo*",
        `Item: ${field(p.name)}`,
        `Id: ${field(p.id)}`,
      ].join("\n");
  }
}

async function isAuthorized(req: Request, rawBody: string): Promise<boolean> {
  const secret = Deno.env.get("NOTIFY_WEBHOOK_SECRET");
  const timestamp = req.headers.get("x-notify-timestamp") ?? "";
  const supplied = req.headers.get("x-notify-signature") ?? "";

  if (!secret || !/^\\d{10}$/.test(timestamp) || !/^[a-f0-9]{64}$/.test(supplied)) {
    return false;
  }

  const timestampSeconds = Number(timestamp);
  if (!Number.isSafeInteger(timestampSeconds) ||
      Math.abs(Math.floor(Date.now() / 1000) - timestampSeconds) > 300) {
    return false;
  }

  const key = await crypto.subtle.importKey(
    "raw",
    new TextEncoder().encode(secret),
    { name: "HMAC", hash: "SHA-256" },
    false,
    ["sign"],
  );
  const signed = await crypto.subtle.sign(
    "HMAC",
    key,
    new TextEncoder().encode(`${timestamp}.${rawBody}`),
  );
  const expected = Array.from(new Uint8Array(signed), (byte) =>
    byte.toString(16).padStart(2, "0")
  ).join("");

  return constantTimeEqual(supplied, expected);
}

function constantTimeEqual(a: string, b: string): boolean {
  if (a.length !== b.length) return false;
  let diff = 0;
  for (let i = 0; i < a.length; i++) diff |= a.charCodeAt(i) ^ b.charCodeAt(i);
  return diff === 0;
}

async function sendWhatsApp(message: string): Promise<{ ok: boolean; detail: string }> {
  const phone = Deno.env.get("CALLMEBOT_PHONE");
  const apikey = Deno.env.get("CALLMEBOT_APIKEY");
  if (!phone || !apikey) throw new Error("CALLMEBOT_PHONE/CALLMEBOT_APIKEY secrets missing");

  const url = new URL(CALLMEBOT_URL);
  url.searchParams.set("phone", phone);
  url.searchParams.set("text", message);
  url.searchParams.set("apikey", apikey);

  const response = await fetch(url, { method: "GET", signal: AbortSignal.timeout(10000) });
  const detail = (await response.text()).slice(0, 300);
  return { ok: response.ok && (/queued|message to:/i.test(detail) || detail.length < 300), detail };
}

Deno.serve(async (req) => {
  if (req.method !== "POST") return json(405, { error: "Method not allowed. Use POST." });
  if (!isAuthorized(req)) return json(401, { error: "Unauthorized" });

  const rawBody = await req.text();
  if (!await isAuthorized(req, rawBody)) {
    return json(401, { error: "Unauthorized" });
  }

  let raw: Record<string, unknown>;
  try {
    const parsed: unknown = JSON.parse(rawBody);
    if (!parsed || typeof parsed !== "object" || Array.isArray(parsed)) {
      return json(400, { error: "Invalid JSON payload" });
    }
    raw = parsed as Record<string, unknown>;
  } catch {
    return json(400, { error: "Invalid JSON payload" });
  }

  const body = normalizeBody(raw);
  if (!body) return json(200, { ok: true, skipped: true, reason: "Unsupported database event" });

  try {
    const message = formatMessage(body);
    const result = await sendWhatsApp(message);
    if (!result.ok) {
      console.error("[notify-whatsapp] CallMeBot rejected notification", result.detail);
      return json(502, { error: "WhatsApp delivery failed" });
    }
    return json(200, { ok: true, type: body.type, provider: "callmebot" });
  } catch (error) {
    console.error("[notify-whatsapp]", error instanceof Error ? error.message : String(error));
    return json(502, { error: "Notification provider unavailable" });
  }
});
