import test from "node:test";
import assert from "node:assert/strict";
import {
  createEmployeeWithMembership,
  parseJsonObject,
  postOnlyResponse,
  publicEmployeeError,
  readBoundedBody,
} from "../_shared/employee_request.mjs";

const cors = { "Access-Control-Allow-Methods": "POST, OPTIONS" };

test("only POST reaches an endpoint and OPTIONS remains available for CORS", async () => {
  assert.equal(postOnlyResponse("POST", cors), null);
  const options = postOnlyResponse("OPTIONS", cors);
  assert.equal(options.status, 200);
  assert.equal(options.headers.get("Access-Control-Allow-Methods"), "POST, OPTIONS");
  for (const method of ["GET", "PUT", "PATCH", "DELETE"]) {
    const response = postOnlyResponse(method, cors);
    assert.equal(response.status, 405);
    assert.deepEqual(await response.json(), { error: "METHOD_NOT_ALLOWED" });
  }
});

test("JSON parsing accepts only objects", () => {
  assert.deepEqual(parseJsonObject('{"username":"sami"}'), { username: "sami" });
  for (const value of ["", "{", "null", "[]", '"text"', "42"]) {
    assert.equal(parseJsonObject(value), null, `reject ${JSON.stringify(value)}`);
  }
});

test("bounded body reader accepts the byte limit and rejects declared or streamed overflow", async () => {
  assert.equal(await readBoundedBody(new Request("http://local", { method: "POST", body: "abcd" }), 4), "abcd");
  assert.equal(await readBoundedBody(new Request("http://local", { method: "POST", body: "abcde" }), 4), null);
  const declaredTooLarge = new Request("http://local", {
    method: "POST",
    headers: { "content-length": "5" },
    body: "abcd",
  });
  assert.equal(await readBoundedBody(declaredTooLarge, 4), null);
});

test("bounded body reader rejects invalid UTF-8", async () => {
  const invalidUtf8 = new Request("http://local", {
    method: "POST",
    body: new Uint8Array([0xc3, 0x28]),
  });
  await assert.rejects(readBoundedBody(invalidUtf8, 8), TypeError);
});

test("employee creation deletes the auth user when membership creation fails", async () => {
  const calls = [];
  const admin = {
    auth: { admin: {
      createUser: async () => ({ data: { user: { id: "employee-1" } }, error: null }),
      deleteUser: async (id) => { calls.push(["deleteUser", id]); return { error: null }; },
    } },
    from: (table) => ({
      upsert: async (row) => { calls.push([table, "upsert", row]); return { error: null }; },
      insert: async (row) => { calls.push([table, "insert", row]); return { error: new Error("secret database constraint detail") }; },
    }),
  };
  await assert.rejects(createEmployeeWithMembership(admin, "org-1", {
    email: "sami@accounts.baqalati.invalid", username: "sami", displayName: "Sami", password: "safe-password", role: "CASHIER",
  }), /secret database constraint detail/);
  assert.deepEqual(calls.map((call) => call.slice(0, 2)), [
    ["profiles", "upsert"],
    ["organization_members", "insert"],
    ["deleteUser", "employee-1"],
  ]);
});

test("public employee errors do not expose Supabase internals", () => {
  assert.equal(publicEmployeeError(new Error("INVALID_EMPLOYEE_INPUT")), "INVALID_EMPLOYEE_INPUT");
  assert.equal(publicEmployeeError(new Error("ROLE_NOT_ALLOWED")), "ROLE_NOT_ALLOWED");
  assert.equal(publicEmployeeError(new Error("secret database constraint detail")), "EMPLOYEE_CREATION_FAILED");
});
