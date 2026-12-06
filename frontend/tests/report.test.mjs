import assert from "node:assert/strict";
import { test } from "node:test";
import {
  barWidth,
  formatAmounts,
  formatHours,
  formatRate,
  parseSortDir,
  parseSortKey,
  sortSuppliers,
} from "../src/lib/report.ts";

function row(code, values) {
  return {
    supplierCode: code,
    supplierName: null,
    poCount: 0,
    poAmounts: [],
    receiptCount: 0,
    onTimeReceiptCount: 0,
    onTimeDeliveryRate: null,
    orderedQty: 0,
    receivedQty: 0,
    fillRate: null,
    invoiceCount: 0,
    heldInvoiceCount: 0,
    invoiceHoldRate: null,
    approvalCount: 0,
    avgApprovalLeadTimeHours: null,
    asnCount: 0,
    asnExceptionCount: 0,
    asnExceptionRate: null,
    ...values,
  };
}

const rows = [
  row("SUP002", { poCount: 1, onTimeDeliveryRate: null }),
  row("SUP003", { poCount: 5, onTimeDeliveryRate: 0.9 }),
  row("SUP001", { poCount: 3, onTimeDeliveryRate: 0.5 }),
];

test("sorts suppliers by code and by numeric metrics in both directions", () => {
  assert.deepEqual(sortSuppliers(rows, "supplier", "asc").map((r) => r.supplierCode), ["SUP001", "SUP002", "SUP003"]);
  assert.deepEqual(sortSuppliers(rows, "supplier", "desc").map((r) => r.supplierCode), ["SUP003", "SUP002", "SUP001"]);
  assert.deepEqual(sortSuppliers(rows, "poCount", "desc").map((r) => r.supplierCode), ["SUP003", "SUP001", "SUP002"]);
});

test("rows without data sort last whatever the direction, and the input is not mutated", () => {
  const before = rows.map((r) => r.supplierCode);
  assert.deepEqual(sortSuppliers(rows, "onTimeDeliveryRate", "asc").map((r) => r.supplierCode), ["SUP001", "SUP003", "SUP002"]);
  assert.deepEqual(sortSuppliers(rows, "onTimeDeliveryRate", "desc").map((r) => r.supplierCode), ["SUP003", "SUP001", "SUP002"]);
  assert.deepEqual(rows.map((r) => r.supplierCode), before);
});

test("parses sort parameters with safe defaults", () => {
  assert.equal(parseSortKey("fillRate"), "fillRate");
  assert.equal(parseSortKey("evil"), "supplier");
  assert.equal(parseSortKey(undefined), "supplier");
  assert.equal(parseSortDir("desc"), "desc");
  assert.equal(parseSortDir("x"), "asc");
});

test("formats rates, hours and per-currency amounts; null means no data", () => {
  assert.equal(formatRate(0.8754), "87.5%");
  assert.equal(formatRate(0), "0.0%");
  assert.equal(formatRate(null), "—");
  assert.equal(formatHours(15), "15.0 h");
  assert.equal(formatHours(null), "—");
  assert.deepEqual(formatAmounts([{ currency: "JPY", amount: 1500 }, { currency: "USD", amount: 250.5 }]),
    ["1,500 JPY", "250.5 USD"]);
});

test("bar width is a clamped percentage", () => {
  assert.equal(barWidth(0.5), 50);
  assert.equal(barWidth(1.2), 100);
  assert.equal(barWidth(-1), 0);
  assert.equal(barWidth(null), 0);
});
