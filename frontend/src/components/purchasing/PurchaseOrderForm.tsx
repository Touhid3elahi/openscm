"use client";

import Link from "next/link";
import { useRouter } from "next/navigation";
import { useState } from "react";
import { PurchaseOrderStatusBadge } from "@/components/purchasing/PurchaseOrderStatusBadge";
import { Button } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
import { Label } from "@/components/ui/label";
import type { Item, Plant, PurchaseOrderDetail, Supplier } from "@/lib/api";
import type { DemoUser } from "@/lib/demoUser";
import type { Lang } from "@/lib/i18n";

export type PurchaseOrderFormLabels = {
  backToList: string;
  poNo: string;
  status: string;
  statusDraft: string;
  statusSubmitted: string;
  statusApproved: string;
  statusRejected: string;
  supplier: string;
  plant: string;
  orderDate: string;
  requestedDeliveryDate: string;
  remarks: string;
  currency: string;
  totalAmount: string;
  lines: string;
  lineNo: string;
  item: string;
  quantity: string;
  unitPrice: string;
  amount: string;
  deliveryDate: string;
  addLine: string;
  removeLine: string;
  saveDraft: string;
  submitOrder: string;
  saving: string;
  savedDraft: string;
  submittedOrder: string;
  selectOption: string;
  readOnlySubmitted: string;
  approve: string;
  reject: string;
  reopen: string;
  cancel: string;
  approvedBy: string;
  rejectionReason: string;
  comment: string;
  commentRequiredForReject: string;
  approvedOrder: string;
  rejectedOrder: string;
  reopenedOrder: string;
  selfApprovalHint: string;
};

type LineDraft = {
  key: string;
  itemCode: string;
  quantity: string;
  unitPrice: string;
  deliveryDate: string;
};

type Props = {
  suppliers: Supplier[];
  plants: Plant[];
  items: Item[];
  initialOrder?: PurchaseOrderDetail;
  labels: PurchaseOrderFormLabels;
  lang: Lang;
  demoUser: DemoUser;
};

function todayIso(): string {
  return new Date().toISOString().slice(0, 10);
}

function makeLineKey(): string {
  return Math.random().toString(36).slice(2, 10);
}

function parseNumber(val: string): number {
  const n = Number(val);
  return Number.isFinite(n) && n >= 0 ? n : 0;
}

function currencyDecimals(currency: string): number {
  const upper = currency.trim().toUpperCase();
  if (upper === "JPY" || upper === "") return 0;
  if (upper === "USD" || upper === "EUR") return 2;
  return 2;
}

function roundToCurrency(val: number, currency: string): number {
  const factor = 10 ** currencyDecimals(currency);
  return Math.round((val + Number.EPSILON) * factor) / factor;
}

function formatMoney(val: number, currency: string): string {
  const decimals = currencyDecimals(currency);
  return val.toLocaleString(undefined, {
    minimumFractionDigits: decimals,
    maximumFractionDigits: decimals,
  });
}

