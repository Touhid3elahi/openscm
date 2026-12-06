import type {
  CurrencyAmount,
  EdiCount,
  ReportSummary,
  StatusCount,
  SupplierPerformance,
  SupplierReport,
} from "./report";

/**
 * Demo user header sent on every backend call (read from the `demoUser` cookie), until
 * Keycloak authentication (#5) is wired in. Duplicated from lib/demoUser.ts (rather than
 * imported) so this module stays a dependency-free leaf that Node's test runner can load
 * directly without an import-map for the `@/` path alias.
 */
const DEMO_USER_COOKIE = "demoUser";
const DEFAULT_DEMO_USER = "buyer1";

async function getDemoUser(): Promise<string> {
  try {
    const { cookies } = await import("next/headers");
    return (await cookies()).get(DEMO_USER_COOKIE)?.value ?? DEFAULT_DEMO_USER;
  } catch {
    return DEFAULT_DEMO_USER;
  }
}

export type Supplier = {
  id: number;
  supplierCode: string;
  name: string;
  ediEnabled: boolean;
  active: boolean;
  createdAt: string;
};

export type PackagingType = "SINGLE" | "MASTER" | "MIXED";

export type Item = {
  id: number;
  itemCode: string;
  name: string;
  unitOfMeasure: string;
  packagingType: PackagingType;
  active: boolean;
  createdAt: string;
};

export type Plant = {
  id: number;
  plantCode: string;
  name: string;
  address: string;
  active: boolean;
  createdAt: string;
};

export type PurchaseOrderStatus =
  | "DRAFT"
  | "SUBMITTED"
  | "APPROVED"
  | "REJECTED"
  | "PARTIALLY_RECEIVED"
  | "RECEIVED";

export type PurchaseOrder = {
  id: number;
  poNo: string;
  supplierCode: string;
  plantCode: string;
  orderDate: string;
  requestedDeliveryDate: string | null;
  remarks: string | null;
  status: PurchaseOrderStatus;
  currency: string;
  totalAmount: number;
  version: number;
  createdBy: string;
  updatedBy: string;
  createdAt: string;
  updatedAt: string;
  approvedBy: string | null;
  approvedAt: string | null;
  rejectionReason: string | null;
};

export type PurchaseOrderLine = {
  id: number;
  poId: number;
  lineNo: number;
  itemCode: string;
  quantity: number;
  unitPrice: number;
  amount: number;
  deliveryDate: string | null;
};

export type PurchaseOrderDetail = PurchaseOrder & {
  lines: PurchaseOrderLine[];
};

export type PurchaseOrderPage = {
  content: PurchaseOrder[];
  page: number;
  size: number;
  totalElements: number;
  totalPages: number;
};

export type AuditLog = {
  id: number;
  eventType: string;
  entityType: string;
  entityId: number;
  entityKey: string;
  actor: string;
  occurredAt: string;
  payload: string;
  createdAt: string;
};

export type AuditLogPage = {
  content: AuditLog[];
  page: number;
  size: number;
  totalElements: number;
  totalPages: number;
};

export type GoodsReceipt = {
  id: number;
  grNo: string;
  poNo: string;
  receivedDate: string;
  receivedBy: string;
  remarks: string | null;
  createdAt: string;
  version: number;
};

export type GoodsReceiptPage = {
  content: GoodsReceipt[];
  page: number;
  size: number;
  totalElements: number;
  totalPages: number;
};

export type ReceiptProgressLine = {
  poLineNo: number;
  itemCode: string;
  orderedQty: number;
  receivedQty: number;
  remainingQty: number;
};

export type ReceiptProgress = {
  poNo: string;
  status: PurchaseOrderStatus;
  lines: ReceiptProgressLine[];
};

const backend = process.env.BACKEND_URL ?? "http://localhost:8081";

function isSupplier(value: unknown): value is Supplier {
  return typeof value === "object" && value !== null
    && "id" in value && typeof value.id === "number"
    && "supplierCode" in value && typeof value.supplierCode === "string"
    && "name" in value && typeof value.name === "string"
    && "ediEnabled" in value && typeof value.ediEnabled === "boolean"
    && "active" in value && typeof value.active === "boolean"
    && "createdAt" in value && typeof value.createdAt === "string";
}

function isPackagingType(value: unknown): value is PackagingType {
  return value === "SINGLE" || value === "MASTER" || value === "MIXED";
}

function isItem(value: unknown): value is Item {
  return typeof value === "object" && value !== null
    && "id" in value && typeof value.id === "number"
    && "itemCode" in value && typeof value.itemCode === "string"
    && "name" in value && typeof value.name === "string"
    && "unitOfMeasure" in value && typeof value.unitOfMeasure === "string"
    && "packagingType" in value && isPackagingType(value.packagingType)
    && "active" in value && typeof value.active === "boolean"
    && "createdAt" in value && typeof value.createdAt === "string";
}

function isPlant(value: unknown): value is Plant {
  return typeof value === "object" && value !== null
    && "id" in value && typeof value.id === "number"
    && "plantCode" in value && typeof value.plantCode === "string"
    && "name" in value && typeof value.name === "string"
    && "address" in value && typeof value.address === "string"
    && "active" in value && typeof value.active === "boolean"
    && "createdAt" in value && typeof value.createdAt === "string";
}

async function fetchList<T>(
  path: string,
  guard: (value: unknown) => value is T,
  label: string,
  q?: string,
): Promise<T[] | null> {
  try {
    const trimmed = q?.trim();
    const url = trimmed
      ? `${backend}${path}?q=${encodeURIComponent(trimmed)}`
      : `${backend}${path}`;
    const res = await fetch(url, {
      headers: { "X-Demo-User": await getDemoUser() },
      cache: "no-store",
      signal: AbortSignal.timeout(5000),
    });
    if (!res.ok) throw new Error(`${label} API returned HTTP ${res.status}`);
    const data: unknown = await res.json();
    if (!Array.isArray(data) || !data.every(guard)) {
      throw new Error(`${label} API returned an invalid response`);
    }
    return data;
  } catch (error) {
    console.error(`Unable to load ${label.toLowerCase()}s.`, error);
    return null;
  }
}

/** Returns null on failure so the page can display its localized error state. */
export async function fetchSuppliers(): Promise<Supplier[] | null> {
  return fetchList("/api/masterdata/suppliers", isSupplier, "Supplier");
}

export async function fetchItems(q?: string): Promise<Item[] | null> {
  return fetchList("/api/masterdata/items", isItem, "Item", q);
}

export async function fetchPlants(q?: string): Promise<Plant[] | null> {
  return fetchList("/api/masterdata/plants", isPlant, "Plant", q);
}

function isPurchaseOrderStatus(value: unknown): value is PurchaseOrderStatus {
  return value === "DRAFT" || value === "SUBMITTED" || value === "APPROVED" || value === "REJECTED"
    || value === "PARTIALLY_RECEIVED" || value === "RECEIVED";
}

