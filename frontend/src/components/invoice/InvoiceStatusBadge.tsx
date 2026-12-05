import type { InvoiceStatus } from "@/lib/api";
import { t, type Key, type Lang } from "@/lib/i18n";

const styles: Record<InvoiceStatus, { label: Key; className: string }> = {
  RECEIVED: { label: "statusInvoiceReceived", className: "bg-slate-100 text-slate-800" },
  MATCHED: { label: "statusInvoiceMatched", className: "bg-green-100 text-green-800" },
  ON_HOLD: { label: "statusInvoiceOnHold", className: "bg-red-100 text-red-800" },
  APPROVED_FOR_PAYMENT: { label: "statusInvoiceApprovedForPayment", className: "bg-teal-100 text-teal-800" },
  REJECTED: { label: "statusInvoiceRejected", className: "bg-slate-200 text-slate-700" },
};

export function InvoiceStatusBadge({ status, lang }: { status: InvoiceStatus; lang: Lang }) {
  const style = styles[status];
  return (
    <span className={`rounded px-2 py-0.5 text-xs font-medium ${style.className}`}>
      {t(style.label, lang)}
    </span>
  );
}
