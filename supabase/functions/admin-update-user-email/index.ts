// SOLUX — solicitar cambio de correo de usuario staff (solo admin).
// El perfil se sincroniza cuando Supabase Auth confirma el nuevo correo.

import "jsr:@supabase/functions-js/edge-runtime.d.ts";
import { createClient } from "jsr:@supabase/supabase-js@2";

const corsHeaders: Record<string, string> = {
  "Access-Control-Allow-Origin": "*",
  "Access-Control-Allow-Headers": "authorization, x-client-info, apikey, content-type",
  "Access-Control-Allow-Methods": "POST, OPTIONS",
};

function json(status: number, body: unknown) {
  return new Response(JSON.stringify(body), {
    status,
    headers: { ...corsHeaders, "Content-Type": "application/json" },
  });
}

Deno.serve(async (req) => {
  if (req.method === "OPTIONS") return new Response("ok", { headers: corsHeaders });
  if (req.method !== "POST") return json(405, { error: "Method not allowed" });

  const supabaseUrl = Deno.env.get("SUPABASE_URL") ?? "";
  const anonKey = Deno.env.get("SUPABASE_ANON_KEY") ?? "";
  const serviceKey = Deno.env.get("SUPABASE_SERVICE_ROLE_KEY") ?? "";
  if (!supabaseUrl || !anonKey || !serviceKey) {
    return json(500, { error: "Missing Supabase environment variables" });
  }

  const authHeader = req.headers.get("Authorization") ?? "";
  if (!authHeader.startsWith("Bearer ")) return json(401, { error: "Missing authorization" });

  const callerClient = createClient(supabaseUrl, anonKey, {
    global: { headers: { Authorization: authHeader } },
  });
  const { data: { user: caller }, error: callerError } = await callerClient.auth.getUser();
  if (callerError || !caller) return json(401, { error: "Invalid session" });

  const { data: profile, error: profileError } = await callerClient
    .from("profiles")
    .select("role,is_active")
    .eq("id", caller.id)
    .maybeSingle();
  if (profileError || !profile?.is_active || profile.role !== "admin") {
    return json(403, { error: "Solo administradores pueden cambiar correos" });
  }

  let body: { userId?: string; email?: string };
  try {
    body = await req.json();
  } catch {
    return json(400, { error: "JSON inválido" });
  }

  const userId = (body.userId ?? "").trim();
  const email = (body.email ?? "").trim().toLowerCase();
  if (!/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(email) || email.length > 254) {
    return json(400, { error: "Email inválido" });
  }
  if (!/^[0-9a-f]{8}-[0-9a-f]{4}-[1-8][0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}$/i.test(userId)) {
    return json(400, { error: "Usuario inválido" });
  }

  const admin = createClient(supabaseUrl, serviceKey);
  const { data: targetResult, error: targetError } = await admin.auth.admin.getUserById(userId);
  if (targetError || !targetResult.user) return json(404, { error: "Usuario no encontrado" });
  if ((targetResult.user.email ?? "").toLowerCase() === email) {
    return json(400, { error: "El correo nuevo coincide con el actual" });
  }

  const { error: updateError } = await admin.auth.admin.updateUserById(userId, {
    email,
    email_confirm: false,
  });
  if (updateError) {
    if (/already|exists|registered|duplicate/i.test(updateError.message)) {
      return json(409, { error: "Ya existe una cuenta con ese correo" });
    }
    return json(400, { error: "No se pudo iniciar el cambio de correo" });
  }

  return json(200, {
    message: "Solicitud enviada. El usuario debe confirmar el nuevo correo; el perfil se actualizará después de la confirmación.",
  });
});
