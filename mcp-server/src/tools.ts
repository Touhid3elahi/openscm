import { z } from "zod";
import type { ApiClient } from "./client.js";

export const RAW_PAYLOAD_LIMIT_BYTES = 4096;
const AUDIT_PAYLOAD_LIMIT = 500;

const page = z.number().int().min(0).default(0).describe("Zero-based page number (default 0).");
const size = z.number().int().min(1).max(50).default(20).describe("Rows per page, 1-50 (default 20).");
const poNoField = z.string().trim().min(1).max(40);
const isoDate = z.string().regex(/^\d{4}-\d{2}-\d{2}$/, "Use ISO date format YYYY-MM-DD.");

const PO_STATUSES = ["DRAFT", "SUBMITTED", "APPROVED", "REJECTED", "PARTIALLY_RECEIVED", "RECEIVED"] as const;
const INVOICE_STATUSES = ["RECEIVED", "MATCHED", "ON_HOLD", "APPROVED_FOR_PAYMENT", "REJECTED"] as const;
const EDI_STATUSES = ["GENERATED", "SENT", "FAILED", "RECEIVED", "PROCESSED"] as const;

export interface ToolDef<S extends z.ZodRawShape = z.ZodRawShape> {
  name: string;
  title: string;
  description: string;
  inputSchema: S;
  run: (api: ApiClient, args: z.infer<z.ZodObject<S>>) => Promise<unknown>;
}

function tool<S extends z.ZodRawShape>(def: ToolDef<S>): ToolDef<S> {
  return def;
}

/** Drops null/undefined fields so outputs stay small. */
export function compact<T>(value: T): T {
  if (Array.isArray(value)) return value.map(compact) as T;
  if (value && typeof value === "object") {
    const out: Record<string, unknown> = {};
    for (const [k, v] of Object.entries(value)) if (v !== null && v !== undefined) out[k] = compact(v);
    return out as T;
  }
  return value;
}

interface Paged<T> {
  content?: T[];
  page?: number;
  size?: number;
  totalElements?: number;
  totalPages?: number;
}

function pageOf<T, R = T>(p: Paged<T>, map: (row: T) => R = (r) => r as unknown as R) {
  return {
    page: p.page ?? 0,
    size: p.size ?? 0,
    totalElements: p.totalElements ?? 0,
    totalPages: p.totalPages ?? 0,
    items: (p.content ?? []).map(map),
  };
}

/** Cuts a string to at most `limit` UTF-8 bytes without splitting a character. */
export function truncateBytes(text: string, limit: number) {
  const buf = Buffer.from(text, "utf8");
  if (buf.length <= limit) return { text, truncated: false, bytes: buf.length };
  let end = limit;
  while (end > 0 && (buf[end]! & 0xc0) === 0x80) end--;
  return { text: buf.subarray(0, end).toString("utf8"), truncated: true, bytes: buf.length };
}

type Row = Record<string, unknown>;
const omit = (row: Row, ...keys: string[]) => {
  const copy = { ...row };
  for (const k of keys) delete copy[k];
  return copy;
};

