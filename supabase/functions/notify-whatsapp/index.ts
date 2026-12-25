// Supabase Edge Function: notificaciones WhatsApp vía CallMeBot
// Deploy: supabase functions deploy notify-whatsapp --no-verify-jwt
// Secrets: CALLMEBOT_PHONE, CALLMEBOT_APIKEY, NOTIFY_WEBHOOK_SECRET (obligatorio)
// Acepta:
//   A) { type, payload } manual
//   B) Database Webhook: { type: "INSERT", table, record }

import "jsr:@supabase/functions-js/edge-runtime.d.ts";

const CALLMEBOT_URL = "https://api.callmebot.com/whatsapp.php";

type NotifyType =
  | "reservation"
  | "ticket"
  | "contact"
  | "catalog"
  | "custom";

interface NotifyBody {
  type: NotifyType;
  text?: string;
  payload?: Record<string, unknown>;
}

const corsHeaders: Record<string, string> = {
  "Access-Control-Allow-Origin": "*",
  "Access-Control-Allow-Headers":
    "authorization, x-client-info, apikey, content-type, x-notify-timestamp, x-notify-signature",
  "Access-Control-Allow-Methods": "POST, OPTIONS",
};

const TABLE_TO_TYPE: Record<string, NotifyType> = {
  reservations: "reservation",
  support_tickets: "ticket",
  contact_messages: "contact",
  catalog_items: "catalog",
};

function json(status: number, body: unknown) {
  return new Response(JSON.stringify(body), {
    status,
    headers: { ...corsHeaders, "Content-Type": "application/json" },
  });
}

function str(v: unknown, fallback = "—"): string {
  if (v == null || v === "") return fallback;
  return String(v);
}

function normalizeBody(raw: Record<string, unknown>): NotifyBody | null {
  const manualType = raw.type as string | undefined;
  if (
    manualType &&
    ["reservation", "ticket", "contact", "catalog", "custom"].includes(manualType)
  ) {
    return {
      type: manualType as NotifyType,
      text: typeof raw.text === "string" ? raw.text : undefined,
      payload: (raw.payload as Record<string, unknown>) ?? {},
    };
  }

  const table = raw.table as string | undefined;
  const event = (raw.type as string | undefined)?.toUpperCase();
  const record = (raw.record ?? null) as Record<string, unknown> | null;

  if (!table || !record) return null;
  if (event && event !== "INSERT") return null;

  const notifyType = TABLE_TO_TYPE[table];
  if (!notifyType) return null;

  return {
    type: notifyType,
    payload: {
      ...record,
      action: event === "INSERT" ? "nuevo" : event,
    },
  };
}

function brandHeader(kind: string, title: string): string {
  // WhatsApp: *bold* _italic_ — CallMeBot free no envía imágenes del logo
  return [
    "🌿 *SOLUX*",
    `┌────────────────`,
    `│ ${kind}`,
    `│ *${title}*`,
    `└────────────────`,
  ].join("\n");
}

function line(label: string, value: unknown, skipEmpty = true): string | null {
  const v = str(value, "");
  if (skipEmpty && (!v || v === "—")) return null;
  return `• *${label}:* ${v || "—"}`;
}

