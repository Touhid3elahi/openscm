"use client";

import Link from "next/link";
import { useRouter } from "next/navigation";
import { useState } from "react";
import { Button } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
import { Label } from "@/components/ui/label";
import type { ShippableOrder } from "@/lib/api";
import type { DemoUser } from "@/lib/demoUser";
import { buildShipmentPackages, packedTotals, type PackageDraft, type PackageKind } from "@/lib/shipping";

export type ShipmentFormLabels = {
  poNo: string;
  shipToPlant: string;
  shipDate: string;
  carrier: string;
  trackingNo: string;
  eta: string;
  lineNo: string;
  item: string;
  orderedQty: string;
  receivedQty: string;
  inTransitQty: string;
  shippableQty: string;
  packedTotal: string;
  packages: string;
  packageType: string;
  packageSingle: string;
  packageMixed: string;
  packageMaster: string;
  parentPackage: string;
  noParent: string;
  addPackage: string;
  removePackage: string;
  packQty: string;
  packingRulesHint: string;
  saveShipmentDraft: string;
  saving: string;
  cancel: string;
  shipmentNeedsPackage: string;
  shipmentQtyExceeds: string;
};

type Props = {
  order: ShippableOrder;
  demoUser: DemoUser;
  labels: ShipmentFormLabels;
};

function todayIso(): string {
  return new Date().toISOString().slice(0, 10);
}

let keySeq = 0;
function newDraft(type: PackageKind, parentKey: string | null = null): PackageDraft {
  keySeq += 1;
  return { key: `p${keySeq}`, type, parentKey, qty: {} };
}

