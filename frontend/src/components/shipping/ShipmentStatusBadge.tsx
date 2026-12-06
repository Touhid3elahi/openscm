import type { PackageType, ShipmentStatus } from "@/lib/api";
import { t, type Key, type Lang } from "@/lib/i18n";

export function ShipmentStatusBadge({ status, lang }: { status: ShipmentStatus; lang: Lang }) {
  if (status === "CONFIRMED") {
    return (
      <span className="rounded bg-green-100 px-2 py-0.5 text-xs font-medium text-green-800">
        {t("shipmentStatusConfirmed", lang)}
      </span>
    );
  }
  if (status === "CANCELLED") {
    return (
      <span className="rounded bg-slate-200 px-2 py-0.5 text-xs font-medium text-slate-700">
        {t("shipmentStatusCancelled", lang)}
      </span>
    );
  }
  return (
    <span className="rounded bg-amber-100 px-2 py-0.5 text-xs font-medium text-amber-800">
      {t("statusDraft", lang)}
    </span>
  );
}

export const packageTypeLabel: Record<PackageType, Key> = {
  SINGLE: "packageSingle",
  MIXED: "packageMixed",
  MASTER: "packageMaster",
};
