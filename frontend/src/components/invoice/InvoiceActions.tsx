"use client";

import { useRouter } from "next/navigation";
import { useState } from "react";
import { Button } from "@/components/ui/button";
import { Label } from "@/components/ui/label";
import type { InvoiceStatus } from "@/lib/api";
import type { DemoUser } from "@/lib/demoUser";

export type InvoiceActionsLabels = {
  rematch: string;
  approvePayment: string;
  releaseHold: string;
  comment: string;
  cancel: string;
  commentRequiredForRelease: string;
  rematchedInvoice: string;
  paymentApprovedInvoice: string;
  holdReleasedInvoice: string;
};

type Props = {
  invoiceId: number;
  status: InvoiceStatus;
  version: number;
  demoUser: DemoUser;
  labels: InvoiceActionsLabels;
};

type Action = "rematch" | "approve-payment" | "release-hold";

export function InvoiceActions({ invoiceId, status, version, demoUser, labels }: Props) {
  const router = useRouter();
  const [submitting, setSubmitting] = useState(false);
  const [errorMsg, setErrorMsg] = useState<string | null>(null);
  const [notice, setNotice] = useState<string | null>(null);
  const [showReleaseDialog, setShowReleaseDialog] = useState(false);
  const [comment, setComment] = useState("");

  const canRematch = status !== "APPROVED_FOR_PAYMENT";
  const canApprove = status === "MATCHED";
  const canRelease = status === "ON_HOLD";

  async function perform(action: Action, releaseComment?: string) {
    if (submitting) return;
    setSubmitting(true);
    setErrorMsg(null);
    setNotice(null);
    try {
      const res = await fetch(`/api/invoices/${invoiceId}/${action}`, {
        method: "POST",
        headers: { "Content-Type": "application/json", "X-Demo-User": demoUser },
        body: JSON.stringify(
          action === "release-hold" ? { version, comment: releaseComment } : { version },
        ),
      });
      if (!res.ok) {
        await handleErrorResponse(res);
        return;
      }
      setNotice(
        action === "rematch"
          ? labels.rematchedInvoice
          : action === "approve-payment"
            ? labels.paymentApprovedInvoice
            : labels.holdReleasedInvoice,
      );
      setShowReleaseDialog(false);
      setComment("");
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

  function confirmRelease() {
    if (!comment.trim()) {
      setErrorMsg(labels.commentRequiredForRelease);
      return;
    }
    void perform("release-hold", comment.trim());
  }

  return (
    <div className="space-y-3">
      <div className="flex flex-wrap items-center gap-2">
        {canRematch && (
          <Button
            type="button"
            variant="outline"
            size="sm"
            disabled={submitting}
            onClick={() => void perform("rematch")}
          >
            {labels.rematch}
          </Button>
        )}
        {canApprove && (
          <Button
            type="button"
            size="sm"
            disabled={submitting}
            onClick={() => void perform("approve-payment")}
            className="bg-green-700 text-white hover:bg-green-800"
          >
            {labels.approvePayment}
          </Button>
        )}
        {canRelease && (
          <Button
            type="button"
            size="sm"
            disabled={submitting}
            onClick={() => {
              setComment("");
              setErrorMsg(null);
              setShowReleaseDialog(true);
            }}
            className="bg-blue-800 text-white hover:bg-blue-900"
          >
            {labels.releaseHold}
          </Button>
        )}
      </div>

      {notice && (
        <p role="status" className="rounded border border-green-200 bg-green-50 px-4 py-3 text-sm text-green-800">
          {notice}
        </p>
      )}
      {errorMsg && (
        <p role="alert" className="rounded border border-red-200 bg-red-50 px-4 py-3 text-sm text-red-700">
          {errorMsg}
        </p>
      )}

      {showReleaseDialog && (
        <div className="fixed inset-0 z-50 flex items-center justify-center bg-slate-900/40 p-4">
          <div className="w-full max-w-md space-y-4 rounded-lg bg-white p-5 shadow-lg">
            <h3 className="text-base font-semibold text-slate-800">{labels.releaseHold}</h3>
            <div className="space-y-1.5">
              <Label htmlFor="releaseComment">{labels.comment}</Label>
              <textarea
                id="releaseComment"
                value={comment}
                onChange={(e) => setComment(e.target.value)}
                maxLength={500}
                required
                rows={3}
                className="w-full rounded-md border border-slate-200 bg-white px-3 py-2 text-sm"
              />
            </div>
            {errorMsg && <p className="text-xs text-red-700">{errorMsg}</p>}
            <div className="flex justify-end gap-2">
              <Button
                type="button"
                variant="outline"
                size="sm"
                disabled={submitting}
                onClick={() => setShowReleaseDialog(false)}
              >
                {labels.cancel}
              </Button>
              <Button
                type="button"
                size="sm"
                disabled={submitting}
                onClick={confirmRelease}
                className="bg-blue-800 text-white hover:bg-blue-900"
              >
                {labels.releaseHold}
              </Button>
            </div>
          </div>
        </div>
      )}
    </div>
  );
}