export function ShipmentForm({ order, demoUser, labels }: Props) {
  const router = useRouter();
  const [shipDate, setShipDate] = useState(todayIso());
  const [carrier, setCarrier] = useState("");
  const [trackingNo, setTrackingNo] = useState("");
  const [eta, setEta] = useState("");
  const [drafts, setDrafts] = useState<PackageDraft[]>(() => [newDraft("SINGLE")]);
  const [submitting, setSubmitting] = useState(false);
  const [errorMsg, setErrorMsg] = useState<string | null>(null);
  const [badKeys, setBadKeys] = useState<string[]>([]);
  const [badLines, setBadLines] = useState<number[]>([]);

  const typeLabel: Record<PackageKind, string> = {
    SINGLE: labels.packageSingle,
    MIXED: labels.packageMixed,
    MASTER: labels.packageMaster,
  };
  const totals = packedTotals(drafts);
  const masters = drafts.filter((d) => d.type === "MASTER");
  const backHref = `/purchasing/orders/${encodeURIComponent(order.poNo)}`;

  function update(key: string, change: (d: PackageDraft) => PackageDraft) {
    setDrafts((prev) => prev.map((d) => (d.key === key ? change(d) : d)));
  }

  function remove(key: string) {
    setDrafts((prev) =>
      prev.filter((d) => d.key !== key).map((d) => (d.parentKey === key ? { ...d, parentKey: null } : d)),
    );
  }

  function masterName(key: string): string {
    const index = masters.findIndex((m) => m.key === key);
    return `${labels.packageMaster} #${index + 1}`;
  }

  async function submit() {
    if (submitting) return;
    setErrorMsg(null);
    setBadKeys([]);
    setBadLines([]);
    const built = buildShipmentPackages(drafts, order.lines);
    if (!built.ok) {
      if (built.error === "needPackage") setErrorMsg(labels.shipmentNeedsPackage);
      if (built.error === "packingRule") {
        setErrorMsg(labels.packingRulesHint);
        setBadKeys(built.packageKeys ?? []);
      }
      if (built.error === "qtyExceeds") {
        setErrorMsg(labels.shipmentQtyExceeds);
        setBadLines(built.lineNos ?? []);
      }
      return;
    }

    setSubmitting(true);
    try {
      const res = await fetch("/api/shipping/shipments", {
        method: "POST",
        headers: { "Content-Type": "application/json", "X-Demo-User": demoUser },
        body: JSON.stringify({
          poNo: order.poNo,
          shipDate,
          carrier: carrier.trim() || undefined,
          trackingNo: trackingNo.trim() || undefined,
          eta: eta || undefined,
          packages: built.packages,
        }),
      });
      const data: unknown = await res.json().catch(() => null);
      if (!res.ok) {
        setErrorMsg(problemMessage(data, res.status));
        if (data && typeof data === "object" && "lines" in data && Array.isArray(data.lines)) {
          setBadLines(
            data.lines
              .map((l: unknown) => (l && typeof l === "object" && "poLineNo" in l ? Number(l.poLineNo) : NaN))
              .filter((n: number) => Number.isFinite(n)),
          );
        }
        return;
      }
      const id = data && typeof data === "object" && "id" in data ? String(data.id) : "";
      router.push(id ? `/shipping/shipments/${id}` : "/shipping/shipments");
      router.refresh();
    } catch (err) {
      setErrorMsg(err instanceof Error ? err.message : "Request failed");
    } finally {
      setSubmitting(false);
    }
  }

  return (
    <form
      onSubmit={(e) => {
        e.preventDefault();
        void submit();
      }}
      className="space-y-6 rounded-lg border border-slate-200 bg-white p-5"
    >
      {errorMsg && (
        <p role="alert" className="rounded border border-red-200 bg-red-50 px-4 py-3 text-sm text-red-700">
          {errorMsg}
        </p>
      )}

      <div className="grid grid-cols-1 gap-4 sm:grid-cols-3">
        <div className="space-y-1.5">
          <Label htmlFor="poNo">{labels.poNo}</Label>
          <Input id="poNo" value={order.poNo} readOnly className="bg-slate-50 font-mono" />
        </div>
        <div className="space-y-1.5">
          <Label htmlFor="plant">{labels.shipToPlant}</Label>
          <Input id="plant" value={order.shipToPlantCode} readOnly className="bg-slate-50 font-mono" />
        </div>
        <div className="space-y-1.5">
          <Label htmlFor="shipDate">{labels.shipDate}</Label>
          <Input id="shipDate" type="date" value={shipDate} required disabled={submitting}
            onChange={(e) => setShipDate(e.target.value)} />
        </div>
        <div className="space-y-1.5">
          <Label htmlFor="carrier">{labels.carrier}</Label>
          <Input id="carrier" value={carrier} maxLength={100} disabled={submitting}
            onChange={(e) => setCarrier(e.target.value)} />
        </div>
        <div className="space-y-1.5">
          <Label htmlFor="trackingNo">{labels.trackingNo}</Label>
          <Input id="trackingNo" value={trackingNo} maxLength={100} disabled={submitting}
            onChange={(e) => setTrackingNo(e.target.value)} />
        </div>
        <div className="space-y-1.5">
          <Label htmlFor="eta">{labels.eta}</Label>
          <Input id="eta" type="date" value={eta} min={shipDate} disabled={submitting}
            onChange={(e) => setEta(e.target.value)} />
        </div>
      </div>

      <div className="overflow-x-auto rounded border border-slate-200">
        <table className="w-full min-w-[40rem] text-sm">
          <thead className="bg-slate-100 text-left text-slate-600">
            <tr>
              <th className="w-12 px-3 py-2">{labels.lineNo}</th>
              <th className="px-3 py-2">{labels.item}</th>
              <th className="px-3 py-2 text-right">{labels.orderedQty}</th>
              <th className="px-3 py-2 text-right">{labels.receivedQty}</th>
              <th className="px-3 py-2 text-right">{labels.inTransitQty}</th>
              <th className="px-3 py-2 text-right">{labels.shippableQty}</th>
              <th className="px-3 py-2 text-right">{labels.packedTotal}</th>
            </tr>
          </thead>
          <tbody>
            {order.lines.map((l) => (
              <tr key={l.poLineNo} className={`border-t border-slate-100 ${badLines.includes(l.poLineNo) ? "bg-red-50" : ""}`}>
                <td className="px-3 py-2">{l.poLineNo}</td>
                <td className="px-3 py-2 font-mono">{l.itemCode}</td>
                <td className="px-3 py-2 text-right font-mono">{l.orderedQty}</td>
                <td className="px-3 py-2 text-right font-mono">{l.receivedQty}</td>
                <td className="px-3 py-2 text-right font-mono">{l.inTransitQty}</td>
                <td className="px-3 py-2 text-right font-mono">{l.remainingQty}</td>
                <td className={`px-3 py-2 text-right font-mono ${(totals[l.poLineNo] ?? 0) > l.remainingQty ? "text-red-700" : ""}`}>
                  {totals[l.poLineNo] ?? 0}
                </td>
              </tr>
            ))}
          </tbody>
        </table>
      </div>

      <div className="space-y-3">
        <div className="flex flex-wrap items-center justify-between gap-2">
          <h2 className="text-base font-semibold text-slate-800">{labels.packages}</h2>
          <div className="flex flex-wrap gap-2">
            {(["SINGLE", "MIXED", "MASTER"] as const).map((type) => (
              <Button key={type} type="button" variant="outline" size="sm" disabled={submitting}
                onClick={() => setDrafts((prev) => [...prev, newDraft(type)])}>
                + {typeLabel[type]}
              </Button>
            ))}
          </div>
        </div>
        <p className="text-xs text-slate-500">{labels.packingRulesHint}</p>

        {drafts.map((d, index) => (
          <div key={d.key}
            className={`space-y-3 rounded border p-4 ${badKeys.includes(d.key) ? "border-red-300 bg-red-50" : "border-slate-200"}`}>
            <div className="flex flex-wrap items-end gap-3">
              <span className="pb-2 font-mono text-xs text-slate-500">#{index + 1}</span>
              <div className="space-y-1">
                <Label htmlFor={`type-${d.key}`}>{labels.packageType}</Label>
                <select id={`type-${d.key}`} value={d.type} disabled={submitting}
                  className="h-9 rounded-md border border-slate-300 bg-white px-2 text-sm"
                  onChange={(e) => {
                    const type = e.target.value as PackageKind;
                    if (type === "MASTER") {
                      // a pallet holds no lines and cannot sit on another pallet
                      setDrafts((prev) => prev.map((p) =>
                        p.key === d.key ? { ...p, type, parentKey: null, qty: {} } : p));
                    } else {
                      // no longer a pallet: cartons that sat on it become loose packages
                      setDrafts((prev) => prev.map((p) =>
                        p.key === d.key ? { ...p, type }
                          : p.parentKey === d.key ? { ...p, parentKey: null } : p));
                    }
                  }}>
                  <option value="SINGLE">{labels.packageSingle}</option>
                  <option value="MIXED">{labels.packageMixed}</option>
                  <option value="MASTER">{labels.packageMaster}</option>
                </select>
              </div>
              {d.type === "MASTER" ? (
                <span className="pb-2 text-sm font-medium text-slate-700">{masterName(d.key)}</span>
              ) : (
                <div className="space-y-1">
                  <Label htmlFor={`parent-${d.key}`}>{labels.parentPackage}</Label>
                  <select id={`parent-${d.key}`} value={d.parentKey ?? ""} disabled={submitting || masters.length === 0}
                    className="h-9 rounded-md border border-slate-300 bg-white px-2 text-sm"
                    onChange={(e) => update(d.key, (p) => ({ ...p, parentKey: e.target.value || null }))}>
                    <option value="">{labels.noParent}</option>
                    {masters.map((m) => (
                      <option key={m.key} value={m.key}>{masterName(m.key)}</option>
                    ))}
                  </select>
                </div>
              )}
              <Button type="button" variant="outline" size="sm" className="ml-auto" disabled={submitting}
                onClick={() => remove(d.key)}>
                {labels.removePackage}
              </Button>
            </div>
            {d.type !== "MASTER" && (
              <div className="grid grid-cols-1 gap-2 sm:grid-cols-3">
                {order.lines.map((l) => (
                  <div key={l.poLineNo} className="flex items-center gap-2">
                    <span className="w-28 shrink-0 font-mono text-xs">{l.poLineNo} · {l.itemCode}</span>
                    <Input type="number" min="0" step="any" value={d.qty[l.poLineNo] ?? ""}
                      disabled={submitting || l.remainingQty <= 0}
                      aria-label={`${labels.packQty} #${index + 1} ${l.poLineNo}`}
                      onChange={(e) => update(d.key, (p) => ({ ...p, qty: { ...p.qty, [l.poLineNo]: e.target.value } }))} />
                  </div>
                ))}
              </div>
            )}
          </div>
        ))}
      </div>

      <div className="flex items-center justify-end gap-3 border-t border-slate-200 pt-4">
        <Button asChild variant="outline">
          <Link href={backHref}>{labels.cancel}</Link>
        </Button>
        <Button type="submit" disabled={submitting} className="bg-blue-800 text-white hover:bg-blue-900">
          {submitting ? labels.saving : labels.saveShipmentDraft}
        </Button>
      </div>
    </form>
  );
}

function problemMessage(data: unknown, status: number): string {
  if (data && typeof data === "object") {
    if ("errors" in data && Array.isArray(data.errors) && data.errors.length > 0) {
      return data.errors.map(String).join(" / ");
    }
    if ("detail" in data && typeof data.detail === "string") return data.detail;
  }
  return `HTTP ${status}`;
}