function isPurchaseOrder(value: unknown): value is PurchaseOrder {
  return typeof value === "object" && value !== null
    && "id" in value && typeof value.id === "number"
    && "poNo" in value && typeof value.poNo === "string"
    && "supplierCode" in value && typeof value.supplierCode === "string"
    && "plantCode" in value && typeof value.plantCode === "string"
    && "orderDate" in value && typeof value.orderDate === "string"
    && "requestedDeliveryDate" in value && (value.requestedDeliveryDate === null || typeof value.requestedDeliveryDate === "string")
    && "remarks" in value && (value.remarks === null || typeof value.remarks === "string")
    && "status" in value && isPurchaseOrderStatus(value.status)
    && "currency" in value && typeof value.currency === "string"
    && "totalAmount" in value && typeof value.totalAmount === "number"
    && "version" in value && typeof value.version === "number"
    && "createdBy" in value && typeof value.createdBy === "string"
    && "updatedBy" in value && typeof value.updatedBy === "string"
    && "createdAt" in value && typeof value.createdAt === "string"
    && "updatedAt" in value && typeof value.updatedAt === "string"
    && "approvedBy" in value && (value.approvedBy === null || typeof value.approvedBy === "string")
    && "approvedAt" in value && (value.approvedAt === null || typeof value.approvedAt === "string")
    && "rejectionReason" in value && (value.rejectionReason === null || typeof value.rejectionReason === "string");
}

function isPurchaseOrderLine(value: unknown): value is PurchaseOrderLine {
  return typeof value === "object" && value !== null
    && "id" in value && typeof value.id === "number"
    && "poId" in value && typeof value.poId === "number"
    && "lineNo" in value && typeof value.lineNo === "number"
    && "itemCode" in value && typeof value.itemCode === "string"
    && "quantity" in value && typeof value.quantity === "number"
    && "unitPrice" in value && typeof value.unitPrice === "number"
    && "amount" in value && typeof value.amount === "number"
    && "deliveryDate" in value && (value.deliveryDate === null || typeof value.deliveryDate === "string");
}

function isPurchaseOrderDetail(value: unknown): value is PurchaseOrderDetail {
  return isPurchaseOrder(value)
    && "lines" in value && Array.isArray(value.lines) && value.lines.every(isPurchaseOrderLine);
}

function isPurchaseOrderPage(value: unknown): value is PurchaseOrderPage {
  return typeof value === "object" && value !== null
    && "content" in value && Array.isArray(value.content) && value.content.every(isPurchaseOrder)
    && "page" in value && typeof value.page === "number"
    && "size" in value && typeof value.size === "number"
    && "totalElements" in value && typeof value.totalElements === "number"
    && "totalPages" in value && typeof value.totalPages === "number";
}

export type PurchaseOrderFilter = {
  supplierCode?: string;
  status?: string;
  orderDateFrom?: string;
  orderDateTo?: string;
  page?: number;
  size?: number;
};

export async function fetchPurchaseOrders(filter: PurchaseOrderFilter = {}): Promise<PurchaseOrderPage | null> {
  try {
    const params = new URLSearchParams();
    if (filter.supplierCode?.trim()) params.set("supplierCode", filter.supplierCode.trim());
    if (filter.status?.trim()) params.set("status", filter.status.trim());
    if (filter.orderDateFrom?.trim()) params.set("orderDateFrom", filter.orderDateFrom.trim());
    if (filter.orderDateTo?.trim()) params.set("orderDateTo", filter.orderDateTo.trim());
    if (filter.page !== undefined) params.set("page", String(filter.page));
    if (filter.size !== undefined) params.set("size", String(filter.size));
    const qs = params.toString();
    const url = qs ? `${backend}/api/purchasing/orders?${qs}` : `${backend}/api/purchasing/orders`;
    const res = await fetch(url, {
      headers: { "X-Demo-User": await getDemoUser() },
      cache: "no-store",
      signal: AbortSignal.timeout(5000),
    });
    if (!res.ok) throw new Error(`PurchaseOrder API returned HTTP ${res.status}`);
    const data: unknown = await res.json();
    if (!isPurchaseOrderPage(data)) {
      throw new Error("PurchaseOrder API returned an invalid page response");
    }
    return data;
  } catch (error) {
    console.error("Unable to load purchase orders.", error);
    return null;
  }
}

export async function fetchPurchaseOrder(poNo: string): Promise<PurchaseOrderDetail | "not_found" | null> {
  try {
    const res = await fetch(`${backend}/api/purchasing/orders/${encodeURIComponent(poNo)}`, {
      headers: { "X-Demo-User": await getDemoUser() },
      cache: "no-store",
      signal: AbortSignal.timeout(5000),
    });
    if (res.status === 404) return "not_found";
    if (!res.ok) throw new Error(`PurchaseOrder API returned HTTP ${res.status}`);
    const data: unknown = await res.json();
    if (!isPurchaseOrderDetail(data)) {
      throw new Error("PurchaseOrder API returned an invalid detail response");
    }
    return data;
  } catch (error) {
    console.error("Unable to load purchase order.", error);
    return null;
  }
}

function isAuditLog(value: unknown): value is AuditLog {
  return typeof value === "object" && value !== null
    && "id" in value && typeof value.id === "number"
    && "eventType" in value && typeof value.eventType === "string"
    && "entityType" in value && typeof value.entityType === "string"
    && "entityId" in value && typeof value.entityId === "number"
    && "entityKey" in value && typeof value.entityKey === "string"
    && "actor" in value && typeof value.actor === "string"
    && "occurredAt" in value && typeof value.occurredAt === "string"
    && "payload" in value && typeof value.payload === "string"
    && "createdAt" in value && typeof value.createdAt === "string";
}

function isAuditLogPage(value: unknown): value is AuditLogPage {
  return typeof value === "object" && value !== null
    && "content" in value && Array.isArray(value.content) && value.content.every(isAuditLog)
    && "page" in value && typeof value.page === "number"
    && "size" in value && typeof value.size === "number"
    && "totalElements" in value && typeof value.totalElements === "number"
    && "totalPages" in value && typeof value.totalPages === "number";
}

export async function fetchAuditLogs(params: {
  entityType?: string;
  entityKey?: string;
  page?: number;
  size?: number;
} = {}): Promise<AuditLogPage | null> {
  try {
    const qs = new URLSearchParams();
    if (params.entityType?.trim()) qs.set("entityType", params.entityType.trim());
    if (params.entityKey?.trim()) qs.set("entityKey", params.entityKey.trim());
    if (params.page !== undefined) qs.set("page", String(params.page));
    if (params.size !== undefined) qs.set("size", String(params.size));
    const query = qs.toString();
    const url = query ? `${backend}/api/audit/logs?${query}` : `${backend}/api/audit/logs`;
    const res = await fetch(url, {
      headers: { "X-Demo-User": await getDemoUser() },
      cache: "no-store",
      signal: AbortSignal.timeout(5000),
    });
    if (!res.ok) throw new Error(`Audit API returned HTTP ${res.status}`);
    const data: unknown = await res.json();
    if (!isAuditLogPage(data)) {
      throw new Error("Audit API returned an invalid page response");
    }
    return data;
  } catch (error) {
    console.error("Unable to load audit logs.", error);
    return null;
  }
}