function formatMessage(body: NotifyBody): string {
  const p = body.payload ?? {};
  const footer = "\n_Notificación automática SOLUX_";

  switch (body.type) {
    case "reservation":
      return [
        brandHeader("📅 RESERVA", "Nueva solicitud de visita"),
        "",
        line("Código", p.trackingCode ?? p.tracking_code, false),
        line("Cliente", p.customerName ?? p.customer_name),
        line("Email", p.customer_email ?? p.email),
        line("Teléfono", p.phone ?? p.customer_phone),
        line("Servicio", p.serviceCategory ?? p.service_category),
        line("Fecha", p.preferredDate ?? p.preferred_date),
        line("Horario", p.preferred_time_slot),
        line("Dirección", p.address),
        line("Notas", p.notes ?? p.message),
        footer,
      ]
        .filter((x) => x !== null)
        .join("\n");

    case "ticket":
      return [
        brandHeader("🛠️ SOPORTE", "Nuevo ticket técnico"),
        "",
        line("Código", p.trackingCode ?? p.tracking_code, false),
        line("Cliente", p.customerName ?? p.customer_name),
        line("Email", p.customer_email ?? p.email),
        line("Teléfono", p.phone ?? p.customer_phone),
        line("Asunto", p.subject ?? p.title),
        line("Prioridad", p.priority),
        line("Estado", p.status),
        line("Detalle", p.description ?? p.message),
        footer,
      ]
        .filter((x) => x !== null)
        .join("\n");

    case "contact":
      return [
        brandHeader("💬 CONTACTO", "Nuevo mensaje del sitio"),
        "",
        line("Nombre", p.name ?? p.full_name),
        line("Email", p.email),
        line("Teléfono", p.phone),
        line("Asunto", p.subject),
        line("Mensaje", p.message ?? p.body),
        footer,
      ]
        .filter((x) => x !== null)
        .join("\n");

    case "catalog":
      return [
        brandHeader("🛒 CATÁLOGO", "Cambio en productos / servicios"),
        "",
        line("Acción", p.action ?? "actualización"),
        line("Item", p.name ?? p.title),
        line("Tipo", p.type),
        line("Id", p.id),
        footer,
      ]
        .filter((x) => x !== null)
        .join("\n");

    case "custom": {
      const bodyText = (body.text ?? str(p.text)).trim() || "Notificación";
      return [
        brandHeader("🔔 AVISO", "Mensaje personalizado"),
        "",
        bodyText,
        footer,
      ].join("\n");
    }

    default:
      return [
        brandHeader("🔔 AVISO", String(body.type)),
        "",
        body.text?.trim() || "Evento SOLUX",
        footer,
      ].join("\n");
  }
}

async function sendWhatsApp(text: string): Promise<{ ok: boolean; detail: string }> {
  const phone = Deno.env.get("CALLMEBOT_PHONE");
  const apikey = Deno.env.get("CALLMEBOT_APIKEY");

  if (!phone || !apikey) {
    return {
      ok: false,
      detail: "Faltan CALLMEBOT_PHONE o CALLMEBOT_APIKEY en secrets de la function",
    };
  }

  const url = new URL(CALLMEBOT_URL);
  url.searchParams.set("phone", phone);
  url.searchParams.set("text", text);
  url.searchParams.set("apikey", apikey);

  const res = await fetch(url.toString(), { method: "GET" });
  const detail = await res.text();

  const ok =
    res.ok &&
    (/queued|message to:/i.test(detail) || detail.length < 500);

  return { ok, detail: detail.slice(0, 500) };
}

async function isAuthorized(req: Request, rawBody: string): Promise<boolean> {
  const secret = Deno.env.get("NOTIFY_WEBHOOK_SECRET");
  const timestamp = req.headers.get("x-notify-timestamp") ?? "";
  const supplied = req.headers.get("x-notify-signature") ?? "";

  if (!secret || !/^\d{10}$/.test(timestamp) || !/^[a-f0-9]{64}$/.test(supplied)) {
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
    new TextEncoder().encode(timestamp + "." + rawBody),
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

Deno.serve(async (req) => {
  if (req.method === "OPTIONS") {
    return new Response("ok", { headers: corsHeaders });
  }

  if (req.method !== "POST") {
    return json(405, { error: "Method not allowed. Use POST." });
  }

  const rawBody = await req.text();
  if (!await isAuthorized(req, rawBody)) {
    return json(401, { error: "Unauthorized" });
  }

  let raw: Record<string, unknown>;
  try {
    const parsed: unknown = JSON.parse(rawBody);
    if (!parsed || typeof parsed !== "object" || Array.isArray(parsed)) {
      return json(400, { error: "JSON inválido" });
    }
    raw = parsed as Record<string, unknown>;
  } catch {
    return json(400, { error: "JSON inválido" });
  }

  const body = normalizeBody(raw);

  if (!body) {
    return json(200, {
      ok: true,
      skipped: true,
      reason: "Evento no notifiable (solo INSERT en tablas conocidas o body manual)",
    });
  }

  const message = formatMessage(body);
  if (!message.trim()) {
    return json(400, { error: "Mensaje vacío" });
  }

  try {
    const result = await sendWhatsApp(message);
    if (!result.ok) {
      console.error("[notify-whatsapp] CallMeBot error", result.detail);
      return json(502, {
        error: "No se pudo enviar el WhatsApp",
        detail: result.detail,
      });
    }

    return json(200, {
      ok: true,
      type: body.type,
      preview: message.slice(0, 280),
      provider: "callmebot",
      detail: result.detail,
    });
  } catch (e) {
    const msg = e instanceof Error ? e.message : String(e);
    console.error("[notify-whatsapp]", msg);
    return json(500, { error: msg });
  }
});
