/**
 * Pure helpers for the new-shipment form (no imports, so Node's test runner can load this file directly).
 * Mirrors the backend packing rules so most mistakes are caught before the request; the backend stays authoritative.
 */

export type PackageKind = "SINGLE" | "MIXED" | "MASTER";

export type PackageDraft = {
  key: string;
  type: PackageKind;
  /** key of the MASTER pallet this carton sits on, or null */
  parentKey: string | null;
  /** quantity input per PO line number (raw text) */
  qty: Record<number, string>;
};

export type ShippableLineInput = { poLineNo: number; itemCode: string; remainingQty: number };

export type PackageRequest = {
  type: PackageKind;
  parentIndex?: number;
  lines?: { poLineNo: number; qty: number }[];
};

export type BuildResult =
  | { ok: true; packages: PackageRequest[] }
  | { ok: false; error: "needPackage" | "qtyExceeds" | "packingRule"; lineNos?: number[]; packageKeys?: string[] };

function parsedLines(draft: PackageDraft): { poLineNo: number; qty: number }[] {
  const result: { poLineNo: number; qty: number }[] = [];
  for (const [lineNo, raw] of Object.entries(draft.qty)) {
    const trimmed = raw.trim();
    if (!trimmed) continue;
    const qty = Number(trimmed);
    if (!Number.isFinite(qty) || qty <= 0) continue;
    result.push({ poLineNo: Number(lineNo), qty });
  }
  return result.sort((a, b) => a.poLineNo - b.poLineNo);
}

/** Packed quantity per PO line over all drafts (MASTER pallets carry no lines). */
export function packedTotals(drafts: PackageDraft[]): Record<number, number> {
  const totals: Record<number, number> = {};
  for (const d of drafts) {
    if (d.type === "MASTER") continue;
    for (const l of parsedLines(d)) {
      totals[l.poLineNo] = (totals[l.poLineNo] ?? 0) + l.qty;
    }
  }
  return totals;
}

/**
 * Builds the `packages` array of POST /api/shipping/shipments: MASTER pallets first (so `parentIndex` always points
 * to an earlier entry), then cartons in input order. Checks SINGLE = one item, MIXED = two or more items, MASTER =
 * no lines and at least one carton, and packed qty per line <= remaining.
 */
export function buildShipmentPackages(drafts: PackageDraft[], lines: ShippableLineInput[]): BuildResult {
  const itemByLine = new Map(lines.map((l) => [l.poLineNo, l.itemCode]));
  const masters = drafts.filter((d) => d.type === "MASTER");
  const cartons = drafts.filter((d) => d.type !== "MASTER");

  const cartonLines = cartons.map((d) => ({ draft: d, lines: parsedLines(d).filter((l) => itemByLine.has(l.poLineNo)) }));
  if (cartonLines.every((c) => c.lines.length === 0)) {
    return { ok: false, error: "needPackage" };
  }

  const badPackages: string[] = [];
  for (const c of cartonLines) {
    const items = new Set(c.lines.map((l) => itemByLine.get(l.poLineNo)));
    if (c.draft.type === "SINGLE" && items.size !== 1) badPackages.push(c.draft.key);
    if (c.draft.type === "MIXED" && items.size < 2) badPackages.push(c.draft.key);
    if (c.draft.parentKey !== null && !masters.some((m) => m.key === c.draft.parentKey)) badPackages.push(c.draft.key);
  }
  for (const m of masters) {
    if (!cartons.some((c) => c.parentKey === m.key)) badPackages.push(m.key);
  }
  if (badPackages.length > 0) {
    return { ok: false, error: "packingRule", packageKeys: badPackages };
  }

  const totals = packedTotals(drafts);
  const exceeded = lines.filter((l) => (totals[l.poLineNo] ?? 0) > l.remainingQty).map((l) => l.poLineNo);
  if (exceeded.length > 0) {
    return { ok: false, error: "qtyExceeds", lineNos: exceeded };
  }

  const masterIndex = new Map(masters.map((m, i) => [m.key, i]));
  const packages: PackageRequest[] = [
    ...masters.map((): PackageRequest => ({ type: "MASTER" })),
    ...cartonLines.map(({ draft, lines: ls }): PackageRequest => {
      const parentIndex = draft.parentKey === null ? undefined : masterIndex.get(draft.parentKey);
      return parentIndex === undefined ? { type: draft.type, lines: ls } : { type: draft.type, parentIndex, lines: ls };
    }),
  ];
  return { ok: true, packages };
}