function isGoodsReceipt(value: unknown): value is GoodsReceipt {
  return typeof value === "object" && value !== null
    && "id" in value && typeof value.id === "number"
    && "grNo" in value && typeof value.grNo === "string"
    && "poNo" in value && typeof value.poNo === "string"
    && "receivedDate" in value && typeof value.receivedDate === "string"
    && "receivedBy" in value && typeof value.receivedBy === "string"
    && "remarks" in value && (value.remarks === null || typeof value.remarks === "string")
    && "createdAt" in value && typeof value.createdAt === "string"
    && "version" in value && typeof value.version === "number";
}

function isGoodsReceiptPage(value: unknown): value is GoodsReceiptPage {
  return typeof value === "object" && value !== null
    && "content" in value && Array.isArray(value.content) && value.content.every(isGoodsReceipt)
    && "page" in value && typeof value.page === "number"
    && "size" in value && typeof value.size === "number"
    && "totalElements" in value && typeof value.totalElements === "number"
    && "totalPages" in value && typeof value.totalPages === "number";
}

function isReceiptProgressLine(value: unknown): value is ReceiptProgressLine {
  return typeof value === "object" && value !== null
    && "poLineNo" in value && typeof value.poLineNo === "number"
    && "itemCode" in value && typeof value.itemCode === "string"
    && "orderedQty" in value && typeof value.orderedQty === "number"
    && "receivedQty" in value && typeof value.receivedQty === "number"
    && "remainingQty" in value && typeof value.remainingQty === "number";
}

function isReceiptProgress(value: unknown): value is ReceiptProgress {
  return typeof value === "object" && value !== null
    && "poNo" in value && typeof value.poNo === "string"
    && "status" in value && isPurchaseOrderStatus(value.status)
    && "lines" in value && Array.isArray(value.lines) && value.lines.every(isReceiptProgressLine);
}

export async function fetchGoodsReceipts(params: {
  poNo?: string;
  page?: number;
  size?: number;
} = {}): Promise<GoodsReceiptPage | null> {
  try {
    const qs = new URLSearchParams();
    if (params.poNo?.trim()) qs.set("poNo", params.poNo.trim());
    if (params.page !== undefined) qs.set("page", String(params.page));
    if (params.size !== undefined) qs.set("size", String(params.size));
    const query = qs.toString();
    const url = query ? `${backend}/api/receiving/receipts?${query}` : `${backend}/api/receiving/receipts`;
    const res = await fetch(url, {
      headers: { "X-Demo-User": await getDemoUser() },
      cache: "no-store",
      signal: AbortSignal.timeout(5000),
    });
    if (!res.ok) throw new Error(`Receiving API returned HTTP ${res.status}`);
    const data: unknown = await res.json();
    if (!isGoodsReceiptPage(data)) {
      throw new Error("Receiving API returned an invalid page response");
    }
    return data;
  } catch (error) {
    console.error("Unable to load goods receipts.", error);
    return null;
  }
}

export async function fetchReceiptProgress(poNo: string): Promise<ReceiptProgress | "not_found" | null> {
  try {
    const res = await fetch(`${backend}/api/receiving/orders/${encodeURIComponent(poNo)}/progress`, {
      headers: { "X-Demo-User": await getDemoUser() },
      cache: "no-store",
      signal: AbortSignal.timeout(5000),
    });
    if (res.status === 404) return "not_found";
    if (!res.ok) throw new Error(`Receiving API returned HTTP ${res.status}`);
    const data: unknown = await res.json();
    if (!isReceiptProgress(data)) {
      throw new Error("Receiving API returned an invalid progress response");
    }
    return data;
  } catch (error) {
    console.error("Unable to load receipt progress.", error);
    return null;
  }
}

export type InvoiceStatus = "RECEIVED" | "MATCHED" | "ON_HOLD" | "APPROVED_FOR_PAYMENT" | "REJECTED";

export type MatchReason =
  | "QTY_EXCEEDS_RECEIVED"
  | "PRICE_VARIANCE"
  | "SUPPLIER_MISMATCH"
  | "CURRENCY_MISMATCH";

/** MANUAL = entered in the UI/API; EDI = created from an inbound X12 810 (see ediMessageId). */
export type InvoiceSource = "MANUAL" | "EDI";

export type Invoice = {
  id: number;
  invoiceNo: string;
  supplierCode: string;
  poNo: string;
  invoiceDate: string;
  currency: string;
  totalAmount: number;
  status: InvoiceStatus;
  matchedAt: string | null;
  approvedBy: string | null;
  approvedAt: string | null;
  releaseComment: string | null;
  rejectedBy: string | null;
  rejectedAt: string | null;
  rejectComment: string | null;
  createdBy: string;
  createdAt: string;
  version: number;
  source: InvoiceSource;
  ediMessageId: number | null;
};

export type InvoiceLine = {
  id: number;
  invoiceId: number;
  poLineNo: number;
  itemCode: string;
  quantity: number;
  unitPrice: number;
  amount: number;
};

export type MatchLine = {
  poLineNo: number;
  itemCode: string;
  orderedQty: number;
  receivedQty: number;
  invoicedQty: number;
  poUnitPrice: number;
  invoiceUnitPrice: number;
  reasons: MatchReason[];
};

export type MatchResult = {
  matched: boolean;
  lines: MatchLine[];
};

export type InvoiceDetail = Invoice & {
  lines: InvoiceLine[];
  match: MatchResult | null;
};

export type InvoicePage = {
  content: Invoice[];
  page: number;
  size: number;
  totalElements: number;
  totalPages: number;
};

export type BillingLine = {
  poLineNo: number;
  itemCode: string;
  orderedQty: number;
  receivedQty: number;
  invoicedQty: number;
  billableQty: number;
  poUnitPrice: number;
};

export type BillingProgress = {
  poNo: string;
  status: PurchaseOrderStatus;
  supplierCode: string;
  currency: string;
  lines: BillingLine[];
};

function isInvoiceStatus(value: unknown): value is InvoiceStatus {
  return value === "RECEIVED" || value === "MATCHED" || value === "ON_HOLD" || value === "APPROVED_FOR_PAYMENT"
    || value === "REJECTED";
}

function isMatchReason(value: unknown): value is MatchReason {
  return value === "QTY_EXCEEDS_RECEIVED" || value === "PRICE_VARIANCE"
    || value === "SUPPLIER_MISMATCH" || value === "CURRENCY_MISMATCH";
}

