import assert from "node:assert/strict";
import { test } from "node:test";
import { fetchItems, fetchPlants, fetchSuppliers } from "../src/lib/api.ts";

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

test("loads items and passes encoded search query", async (t) => {
  const items = [{
    id: 1,
    itemCode: "ITM001",
    name: "M8 Hex Bolt",
    unitOfMeasure: "PCS",
    packagingType: "SINGLE",
    active: true,
    createdAt: "2026-01-01T00:00:00",
  }];
  const urls = [];
  t.mock.method(globalThis, "fetch", async (url) => {
    urls.push(String(url));
    return Response.json(items);
  });
  assert.deepEqual(await fetchItems("bolt m8"), items);
  assert.ok(urls[0].endsWith("/api/masterdata/items?q=bolt%20m8"));
});

test("loads plants and rejects invalid item packaging type", async (t) => {
  const plants = [{
    id: 1,
    plantCode: "PLT001",
    name: "Kobe Main Plant",
    address: "Kobe, Hyogo",
    active: true,
    createdAt: "2026-01-01T00:00:00",
  }];
  const fetchMock = t.mock.method(globalThis, "fetch", async () => Response.json(plants));
  assert.deepEqual(await fetchPlants(), plants);

  fetchMock.mock.mockImplementation(async () => Response.json([{
    id: 1,
    itemCode: "ITM001",
    name: "Bolt",
    unitOfMeasure: "PCS",
    packagingType: "INVALID",
    active: true,
    createdAt: "2026-01-01T00:00:00",
  }]));
  t.mock.method(console, "error", () => {});
  assert.equal(await fetchItems(), null);
});
