import { createClient } from "https://esm.sh/@supabase/supabase-js@2";

const cors = {
  "Access-Control-Allow-Origin": "*",
  "Access-Control-Allow-Headers": "authorization, x-client-info, apikey, content-type",
  "Access-Control-Allow-Methods": "POST, OPTIONS",
  "Content-Type": "application/json; charset=utf-8",
};
const json = (body: unknown, status = 200) =>
  new Response(JSON.stringify(body), { status, headers: cors });

Deno.serve(async (req) => {
  if (req.method === "OPTIONS") return new Response("ok", { headers: cors });
  if (req.method !== "POST") return json({ error: "METHOD_NOT_ALLOWED" }, 405);

  try {
    const url = Deno.env.get("SUPABASE_URL");
    const anon = Deno.env.get("SUPABASE_ANON_KEY");
    const service = Deno.env.get("SUPABASE_SERVICE_ROLE_KEY");
    if (!url || !anon || !service) return json({ error: "SERVER_CONFIGURATION_ERROR" }, 500);

    const authorization = req.headers.get("Authorization") ?? "";
    if (!authorization.startsWith("Bearer ")) return json({ error: "UNAUTHORIZED" }, 401);

    const caller = createClient(url, anon, {
      global: { headers: { Authorization: authorization } },
      auth: { persistSession: false, autoRefreshToken: false },
    });
    const { data: authData, error: authError } = await caller.auth.getUser();
    if (authError || !authData.user) return json({ error: "UNAUTHORIZED" }, 401);

    const admin = createClient(url, service, {
      auth: { persistSession: false, autoRefreshToken: false },
    });
    const { data: member, error: memberError } = await admin
      .from("organization_members")
      .select("organization_id,role,active")
      .eq("user_id", authData.user.id)
      .maybeSingle();
    if (memberError) throw memberError;
    if (!member?.active || !["OWNER", "MANAGER"].includes(member.role)) {
      return json({ error: "FORBIDDEN" }, 403);
    }

    const rawBody = await req.text();
    if (new TextEncoder().encode(rawBody).length > 8192) {
      return json({ error: "REQUEST_TOO_LARGE" }, 413);
    }
    let body: Record<string, unknown>;
    try {
      body = JSON.parse(rawBody);
    } catch {
      return json({ error: "INVALID_JSON" }, 400);
    }
    if (!body || typeof body !== "object" || Array.isArray(body)) {
      return json({ error: "INVALID_REQUEST_BODY" }, 400);
    }
    const action = String(body.action ?? "").toUpperCase();

    if (action === "LIST") {
      const { data: memberships, error } = await admin
        .from("organization_members")
        .select("user_id,role,active,permissions,created_at")
        .eq("organization_id", member.organization_id)
        .order("created_at", { ascending: true });
      if (error) throw error;
      const userIds = (memberships ?? []).map((row) => row.user_id);
      const { data: profiles, error: profilesError } = userIds.length
        ? await admin.from("profiles").select("user_id,username,display_name").in("user_id", userIds)
        : { data: [], error: null };
      if (profilesError) throw profilesError;
      const profileById = new Map((profiles ?? []).map((profile) => [profile.user_id, profile]));
      const employees = (memberships ?? []).map((row) => ({
        ...row,
        profile: profileById.get(row.user_id) ?? null,
      }));
      return json({ employees });
    }

    const targetUserId = String(body.user_id ?? "");
    if (!/^[0-9a-f]{8}-[0-9a-f]{4}-[1-8][0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}$/i.test(targetUserId)) {
      return json({ error: "INVALID_MEMBER_TARGET" }, 400);
    }

    const role = body.role == null ? null : String(body.role).toUpperCase();
    if (action === "CHANGE_PERMISSIONS") {
      const permissions = body.permissions;
      if (!permissions || typeof permissions !== "object" || Array.isArray(permissions)) {
        return json({ error: "INVALID_PERMISSIONS_OBJECT" }, 400);
      }
      const { data, error } = await admin.rpc("manage_organization_member_permissions", {
        p_actor_user_id: authData.user.id,
        p_target_user_id: targetUserId,
        p_permissions: permissions,
      });
      if (error) {
        const message = String(error.message ?? "PERMISSIONS_UPDATE_FAILED");
        const status = /OWNER_PERMISSION_REQUIRED|FORBIDDEN|OWNER_CANNOT_BE_MANAGED/.test(message) ? 403 : 400;
        return json({ error: message }, status);
      }
      return json({ member: data });
    }

    const { data, error } = await admin.rpc("manage_organization_member", {
      p_actor_user_id: authData.user.id,
      p_target_user_id: targetUserId,
      p_action: action,
      p_role: role,
    });
    if (error) {
      const message = String(error.message ?? "MEMBER_UPDATE_FAILED");
      const status = /PERMISSION|FORBIDDEN|ROLE_NOT_ALLOWED|OWNER_CANNOT|MANAGER_CANNOT/.test(message) ? 403 : 400;
      return json({ error: message }, status);
    }
    return json({ member: data });
  } catch (error) {
    return json({ error: String(error instanceof Error ? error.message : error) }, 400);
  }
});