function isInvoice(value: unknown): value is Invoice {
  return typeof value === "object" && value !== null
    && "id" in value && typeof value.id === "number"
    && "invoiceNo" in value && typeof value.invoiceNo === "string"
    && "supplierCode" in value && typeof value.supplierCode === "string"
    && "poNo" in value && typeof value.poNo === "string"
    && "invoiceDate" in value && typeof value.invoiceDate === "string"
    && "currency" in value && typeof value.currency === "string"
    && "totalAmount" in value && typeof value.totalAmount === "number"
    && "status" in value && isInvoiceStatus(value.status)
    && "matchedAt" in value && (value.matchedAt === null || typeof value.matchedAt === "string")
    && "approvedBy" in value && (value.approvedBy === null || typeof value.approvedBy === "string")
    && "approvedAt" in value && (value.approvedAt === null || typeof value.approvedAt === "string")
    && "releaseComment" in value && (value.releaseComment === null || typeof value.releaseComment === "string")
    && "rejectedBy" in value && (value.rejectedBy === null || typeof value.rejectedBy === "string")
    && "rejectedAt" in value && (value.rejectedAt === null || typeof value.rejectedAt === "string")
    && "rejectComment" in value && (value.rejectComment === null || typeof value.rejectComment === "string")
    && "createdBy" in value && typeof value.createdBy === "string"
    && "createdAt" in value && typeof value.createdAt === "string"
    && "version" in value && typeof value.version === "number"
    && "source" in value && (value.source === "MANUAL" || value.source === "EDI")
    && "ediMessageId" in value && (value.ediMessageId === null || typeof value.ediMessageId === "number");
}

function isInvoiceLine(value: unknown): value is InvoiceLine {
  return typeof value === "object" && value !== null
    && "id" in value && typeof value.id === "number"
    && "invoiceId" in value && typeof value.invoiceId === "number"
    && "poLineNo" in value && typeof value.poLineNo === "number"
    && "itemCode" in value && typeof value.itemCode === "string"
    && "quantity" in value && typeof value.quantity === "number"
    && "unitPrice" in value && typeof value.unitPrice === "number"
    && "amount" in value && typeof value.amount === "number";
}

function isMatchLine(value: unknown): value is MatchLine {
  return typeof value === "object" && value !== null
    && "poLineNo" in value && typeof value.poLineNo === "number"
    && "itemCode" in value && typeof value.itemCode === "string"
    && "orderedQty" in value && typeof value.orderedQty === "number"
    && "receivedQty" in value && typeof value.receivedQty === "number"
    && "invoicedQty" in value && typeof value.invoicedQty === "number"
    && "poUnitPrice" in value && typeof value.poUnitPrice === "number"
    && "invoiceUnitPrice" in value && typeof value.invoiceUnitPrice === "number"
    && "reasons" in value && Array.isArray(value.reasons) && value.reasons.every(isMatchReason);
}

function isMatchResult(value: unknown): value is MatchResult {
  return typeof value === "object" && value !== null
    && "matched" in value && typeof value.matched === "boolean"
    && "lines" in value && Array.isArray(value.lines) && value.lines.every(isMatchLine);
}

function isInvoiceDetail(value: unknown): value is InvoiceDetail {
  return isInvoice(value)
    && "lines" in value && Array.isArray(value.lines) && value.lines.every(isInvoiceLine)
    && "match" in value && (value.match === null || isMatchResult(value.match));
}

function isInvoicePage(value: unknown): value is InvoicePage {
  return typeof value === "object" && value !== null
    && "content" in value && Array.isArray(value.content) && value.content.every(isInvoice)
    && "page" in value && typeof value.page === "number"
    && "size" in value && typeof value.size === "number"
    && "totalElements" in value && typeof value.totalElements === "number"
    && "totalPages" in value && typeof value.totalPages === "number";
}

function isBillingLine(value: unknown): value is BillingLine {
  return typeof value === "object" && value !== null
    && "poLineNo" in value && typeof value.poLineNo === "number"
    && "itemCode" in value && typeof value.itemCode === "string"
    && "orderedQty" in value && typeof value.orderedQty === "number"
    && "receivedQty" in value && typeof value.receivedQty === "number"
    && "invoicedQty" in value && typeof value.invoicedQty === "number"
    && "billableQty" in value && typeof value.billableQty === "number"
    && "poUnitPrice" in value && typeof value.poUnitPrice === "number";
}

function isBillingProgress(value: unknown): value is BillingProgress {
  return typeof value === "object" && value !== null
    && "poNo" in value && typeof value.poNo === "string"
    && "status" in value && isPurchaseOrderStatus(value.status)
    && "supplierCode" in value && typeof value.supplierCode === "string"
    && "currency" in value && typeof value.currency === "string"
    && "lines" in value && Array.isArray(value.lines) && value.lines.every(isBillingLine);
}

export async function fetchInvoices(params: {
  poNo?: string;
  status?: string;
  page?: number;
  size?: number;
} = {}): Promise<InvoicePage | null> {
  try {
    const qs = new URLSearchParams();
    if (params.poNo?.trim()) qs.set("poNo", params.poNo.trim());
    if (params.status?.trim()) qs.set("status", params.status.trim());
    if (params.page !== undefined) qs.set("page", String(params.page));
    if (params.size !== undefined) qs.set("size", String(params.size));
    const query = qs.toString();
    const url = query ? `${backend}/api/invoices?${query}` : `${backend}/api/invoices`;
    const res = await fetch(url, {
      headers: { "X-Demo-User": await getDemoUser() },
      cache: "no-store",
      signal: AbortSignal.timeout(5000),
    });
    if (!res.ok) throw new Error(`Invoice API returned HTTP ${res.status}`);
    const data: unknown = await res.json();
    if (!isInvoicePage(data)) {
      throw new Error("Invoice API returned an invalid page response");
    }
    return data;
  } catch (error) {
    console.error("Unable to load invoices.", error);
    return null;
  }
}

export async function fetchInvoice(id: string): Promise<InvoiceDetail | "not_found" | null> {
  try {
    const res = await fetch(`${backend}/api/invoices/${encodeURIComponent(id)}`, {
      headers: { "X-Demo-User": await getDemoUser() },
      cache: "no-store",
      signal: AbortSignal.timeout(5000),
    });
    if (res.status === 404) return "not_found";
    if (!res.ok) throw new Error(`Invoice API returned HTTP ${res.status}`);
    const data: unknown = await res.json();
    if (!isInvoiceDetail(data)) {
      throw new Error("Invoice API returned an invalid detail response");
    }
    return data;
  } catch (error) {
    console.error("Unable to load invoice.", error);
    return null;
  }
}

export async function fetchBillingProgress(poNo: string): Promise<BillingProgress | "not_found" | null> {
  try {
    const res = await fetch(`${backend}/api/invoices/orders/${encodeURIComponent(poNo)}/billing`, {
      headers: { "X-Demo-User": await getDemoUser() },
      cache: "no-store",
      signal: AbortSignal.timeout(5000),
    });
    if (res.status === 404) return "not_found";
    if (!res.ok) throw new Error(`Invoice API returned HTTP ${res.status}`);
    const data: unknown = await res.json();
    if (!isBillingProgress(data)) {
      throw new Error("Invoice API returned an invalid billing response");
    }
    return data;
  } catch (error) {
    console.error("Unable to load billing progress.", error);
    return null;
  }
}

