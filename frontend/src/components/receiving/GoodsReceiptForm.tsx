"use client";

import Link from "next/link";
import { useRouter } from "next/navigation";
import { useState } from "react";
import { Button } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
import { Label } from "@/components/ui/label";
import type { ReceiptProgress } from "@/lib/api";
import type { DemoUser } from "@/lib/demoUser";

export type GoodsReceiptFormLabels = {
  poNo: string;
  receivedDate: string;
  remarks: string;
  lineNo: string;
  item: string;
  orderedQty: string;
  alreadyReceivedQty: string;
  remainingQty: string;
  receiveQty: string;
  postReceipt: string;
  saving: string;
  cancel: string;
  receiptEnterQty: string;
  receiptQtyExceeds: string;
};

type Props = {
  progress: ReceiptProgress;
  labels: GoodsReceiptFormLabels;
  demoUser: DemoUser;
  /** Expected receipt (ASN) this receipt confirms; sent with the post so the backend marks it CONFIRMED. */
  expectedReceiptId?: number | null;
  initialQuantities?: Record<number, string>;
  asnBanner?: { title: string; hint: string; skipped: string | null } | null;
};

function todayIso(): string {
  return new Date().toISOString().slice(0, 10);
}

export function GoodsReceiptForm({
  progress,
  labels,
  demoUser,
  expectedReceiptId = null,
  initialQuantities = {},
  asnBanner = null,
}: Props) {
  const router = useRouter();
  const [receivedDate, setReceivedDate] = useState(todayIso());
  const [remarks, setRemarks] = useState("");
  const [quantities, setQuantities] = useState<Record<number, string>>(initialQuantities);
  const [submitting, setSubmitting] = useState(false);
  const [errorMsg, setErrorMsg] = useState<string | null>(null);
  const [lineErrors, setLineErrors] = useState<Record<number, string>>({});

  const backHref = `/purchasing/orders/${encodeURIComponent(progress.poNo)}`;

  async function submit() {
    if (submitting) return;
    setErrorMsg(null);
    setLineErrors({});

    const lines: { poLineNo: number; receivedQty: number }[] = [];
    const clientErrors: Record<number, string> = {};
    for (const line of progress.lines) {
      const raw = quantities[line.poLineNo]?.trim();
      if (!raw) continue;
      const qty = Number(raw);
      if (!Number.isFinite(qty) || qty <= 0) continue;
      if (qty > line.remainingQty) clientErrors[line.poLineNo] = labels.receiptQtyExceeds;
      lines.push({ poLineNo: line.poLineNo, receivedQty: qty });
    }
    if (lines.length === 0) {
      setErrorMsg(labels.receiptEnterQty);
      return;
    }
    if (Object.keys(clientErrors).length > 0) {
      setLineErrors(clientErrors);
      setErrorMsg(labels.receiptQtyExceeds);
      return;
    }

    setSubmitting(true);
    try {
      const res = await fetch("/api/receiving/receipts", {
        method: "POST",
        headers: { "Content-Type": "application/json", "X-Demo-User": demoUser },
        body: JSON.stringify({
          poNo: progress.poNo,
          receivedDate,
          remarks: remarks.trim() || undefined,
          lines,
          expectedReceiptId: expectedReceiptId ?? undefined,
        }),
      });
      if (!res.ok) {
        await handleErrorResponse(res);
        return;
      }
      router.push(backHref);
      router.refresh();
    } catch (err) {
      setErrorMsg(err instanceof Error ? err.message : "Request failed");
    } finally {
      setSubmitting(false);
    }
  }

  async function handleErrorResponse(res: Response) {
    try {
      const data: unknown = await res.json();
      if (data && typeof data === "object") {
        if ("lines" in data && Array.isArray(data.lines)) {
          const errors: Record<number, string> = {};
          for (const l of data.lines) {
            if (l && typeof l === "object" && "poLineNo" in l && typeof l.poLineNo === "number") {
              errors[l.poLineNo] = labels.receiptQtyExceeds;
            }
          }
          setLineErrors(errors);
        }
        if ("detail" in data && typeof data.detail === "string") {
          setErrorMsg(data.detail);
          return;
        }
        if ("error" in data && typeof data.error === "string") {
          setErrorMsg(data.error);
          return;
        }
      }
    } catch {
      // ignore JSON parse failure
    }
    setErrorMsg(`HTTP ${res.status}`);
  }

  return (
    <form
      onSubmit={(e) => {
        e.preventDefault();
        void submit();
      }}
      className="space-y-6 rounded-lg border border-slate-200 bg-white p-5"
    >
      {asnBanner && (
        <div className="space-y-1 rounded border border-blue-200 bg-blue-50 px-4 py-3 text-sm text-blue-900">
          <p className="font-semibold">{asnBanner.title}</p>
          <p>{asnBanner.hint}</p>
          {asnBanner.skipped && <p className="text-amber-800">{asnBanner.skipped}</p>}
        </div>
      )}

      {errorMsg && (
        <p role="alert" className="rounded border border-red-200 bg-red-50 px-4 py-3 text-sm text-red-700">
          {errorMsg}
        </p>
      )}

      <div className="grid grid-cols-1 gap-4 sm:grid-cols-3">
        <div className="space-y-1.5">
          <Label htmlFor="poNo">{labels.poNo}</Label>
          <Input id="poNo" value={progress.poNo} readOnly className="bg-slate-50 font-mono" />
        </div>
        <div className="space-y-1.5">
          <Label htmlFor="receivedDate">{labels.receivedDate}</Label>
          <Input
            id="receivedDate"
            type="date"
            value={receivedDate}
            onChange={(e) => setReceivedDate(e.target.value)}
            disabled={submitting}
            required
          />
        </div>
        <div className="space-y-1.5">
          <Label htmlFor="remarks">{labels.remarks}</Label>
          <Input
            id="remarks"
            value={remarks}
            maxLength={500}
            onChange={(e) => setRemarks(e.target.value)}
            disabled={submitting}
          />
        </div>
      </div>

      <div className="overflow-x-auto rounded border border-slate-200">
        <table className="w-full min-w-[40rem] text-sm">
          <thead className="bg-slate-100 text-left text-slate-600">
            <tr>
              <th className="w-12 px-3 py-2">{labels.lineNo}</th>
              <th className="px-3 py-2">{labels.item}</th>
              <th className="px-3 py-2 text-right">{labels.orderedQty}</th>
              <th className="px-3 py-2 text-right">{labels.alreadyReceivedQty}</th>
              <th className="px-3 py-2 text-right">{labels.remainingQty}</th>
              <th className="w-40 px-3 py-2">{labels.receiveQty}</th>
            </tr>
          </thead>
          <tbody>
            {progress.lines.map((line) => (
              <tr key={line.poLineNo} className="border-t border-slate-100">
                <td className="px-3 py-2">{line.poLineNo}</td>
                <td className="px-3 py-2 font-mono">{line.itemCode}</td>
                <td className="px-3 py-2 text-right font-mono">{line.orderedQty}</td>
                <td className="px-3 py-2 text-right font-mono">{line.receivedQty}</td>
                <td className="px-3 py-2 text-right font-mono">{line.remainingQty}</td>
                <td className="px-3 py-2">
                  <Input
                    type="number"
                    min="0"
                    max={line.remainingQty}
                    step="any"
                    value={quantities[line.poLineNo] ?? ""}
                    onChange={(e) =>
                      setQuantities((prev) => ({ ...prev, [line.poLineNo]: e.target.value }))
                    }
                    disabled={submitting || line.remainingQty <= 0}
                    aria-label={`${labels.receiveQty} ${line.poLineNo}`}
                    aria-invalid={lineErrors[line.poLineNo] ? true : undefined}
                  />
                  {lineErrors[line.poLineNo] && (
                    <p className="mt-1 text-xs text-red-700">{lineErrors[line.poLineNo]}</p>
                  )}
                </td>
              </tr>
            ))}
          </tbody>
        </table>
      </div>

      <div className="flex items-center justify-end gap-3 border-t border-slate-200 pt-4">
        <Button asChild variant="outline">
          <Link href={backHref}>{labels.cancel}</Link>
        </Button>
        <Button type="submit" disabled={submitting} className="bg-blue-800 text-white hover:bg-blue-900">
          {submitting ? labels.saving : labels.postReceipt}
        </Button>
      </div>
    </form>
  );
}
