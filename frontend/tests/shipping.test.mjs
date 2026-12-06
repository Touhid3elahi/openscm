import assert from "node:assert/strict";
import { test } from "node:test";
import { buildShipmentPackages, packedTotals } from "../src/lib/shipping.ts";

const lines = [
  { poLineNo: 1, itemCode: "ITM001", remainingQty: 10 },
  { poLineNo: 2, itemCode: "ITM004", remainingQty: 4 },
];

test("builds a master pallet with two mixed cartons, masters first with parentIndex", () => {
  const drafts = [
    { key: "a", type: "MIXED", parentKey: "m", qty: { 1: "3", 2: "1" } },
    { key: "m", type: "MASTER", parentKey: null, qty: {} },
    { key: "b", type: "MIXED", parentKey: "m", qty: { 1: "3", 2: " 1 " } },
    { key: "c", type: "SINGLE", parentKey: null, qty: { 1: "2", 2: "" } },
  ];
  assert.deepEqual(packedTotals(drafts), { 1: 8, 2: 2 });
  assert.deepEqual(buildShipmentPackages(drafts, lines), {
    ok: true,
    packages: [
      { type: "MASTER" },
      { type: "MIXED", parentIndex: 0, lines: [{ poLineNo: 1, qty: 3 }, { poLineNo: 2, qty: 1 }] },
      { type: "MIXED", parentIndex: 0, lines: [{ poLineNo: 1, qty: 3 }, { poLineNo: 2, qty: 1 }] },
      { type: "SINGLE", lines: [{ poLineNo: 1, qty: 2 }] },
    ],
  });
});

test("enforces single / mixed / master packing rules", () => {
  assert.deepEqual(
    buildShipmentPackages([{ key: "s", type: "SINGLE", parentKey: null, qty: { 1: "1", 2: "1" } }], lines),
    { ok: false, error: "packingRule", packageKeys: ["s"] },
  );
  assert.deepEqual(
    buildShipmentPackages([{ key: "x", type: "MIXED", parentKey: null, qty: { 1: "1" } }], lines),
    { ok: false, error: "packingRule", packageKeys: ["x"] },
  );
  const emptyMaster = buildShipmentPackages([
    { key: "m", type: "MASTER", parentKey: null, qty: {} },
    { key: "s", type: "SINGLE", parentKey: null, qty: { 1: "1" } },
  ], lines);
  assert.deepEqual(emptyMaster, { ok: false, error: "packingRule", packageKeys: ["m"] });
});

test("requires a packed quantity and blocks quantities above what is left to ship", () => {
  assert.deepEqual(
    buildShipmentPackages([{ key: "s", type: "SINGLE", parentKey: null, qty: { 1: "0" } }], lines),
    { ok: false, error: "needPackage" },
  );
  assert.deepEqual(buildShipmentPackages([], lines), { ok: false, error: "needPackage" });
  assert.deepEqual(
    buildShipmentPackages([
      { key: "a", type: "SINGLE", parentKey: null, qty: { 2: "3" } },
      { key: "b", type: "SINGLE", parentKey: null, qty: { 2: "2" } },
    ], lines),
    { ok: false, error: "qtyExceeds", lineNos: [2] },
  );
});