export const tools = [
  tool({
    name: "list_purchase_orders",
    title: "List purchase orders",
    description:
      "List purchase orders (newest first as returned by the backend), optionally filtered by status and/or supplier code. " +
      "Returns a page of header rows (poNo, supplier, plant, dates, status, currency, totalAmount). " +
      "Use get_purchase_order for lines, receipts, invoices and shipments.",
    inputSchema: {
      status: z.enum(PO_STATUSES).optional().describe("PO status filter."),
      supplierCode: z.string().trim().min(1).max(20).optional().describe("Supplier code, e.g. SUP001."),
      page,
      size,
    },
    run: async (api, a) =>
      pageOf(
        await api.getJson<Paged<Row>>("/api/purchasing/orders", {
          status: a.status,
          supplierCode: a.supplierCode,
          page: a.page,
          size: a.size,
        }),
        (r) => compact(omit(r, "updatedBy", "updatedAt")),
      ),
  }),

  tool({
    name: "get_purchase_order",
    title: "Get purchase order",
    description:
      "Get one purchase order by PO number: header, ordered lines, receipt progress (ordered/received/remaining per line), " +
      "linked supplier invoices (summary) and shipments (summary). Related sections that fail to load are listed in `warnings`.",
    inputSchema: { poNo: poNoField.describe("Purchase order number, e.g. PO-20250101-0001.") },
    run: async (api, a) => {
      const enc = encodeURIComponent(a.poNo);
      const order = await api.getJson<Row>(`/api/purchasing/orders/${enc}`);
      const warnings: string[] = [];
      const safe = async <T>(label: string, fn: () => Promise<T>): Promise<T | undefined> => {
        try {
          return await fn();
        } catch (e) {
          warnings.push(`${label}: ${e instanceof Error ? e.message : "failed to load"}`);
          return undefined;
        }
      };
      const [progress, invoices, shipments] = await Promise.all([
        safe("receiptProgress", () => api.getJson<Row>(`/api/receiving/orders/${enc}/progress`)),
        safe("invoices", () => api.getJson<Paged<Row>>("/api/invoices", { poNo: a.poNo, size: 50 })),
        safe("shipments", () => api.getJson<Paged<Row>>("/api/shipping/shipments", { poNo: a.poNo, size: 50 })),
      ]);
      return compact({
        order,
        receiptProgress: progress?.lines,
        invoices: invoices?.content?.map((i) =>
          pick(i, ["id", "invoiceNo", "status", "invoiceDate", "currency", "totalAmount", "source"]),
        ),
        shipments: shipments?.content?.map((s) =>
          pick(s, ["id", "shipmentNo", "status", "shipDate", "eta", "carrier", "packageCount", "totalQty"]),
        ),
        warnings: warnings.length ? warnings : undefined,
      });
    },
  }),

  tool({
    name: "list_invoices",
    title: "List supplier invoices",
    description:
      "List supplier invoices, optionally filtered by status (MATCHED, ON_HOLD, ...) and/or PO number. " +
      "Use get_invoice for the per-line 3-way match result and hold reasons.",
    inputSchema: {
      status: z.enum(INVOICE_STATUSES).optional().describe("Invoice status filter."),
      poNo: poNoField.optional().describe("Only invoices against this PO."),
      page,
      size,
    },
    run: async (api, a) =>
      pageOf(
        await api.getJson<Paged<Row>>("/api/invoices", { status: a.status, poNo: a.poNo, page: a.page, size: a.size }),
        (r) => compact(pick(r, ["id", "invoiceNo", "supplierCode", "poNo", "invoiceDate", "currency", "totalAmount", "status", "source", "createdBy"])),
      ),
  }),

  tool({
    name: "get_invoice",
    title: "Get supplier invoice",
    description:
      "Get one supplier invoice by numeric id: header, lines, and the latest 3-way match evidence per line " +
      "(ordered, received, cumulative invoiced qty, PO vs invoice price). `holdReasons` lists lines that failed with reasons " +
      "QTY_EXCEEDS_RECEIVED, PRICE_VARIANCE, SUPPLIER_MISMATCH or CURRENCY_MISMATCH. Also shows release/reject comments.",
    inputSchema: { id: z.number().int().positive().describe("Invoice id (numeric, from list_invoices).") },
    run: async (api, a) => {
      const inv = await api.getJson<Row & { match?: { matched?: boolean; lines?: Row[] } }>(`/api/invoices/${a.id}`);
      const failed = (inv.match?.lines ?? []).filter((l) => Array.isArray(l.reasons) && l.reasons.length > 0);
      return compact({
        ...inv,
        holdReasons: failed.map((l) => ({ poLineNo: l.poLineNo, itemCode: l.itemCode, reasons: l.reasons })),
      });
    },
  }),

  tool({
    name: "list_goods_receipts",
    title: "List goods receipts",
    description: "List goods receipts, optionally for one PO number. Paged header rows (grNo, poNo, received date, status).",
    inputSchema: { poNo: poNoField.optional().describe("Only receipts for this PO."), page, size },
    run: async (api, a) =>
      pageOf(
        await api.getJson<Paged<Row>>("/api/receiving/receipts", { poNo: a.poNo, page: a.page, size: a.size }),
        (r) => compact(r),
      ),
  }),

  tool({
    name: "list_edi_messages",
    title: "List EDI messages",
    description:
      "List stored X12 EDI messages (850 out, 856/810 in, 997 out), newest first, optionally by transaction set type and PO. " +
      "The backend cannot filter by status, so `status` is applied to the fetched page only (see `statusFilterNote`); " +
      "page through for more. Raw payloads are not included - use get_edi_message.",
    inputSchema: {
      type: z.enum(["850", "856", "810", "997"]).optional().describe("X12 transaction set."),
      status: z.enum(EDI_STATUSES).optional().describe("Status filter applied to the returned page only."),
      poNo: poNoField.optional(),
      page,
      size,
    },
    run: async (api, a) => {
      const res = pageOf(
        await api.getJson<Paged<Row>>("/api/edi/messages", { type: a.type, poNo: a.poNo, page: a.page, size: a.size }),
        (r) => compact(omit(r, "payload")),
      );
      if (!a.status) return res;
      return {
        ...res,
        items: res.items.filter((m) => (m as Row).status === a.status),
        statusFilterNote: "status filter applied to this page only; totalElements counts all matches of type/poNo.",
      };
    },
  }),

  tool({
    name: "get_edi_message",
    title: "Get EDI message",
    description:
      "Get one EDI message by numeric id: metadata, parse errors, parsed view (856/810), the 997 acknowledgment if any, " +
      `and the raw X12 text truncated to ${RAW_PAYLOAD_LIMIT_BYTES} bytes (see rawPayloadTruncated / rawPayloadBytes).`,
    inputSchema: { id: z.number().int().positive().describe("EDI message id (from list_edi_messages).") },
    run: async (api, a) => {
      const d = await api.getJson<{ message?: Row & { payload?: string }; errors?: string[] } & Row>(`/api/edi/messages/${a.id}`);
      const { payload, ...message } = d.message ?? {};
      const raw = typeof payload === "string" ? truncateBytes(payload, RAW_PAYLOAD_LIMIT_BYTES) : undefined;
      return compact({
        ...d,
        message,
        errors: d.errors ?? [],
        rawPayload: raw?.text,
        rawPayloadTruncated: raw?.truncated ?? false,
        rawPayloadBytes: raw?.bytes,
      });
    },
  }),

  tool({
    name: "supplier_performance",
    title: "Supplier performance report",
    description:
      "Supplier performance KPIs for POs with order date in [from, to] (inclusive, ISO dates; default: last 90 days; max 1096 days): " +
      "PO count/amount per currency, on-time delivery rate, fill rate, invoice hold rate, approval lead time, ASN exception rate. " +
      "Rates are ratios (0.95 = 95%) or null when there is no data.",
    inputSchema: {
      from: isoDate.optional().describe("Start date YYYY-MM-DD."),
      to: isoDate.optional().describe("End date YYYY-MM-DD."),
    },
    run: async (api, a) => compact(await api.getJson("/api/reports/suppliers", { from: a.from, to: a.to })),
  }),

  tool({
    name: "summary_report",
    title: "Summary report",
    description: "Current PO and invoice counts per status, and EDI message counts per direction/transaction set/status for the last 30 days.",
    inputSchema: {},
    run: async (api) => compact(await api.getJson("/api/reports/summary")),
  }),

  tool({
    name: "get_audit_history",
    title: "Get audit history",
    description:
      "Audit trail of domain events for one entity. entityType is e.g. PURCHASE_ORDER, GOODS_RECEIPT, INVOICE, EDI_MESSAGE or SHIPMENT; " +
      "entityKey is the PO number / GR number / invoice id / EDI message id / shipment number. Event payloads are cut to " +
      `${AUDIT_PAYLOAD_LIMIT} characters.`,
    inputSchema: {
      entityType: z.string().trim().min(1).max(40).describe("Entity type, e.g. INVOICE."),
      entityKey: z.string().trim().min(1).max(60).describe("Entity key, e.g. a PO number or an invoice id."),
      page,
      size,
    },
    run: async (api, a) =>
      pageOf(
        await api.getJson<Paged<Row>>("/api/audit/logs", {
          entityType: a.entityType,
          entityKey: a.entityKey,
          page: a.page,
          size: a.size,
        }),
        (r) =>
          compact({
            ...pick(r, ["id", "eventType", "entityType", "entityKey", "actor", "occurredAt"]),
            payload: typeof r.payload === "string" ? r.payload.slice(0, AUDIT_PAYLOAD_LIMIT) : undefined,
          }),
      ),
  }),
];

function pick(row: Row, keys: string[]): Row {
  const out: Row = {};
  for (const k of keys) if (row[k] !== undefined) out[k] = row[k];
  return out;
}
