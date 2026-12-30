import { createClient } from "https://esm.sh/@supabase/supabase-js@2";
import { parseJsonObject, postOnlyResponse, readBoundedBody } from "../_shared/employee_request.mjs";
const cors = { "Access-Control-Allow-Origin": "*", "Access-Control-Allow-Headers": "authorization, x-client-info, apikey, content-type", "Access-Control-Allow-Methods": "POST, OPTIONS" };

Deno.serve(async (req) => {
  const methodResponse = postOnlyResponse(req.method, cors);
  if (methodResponse) return methodResponse;
  try {
    const url = Deno.env.get("SUPABASE_URL")!;
    const anon = Deno.env.get("SUPABASE_ANON_KEY")!;
    const rawBody = await readBoundedBody(req, 8192);
    if (rawBody === null) {
      return new Response(JSON.stringify({ error: "INVALID_CREDENTIALS" }), { status: 401, headers: { ...cors, "Content-Type": "application/json" } });
    }
    const parsed = parseJsonObject(rawBody);
    if (!parsed) {
      return new Response(JSON.stringify({ error: "INVALID_CREDENTIALS" }), { status: 401, headers: { ...cors, "Content-Type": "application/json" } });
    }
    const body = parsed as Record<string, unknown>;
    const username = String(body.username ?? "").trim().toLowerCase();
    const password = String(body.password ?? "");
    if (!/^[a-z0-9_.-]{3,32}$/.test(username) || !password || password.length > 1024) throw new Error("INVALID_CREDENTIALS");
    const client = createClient(url, anon);
    const { data, error } = await client.auth.signInWithPassword({ email: `${username}@accounts.baqalati.invalid`, password });
    if (error || !data.session) throw new Error("INVALID_CREDENTIALS");
    return new Response(JSON.stringify({ access_token: data.session.access_token, refresh_token: data.session.refresh_token, expires_in: data.session.expires_in, user: { id: data.user.id, username } }), { status: 200, headers: { ...cors, "Content-Type": "application/json" } });
  } catch {
    return new Response(JSON.stringify({ error: "INVALID_CREDENTIALS" }), { status: 401, headers: { ...cors, "Content-Type": "application/json" } });
  }
});
