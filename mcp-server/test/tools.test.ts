import { describe, expect, it } from "vitest";
import { RAW_PAYLOAD_LIMIT_BYTES, tools } from "../src/tools.js";
import { setup } from "./helpers.js";

const page = (content: unknown[]) => ({ content, page: 0, size: 20, totalElements: content.length, totalPages: 1 });

describe("server", () => {
  it("exposes exactly the read-only tools, all flagged readOnly, no write tools", async () => {
    const { client } = await setup(() => ({}));
    const list = (await client.listTools()).tools;
    expect(list.map((t) => t.name).sort()).toEqual(
      [
        "get_audit_history", "get_edi_message", "get_invoice", "get_purchase_order", "list_edi_messages",
        "list_goods_receipts", "list_invoices", "list_purchase_orders", "summary_report", "supplier_performance",
      ].sort(),
    );
    expect(tools).toHaveLength(10);
    for (const t of list) {
      expect(t.annotations?.readOnlyHint).toBe(true);
      expect(t.description!.length).toBeGreaterThan(30);
    }
  });

  it("sends X-Demo-User and only GET requests", async () => {
    const { call, fetchMock } = await setup(() => ({ body: page([]) }));
    await call("list_purchase_orders");
    const init = fetchMock.mock.calls[0]![1] as RequestInit;
    expect(init.method).toBe("GET");
    expect((init.headers as Record<string, string>)["X-Demo-User"]).toBe("buyer1");
  });
});

describe("list_purchase_orders", () => {
  it("passes filters/pagination and trims output", async () => {
    const { call, fetchMock } = await setup(() => ({
      body: page([{ poNo: "PO-1", status: "APPROVED", supplierCode: "SUP001", remarks: null, updatedBy: "x", updatedAt: "t" }]),
    }));
    const r = await call("list_purchase_orders", { status: "APPROVED", supplierCode: "SUP001", page: 1, size: 5 });
    const url = new URL(String(fetchMock.mock.calls[0]![0]));
    expect(url.pathname).toBe("/api/purchasing/orders");
    expect(Object.fromEntries(url.searchParams)).toEqual({ status: "APPROVED", supplierCode: "SUP001", page: "1", size: "5" });
    expect(r.json.items).toEqual([{ poNo: "PO-1", status: "APPROVED", supplierCode: "SUP001" }]);
    expect(r.json.totalElements).toBe(1);
  });
  it("rejects invalid input without calling the backend", async () => {
    const { call, fetchMock } = await setup(() => ({}));
    expect((await call("list_purchase_orders", { status: "BOGUS" })).isError).toBe(true);
    expect((await call("list_purchase_orders", { size: 500 })).isError).toBe(true);
    expect((await call("list_purchase_orders", { page: -1 })).isError).toBe(true);
    expect(fetchMock).not.toHaveBeenCalled();
  });
});

