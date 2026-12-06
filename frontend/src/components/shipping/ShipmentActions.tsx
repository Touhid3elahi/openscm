"use client";

import { useRouter } from "next/navigation";
import { useState } from "react";
import { Button } from "@/components/ui/button";
import type { ShipmentStatus } from "@/lib/api";
import type { DemoUser } from "@/lib/demoUser";

export type ShipmentActionsLabels = {
  confirmShipment: string;
  cancelShipment: string;
  shipmentConfirmedNotice: string;
  shipmentCancelledNotice: string;
  expectedReceiptAsync: string;
  cancelShipmentHint: string;
};

type Props = {
  shipmentId: number;
  status: ShipmentStatus;
  version: number;
  demoUser: DemoUser;
  labels: ShipmentActionsLabels;
};

/** Confirm (DRAFT -> CONFIRMED) and cancel; both send the version for optimistic locking. */
export function ShipmentActions({ shipmentId, status, version, demoUser, labels }: Props) {
  const router = useRouter();
  const [submitting, setSubmitting] = useState(false);
  const [errorMsg, setErrorMsg] = useState<string | null>(null);
  const [notice, setNotice] = useState<string | null>(null);

  if (status === "CANCELLED") return null;

  async function perform(action: "confirm" | "cancel") {
    if (submitting) return;
    setSubmitting(true);
    setErrorMsg(null);
    setNotice(null);
    try {
      const res = await fetch(`/api/shipping/shipments/${shipmentId}/${action}`, {
        method: "POST",
        headers: { "Content-Type": "application/json", "X-Demo-User": demoUser },
        body: JSON.stringify({ version }),
      });
      if (!res.ok) {
        const data: unknown = await res.json().catch(() => null);
        if (data && typeof data === "object" && "errors" in data && Array.isArray(data.errors) && data.errors.length) {
          setErrorMsg(data.errors.map(String).join(" / "));
        } else if (data && typeof data === "object" && "detail" in data && typeof data.detail === "string") {
          setErrorMsg(data.detail);
        } else {
          setErrorMsg(`HTTP ${res.status}`);
        }
        return;
      }
      setNotice(action === "confirm" ? labels.shipmentConfirmedNotice : labels.shipmentCancelledNotice);
      router.refresh();
    } catch (err) {
      setErrorMsg(err instanceof Error ? err.message : "Request failed");
    } finally {
      setSubmitting(false);
    }
  }

  return (
    <div className="space-y-2">
      {errorMsg && (
        <p role="alert" className="rounded border border-red-200 bg-red-50 px-4 py-3 text-sm text-red-700">
          {errorMsg}
        </p>
      )}
      {notice && (
        <p role="status" className="rounded border border-green-200 bg-green-50 px-4 py-3 text-sm text-green-800">
          {notice}
        </p>
      )}
      <div className="flex flex-wrap items-center gap-3">
        {status === "DRAFT" && (
          <Button type="button" disabled={submitting} onClick={() => void perform("confirm")}
            className="bg-blue-800 text-white hover:bg-blue-900">
            {labels.confirmShipment}
          </Button>
        )}
        <Button type="button" variant="outline" disabled={submitting} onClick={() => void perform("cancel")}>
          {labels.cancelShipment}
        </Button>
      </div>
      <p className="text-xs text-slate-500">
        {status === "DRAFT" ? labels.expectedReceiptAsync : labels.cancelShipmentHint}
      </p>
    </div>
  );
}
