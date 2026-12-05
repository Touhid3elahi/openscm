"use client";

import Link from "next/link";
import { useRouter } from "next/navigation";
import { useState } from "react";
import { Button } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
import { Label } from "@/components/ui/label";
import type { BillingProgress } from "@/lib/api";
import type { DemoUser } from "@/lib/demoUser";

export type InvoiceFormLabels = {
  invoiceNo: string;
  invoiceDate: string;
  poNo: string;
  supplierCode: string;
  currency: string;
  lineNo: string;
  item: string;
  orderedQty: string;
  receivedQty: string;
  invoicedQty: string;
  billableQty: string;
  poUnitPrice: string;
  invoiceQty: string;
  invoiceUnitPrice: string;
  amount: string;
  totalAmount: string;
  registerInvoice: string;
  saving: string;
  cancel: string;
  invoiceEnterQty: string;
};

type Props = {
  billing: BillingProgress;
  labels: InvoiceFormLabels;
  demoUser: DemoUser;
};

function todayIso(): string {
  return new Date().toISOString().slice(0, 10);
}

export function InvoiceForm({ billing, labels, demoUser }: Props) {
  const router = useRouter();
  const [invoiceNo, setInvoiceNo] = useState("");
  const [invoiceDate, setInvoiceDate] = useState(todayIso());
  const [supplierCode, setSupplierCode] = useState(billing.supplierCode);
  const [currency, setCurrency] = useState(billing.currency);
  const [quantities, setQuantities] = useState<Record<number, string>>(() =>
    Object.fromEntries(
      billing.lines.map((l) => [l.poLineNo, l.billableQty > 0 ? String(l.billableQty) : ""]),
    ),
  );
  const [prices, setPrices] = useState<Record<number, string>>(() =>
    Object.fromEntries(billing.lines.map((l) => [l.poLineNo, String(l.poUnitPrice)])),
  );
  const [submitting, setSubmitting] = useState(false);
  const [errorMsg, setErrorMsg] = useState<string | null>(null);
  const [fieldErrors, setFieldErrors] = useState<Record<string, string>>({});

  const backHref = `/purchasing/orders/${encodeURIComponent(billing.poNo)}`;

  const total = billing.lines.reduce((sum, l) => {
    const qty = Number(quantities[l.poLineNo]);
    const price = Number(prices[l.poLineNo]);
    return Number.isFinite(qty) && Number.isFinite(price) && qty > 0 ? sum + qty * price : sum;
  }, 0);

  async function submit() {
    if (submitting) return;
    setErrorMsg(null);
    setFieldErrors({});

    const lines: { poLineNo: number; quantity: number; unitPrice: number }[] = [];
    for (const line of billing.lines) {
      const qty = Number(quantities[line.poLineNo]?.trim());
      const price = Number(prices[line.poLineNo]?.trim());
      if (!Number.isFinite(qty) || qty <= 0 || !Number.isFinite(price) || price < 0) continue;
      lines.push({ poLineNo: line.poLineNo, quantity: qty, unitPrice: price });
    }
    if (lines.length === 0) {
      setErrorMsg(labels.invoiceEnterQty);
      return;
    }

    setSubmitting(true);
    try {
      const res = await fetch("/api/invoices", {
        method: "POST",
        headers: { "Content-Type": "application/json", "X-Demo-User": demoUser },
        body: JSON.stringify({
          invoiceNo: invoiceNo.trim(),
          supplierCode: supplierCode.trim(),
          poNo: billing.poNo,
          invoiceDate,
          currency: currency.trim().toUpperCase(),
          lines,
        }),
      });
      if (!res.ok) {
        await handleErrorResponse(res);
        return;
      }
      const created: unknown = await res.json();
      const id =
        created && typeof created === "object" && "id" in created && typeof created.id === "number"
          ? created.id
          : null;
      router.push(id === null ? backHref : `/invoices/${id}`);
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
        if ("fieldErrors" in data && data.fieldErrors && typeof data.fieldErrors === "object") {
          setFieldErrors(data.fieldErrors as Record<string, string>);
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
      {errorMsg && (
        <p role="alert" className="rounded border border-red-200 bg-red-50 px-4 py-3 text-sm text-red-700">
          {errorMsg}
        </p>
      )}

      <div className="grid grid-cols-1 gap-4 sm:grid-cols-3">
        <div className="space-y-1.5">
          <Label htmlFor="poNo">{labels.poNo}</Label>
          <Input id="poNo" value={billing.poNo} readOnly className="bg-slate-50 font-mono" />
        </div>
        <div className="space-y-1.5">
          <Label htmlFor="invoiceNo">{labels.invoiceNo}</Label>
          <Input
            id="invoiceNo"
            value={invoiceNo}
            maxLength={40}
            onChange={(e) => setInvoiceNo(e.target.value)}
            disabled={submitting}
            required
            aria-invalid={fieldErrors.invoiceNo ? true : undefined}
            className="font-mono"
          />
          {fieldErrors.invoiceNo && <p className="text-xs text-red-700">{fieldErrors.invoiceNo}</p>}
        </div>
        <div className="space-y-1.5">
          <Label htmlFor="invoiceDate">{labels.invoiceDate}</Label>
          <Input
            id="invoiceDate"
            type="date"
            value={invoiceDate}
            onChange={(e) => setInvoiceDate(e.target.value)}
            disabled={submitting}
            required
          />
        </div>
        <div className="space-y-1.5">
          <Label htmlFor="supplierCode">{labels.supplierCode}</Label>
          <Input
            id="supplierCode"
            value={supplierCode}
            maxLength={20}
            onChange={(e) => setSupplierCode(e.target.value)}
            disabled={submitting}
            required
            className="font-mono"
          />
        </div>
        <div className="space-y-1.5">
          <Label htmlFor="currency">{labels.currency}</Label>
          <Input
            id="currency"
            value={currency}
            maxLength={3}
            onChange={(e) => setCurrency(e.target.value)}
            disabled={submitting}
            required
            className="font-mono uppercase"
          />
        </div>
        <div className="space-y-1.5">
          <Label htmlFor="total">{labels.totalAmount}</Label>
          <Input
            id="total"
            value={total.toLocaleString("en-US", { maximumFractionDigits: 4 })}
            readOnly
            className="bg-slate-50 font-mono"
          />
        </div>
      </div>

      <div className="overflow-x-auto rounded border border-slate-200">
        <table className="w-full min-w-[56rem] text-sm">
          <thead className="bg-slate-100 text-left text-slate-600">
            <tr>
              <th className="w-12 px-3 py-2">{labels.lineNo}</th>
              <th className="px-3 py-2">{labels.item}</th>
              <th className="px-3 py-2 text-right">{labels.orderedQty}</th>
              <th className="px-3 py-2 text-right">{labels.receivedQty}</th>
              <th className="px-3 py-2 text-right">{labels.invoicedQty}</th>
              <th className="px-3 py-2 text-right">{labels.billableQty}</th>
              <th className="px-3 py-2 text-right">{labels.poUnitPrice}</th>
              <th className="w-32 px-3 py-2">{labels.invoiceQty}</th>
              <th className="w-32 px-3 py-2">{labels.invoiceUnitPrice}</th>
            </tr>
          </thead>
          <tbody>
            {billing.lines.map((line) => (
              <tr key={line.poLineNo} className="border-t border-slate-100">
                <td className="px-3 py-2">{line.poLineNo}</td>
                <td className="px-3 py-2 font-mono">{line.itemCode}</td>
                <td className="px-3 py-2 text-right font-mono">{line.orderedQty}</td>
                <td className="px-3 py-2 text-right font-mono">{line.receivedQty}</td>
                <td className="px-3 py-2 text-right font-mono">{line.invoicedQty}</td>
                <td className="px-3 py-2 text-right font-mono">{line.billableQty}</td>
                <td className="px-3 py-2 text-right font-mono">{line.poUnitPrice}</td>
                <td className="px-3 py-2">
                  <Input
                    type="number"
                    min="0"
                    step="any"
                    value={quantities[line.poLineNo] ?? ""}
                    onChange={(e) =>
                      setQuantities((prev) => ({ ...prev, [line.poLineNo]: e.target.value }))
                    }
                    disabled={submitting}
                    aria-label={`${labels.invoiceQty} ${line.poLineNo}`}
                  />
                </td>
                <td className="px-3 py-2">
                  <Input
                    type="number"
                    min="0"
                    step="any"
                    value={prices[line.poLineNo] ?? ""}
                    onChange={(e) =>
                      setPrices((prev) => ({ ...prev, [line.poLineNo]: e.target.value }))
                    }
                    disabled={submitting}
                    aria-label={`${labels.invoiceUnitPrice} ${line.poLineNo}`}
                  />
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
          {submitting ? labels.saving : labels.registerInvoice}
        </Button>
      </div>
    </form>
  );
}