describe("get_purchase_order", () => {
  const route = (url: URL) => {
    if (url.pathname === "/api/purchasing/orders/PO-1") return { body: { poNo: "PO-1", status: "PARTIALLY_RECEIVED", lines: [{ lineNo: 1 }] } };
    if (url.pathname === "/api/receiving/orders/PO-1/progress") return { body: { poNo: "PO-1", lines: [{ poLineNo: 1, orderedQty: 10, receivedQty: 4, remainingQty: 6 }] } };
    if (url.pathname === "/api/invoices") return { body: page([{ id: 7, invoiceNo: "INV-7", status: "ON_HOLD", lines: [{}], match: {} }]) };
    if (url.pathname === "/api/shipping/shipments") return { body: page([{ id: 3, shipmentNo: "SHP-1", status: "CONFIRMED", packageCount: 3 }]) };
    return { status: 404 };
  };
  it("combines order, receipt progress, invoices and shipments", async () => {
    const { call } = await setup(route);
    const r = await call("get_purchase_order", { poNo: "PO-1" });
    expect(r.json.order.lines).toHaveLength(1);
    expect(r.json.receiptProgress[0].remainingQty).toBe(6);
    expect(r.json.invoices).toEqual([{ id: 7, invoiceNo: "INV-7", status: "ON_HOLD" }]);
    expect(r.json.shipments[0].shipmentNo).toBe("SHP-1");
    expect(r.json.warnings).toBeUndefined();
  });
  it("degrades to warnings when a related section fails", async () => {
    const { call } = await setup((u) => (u.pathname === "/api/shipping/shipments" ? { status: 500, text: "<html>boom at com.x.Y</html>" } : route(u)));
    const r = await call("get_purchase_order", { poNo: "PO-1" });
    expect(r.json.invoices).toHaveLength(1);
    expect(r.json.warnings[0]).toContain("shipments");
    expect(r.text).not.toContain("com.x.Y");
  });
  it("maps 404 and validates poNo", async () => {
    const { call } = await setup(() => ({ status: 404, body: { detail: "PO not found" } }));
    const r = await call("get_purchase_order", { poNo: "NOPE" });
    expect(r.isError).toBe(true);
    expect(r.text).toBe("Not found: PO not found.");
    expect((await call("get_purchase_order", { poNo: "" })).isError).toBe(true);
    expect((await call("get_purchase_order", {})).isError).toBe(true);
  });
});

describe("list_invoices", () => {
  it("filters and shapes rows", async () => {
    const { call, fetchMock } = await setup(() => ({ body: page([{ id: 1, invoiceNo: "A", status: "ON_HOLD", poNo: "PO-1", version: 3, releaseComment: null }]) }));
    const r = await call("list_invoices", { status: "ON_HOLD", poNo: "PO-1" });
    const url = new URL(String(fetchMock.mock.calls[0]![0]));
    expect(url.searchParams.get("status")).toBe("ON_HOLD");
    expect(url.searchParams.get("poNo")).toBe("PO-1");
    expect(r.json.items[0]).toEqual({ id: 1, invoiceNo: "A", status: "ON_HOLD", poNo: "PO-1" });
  });
  it("rejects an unknown status", async () => {
    const { call } = await setup(() => ({}));
    expect((await call("list_invoices", { status: "PAID" })).isError).toBe(true);
  });
});

describe("get_invoice", () => {
  it("adds holdReasons from failed match lines", async () => {
    const { call } = await setup(() => ({
      body: {
        id: 5, invoiceNo: "INV-5", status: "ON_HOLD", releaseComment: null,
        match: {
          matched: false,
          lines: [
            { poLineNo: 1, itemCode: "A", reasons: [] },
            { poLineNo: 2, itemCode: "B", reasons: ["QTY_EXCEEDS_RECEIVED", "PRICE_VARIANCE"] },
          ],
        },
      },
    }));
    const r = await call("get_invoice", { id: 5 });
    expect(r.json.holdReasons).toEqual([{ poLineNo: 2, itemCode: "B", reasons: ["QTY_EXCEEDS_RECEIVED", "PRICE_VARIANCE"] }]);
    expect(r.json.releaseComment).toBeUndefined();
    expect(r.json.match.lines).toHaveLength(2);
  });
  it("validates id and maps 404", async () => {
    const { call } = await setup(() => ({ status: 404 }));
    expect((await call("get_invoice", { id: 0 })).isError).toBe(true);
    expect((await call("get_invoice", { id: "x" })).isError).toBe(true);
    expect((await call("get_invoice", { id: 99 })).text).toBe("Not found.");
  });
});

