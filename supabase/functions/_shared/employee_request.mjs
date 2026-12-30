export async function readBoundedBody(req, maxBytes) {
  const declaredLength = req.headers.get("content-length");
  if (declaredLength !== null) {
    const length = Number(declaredLength);
    if (!Number.isFinite(length) || length < 0 || length > maxBytes) return null;
  }

  if (!req.body) return "";
  const reader = req.body.getReader();
  const chunks = [];
  let total = 0;
  try {
    while (true) {
      const { done, value } = await reader.read();
      if (done) break;
      total += value.byteLength;
      if (total > maxBytes) {
        await reader.cancel();
        return null;
      }
      chunks.push(value);
    }
  } finally {
    reader.releaseLock();
  }

  const bytes = new Uint8Array(total);
  let offset = 0;
  for (const chunk of chunks) {
    bytes.set(chunk, offset);
    offset += chunk.byteLength;
  }
  return new TextDecoder("utf-8", { fatal: true }).decode(bytes);
}

export function parseJsonObject(rawBody) {
  try {
    const value = JSON.parse(rawBody);
    return value && typeof value === "object" && !Array.isArray(value) ? value : null;
  } catch {
    return null;
  }
}

export function postOnlyResponse(method, cors) {
  if (method === "OPTIONS") return new Response("ok", { headers: cors });
  if (method === "POST") return null;
  return new Response(JSON.stringify({ error: "METHOD_NOT_ALLOWED" }), {
    status: 405,
    headers: { ...cors, "Content-Type": "application/json" },
  });
}

export function publicEmployeeError(error) {
  const message = error instanceof Error ? error.message : "";
  return ["INVALID_EMPLOYEE_INPUT", "ROLE_NOT_ALLOWED"].includes(message)
    ? message
    : "EMPLOYEE_CREATION_FAILED";
}

export async function createEmployeeWithMembership(admin, organizationId, values) {
  const { data: created, error: createError } = await admin.auth.admin.createUser({
    email: values.email,
    password: values.password,
    email_confirm: true,
    user_metadata: { username: values.username, display_name: values.displayName },
  });
  if (createError || !created?.user) throw createError ?? new Error("USER_CREATE_FAILED");

  try {
    const { error: profileError } = await admin.from("profiles").upsert({
      user_id: created.user.id,
      username: values.username,
      display_name: values.displayName,
    });
    if (profileError) throw profileError;

    const { error: membershipError } = await admin.from("organization_members").insert({
      organization_id: organizationId,
      user_id: created.user.id,
      role: values.role,
      permissions: {},
    });
    if (membershipError) throw membershipError;
  } catch (error) {
    // User deletion is best effort; the caller returns only a safe public error.
    await admin.auth.admin.deleteUser(created.user.id).catch(() => undefined);
    throw error;
  }

  return created.user;
}
