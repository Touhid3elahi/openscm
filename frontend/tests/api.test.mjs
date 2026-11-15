import assert from "node:assert/strict";
import { test } from "node:test";
import { fetchSuppliers } from "../src/lib/api.ts";

test("loads suppliers and preserves an empty result", async (t) => {
  const suppliers = [{
    id: 1,
    supplierCode: "SUP001",
    name: "Demo supplier",
    ediEnabled: true,
    createdAt: "2026-01-01T00:00:00",
  }];
  const fetchMock = t.mock.method(globalThis, "fetch", async () => Response.json(suppliers));
  assert.deepEqual(await fetchSuppliers(), suppliers);

  fetchMock.mock.mockImplementation(async () => Response.json([]));
  assert.deepEqual(await fetchSuppliers(), []);
});

for (const [scenario, response] of [
  ["HTTP failure", () => new Response("Unavailable", { status: 503 })],
  ["invalid JSON", () => new Response("not JSON")],
  ["non-array response", () => Response.json({ suppliers: [] })],
  ["malformed supplier", () => Response.json([{ id: 1, ediEnabled: "yes" }])],
]) {
  test(`reports ${scenario} instead of returning success-shaped data`, async (t) => {
    t.mock.method(globalThis, "fetch", async () => response());
    const errors = t.mock.method(console, "error", () => {});
    assert.equal(await fetchSuppliers(), null);
    assert.equal(errors.mock.callCount(), 1);
    assert.ok(errors.mock.calls[0].arguments[1] instanceof Error);
  });
}

test("reports connection failures", async (t) => {
  const failure = new TypeError("Connection refused");
  t.mock.method(globalThis, "fetch", async () => { throw failure; });
  const errors = t.mock.method(console, "error", () => {});
  assert.equal(await fetchSuppliers(), null);
  assert.equal(errors.mock.callCount(), 1);
  assert.equal(errors.mock.calls[0].arguments[1], failure);
});
