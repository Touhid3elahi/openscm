import type { AuditLog } from "@/lib/api";
import { formatJstTimestamp } from "@/lib/datetime";
import { t, type Lang } from "@/lib/i18n";

function eventLabel(eventType: string, lang: Lang): string {
  switch (eventType) {
    case "PurchaseOrderCreated":
      return t("eventPurchaseOrderCreated", lang);
    case "PurchaseOrderUpdated":
      return t("eventPurchaseOrderUpdated", lang);
    case "PurchaseOrderSubmitted":
      return t("eventPurchaseOrderSubmitted", lang);
    case "PurchaseOrderApproved":
      return t("eventPurchaseOrderApproved", lang);
    case "PurchaseOrderRejected":
      return t("eventPurchaseOrderRejected", lang);
    case "PurchaseOrderReopened":
      return t("eventPurchaseOrderReopened", lang);
    case "PurchaseOrderReceiptStatusChanged":
      return t("eventPurchaseOrderReceiptStatusChanged", lang);
    case "InvoiceMatched":
      return t("eventInvoiceMatched", lang);
    case "InvoicePutOnHold":
      return t("eventInvoicePutOnHold", lang);
    case "InvoiceApprovedForPayment":
      return t("eventInvoiceApprovedForPayment", lang);
    case "InvoiceRejected":
      return t("eventInvoiceRejected", lang);
    case "ShipmentConfirmed":
      return t("eventShipmentConfirmed", lang);
    case "ShipmentCancelled":
      return t("eventShipmentCancelled", lang);
    case "LabelReissued":
      return t("eventLabelReissued", lang);
    default:
      return eventType;
  }
}

export function AuditHistorySection({
  logs,
  lang,
}: {
  logs: AuditLog[] | null;
  lang: Lang;
}) {
  return (
    <div className="space-y-3 rounded-lg border border-slate-200 bg-white p-5">
      <h2 className="text-base font-semibold text-slate-800">{t("history", lang)}</h2>

      {logs === null ? (
        <p role="alert" className="text-sm text-red-700">
          {t("backendDown", lang)}
        </p>
      ) : logs.length === 0 ? (
        <p className="text-sm text-slate-500">{t("noHistory", lang)}</p>
      ) : (
        <div className="overflow-x-auto rounded border border-slate-200">
          <table className="w-full min-w-[32rem] text-sm">
            <thead className="bg-slate-100 text-left text-slate-600">
              <tr>
                <th className="px-4 py-2">{t("historyTime", lang)}</th>
                <th className="px-4 py-2">{t("historyActor", lang)}</th>
                <th className="px-4 py-2">{t("historyEvent", lang)}</th>
              </tr>
            </thead>
            <tbody>
              {logs.map((entry) => (
                <tr key={entry.id} className="border-t border-slate-100">
                  <td className="px-4 py-2 font-mono text-xs text-slate-600">
                    {formatJstTimestamp(entry.occurredAt)}
                  </td>
                  <td className="px-4 py-2 font-mono text-xs">{entry.actor}</td>
                  <td className="px-4 py-2">
                    <span className="rounded bg-slate-100 px-2 py-0.5 text-xs font-medium text-slate-700">
                      {eventLabel(entry.eventType, lang)}
                    </span>
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}
    </div>
  );
}
