import Link from "next/link";
import { Button } from "@/components/ui/button";
import { ShipmentStatusBadge } from "@/components/shipping/ShipmentStatusBadge";
import type { PurchaseOrderStatus, ShipmentSummary } from "@/lib/api";
import { t, type Lang } from "@/lib/i18n";

/** Shipments (portal ASNs) of one purchase order, shown on the PO detail page. */
export function ShipmentSection({
  poNo,
  status,
  shipments,
  lang,
}: {
  poNo: string;
  status: PurchaseOrderStatus;
  shipments: ShipmentSummary[] | null;
  lang: Lang;
}) {
  const canShip = status === "APPROVED" || status === "PARTIALLY_RECEIVED";
  if (!canShip && (shipments?.length ?? 0) === 0) return null;

  return (
    <div className="space-y-3 rounded-lg border border-slate-200 bg-white p-5">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <h2 className="text-base font-semibold text-slate-800">{t("shipmentsForOrder", lang)}</h2>
        {canShip && (
          <Button asChild size="sm" className="bg-blue-800 text-white hover:bg-blue-900">
            <Link href={`/shipping/shipments/new?poNo=${encodeURIComponent(poNo)}`}>{t("createShipment", lang)}</Link>
          </Button>
        )}
      </div>
      {shipments === null ? (
        <p role="alert" className="text-sm text-red-700">
          {t("backendDown", lang)}
        </p>
      ) : shipments.length === 0 ? (
        <p className="text-sm text-slate-500">{t("noShipments", lang)}</p>
      ) : (
        <div className="overflow-x-auto rounded border border-slate-200">
          <table className="w-full min-w-[36rem] text-sm">
            <thead className="bg-slate-100 text-left text-slate-600">
              <tr>
                <th className="px-4 py-2">{t("shipmentNo", lang)}</th>
                <th className="px-4 py-2">{t("status", lang)}</th>
                <th className="px-4 py-2">{t("shipDate", lang)}</th>
                <th className="px-4 py-2">{t("carrier", lang)}</th>
                <th className="px-4 py-2 text-right">{t("packages", lang)}</th>
                <th className="px-4 py-2 text-right">{t("packedTotal", lang)}</th>
              </tr>
            </thead>
            <tbody>
              {shipments.map((s) => (
                <tr key={s.id} className="border-t border-slate-100">
                  <td className="px-4 py-2 font-mono">
                    <Link href={`/shipping/shipments/${s.id}`} className="text-blue-700 hover:underline">
                      {s.shipmentNo}
                    </Link>
                  </td>
                  <td className="px-4 py-2">
                    <ShipmentStatusBadge status={s.status} lang={lang} />
                  </td>
                  <td className="px-4 py-2">{s.shipDate}</td>
                  <td className="px-4 py-2">{s.carrier ?? ""}</td>
                  <td className="px-4 py-2 text-right font-mono">{s.packageCount}</td>
                  <td className="px-4 py-2 text-right font-mono">{s.totalQty}</td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}
    </div>
  );
}
