import type { PurchaseOrderStatus } from "@/lib/api";
import { t, type Lang } from "@/lib/i18n";

export function PurchaseOrderStatusBadge({
  status,
  lang,
}: {
  status: PurchaseOrderStatus;
  lang: Lang;
}) {
  if (status === "SUBMITTED") {
    return (
      <span className="rounded bg-blue-100 px-2 py-0.5 text-xs font-medium text-blue-800">
        {t("statusSubmitted", lang)}
      </span>
    );
  }
  if (status === "APPROVED") {
    return (
      <span className="rounded bg-green-100 px-2 py-0.5 text-xs font-medium text-green-800">
        {t("statusApproved", lang)}
      </span>
    );
  }
  if (status === "REJECTED") {
    return (
      <span className="rounded bg-red-100 px-2 py-0.5 text-xs font-medium text-red-800">
        {t("statusRejected", lang)}
      </span>
    );
  }
  if (status === "PARTIALLY_RECEIVED") {
    return (
      <span className="rounded bg-orange-100 px-2 py-0.5 text-xs font-medium text-orange-800">
        {t("statusPartiallyReceived", lang)}
      </span>
    );
  }
  if (status === "RECEIVED") {
    return (
      <span className="rounded bg-teal-100 px-2 py-0.5 text-xs font-medium text-teal-800">
        {t("statusReceived", lang)}
      </span>
    );
  }
  return (
    <span className="rounded bg-amber-100 px-2 py-0.5 text-xs font-medium text-amber-800">
      {t("statusDraft", lang)}
    </span>
  );
}