export type EdiMessageStatus = "GENERATED" | "SENT" | "FAILED" | "RECEIVED" | "PROCESSED";

/** Stored EDI message without payload (list view). */
export type EdiMessage = {
  id: number;
  direction: "OUT" | "IN";
  transactionSet: string;
  /** Null for an inbound file whose PO number could not be read. */
  poNo: string | null;
  controlNumber: string | null;
  status: EdiMessageStatus;
  createdAt: string;
  shipmentId: string | null;
  errorText: string | null;
  /** Inbound 810 only: invoice number and supplier code read from the file. */
  invoiceNo: string | null;
  supplierCode: string | null;
  /** Inbound 810 only: the supplier invoice created from it (set once the invoice listener has run). */
  invoiceId: number | null;
  /** Outbound 997 only: the inbound message it acknowledges. */
  relatedMessageId: number | null;
};

export type EdiMessagePage = {
  content: EdiMessage[];
  page: number;
  size: number;
  totalElements: number;
  totalPages: number;
};

function isEdiMessageStatus(value: unknown): value is EdiMessageStatus {
  return value === "GENERATED" || value === "SENT" || value === "FAILED"
    || value === "RECEIVED" || value === "PROCESSED";
}

function isEdiMessage(value: unknown): value is EdiMessage {
  return typeof value === "object" && value !== null
    && "id" in value && typeof value.id === "number"
    && "direction" in value && (value.direction === "OUT" || value.direction === "IN")
    && "transactionSet" in value && typeof value.transactionSet === "string"
    && "poNo" in value && (value.poNo === null || typeof value.poNo === "string")
    && "controlNumber" in value && (value.controlNumber === null || typeof value.controlNumber === "string")
    && "status" in value && isEdiMessageStatus(value.status)
    && "createdAt" in value && typeof value.createdAt === "string"
    && "shipmentId" in value && (value.shipmentId === null || typeof value.shipmentId === "string")
    && "errorText" in value && (value.errorText === null || typeof value.errorText === "string")
    && "invoiceNo" in value && (value.invoiceNo === null || typeof value.invoiceNo === "string")
    && "supplierCode" in value && (value.supplierCode === null || typeof value.supplierCode === "string")
    && "invoiceId" in value && (value.invoiceId === null || typeof value.invoiceId === "number")
    && "relatedMessageId" in value
    && (value.relatedMessageId === null || typeof value.relatedMessageId === "number");
}

function isEdiMessagePage(value: unknown): value is EdiMessagePage {
  return typeof value === "object" && value !== null
    && "content" in value && Array.isArray(value.content) && value.content.every(isEdiMessage)
    && "page" in value && typeof value.page === "number"
    && "size" in value && typeof value.size === "number"
    && "totalElements" in value && typeof value.totalElements === "number"
    && "totalPages" in value && typeof value.totalPages === "number";
}

export async function fetchEdiMessages(params: {
  poNo?: string;
  type?: string;
  page?: number;
  size?: number;
} = {}): Promise<EdiMessagePage | null> {
  try {
    const qs = new URLSearchParams();
    if (params.poNo?.trim()) qs.set("poNo", params.poNo.trim());
    if (params.type?.trim()) qs.set("type", params.type.trim());
    if (params.page !== undefined) qs.set("page", String(params.page));
    if (params.size !== undefined) qs.set("size", String(params.size));
    const query = qs.toString();
    const url = query ? `${backend}/api/edi/messages?${query}` : `${backend}/api/edi/messages`;
    const res = await fetch(url, {
      headers: { "X-Demo-User": await getDemoUser() },
      cache: "no-store",
      signal: AbortSignal.timeout(5000),
    });
    if (!res.ok) throw new Error(`EDI API returned HTTP ${res.status}`);
    const data: unknown = await res.json();
    if (!isEdiMessagePage(data)) {
      throw new Error("EDI API returned an invalid page response");
    }
    return data;
  } catch (error) {
    console.error("Unable to load EDI messages.", error);
    return null;
  }
}

/** Raw X12 text of one stored message; "not_found" for 404, null on backend failure. */
export async function fetchEdiMessageRaw(
  id: string,
): Promise<{ body: string; contentDisposition: string | null } | "not_found" | null> {
  try {
    const res = await fetch(`${backend}/api/edi/messages/${encodeURIComponent(id)}/raw`, {
      headers: { "X-Demo-User": await getDemoUser() },
      cache: "no-store",
      signal: AbortSignal.timeout(5000),
    });
    if (res.status === 404) return "not_found";
    if (!res.ok) throw new Error(`EDI API returned HTTP ${res.status}`);
    return { body: await res.text(), contentDisposition: res.headers.get("Content-Disposition") };
  } catch (error) {
    console.error("Unable to load EDI message.", error);
    return null;
  }
}


export type ParsedAsnLine = {
  position: number;
  poLineNo: number | null;
  itemCode: string | null;
  shippedQty: number;
};

/** Parsed view of an inbound 856 (header fields are best effort when the file has errors). */
export type ParsedAsn = {
  shipmentId: string | null;
  shipDate: string | null;
  poNo: string | null;
  lines: ParsedAsnLine[];
};

export type ParsedInvoiceLine = {
  position: number;
  poLineNo: number;
  quantity: number;
  unitOfMeasure: string;
  unitPrice: number;
  buyerPart: string | null;
};

/** Parsed view of an inbound 810; currency is null when the file had no CUR segment (PO currency applies). */
export type ParsedInvoice = {
  invoiceNo: string | null;
  invoiceDate: string | null;
  poNo: string | null;
  supplierCode: string | null;
  currency: string | null;
  totalAmount: number | null;
  lines: ParsedInvoiceLine[];
};

export type EdiMessageDetail = {
  message: EdiMessage;
  errors: string[];
  /** Inbound 856 only. */
  parsed: ParsedAsn | null;
  /** Inbound 810 only. */
  parsedInvoice: ParsedInvoice | null;
  /** Inbound only: the outbound 997 once the edi listener generated it (null before that or for unreadable files). */
  acknowledgment: EdiAcknowledgment | null;
};

/** AK5 code of a 997: A accepted, E accepted with errors, R rejected. */
export type AckCode = "A" | "E" | "R";

export type EdiAcknowledgment = {
  id: number;
  controlNumber: string;
  code: AckCode | null;
  createdAt: string;
};

function isEdiAcknowledgment(value: unknown): value is EdiAcknowledgment {
  return typeof value === "object" && value !== null
    && "id" in value && typeof value.id === "number"
    && "controlNumber" in value && typeof value.controlNumber === "string"
    && "code" in value && (value.code === null || value.code === "A" || value.code === "E" || value.code === "R")
    && "createdAt" in value && typeof value.createdAt === "string";
}