export function PurchaseOrderForm({
  suppliers,
  plants,
  items,
  initialOrder,
  labels,
  lang,
  demoUser,
}: Props) {
  const router = useRouter();
  const isEdit = Boolean(initialOrder);
  const status = initialOrder?.status;
  const isReadOnly = isEdit && status !== "DRAFT";
  const isSelfCreated = isEdit && initialOrder?.createdBy === demoUser;
  const canApproveOrReject = isEdit && status === "SUBMITTED" && !isSelfCreated;
  const canReopen = isEdit && status === "REJECTED";

  const activeSuppliers = suppliers.filter((s) => s.active);
  const activePlants = plants.filter((p) => p.active);
  const activeItems = items.filter((i) => i.active);

  const [version, setVersion] = useState(initialOrder?.version ?? 0);
  const [supplierCode, setSupplierCode] = useState(
    initialOrder?.supplierCode ?? activeSuppliers[0]?.supplierCode ?? "",
  );
  const [plantCode, setPlantCode] = useState(
    initialOrder?.plantCode ?? activePlants[0]?.plantCode ?? "",
  );
  const [orderDate, setOrderDate] = useState(
    initialOrder?.orderDate ?? todayIso(),
  );
  const [requestedDeliveryDate, setRequestedDeliveryDate] = useState(
    initialOrder?.requestedDeliveryDate ?? "",
  );
  const [remarks, setRemarks] = useState(initialOrder?.remarks ?? "");
  const [currency, setCurrency] = useState(initialOrder?.currency ?? "JPY");
  const [lines, setLines] = useState<LineDraft[]>(() =>
    initialOrder && initialOrder.lines.length > 0
      ? initialOrder.lines.map((l) => ({
          key: String(l.id ?? l.lineNo),
          itemCode: l.itemCode,
          quantity: String(l.quantity),
          unitPrice: String(l.unitPrice),
          deliveryDate: l.deliveryDate ?? "",
        }))
      : [
          {
            key: makeLineKey(),
            itemCode: activeItems[0]?.itemCode ?? "",
            quantity: "1",
            unitPrice: "0",
            deliveryDate: "",
          },
        ],
  );

  const [submitting, setSubmitting] = useState(false);
  const [errorMsg, setErrorMsg] = useState<string | null>(null);
  const [fieldErrors, setFieldErrors] = useState<Record<string, string>>({});
  const [notice, setNotice] = useState<string | null>(null);
  const [showRejectDialog, setShowRejectDialog] = useState(false);
  const [rejectComment, setRejectComment] = useState("");

  const lineAmounts = lines.map((l) =>
    roundToCurrency(parseNumber(l.quantity) * parseNumber(l.unitPrice), currency),
  );
  const totalAmount = roundToCurrency(
    lineAmounts.reduce((sum, a) => sum + a, 0),
    currency,
  );

  function addLine() {
    setLines((prev) => [
      ...prev,
      {
        key: makeLineKey(),
        itemCode: activeItems[0]?.itemCode ?? "",
        quantity: "1",
        unitPrice: "0",
        deliveryDate: "",
      },
    ]);
  }

  function removeLine(key: string) {
    setLines((prev) => (prev.length > 1 ? prev.filter((l) => l.key !== key) : prev));
  }

  function updateLine(key: string, patch: Partial<LineDraft>) {
    setLines((prev) =>
      prev.map((l) => (l.key === key ? { ...l, ...patch } : l)),
    );
  }

  async function saveOrder(mode: "draft" | "submit") {
    if (isReadOnly || submitting) return;
    setSubmitting(true);
    setErrorMsg(null);
    setFieldErrors({});
    setNotice(null);

    const payload = {
      ...(isEdit ? { version } : {}),
      supplierCode,
      plantCode,
      orderDate,
      requestedDeliveryDate: requestedDeliveryDate.trim() ? requestedDeliveryDate.trim() : null,
      remarks: remarks.trim() ? remarks.trim() : null,
      currency: currency.trim() || "JPY",
      lines: lines.map((l) => ({
        itemCode: l.itemCode,
        quantity: Number(l.quantity),
        unitPrice: Number(l.unitPrice),
        deliveryDate: l.deliveryDate.trim() ? l.deliveryDate.trim() : null,
      })),
    };

    try {
      const saveUrl = isEdit
        ? `/api/purchasing/orders/${encodeURIComponent(initialOrder!.poNo)}`
        : "/api/purchasing/orders";
      const saveMethod = isEdit ? "PUT" : "POST";

      const res = await fetch(saveUrl, {
        method: saveMethod,
        headers: { "Content-Type": "application/json", "X-Demo-User": demoUser },
        body: JSON.stringify(payload),
      });

      if (!res.ok) {
        await handleErrorResponse(res);
        return;
      }

      const saved: PurchaseOrderDetail = await res.json();
      setVersion(saved.version);

      if (mode === "submit") {
        const submitRes = await fetch(
          `/api/purchasing/orders/${encodeURIComponent(saved.poNo)}/submit`,
          {
            method: "POST",
            headers: { "Content-Type": "application/json", "X-Demo-User": demoUser },
            body: JSON.stringify({ version: saved.version }),
          },
        );
        if (!submitRes.ok) {
          await handleErrorResponse(submitRes);
          return;
        }
        const submitted: PurchaseOrderDetail = await submitRes.json();
        setVersion(submitted.version);
        setNotice(labels.submittedOrder);
        if (!isEdit) {
          router.push(`/purchasing/orders/${encodeURIComponent(submitted.poNo)}`);
        } else {
          router.refresh();
        }
        return;
      }

      setNotice(labels.savedDraft);
      if (!isEdit) {
        router.push(`/purchasing/orders/${encodeURIComponent(saved.poNo)}`);
      } else {
        router.refresh();
      }
    } catch (err) {
      setErrorMsg(err instanceof Error ? err.message : "Request failed");
    } finally {
      setSubmitting(false);
    }
  }

  async function performApprovalAction(
    action: "approve" | "reject" | "reopen",
    comment?: string,
  ) {
    if (!initialOrder || submitting) return;
    setSubmitting(true);
    setErrorMsg(null);
    setFieldErrors({});
    setNotice(null);

    try {
      const body: { version: number; comment?: string } = { version };
      if (action !== "reopen") {
        body.comment = comment ?? undefined;
      }

      const res = await fetch(
        `/api/purchasing/orders/${encodeURIComponent(initialOrder.poNo)}/${action}`,
        {
          method: "POST",
          headers: { "Content-Type": "application/json", "X-Demo-User": demoUser },
          body: JSON.stringify(body),
        },
      );

      if (!res.ok) {
        await handleErrorResponse(res);
        return;
      }

      const updated: PurchaseOrderDetail = await res.json();
      setVersion(updated.version);
      setNotice(
        action === "approve"
          ? labels.approvedOrder
          : action === "reject"
            ? labels.rejectedOrder
            : labels.reopenedOrder,
      );
      setShowRejectDialog(false);
      setRejectComment("");
      router.refresh();
    } catch (err) {
      setErrorMsg(err instanceof Error ? err.message : "Request failed");
    } finally {
      setSubmitting(false);
    }
  }

  function confirmReject() {
    if (!rejectComment.trim()) {
      setErrorMsg(labels.commentRequiredForReject);
      return;
    }
    void performApprovalAction("reject", rejectComment.trim());
  }

  async function handleErrorResponse(res: Response) {
    try {
      const data = await res.json();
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
    <div className="space-y-6">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <div className="flex items-center gap-3">
          {initialOrder && (
            <span className="font-mono text-lg font-semibold text-slate-800">
              {initialOrder.poNo}
            </span>
          )}
          {initialOrder && (
            <PurchaseOrderStatusBadge status={initialOrder.status} lang={lang} />
          )}
        </div>
        <div className="flex items-center gap-2">
          {canApproveOrReject && (
            <>
              <Button
                type="button"
                size="sm"
                disabled={submitting}
                onClick={() => void performApprovalAction("approve")}
                className="bg-green-700 text-white hover:bg-green-800"
              >
                {labels.approve}
              </Button>
              <Button
                type="button"
                variant="outline"
                size="sm"
                disabled={submitting}
                onClick={() => {
                  setRejectComment("");
                  setShowRejectDialog(true);
                }}
                className="border-red-300 text-red-700 hover:bg-red-50"
              >
                {labels.reject}
              </Button>
            </>
          )}
          {canReopen && (
            <Button
              type="button"
              size="sm"
              disabled={submitting}
              onClick={() => void performApprovalAction("reopen")}
              className="bg-blue-800 text-white hover:bg-blue-900"
            >
              {labels.reopen}
            </Button>
          )}
          <Button asChild variant="outline" size="sm">
            <Link href="/purchasing/orders">{labels.backToList}</Link>
          </Button>
        </div>
      </div>

      {isSelfCreated && status === "SUBMITTED" && (
        <p className="rounded border border-amber-200 bg-amber-50 px-4 py-3 text-sm text-amber-800">
          {labels.selfApprovalHint}
        </p>
      )}

      {initialOrder?.status === "REJECTED" && initialOrder.rejectionReason && (
        <p className="rounded border border-red-200 bg-red-50 px-4 py-3 text-sm text-red-800">
          <span className="font-medium">{labels.rejectionReason}:</span> {initialOrder.rejectionReason}
        </p>
      )}

      {initialOrder?.status === "APPROVED" && initialOrder.approvedBy && (
        <p className="rounded border border-green-200 bg-green-50 px-4 py-3 text-sm text-green-800">
          <span className="font-medium">{labels.approvedBy}:</span> {initialOrder.approvedBy}
        </p>
      )}

      {isReadOnly && (
        <p className="rounded border border-blue-200 bg-blue-50 px-4 py-3 text-sm text-blue-800">
          {labels.readOnlySubmitted}
        </p>
      )}

      {showRejectDialog && (
        <div className="fixed inset-0 z-50 flex items-center justify-center bg-slate-900/40 p-4">
          <div className="w-full max-w-md space-y-4 rounded-lg bg-white p-5 shadow-lg">
            <h3 className="text-base font-semibold text-slate-800">{labels.reject}</h3>
            <div className="space-y-1.5">
              <Label htmlFor="rejectComment">{labels.comment}</Label>
              <textarea
                id="rejectComment"
                value={rejectComment}
                onChange={(e) => setRejectComment(e.target.value)}
                maxLength={500}
                required
                rows={3}
                className="w-full rounded-md border border-slate-200 bg-white px-3 py-2 text-sm"
              />
            </div>
            <div className="flex justify-end gap-2">
              <Button
                type="button"
                variant="outline"
                size="sm"
                disabled={submitting}
                onClick={() => setShowRejectDialog(false)}
              >
                {labels.cancel}
              </Button>
              <Button
                type="button"
                size="sm"
                disabled={submitting}
                onClick={confirmReject}
                className="bg-red-700 text-white hover:bg-red-800"
              >
                {labels.reject}
              </Button>
            </div>
          </div>
        </div>
      )}

      {notice && (
        <p role="status" className="rounded border border-green-200 bg-green-50 px-4 py-3 text-sm text-green-800">
          {notice}
        </p>
      )}

      {errorMsg && (
        <div role="alert" className="rounded border border-red-200 bg-red-50 px-4 py-3 text-sm text-red-700">
          <p className="font-medium">{errorMsg}</p>
          {Object.keys(fieldErrors).length > 0 && (
            <ul className="mt-1 list-inside list-disc text-xs">
              {Object.entries(fieldErrors).map(([field, msg]) => (
                <li key={field}>
                  <span className="font-mono">{field}</span>: {msg}
                </li>
              ))}
            </ul>
          )}
        </div>
      )}

      <form
        onSubmit={(e) => {
          e.preventDefault();
          void saveOrder("draft");
        }}
        className="space-y-6 rounded-lg border border-slate-200 bg-white p-5"
      >
        <div className="grid grid-cols-1 gap-4 sm:grid-cols-2 lg:grid-cols-4">
          <div className="space-y-1.5">
            <Label htmlFor="supplierCode">{labels.supplier}</Label>
            <select
              id="supplierCode"
              value={supplierCode}
              onChange={(e) => setSupplierCode(e.target.value)}
              disabled={isReadOnly || submitting}
              required
              className="h-9 w-full rounded-md border border-slate-200 bg-white px-3 text-sm disabled:bg-slate-100"
            >
              <option value="">{labels.selectOption}</option>
              {activeSuppliers.map((s) => (
                <option key={s.supplierCode} value={s.supplierCode}>
                  {s.supplierCode} — {s.name}
                </option>
              ))}
            </select>
          </div>

          <div className="space-y-1.5">
            <Label htmlFor="plantCode">{labels.plant}</Label>
            <select
              id="plantCode"
              value={plantCode}
              onChange={(e) => setPlantCode(e.target.value)}
              disabled={isReadOnly || submitting}
              required
              className="h-9 w-full rounded-md border border-slate-200 bg-white px-3 text-sm disabled:bg-slate-100"
            >
              <option value="">{labels.selectOption}</option>
              {activePlants.map((p) => (
                <option key={p.plantCode} value={p.plantCode}>
                  {p.plantCode} — {p.name}
                </option>
              ))}
            </select>
          </div>

          <div className="space-y-1.5">
            <Label htmlFor="orderDate">{labels.orderDate}</Label>
            <Input
              id="orderDate"
              type="date"
              value={orderDate}
              onChange={(e) => setOrderDate(e.target.value)}
              disabled={isReadOnly || submitting}
              required
            />
          </div>

          <div className="space-y-1.5">
            <Label htmlFor="currency">{labels.currency}</Label>
            <Input
              id="currency"
              value={currency}
              maxLength={3}
              onChange={(e) => setCurrency(e.target.value.toUpperCase())}
              disabled={isReadOnly || submitting}
              required
            />
          </div>

          <div className="space-y-1.5">
            <Label htmlFor="requestedDeliveryDate">{labels.requestedDeliveryDate}</Label>
            <Input
              id="requestedDeliveryDate"
              type="date"
              value={requestedDeliveryDate}
              onChange={(e) => setRequestedDeliveryDate(e.target.value)}
              disabled={isReadOnly || submitting}
            />
          </div>

          <div className="space-y-1.5 sm:col-span-2 lg:col-span-3">
            <Label htmlFor="remarks">{labels.remarks}</Label>
            <Input
              id="remarks"
              value={remarks}
              maxLength={500}
              onChange={(e) => setRemarks(e.target.value)}
              disabled={isReadOnly || submitting}
            />
          </div>
        </div>

        <div className="space-y-3">
          <div className="flex items-center justify-between">
            <h2 className="text-sm font-semibold text-slate-700">{labels.lines}</h2>
            {!isReadOnly && (
              <Button
                type="button"
                variant="outline"
                size="sm"
                onClick={addLine}
                disabled={submitting}
              >
                + {labels.addLine}
              </Button>
            )}
          </div>

          <div className="overflow-x-auto rounded border border-slate-200">
            <table className="w-full min-w-[44rem] text-sm">
              <thead className="bg-slate-100 text-left text-slate-600">
                <tr>
                  <th className="w-12 px-3 py-2">{labels.lineNo}</th>
                  <th className="px-3 py-2">{labels.item}</th>
                  <th className="w-28 px-3 py-2">{labels.quantity}</th>
                  <th className="w-32 px-3 py-2">{labels.unitPrice}</th>
                  <th className="w-32 px-3 py-2 text-right">{labels.amount}</th>
                  <th className="w-40 px-3 py-2">{labels.deliveryDate}</th>
                  {!isReadOnly && <th className="w-20 px-3 py-2" />}
                </tr>
              </thead>
              <tbody>
                {lines.map((line, index) => (
                  <tr key={line.key} className="border-t border-slate-100">
                    <td className="px-3 py-2 font-mono text-slate-500">{index + 1}</td>
                    <td className="px-3 py-2">
                      <select
                        value={line.itemCode}
                        onChange={(e) => updateLine(line.key, { itemCode: e.target.value })}
                        disabled={isReadOnly || submitting}
                        required
                        aria-label={`${labels.item} ${index + 1}`}
                        className="h-9 w-full rounded-md border border-slate-200 bg-white px-2 text-sm disabled:bg-slate-100"
                      >
                        <option value="">{labels.selectOption}</option>
                        {activeItems.map((item) => (
                          <option key={item.itemCode} value={item.itemCode}>
                            {item.itemCode} — {item.name} ({item.unitOfMeasure})
                          </option>
                        ))}
                      </select>
                    </td>
                    <td className="px-3 py-2">
                      <Input
                        type="number"
                        min="0.0001"
                        step="any"
                        value={line.quantity}
                        onChange={(e) => updateLine(line.key, { quantity: e.target.value })}
                        disabled={isReadOnly || submitting}
                        required
                        aria-label={`${labels.quantity} ${index + 1}`}
                      />
                    </td>
                    <td className="px-3 py-2">
                      <Input
                        type="number"
                        min="0"
                        step="any"
                        value={line.unitPrice}
                        onChange={(e) => updateLine(line.key, { unitPrice: e.target.value })}
                        disabled={isReadOnly || submitting}
                        required
                        aria-label={`${labels.unitPrice} ${index + 1}`}
                      />
                    </td>
                    <td className="px-3 py-2 text-right font-mono">
                      {formatMoney(lineAmounts[index] ?? 0, currency)}
                    </td>
                    <td className="px-3 py-2">
                      <Input
                        type="date"
                        value={line.deliveryDate}
                        onChange={(e) => updateLine(line.key, { deliveryDate: e.target.value })}
                        disabled={isReadOnly || submitting}
                        aria-label={`${labels.deliveryDate} ${index + 1}`}
                      />
                    </td>
                    {!isReadOnly && (
                      <td className="px-3 py-2 text-right">
                        <Button
                          type="button"
                          variant="ghost"
                          size="sm"
                          onClick={() => removeLine(line.key)}
                          disabled={lines.length <= 1 || submitting}
                          className="text-red-600 hover:text-red-700"
                        >
                          {labels.removeLine}
                        </Button>
                      </td>
                    )}
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        </div>

        <div className="flex flex-wrap items-center justify-between gap-4 border-t border-slate-200 pt-4">
          <div className="text-base font-semibold text-slate-800">
            {labels.totalAmount}:{" "}
            <span className="font-mono">
              {currency || "JPY"} {formatMoney(totalAmount, currency)}
            </span>
          </div>

          {!isReadOnly && (
            <div className="flex items-center gap-3">
              <Button
                type="submit"
                variant="outline"
                disabled={submitting}
              >
                {submitting ? labels.saving : labels.saveDraft}
              </Button>
              <Button
                type="button"
                disabled={submitting}
                onClick={() => void saveOrder("submit")}
                className="bg-blue-800 text-white hover:bg-blue-900"
              >
                {submitting ? labels.saving : labels.submitOrder}
              </Button>
            </div>
          )}
        </div>
      </form>
    </div>
  );
}
