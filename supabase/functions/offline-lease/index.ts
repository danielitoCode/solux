import "jsr:@supabase/functions-js/edge-runtime.d.ts";
import { createClient } from "jsr:@supabase/supabase-js@2";

const cors = {
  "Access-Control-Allow-Origin": "*",
  "Access-Control-Allow-Headers": "authorization, apikey, content-type, x-client-info",
  "Access-Control-Allow-Methods": "POST, OPTIONS",
};
const encoder = new TextEncoder();
const json = (status: number, body: unknown) =>
  new Response(JSON.stringify(body), { status, headers: { ...cors, "Content-Type": "application/json" } });

function b64url(bytes: Uint8Array): string {
  let binary = "";
  for (const byte of bytes) binary += String.fromCharCode(byte);
  return btoa(binary).replace(/=/g, "").replace(/\+/g, "-").replace(/\//g, "_");
}
function fromB64(value: string): Uint8Array {
  const normalized = value.replace(/-/g, "+").replace(/_/g, "/");
  return Uint8Array.from(atob(normalized.padEnd(Math.ceil(normalized.length / 4) * 4, "=")), c => c.charCodeAt(0));
}
function pemBytes(pem: string): Uint8Array {
  return fromB64(pem.replace(/-----BEGIN PRIVATE KEY-----|-----END PRIVATE KEY-----|\s/g, ""));
}
async function sha256Hex(bytes: Uint8Array): Promise<string> {
  return Array.from(new Uint8Array(await crypto.subtle.digest("SHA-256", bytes)))
    .map(v => v.toString(16).padStart(2, "0")).join("");
}
function derEcdsaToRaw(der: Uint8Array): Uint8Array {
  let offset = 2;
  if (der[1] & 0x80) offset = 2 + (der[1] & 0x7f);
  if (der[offset++] !== 0x02) throw new Error("invalid_ecdsa_signature");
  const rLength = der[offset++];
  let r = der.slice(offset, offset + rLength); offset += rLength;
  if (der[offset++] !== 0x02) throw new Error("invalid_ecdsa_signature");
  const sLength = der[offset++];
  let s = der.slice(offset, offset + sLength);
  while (r.length > 32 && r[0] === 0) r = r.slice(1);
  while (s.length > 32 && s[0] === 0) s = s.slice(1);
  if (r.length > 32 || s.length > 32) throw new Error("invalid_ecdsa_signature");
  const raw = new Uint8Array(64);
  raw.set(r, 32 - r.length);
  raw.set(s, 64 - s.length);
  return raw;
}
async function verifyInstallationProof(spkiB64: string, operation: string, nonce: string, signatureB64: string) {
  if (nonce.length < 32 || nonce.length > 128 || signatureB64.length > 512) throw new Error("invalid_installation_proof");
  const spki = fromB64(spkiB64);
  const thumbprint = await sha256Hex(spki);
  const key = await crypto.subtle.importKey("spki", spki, { name: "ECDSA", namedCurve: "P-256" }, false, ["verify"]);
  const der = fromB64(signatureB64);
  const raw = derEcdsaToRaw(der);
  const valid = await crypto.subtle.verify(
    { name: "ECDSA", hash: "SHA-256" }, key, raw, encoder.encode(`${operation}:${thumbprint}:${nonce}`)
  );
  if (!valid) throw new Error("invalid_installation_proof");
  return { spki, thumbprint };
}
async function signLease(claims: Record<string, unknown>): Promise<string> {
  const pem = Deno.env.get("LEASE_SIGNING_PRIVATE_KEY") ?? "";
  if (!pem) throw new Error("missing_lease_signing_key");
  const privateKey = await crypto.subtle.importKey("pkcs8", pemBytes(pem), { name: "Ed25519" }, false, ["sign"]);
  const header = b64url(encoder.encode(JSON.stringify({ alg: "EdDSA", typ: "JWT", kid: Deno.env.get("LEASE_SIGNING_KID") ?? "solux-lease-1" })));
  const payload = b64url(encoder.encode(JSON.stringify(claims)));
  const input = encoder.encode(header + "." + payload);
  const signature = new Uint8Array(await crypto.subtle.sign("Ed25519", privateKey, input));
  return header + "." + payload + "." + b64url(signature);
}

Deno.serve(async (req) => {
  if (req.method === "OPTIONS") return new Response("ok", { headers: cors });
  if (req.method !== "POST") return json(405, { error: "method_not_allowed" });
  try {
    const url = Deno.env.get("SUPABASE_URL") ?? "";
    const anon = Deno.env.get("SUPABASE_ANON_KEY") ?? "";
    const service = Deno.env.get("SUPABASE_SERVICE_ROLE_KEY") ?? "";
    const authorization = req.headers.get("Authorization") ?? "";
    if (!url || !anon || !service) return json(500, { error: "missing_supabase_configuration" });
    if (!authorization.startsWith("Bearer ")) return json(401, { error: "missing_authorization" });

    const caller = createClient(url, anon, { global: { headers: { Authorization: authorization } } });
    const { data: authData, error: authError } = await caller.auth.getUser();
    if (authError || !authData.user) return json(401, { error: "invalid_session" });

    const admin = createClient(url, service);
    const { data: profile, error: profileError } = await admin
      .from("profiles").select("id, role, operational_role, is_active, updated_at")
      .eq("id", authData.user.id).maybeSingle();
    if (profileError) return json(503, { error: "profile_lookup_failed" });
    if (!profile?.is_active) return json(403, { error: "inactive_profile" });
    if (profile.role !== "admin" && !["engineer", "operator"].includes(profile.operational_role ?? "")) {
      return json(403, { error: "operational_role_required" });
    }

    const body = await req.json();
    const operation = body?.operation;
    const now = Math.floor(Date.now() / 1000);
    const configuredDuration = Number(Deno.env.get("OFFLINE_LEASE_SECONDS") ?? "604800");
    const duration = Number.isFinite(configuredDuration)
      ? Math.min(Math.max(configuredDuration, 3600), 604800)
      : 604800;
    let installation: { id: string; key_thumbprint: string; public_key_spki: string } | null = null;

    if (operation === "issue") {
      if (typeof body.public_key_spki !== "string" || typeof body.proof_nonce !== "string" || typeof body.proof_signature !== "string") {
        return json(400, { error: "invalid_issue_request" });
      }
      const proof = await verifyInstallationProof(body.public_key_spki, "issue", body.proof_nonce, body.proof_signature);
      const spkiB64 = b64url(proof.spki);
      const { data: existing, error: existingError } = await admin.from("offline_installations")
        .select("id, user_id, key_thumbprint, public_key_spki")
        .eq("key_thumbprint", proof.thumbprint)
        .is("revoked_at", null).maybeSingle();
      if (existingError) return json(503, { error: "installation_lookup_failed" });
      if (existing && existing.user_id !== authData.user.id) {
        return json(409, { error: "installation_already_bound_to_another_user" });
      }
      if (existing && existing.public_key_spki !== spkiB64) return json(409, { error: "installation_key_conflict" });
      if (existing) {
        installation = existing;
        await admin.from("offline_installations").update({ last_seen_at: new Date().toISOString() }).eq("id", existing.id);
      } else {
        const { data: created, error } = await admin.from("offline_installations")
          .insert({ user_id: authData.user.id, key_thumbprint: proof.thumbprint, public_key_spki: spkiB64 })
          .select("id, key_thumbprint, public_key_spki").single();
        if (error || !created) return json(503, { error: "installation_registration_failed" });
        installation = created;
      }
    } else if (operation === "renew") {
      if (typeof body.key_thumbprint !== "string" || typeof body.proof_nonce !== "string" || typeof body.proof_signature !== "string") {
        return json(400, { error: "invalid_renew_request" });
      }
      const { data: existing, error } = await admin.from("offline_installations")
        .select("id, key_thumbprint, public_key_spki")
        .eq("user_id", authData.user.id).eq("key_thumbprint", body.key_thumbprint)
        .is("revoked_at", null).maybeSingle();
      if (error || !existing) return json(403, { error: "installation_not_registered" });
      const proof = await verifyInstallationProof(existing.public_key_spki, "renew", body.proof_nonce, body.proof_signature);
      if (proof.thumbprint !== existing.key_thumbprint) return json(403, { error: "installation_key_mismatch" });
      installation = existing;
      await admin.from("offline_installations").update({ last_seen_at: new Date().toISOString() }).eq("id", existing.id);
    } else {
      return json(400, { error: "unsupported_operation" });
    }

    await admin.from("offline_installation_proofs").delete().lt("expires_at", new Date().toISOString());
    const nonceHash = await sha256Hex(encoder.encode(body.proof_nonce));
    const { error: proofError } = await admin.from("offline_installation_proofs").insert({
      nonce_hash: nonceHash,
      installation_id: installation!.id,
      expires_at: new Date(Date.now() + 10 * 60 * 1000).toISOString(),
    });
    if (proofError) return json(proofError.code === "23505" ? 409 : 503, { error: proofError.code === "23505" ? "proof_replayed" : "proof_persistence_failed" });

    const { data: grants, error: grantsError } = await admin.from("user_permissions")
      .select("feature_key, can_read, can_write, expires_at")
      .eq("user_id", authData.user.id).is("revoked_at", null);
    if (grantsError) return json(503, { error: "permissions_lookup_failed" });
    const activeGrants = (grants ?? []).filter((grant: any) => !grant.expires_at || Date.parse(grant.expires_at) > Date.now());
    const { data: jobGrants, error: jobGrantsError } = await admin.from("job_action_permissions")
      .select("action_key, expires_at")
      .eq("user_id", authData.user.id).is("revoked_at", null);
    if (jobGrantsError) return json(503, { error: "job_permissions_lookup_failed" });
    const activeJobGrants = (jobGrants ?? []).filter((grant: any) =>
      !grant.expires_at || Date.parse(grant.expires_at) > Date.now()
    );
    const role = profile.role === "admin" ? "admin" : profile.operational_role === "engineer" ? "ingeniero" : "operador";
    const scopes = activeJobGrants.map((grant: any) => grant.action_key);

    const claims = {
      iss: Deno.env.get("LEASE_ISSUER") ?? url,
      aud: "solux-android",
      sub: authData.user.id,
      jti: crypto.randomUUID(),
      iat: now,
      nbf: now - 5,
      exp: now + duration,
      auth_time: now,
      installation_key_thumbprint: installation!.key_thumbprint,
      role,
      permissions_version: now,
      policy_version: 1,
      offline_access: true,
      offline_scopes: scopes,
      permissions: activeGrants,
      job_action_permissions: activeJobGrants,
    };
    const token = await signLease(claims);
    return json(200, { lease: token, server_time: now, expires_at: claims.exp, key_thumbprint: installation!.key_thumbprint });
  } catch (error) {
    const message = error instanceof Error ? error.message : String(error);
    console.error("[offline-lease]", message);
    if (message === "invalid_installation_proof") return json(403, { error: message });
    return json(500, { error: "lease_issuance_failed" });
  }
});