function isParsedAsnLine(value: unknown): value is ParsedAsnLine {
  return typeof value === "object" && value !== null
    && "position" in value && typeof value.position === "number"
    && "poLineNo" in value && (value.poLineNo === null || typeof value.poLineNo === "number")
    && "itemCode" in value && (value.itemCode === null || typeof value.itemCode === "string")
    && "shippedQty" in value && typeof value.shippedQty === "number";
}

function isParsedAsn(value: unknown): value is ParsedAsn {
  return typeof value === "object" && value !== null
    && "shipmentId" in value && (value.shipmentId === null || typeof value.shipmentId === "string")
    && "shipDate" in value && (value.shipDate === null || typeof value.shipDate === "string")
    && "poNo" in value && (value.poNo === null || typeof value.poNo === "string")
    && "lines" in value && Array.isArray(value.lines) && value.lines.every(isParsedAsnLine);
}

function isNullableString(value: unknown): value is string | null {
  return value === null || typeof value === "string";
}

function isParsedInvoiceLine(value: unknown): value is ParsedInvoiceLine {
  return typeof value === "object" && value !== null
    && "position" in value && typeof value.position === "number"
    && "poLineNo" in value && typeof value.poLineNo === "number"
    && "quantity" in value && typeof value.quantity === "number"
    && "unitOfMeasure" in value && typeof value.unitOfMeasure === "string"
    && "unitPrice" in value && typeof value.unitPrice === "number"
    && "buyerPart" in value && isNullableString(value.buyerPart);
}

function isParsedInvoice(value: unknown): value is ParsedInvoice {
  return typeof value === "object" && value !== null
    && "invoiceNo" in value && isNullableString(value.invoiceNo)
    && "invoiceDate" in value && isNullableString(value.invoiceDate)
    && "poNo" in value && isNullableString(value.poNo)
    && "supplierCode" in value && isNullableString(value.supplierCode)
    && "currency" in value && isNullableString(value.currency)
    && "totalAmount" in value && (value.totalAmount === null || typeof value.totalAmount === "number")
    && "lines" in value && Array.isArray(value.lines) && value.lines.every(isParsedInvoiceLine);
}

function isEdiMessageDetail(value: unknown): value is EdiMessageDetail {
  return typeof value === "object" && value !== null
    && "message" in value && isEdiMessage(value.message)
    && "errors" in value && Array.isArray(value.errors) && value.errors.every((e) => typeof e === "string")
    && "parsed" in value && (value.parsed === null || isParsedAsn(value.parsed))
    && "parsedInvoice" in value && (value.parsedInvoice === null || isParsedInvoice(value.parsedInvoice))
    && "acknowledgment" in value && (value.acknowledgment === null || isEdiAcknowledgment(value.acknowledgment));
}

/** One EDI message with errors and parsed view; "not_found" for 404, null on backend failure. */
export async function fetchEdiMessageDetail(id: string): Promise<EdiMessageDetail | "not_found" | null> {
  try {
    const res = await fetch(`${backend}/api/edi/messages/${encodeURIComponent(id)}`, {
      headers: { "X-Demo-User": await getDemoUser() },
      cache: "no-store",
      signal: AbortSignal.timeout(5000),
    });
    if (res.status === 404) return "not_found";
    if (!res.ok) throw new Error(`EDI API returned HTTP ${res.status}`);
    const data: unknown = await res.json();
    if (!isEdiMessageDetail(data)) {
      throw new Error("EDI API returned an invalid message detail response");
    }
    return data;
  } catch (error) {
    console.error("Unable to load EDI message detail.", error);
    return null;
  }
}

export type ExpectedReceiptStatus = "EXPECTED" | "CONFIRMED" | "CANCELLED";
/** EDI = inbound 856; PORTAL = supplier ship confirmation (shipmentId holds the shipment no). */
export type ExpectedReceiptSource = "EDI" | "PORTAL";
export type ExpectedLineStatus = "OK" | "EXCEPTION";

export type ExpectedReceiptLine = {
  id: number;
  expectedReceiptId: number;
  asnLineNo: number;
  poLineNo: number | null;
  itemCode: string | null;
  shippedQty: number;
  status: ExpectedLineStatus;
  exceptionCode: string | null;
  exceptionDetail: string | null;
};

/**
 * Expected receipt created (asynchronously) from an inbound ASN (EDI 856) or a confirmed portal shipment; pre-fills
 * the goods receipt form.
 */
export type ExpectedReceipt = {
  id: number;
  poNo: string;
  shipmentId: string;
  shipDate: string | null;
  ediMessageId: number | null;
  source: ExpectedReceiptSource;
  status: ExpectedReceiptStatus;
  grNo: string | null;
  confirmedBy: string | null;
  confirmedAt: string | null;
  createdAt: string;
  version: number;
  lines: ExpectedReceiptLine[];
};

function isExpectedReceiptLine(value: unknown): value is ExpectedReceiptLine {
  return typeof value === "object" && value !== null
    && "id" in value && typeof value.id === "number"
    && "expectedReceiptId" in value && typeof value.expectedReceiptId === "number"
    && "asnLineNo" in value && typeof value.asnLineNo === "number"
    && "poLineNo" in value && (value.poLineNo === null || typeof value.poLineNo === "number")
    && "itemCode" in value && (value.itemCode === null || typeof value.itemCode === "string")
    && "shippedQty" in value && typeof value.shippedQty === "number"
    && "status" in value && (value.status === "OK" || value.status === "EXCEPTION")
    && "exceptionCode" in value && (value.exceptionCode === null || typeof value.exceptionCode === "string")
    && "exceptionDetail" in value && (value.exceptionDetail === null || typeof value.exceptionDetail === "string");
}

function isExpectedReceipt(value: unknown): value is ExpectedReceipt {
  return typeof value === "object" && value !== null
    && "id" in value && typeof value.id === "number"
    && "poNo" in value && typeof value.poNo === "string"
    && "shipmentId" in value && typeof value.shipmentId === "string"
    && "shipDate" in value && (value.shipDate === null || typeof value.shipDate === "string")
    && "ediMessageId" in value && (value.ediMessageId === null || typeof value.ediMessageId === "number")
    && "source" in value && (value.source === "EDI" || value.source === "PORTAL")
    && "status" in value && (value.status === "EXPECTED" || value.status === "CONFIRMED" || value.status === "CANCELLED")
    && "grNo" in value && (value.grNo === null || typeof value.grNo === "string")
    && "createdAt" in value && typeof value.createdAt === "string"
    && "version" in value && typeof value.version === "number"
    && "lines" in value && Array.isArray(value.lines) && value.lines.every(isExpectedReceiptLine);
}

