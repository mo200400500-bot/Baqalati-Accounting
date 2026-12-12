import { createClient } from "https://esm.sh/@supabase/supabase-js@2";

const cors = { "Access-Control-Allow-Origin": "*", "Access-Control-Allow-Headers": "authorization, x-client-info, apikey, content-type", "Access-Control-Allow-Methods": "POST, OPTIONS" };
Deno.serve(async (req) => {
  if (req.method === "OPTIONS") return new Response("ok", { headers: cors });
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
    const body = await req.json();
    const username = String(body.username ?? "").trim().toLowerCase();
    const displayName = String(body.display_name ?? "").trim();
    const password = String(body.password ?? "");
    const role = String(body.role ?? "VIEWER").toUpperCase();
    const allowed = ["ACCOUNTANT", "CASHIER", "INVENTORY", "VIEWER"];
    if (!/^[a-z0-9_.-]{3,32}$/.test(username) || password.length < 10 || !allowed.includes(role)) throw new Error("INVALID_EMPLOYEE_INPUT");
    if (member.role === "MANAGER" && !allowed.includes(role)) throw new Error("ROLE_NOT_ALLOWED");
    const email = `${username}@accounts.baqalati.invalid`;
    const { data: created, error: createError } = await admin.auth.admin.createUser({ email, password, email_confirm: true, user_metadata: { username, display_name: displayName } });
    if (createError || !created.user) throw createError ?? new Error("USER_CREATE_FAILED");
    const { error: profileError } = await admin.from("profiles").upsert({ user_id: created.user.id, username, display_name: displayName });
    if (profileError) { await admin.auth.admin.deleteUser(created.user.id); throw profileError; }
    const { error: membershipError } = await admin.from("organization_members").insert({ organization_id: member.organization_id, user_id: created.user.id, role, permissions: {} });
    if (membershipError) { await admin.auth.admin.deleteUser(created.user.id); throw membershipError; }
    return new Response(JSON.stringify({ user_id: created.user.id, username, role }), { status: 200, headers: { ...cors, "Content-Type": "application/json" } });
  } catch (e) {
    return new Response(JSON.stringify({ error: String(e?.message ?? e) }), { status: 400, headers: { ...cors, "Content-Type": "application/json" } });
  }
});
