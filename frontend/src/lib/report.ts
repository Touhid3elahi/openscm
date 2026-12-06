/**
 * Supplier performance report: types, client-side sorting and formatting for the dashboard.
 * Dependency-free leaf (no `@/` imports) so Node's test runner can load it directly.
 */

export type CurrencyAmount = { currency: string; amount: number };

/** Rates are ratios 0..1 (null = no data, i.e. zero denominator); lead time in hours. */
export type SupplierPerformance = {
  supplierCode: string | null;
  supplierName: string | null;
  poCount: number;
  poAmounts: CurrencyAmount[];
  receiptCount: number;
  onTimeReceiptCount: number;
  onTimeDeliveryRate: number | null;
  orderedQty: number;
  receivedQty: number;
  fillRate: number | null;
  invoiceCount: number;
  heldInvoiceCount: number;
  invoiceHoldRate: number | null;
  approvalCount: number;
  avgApprovalLeadTimeHours: number | null;
  asnCount: number;
  asnExceptionCount: number;
  asnExceptionRate: number | null;
};

export type SupplierReport = {
  from: string;
  to: string;
  suppliers: SupplierPerformance[];
  totals: SupplierPerformance;
};

export type StatusCount = { status: string; count: number };

export type EdiCount = { direction: string; transactionSet: string; status: string; count: number };

export type ReportSummary = {
  purchaseOrders: StatusCount[];
  invoices: StatusCount[];
  ediSince: string;
  ediMessages: EdiCount[];
};

export const SORT_KEYS = [
  "supplier",
  "poCount",
  "onTimeDeliveryRate",
  "fillRate",
  "invoiceHoldRate",
  "avgApprovalLeadTimeHours",
  "asnExceptionRate",
] as const;

export type SortKey = (typeof SORT_KEYS)[number];
export type SortDir = "asc" | "desc";

export function parseSortKey(value: string | undefined): SortKey {
  return SORT_KEYS.find((k) => k === value) ?? "supplier";
}

export function parseSortDir(value: string | undefined): SortDir {
  return value === "desc" ? "desc" : "asc";
}

/** Returns a sorted copy. Rows without data (null) always go last, whatever the direction; ties by supplier code. */
export function sortSuppliers(rows: SupplierPerformance[], key: SortKey, dir: SortDir): SupplierPerformance[] {
  const sign = dir === "asc" ? 1 : -1;
  const code = (r: SupplierPerformance) => r.supplierCode ?? "";
  return [...rows].sort((a, b) => {
    if (key === "supplier") return sign * code(a).localeCompare(code(b));
    const va = a[key];
    const vb = b[key];
    if (va === null && vb === null) return code(a).localeCompare(code(b));
    if (va === null) return 1;
    if (vb === null) return -1;
    if (va !== vb) return sign * (va - vb);
    return code(a).localeCompare(code(b));
  });
}

/** 0.8754 -> "87.5%"; null -> "—". */
export function formatRate(rate: number | null): string {
  return rate === null ? "—" : `${(rate * 100).toFixed(1)}%`;
}

/** 15.5 -> "15.5 h"; null -> "—". */
export function formatHours(hours: number | null): string {
  return hours === null ? "—" : `${hours.toFixed(1)} h`;
}

/** One entry per currency, never summed across currencies: "1,500 JPY". */
export function formatAmounts(amounts: CurrencyAmount[]): string[] {
  return amounts.map((a) => `${a.amount.toLocaleString("en-US", { maximumFractionDigits: 2 })} ${a.currency}`);
}

/** Bar width in percent for a ratio, clamped to 0..100; null -> 0. */
export function barWidth(rate: number | null): number {
  if (rate === null || !Number.isFinite(rate)) return 0;
  return Math.min(100, Math.max(0, rate * 100));
}