export async function fetchExpectedReceipts(params: {
  poNo?: string;
  status?: ExpectedReceiptStatus;
} = {}): Promise<ExpectedReceipt[] | null> {
  try {
    const qs = new URLSearchParams();
    if (params.poNo?.trim()) qs.set("poNo", params.poNo.trim());
    if (params.status) qs.set("status", params.status);
    const query = qs.toString();
    const url = query
      ? `${backend}/api/receiving/expected-receipts?${query}`
      : `${backend}/api/receiving/expected-receipts`;
    const res = await fetch(url, {
      headers: { "X-Demo-User": await getDemoUser() },
      cache: "no-store",
      signal: AbortSignal.timeout(5000),
    });
    if (!res.ok) throw new Error(`Receiving API returned HTTP ${res.status}`);
    const data: unknown = await res.json();
    if (!Array.isArray(data) || !data.every(isExpectedReceipt)) {
      throw new Error("Receiving API returned an invalid expected receipts response");
    }
    return data;
  } catch (error) {
    console.error("Unable to load expected receipts.", error);
    return null;
  }
}

export async function fetchExpectedReceipt(id: string): Promise<ExpectedReceipt | "not_found" | null> {
  try {
    const res = await fetch(`${backend}/api/receiving/expected-receipts/${encodeURIComponent(id)}`, {
      headers: { "X-Demo-User": await getDemoUser() },
      cache: "no-store",
      signal: AbortSignal.timeout(5000),
    });
    if (res.status === 404) return "not_found";
    if (!res.ok) throw new Error(`Receiving API returned HTTP ${res.status}`);
    const data: unknown = await res.json();
    if (!isExpectedReceipt(data)) {
      throw new Error("Receiving API returned an invalid expected receipt response");
    }
    return data;
  } catch (error) {
    console.error("Unable to load expected receipt.", error);
    return null;
  }
}

// --- Shipping (supplier ship confirmation) ---------------------------------------------------------------------

export type ShipmentStatus = "DRAFT" | "CONFIRMED" | "CANCELLED";
export type PackageType = "SINGLE" | "MIXED" | "MASTER";

export type ShipmentSummary = {
  id: number;
  shipmentNo: string;
  supplierCode: string;
  poNo: string;
  shipToPlantCode: string;
  shipDate: string;
  carrier: string | null;
  trackingNo: string | null;
  eta: string | null;
  status: ShipmentStatus;
  confirmedBy: string | null;
  confirmedAt: string | null;
  createdAt: string;
  version: number;
  packageCount: number;
  totalQty: number;
};

export type ShipmentPage = {
  content: ShipmentSummary[];
  page: number;
  size: number;
  totalElements: number;
  totalPages: number;
};

export type ShipmentPackageLine = {
  id: number;
  packageId: number;
  poLineNo: number;
  itemCode: string;
  qty: number;
};

export type ShipmentPackage = {
  id: number;
  packageNo: string;
  packageType: PackageType;
  parentPackageId: number | null;
  labelPrintCount: number;
  childCount: number;
  lines: ShipmentPackageLine[];
};

export type ShipmentDetail = {
  id: number;
  shipmentNo: string;
  supplierCode: string;
  poNo: string;
  shipToPlantCode: string;
  shipDate: string;
  carrier: string | null;
  trackingNo: string | null;
  eta: string | null;
  status: ShipmentStatus;
  confirmedBy: string | null;
  confirmedAt: string | null;
  cancelledBy: string | null;
  cancelledAt: string | null;
  createdBy: string;
  createdAt: string;
  updatedBy: string;
  updatedAt: string;
  version: number;
  packages: ShipmentPackage[];
  lineTotals: { poLineNo: number; itemCode: string; qty: number }[];
};

export type ShippableLine = {
  poLineNo: number;
  itemCode: string;
  orderedQty: number;
  receivedQty: number;
  inTransitQty: number;
  remainingQty: number;
};

export type ShippableOrder = {
  poNo: string;
  supplierCode: string;
  shipToPlantCode: string;
  poStatus: string;
  shippable: boolean;
  lines: ShippableLine[];
};

function isObject(value: unknown): value is Record<string, unknown> {
  return typeof value === "object" && value !== null;
}

function isShipmentStatus(value: unknown): value is ShipmentStatus {
  return value === "DRAFT" || value === "CONFIRMED" || value === "CANCELLED";
}

function isPackageType(value: unknown): value is PackageType {
  return value === "SINGLE" || value === "MIXED" || value === "MASTER";
}

function isShipmentHeader(v: Record<string, unknown>): boolean {
  return typeof v.id === "number"
    && typeof v.shipmentNo === "string"
    && typeof v.supplierCode === "string"
    && typeof v.poNo === "string"
    && typeof v.shipToPlantCode === "string"
    && typeof v.shipDate === "string"
    && isNullableString(v.carrier)
    && isNullableString(v.trackingNo)
    && isNullableString(v.eta)
    && isShipmentStatus(v.status)
    && isNullableString(v.confirmedBy)
    && typeof v.version === "number";
}

function isShipmentSummary(value: unknown): value is ShipmentSummary {
  return isObject(value) && isShipmentHeader(value)
    && typeof value.packageCount === "number"
    && typeof value.totalQty === "number";
}

function isShipmentPage(value: unknown): value is ShipmentPage {
  return isObject(value)
    && Array.isArray(value.content) && value.content.every(isShipmentSummary)
    && typeof value.page === "number"
    && typeof value.totalElements === "number"
    && typeof value.totalPages === "number";
}

function isShipmentPackage(value: unknown): value is ShipmentPackage {
  return isObject(value)
    && typeof value.id === "number"
    && typeof value.packageNo === "string"
    && isPackageType(value.packageType)
    && (value.parentPackageId === null || typeof value.parentPackageId === "number")
    && typeof value.labelPrintCount === "number"
    && typeof value.childCount === "number"
    && Array.isArray(value.lines)
    && value.lines.every((l) => isObject(l) && typeof l.poLineNo === "number"
      && typeof l.itemCode === "string" && typeof l.qty === "number");
}

function isShipmentDetail(value: unknown): value is ShipmentDetail {
  return isObject(value) && isShipmentHeader(value)
    && typeof value.createdBy === "string"
    && Array.isArray(value.packages) && value.packages.every(isShipmentPackage)
    && Array.isArray(value.lineTotals);
}

function isShippableOrder(value: unknown): value is ShippableOrder {
  return isObject(value)
    && typeof value.poNo === "string"
    && typeof value.supplierCode === "string"
    && typeof value.shippable === "boolean"
    && Array.isArray(value.lines)
    && value.lines.every((l) => isObject(l) && typeof l.poLineNo === "number" && typeof l.itemCode === "string"
      && typeof l.orderedQty === "number" && typeof l.receivedQty === "number"
      && typeof l.inTransitQty === "number" && typeof l.remainingQty === "number");
}

async function fetchJson<T>(
  path: string,
  guard: (value: unknown) => value is T,
  label: string,
): Promise<T | "not_found" | null> {
  try {
    const res = await fetch(`${backend}${path}`, {
      headers: { "X-Demo-User": await getDemoUser() },
      cache: "no-store",
      signal: AbortSignal.timeout(5000),
    });
    if (res.status === 404) return "not_found";
    if (!res.ok) throw new Error(`${label} API returned HTTP ${res.status}`);
    const data: unknown = await res.json();
    if (!guard(data)) throw new Error(`${label} API returned an invalid response`);
    return data;
  } catch (error) {
    console.error(`Unable to load ${label.toLowerCase()}.`, error);
    return null;
  }
}