describe("list_goods_receipts", () => {
  it("passes poNo and returns a page", async () => {
    const { call, fetchMock } = await setup(() => ({ body: page([{ grNo: "GR-1", poNo: "PO-1" }]) }));
    const r = await call("list_goods_receipts", { poNo: "PO-1" });
    const url = new URL(String(fetchMock.mock.calls[0]![0]));
    expect(url.pathname).toBe("/api/receiving/receipts");
    expect(url.searchParams.get("poNo")).toBe("PO-1");
    expect(r.json.items[0].grNo).toBe("GR-1");
  });
  it("rejects bad pagination", async () => {
    const { call } = await setup(() => ({}));
    expect((await call("list_goods_receipts", { size: 0 })).isError).toBe(true);
  });
});

describe("list_edi_messages", () => {
  const rows = [
    { id: 1, transactionSet: "856", status: "FAILED", payload: "ISA..." },
    { id: 2, transactionSet: "856", status: "PROCESSED" },
  ];
  it("passes type/poNo and strips payload", async () => {
    const { call, fetchMock } = await setup(() => ({ body: page(rows) }));
    const r = await call("list_edi_messages", { type: "856", poNo: "PO-1" });
    const url = new URL(String(fetchMock.mock.calls[0]![0]));
    expect(url.searchParams.get("type")).toBe("856");
    expect(url.searchParams.has("status")).toBe(false);
    expect(r.json.items[0].payload).toBeUndefined();
    expect(r.json.items).toHaveLength(2);
  });
  it("applies status client-side and says so", async () => {
    const { call } = await setup(() => ({ body: page(rows) }));
    const r = await call("list_edi_messages", { status: "FAILED" });
    expect(r.json.items.map((m: { id: number }) => m.id)).toEqual([1]);
    expect(r.json.statusFilterNote).toBeTruthy();
  });
  it("rejects unknown type", async () => {
    const { call } = await setup(() => ({}));
    expect((await call("list_edi_messages", { type: "999" })).isError).toBe(true);
  });
});

describe("get_edi_message", () => {
  it("returns small payload untruncated with errors", async () => {
    const { call } = await setup(() => ({ body: { message: { id: 9, status: "FAILED", payload: "ISA*00~" }, errors: ["bad SE01"] } }));
    const r = await call("get_edi_message", { id: 9 });
    expect(r.json.rawPayload).toBe("ISA*00~");
    expect(r.json.rawPayloadTruncated).toBe(false);
    expect(r.json.errors).toEqual(["bad SE01"]);
    expect(r.json.message.payload).toBeUndefined();
  });
  it("truncates raw payload to 4 KB with a flag", async () => {
    const big = "A".repeat(10_000);
    const { call } = await setup(() => ({ body: { message: { id: 9, payload: big }, errors: [] } }));
    const r = await call("get_edi_message", { id: 9 });
    expect(Buffer.byteLength(r.json.rawPayload)).toBeLessThanOrEqual(RAW_PAYLOAD_LIMIT_BYTES);
    expect(r.json.rawPayloadTruncated).toBe(true);
    expect(r.json.rawPayloadBytes).toBe(10_000);
  });
  it("never splits multibyte characters", async () => {
    const { call } = await setup(() => ({ body: { message: { id: 1, payload: "あ".repeat(2000) } } }));
    const r = await call("get_edi_message", { id: 1 });
    expect(r.json.rawPayload).not.toContain("�");
    expect(r.json.rawPayloadTruncated).toBe(true);
  });
  it("validates id", async () => {
    const { call } = await setup(() => ({}));
    expect((await call("get_edi_message", { id: -1 })).isError).toBe(true);
  });
});

