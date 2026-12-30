import { createClient } from "https://esm.sh/@supabase/supabase-js@2";
import { createEmployeeWithMembership, parseJsonObject, postOnlyResponse, publicEmployeeError, readBoundedBody } from "../_shared/employee_request.mjs";

const cors = { "Access-Control-Allow-Origin": "*", "Access-Control-Allow-Headers": "authorization, x-client-info, apikey, content-type", "Access-Control-Allow-Methods": "POST, OPTIONS" };

Deno.serve(async (req) => {
  const methodResponse = postOnlyResponse(req.method, cors);
  if (methodResponse) return methodResponse;
  try {
    const url = Deno.env.get("SUPABASE_URL")!;
    const anon = Deno.env.get("SUPABASE_ANON_KEY")!;
    const service = Deno.env.get("SUPABASE_SERVICE_ROLE_KEY")!;
    const authHeader = req.headers.get("Authorization") ?? "";
    const caller = createClient(url, anon, { global: { headers: { Authorization: authHeader } } });
    const { data: { user }, error: authError } = await caller.auth.getUser();
    if (authError || !user) return new Response(JSON.stringify({ error: "UNAUTHORIZED" }), { status: 401, headers: { ...cors, "Content-Type": "application/json" } });
    const admin = createClient(url, service);
    const { data: member } = await admin.from("organization_members").select("organization_id,role,active").eq("user_id", user.id).maybeSingle();
    if (!member?.active || !["OWNER", "MANAGER"].includes(member.role)) return new Response(JSON.stringify({ error: "FORBIDDEN" }), { status: 403, headers: { ...cors, "Content-Type": "application/json" } });
    const rawBody = await readBoundedBody(req, 8192);
    if (rawBody === null) {
      return new Response(JSON.stringify({ error: "REQUEST_TOO_LARGE" }), { status: 413, headers: { ...cors, "Content-Type": "application/json" } });
    }
    const parsed = parseJsonObject(rawBody);
    if (!parsed) {
      return new Response(JSON.stringify({ error: "INVALID_REQUEST_BODY" }), { status: 400, headers: { ...cors, "Content-Type": "application/json" } });
    }
    const body = parsed as Record<string, unknown>;
    const username = String(body.username ?? "").trim().toLowerCase();
    const displayName = String(body.display_name ?? "").trim();
    const password = String(body.password ?? "");
    const role = String(body.role ?? "VIEWER").toUpperCase();
    const allowed = ["ACCOUNTANT", "CASHIER", "INVENTORY", "VIEWER"];
    if (!/^[a-z0-9_.-]{3,32}$/.test(username) || password.length < 10 || password.length > 1024 || displayName.length > 120 || !allowed.includes(role)) throw new Error("INVALID_EMPLOYEE_INPUT");
    if (member.role === "MANAGER" && !allowed.includes(role)) throw new Error("ROLE_NOT_ALLOWED");
    const created = await createEmployeeWithMembership(admin, member.organization_id, {
      email: `${username}@accounts.baqalati.invalid`, username, displayName, password, role,
    });
    return new Response(JSON.stringify({ user_id: created.id, username, role }), { status: 200, headers: { ...cors, "Content-Type": "application/json" } });
  } catch (e) {
    const safeError = publicEmployeeError(e);
    return new Response(JSON.stringify({ error: safeError }), { status: 400, headers: { ...cors, "Content-Type": "application/json" } });
  }
});