/** Shipments visible to the current demo user (a supplier user only gets its own); null on failure. */
export async function fetchShipments(params: {
  poNo?: string;
  status?: ShipmentStatus;
  page?: number;
  size?: number;
} = {}): Promise<ShipmentPage | null> {
  const qs = new URLSearchParams();
  if (params.poNo?.trim()) qs.set("poNo", params.poNo.trim());
  if (params.status) qs.set("status", params.status);
  if (params.page !== undefined) qs.set("page", String(params.page));
  if (params.size !== undefined) qs.set("size", String(params.size));
  const query = qs.toString();
  const result = await fetchJson(`/api/shipping/shipments${query ? `?${query}` : ""}`, isShipmentPage, "Shipping");
  return result === "not_found" ? null : result;
}

export async function fetchShipment(id: string): Promise<ShipmentDetail | "not_found" | null> {
  return fetchJson(`/api/shipping/shipments/${encodeURIComponent(id)}`, isShipmentDetail, "Shipping");
}

export async function fetchShippableOrder(poNo: string): Promise<ShippableOrder | "not_found" | null> {
  return fetchJson(`/api/shipping/orders/${encodeURIComponent(poNo)}/shippable`, isShippableOrder, "Shipping");
}

/**
 * Label PDF of one package or of every package of a shipment. Each call is a print (the backend increments the
 * print count; prints after the first are audited as reissues). 409 = shipment not confirmed.
 */
export async function fetchLabelPdf(
  kind: "package" | "shipment",
  id: string,
): Promise<{ body: ArrayBuffer; contentDisposition: string | null } | "not_found" | "conflict" | null> {
  const path = kind === "package"
    ? `/api/shipping/packages/${encodeURIComponent(id)}/label.pdf`
    : `/api/shipping/shipments/${encodeURIComponent(id)}/labels.pdf`;
  try {
    const res = await fetch(`${backend}${path}`, {
      headers: { "X-Demo-User": await getDemoUser() },
      cache: "no-store",
      signal: AbortSignal.timeout(10000),
    });
    if (res.status === 404) return "not_found";
    if (res.status === 409) return "conflict";
    if (!res.ok) throw new Error(`Shipping API returned HTTP ${res.status}`);
    return { body: await res.arrayBuffer(), contentDisposition: res.headers.get("Content-Disposition") };
  } catch (error) {
    console.error("Unable to load shipping label.", error);
    return null;
  }
}

// --- Reporting (dashboard) -------------------------------------------------------------------------------------

function isNullableNumber(value: unknown): value is number | null {
  return value === null || typeof value === "number";
}

function isCurrencyAmount(value: unknown): value is CurrencyAmount {
  return typeof value === "object" && value !== null
    && "currency" in value && typeof value.currency === "string"
    && "amount" in value && typeof value.amount === "number";
}

function isSupplierPerformance(value: unknown): value is SupplierPerformance {
  return typeof value === "object" && value !== null
    && "supplierCode" in value && isNullableString(value.supplierCode)
    && "supplierName" in value && isNullableString(value.supplierName)
    && "poCount" in value && typeof value.poCount === "number"
    && "poAmounts" in value && Array.isArray(value.poAmounts) && value.poAmounts.every(isCurrencyAmount)
    && "onTimeDeliveryRate" in value && isNullableNumber(value.onTimeDeliveryRate)
    && "fillRate" in value && isNullableNumber(value.fillRate)
    && "invoiceHoldRate" in value && isNullableNumber(value.invoiceHoldRate)
    && "avgApprovalLeadTimeHours" in value && isNullableNumber(value.avgApprovalLeadTimeHours)
    && "asnExceptionRate" in value && isNullableNumber(value.asnExceptionRate);
}

function isSupplierReport(value: unknown): value is SupplierReport {
  return typeof value === "object" && value !== null
    && "from" in value && typeof value.from === "string"
    && "to" in value && typeof value.to === "string"
    && "suppliers" in value && Array.isArray(value.suppliers) && value.suppliers.every(isSupplierPerformance)
    && "totals" in value && isSupplierPerformance(value.totals);
}

function isStatusCount(value: unknown): value is StatusCount {
  return typeof value === "object" && value !== null
    && "status" in value && typeof value.status === "string"
    && "count" in value && typeof value.count === "number";
}

function isEdiCount(value: unknown): value is EdiCount {
  return isStatusCount(value)
    && "direction" in value && typeof value.direction === "string"
    && "transactionSet" in value && typeof value.transactionSet === "string";
}

function isReportSummary(value: unknown): value is ReportSummary {
  return typeof value === "object" && value !== null
    && "purchaseOrders" in value && Array.isArray(value.purchaseOrders) && value.purchaseOrders.every(isStatusCount)
    && "invoices" in value && Array.isArray(value.invoices) && value.invoices.every(isStatusCount)
    && "ediSince" in value && typeof value.ediSince === "string"
    && "ediMessages" in value && Array.isArray(value.ediMessages) && value.ediMessages.every(isEdiCount);
}

/**
 * Supplier performance for orders dated in [from, to] (both inclusive; backend default: last 90 days).
 * "invalid_range" for a 400 (from after to, too long, bad date), null on backend failure.
 */
export async function fetchSupplierReport(params: { from?: string; to?: string } = {}):
  Promise<SupplierReport | "invalid_range" | null> {
  try {
    const qs = new URLSearchParams();
    if (params.from?.trim()) qs.set("from", params.from.trim());
    if (params.to?.trim()) qs.set("to", params.to.trim());
    const query = qs.toString();
    const url = query ? `${backend}/api/reports/suppliers?${query}` : `${backend}/api/reports/suppliers`;
    const res = await fetch(url, {
      headers: { "X-Demo-User": await getDemoUser() },
      cache: "no-store",
      signal: AbortSignal.timeout(5000),
    });
    if (res.status === 400) return "invalid_range";
    if (!res.ok) throw new Error(`Report API returned HTTP ${res.status}`);
    const data: unknown = await res.json();
    if (!isSupplierReport(data)) {
      throw new Error("Report API returned an invalid supplier report");
    }
    return data;
  } catch (error) {
    console.error("Unable to load the supplier report.", error);
    return null;
  }
}

/** Status counts (POs, invoices) and EDI messages of the last 30 days; null on backend failure. */
export async function fetchReportSummary(): Promise<ReportSummary | null> {
  try {
    const res = await fetch(`${backend}/api/reports/summary`, {
      headers: { "X-Demo-User": await getDemoUser() },
      cache: "no-store",
      signal: AbortSignal.timeout(5000),
    });
    if (!res.ok) throw new Error(`Report API returned HTTP ${res.status}`);
    const data: unknown = await res.json();
    if (!isReportSummary(data)) {
      throw new Error("Report API returned an invalid summary");
    }
    return data;
  } catch (error) {
    console.error("Unable to load the report summary.", error);
    return null;
  }
}