describe("supplier_performance", () => {
  it("passes dates", async () => {
    const { call, fetchMock } = await setup(() => ({ body: { suppliers: [{ supplierCode: "SUP001", fillRate: 0.9, onTimeDeliveryRate: null }], totals: {} } }));
    const r = await call("supplier_performance", { from: "2026-01-01", to: "2026-03-31" });
    const url = new URL(String(fetchMock.mock.calls[0]![0]));
    expect(url.pathname).toBe("/api/reports/suppliers");
    expect(url.searchParams.get("from")).toBe("2026-01-01");
    expect(r.json.suppliers[0].onTimeDeliveryRate).toBeUndefined();
  });
  it("rejects malformed dates and maps backend 400", async () => {
    const { call } = await setup(() => ({ status: 400, body: { detail: "from after to", code: "INVALID_DATE_RANGE" } }));
    expect((await call("supplier_performance", { from: "01/02/2026" })).isError).toBe(true);
    const r = await call("supplier_performance", { from: "2026-05-01", to: "2026-01-01" });
    expect(r.text).toBe("Request rejected by OpenSCM (HTTP 400): from after to [INVALID_DATE_RANGE].");
  });
});

describe("summary_report", () => {
  it("returns summary", async () => {
    const { call, fetchMock } = await setup(() => ({ body: { purchaseOrders: [{ status: "APPROVED", count: 2 }] } }));
    const r = await call("summary_report");
    expect(new URL(String(fetchMock.mock.calls[0]![0])).pathname).toBe("/api/reports/summary");
    expect(r.json.purchaseOrders[0].count).toBe(2);
  });
});

describe("get_audit_history", () => {
  it("passes entity and truncates payloads", async () => {
    const { call, fetchMock } = await setup(() => ({
      body: page([{ id: 1, eventType: "InvoicePutOnHold", entityType: "INVOICE", entityKey: "5", actor: "system", payload: "x".repeat(2000), createdAt: "t" }]),
    }));
    const r = await call("get_audit_history", { entityType: "INVOICE", entityKey: "5" });
    const url = new URL(String(fetchMock.mock.calls[0]![0]));
    expect(url.searchParams.get("entityType")).toBe("INVOICE");
    expect(url.searchParams.get("entityKey")).toBe("5");
    expect(r.json.items[0].payload).toHaveLength(500);
    expect(r.json.items[0].createdAt).toBeUndefined();
  });
  it("requires both entityType and entityKey", async () => {
    const { call } = await setup(() => ({}));
    expect((await call("get_audit_history", { entityType: "INVOICE" })).isError).toBe(true);
    expect((await call("get_audit_history", { entityKey: "5" })).isError).toBe(true);
  });
});

describe("error mapping (all tools share it)", () => {
  const calls: [string, Record<string, unknown>][] = [
    ["list_purchase_orders", {}], ["get_purchase_order", { poNo: "P" }], ["list_invoices", {}], ["get_invoice", { id: 1 }],
    ["list_goods_receipts", {}], ["list_edi_messages", {}], ["get_edi_message", { id: 1 }], ["supplier_performance", {}],
    ["summary_report", {}], ["get_audit_history", { entityType: "INVOICE", entityKey: "1" }],
  ];
  it.each(calls)("%s: backend down -> short message", async (name, args) => {
    const { call } = await setup(() => new TypeError("fetch failed: ECONNREFUSED at stack/frame.js:1"));
    const r = await call(name, args);
    expect(r.isError).toBe(true);
    expect(r.text).toBe("OpenSCM backend is not reachable at http://backend.test. Is it running?");
  });
  it.each(calls)("%s: 500 -> generic message without body", async (name, args) => {
    const { call } = await setup(() => ({ status: 500, text: "java.lang.NullPointerException\n\tat com.openscm.X" }));
    const r = await call(name, args);
    expect(r.isError).toBe(true);
    expect(r.text).toBe("OpenSCM backend error (HTTP 500). Try again later.");
  });
  it("maps 403 and timeouts", async () => {
    const { call } = await setup(() => ({ status: 403, body: { detail: "other supplier" } }));
    expect((await call("get_invoice", { id: 1 })).text).toBe("Access denied for this demo user: other supplier.");
    const t = await setup(() => Object.assign(new Error("t"), { name: "TimeoutError" }));
    expect((await t.call("summary_report")).text).toContain("did not answer in time");
  });
});
