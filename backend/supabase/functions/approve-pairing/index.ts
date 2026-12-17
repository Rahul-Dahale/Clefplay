// Approves a TV or watch sign-in. The phone app calls this after it scans the QR code shown on the TV.
// Deploy with:  supabase functions deploy approve-pairing   (run from the backend folder)
// The phone must be signed in. The function makes a one-time sign-in link for that account (no email is sent)
// and stores its token for the TV to pick up. SUPABASE_URL, SUPABASE_ANON_KEY and SUPABASE_SERVICE_ROLE_KEY
// are provided automatically by Supabase. Never copy the service role key into the app.
import { createClient } from "npm:@supabase/supabase-js@2";

const cors = {
  "Access-Control-Allow-Origin": "*",
  "Access-Control-Allow-Headers": "authorization, x-client-info, apikey, content-type",
  "Content-Type": "application/json",
};
const reply = (status: number, body: unknown) => new Response(JSON.stringify(body), { status, headers: cors });

Deno.serve(async (req) => {
  if (req.method === "OPTIONS") return new Response("ok", { headers: cors });
  if (req.method !== "POST") return reply(405, { error: "Use POST" });

  const url = Deno.env.get("SUPABASE_URL")!;
  const anonKey = Deno.env.get("SUPABASE_ANON_KEY")!;
  const serviceKey = Deno.env.get("SUPABASE_SERVICE_ROLE_KEY")!;

  // 1. Who is asking? The phone sends its own login token.
  const token = (req.headers.get("Authorization") ?? "").replace(/^Bearer\s+/i, "");
  const caller = createClient(url, anonKey, { auth: { persistSession: false } });
  const { data: userData, error: userError } = await caller.auth.getUser(token);
  if (userError || !userData.user?.email) return reply(401, { error: "Log in on the phone first" });

  // 2. Which code? Only a well-formed id is accepted.
  const body = await req.json().catch(() => ({}));
  const pairingId = body?.pairing_id;
  if (typeof pairingId !== "string" || !/^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i.test(pairingId)) {
    return reply(400, { error: "That is not a Clefplay sign-in code" });
  }

  // 3. A one-time sign-in token for this account, stored for the TV to exchange for its own session.
  const admin = createClient(url, serviceKey, { auth: { persistSession: false } });
  const { data: link, error: linkError } = await admin.auth.admin.generateLink({ type: "magiclink", email: userData.user.email });
  if (linkError || !link?.properties?.hashed_token) return reply(500, { error: "Could not create the sign-in" });

  const { data: rows, error } = await admin.from("device_pairings")
    .update({ status: "approved", token_hash: link.properties.hashed_token })
    .eq("id", pairingId).eq("status", "pending").gt("expires_at", new Date().toISOString())
    .select("id");
  if (error) return reply(500, { error: error.message });
  if (!rows || rows.length === 0) return reply(410, { error: "This code has expired. Refresh the code on the TV." });
  return reply(200, { ok: true });
});
