import Link from "next/link";
import { AuditHistorySection } from "@/components/purchasing/AuditHistorySection";
import { ShipmentActions } from "@/components/shipping/ShipmentActions";
import { packageTypeLabel, ShipmentStatusBadge } from "@/components/shipping/ShipmentStatusBadge";
import { Button } from "@/components/ui/button";
import { fetchAuditLogs, fetchShipment, type ShipmentDetail, type ShipmentPackage } from "@/lib/api";
import { formatJstTimestamp } from "@/lib/datetime";
import { getDemoUser } from "@/lib/demoUser";
import { getLang, t, type Lang } from "@/lib/i18n";

export const dynamic = "force-dynamic";

function PackageRow({
  pkg,
  shipment,
  lang,
  nested,
}: {
  pkg: ShipmentPackage;
  shipment: ShipmentDetail;
  lang: Lang;
  nested: boolean;
}) {
  const confirmed = shipment.status === "CONFIRMED";
  return (
    <tr className="border-t border-slate-100 align-top">
      <td className={`px-4 py-2 font-mono ${nested ? "pl-10" : ""}`}>{nested ? "└ " : ""}{pkg.packageNo}</td>
      <td className="px-4 py-2">{t(packageTypeLabel[pkg.packageType], lang)}</td>
      <td className="px-4 py-2">
        {pkg.packageType === "MASTER" ? (
          <span>{pkg.childCount} {t("childPackages", lang)}</span>
        ) : (
          <ul className="space-y-0.5 font-mono text-xs">
            {pkg.lines.map((l) => (
              <li key={l.poLineNo}>{l.poLineNo} · {l.itemCode} × {l.qty}</li>
            ))}
          </ul>
        )}
      </td>
      <td className="px-4 py-2 text-right font-mono">{pkg.labelPrintCount}</td>
      <td className="px-4 py-2 text-right">
        {confirmed && (
          <a href={`/shipping/packages/${pkg.id}/label`} target="_blank" rel="noopener noreferrer"
            className="text-blue-700 hover:underline">
            {pkg.labelPrintCount > 0 ? t("reissueLabel", lang) : t("printLabel", lang)}
          </a>
        )}
      </td>
    </tr>
  );
}

export default async function ShipmentDetailPage({ params }: { params: Promise<{ id: string }> }) {
  const { id } = await params;
  const [shipment, lang, demoUser] = await Promise.all([
    /^\d+$/.test(id) ? fetchShipment(id) : Promise.resolve("not_found" as const),
    getLang(),
    getDemoUser(),
  ]);
  const audit = shipment && shipment !== "not_found"
    ? await fetchAuditLogs({ entityType: "SHIPMENT", entityKey: shipment.shipmentNo, size: 50 })
    : null;

  return (
    <section className="space-y-4">
      <h1 className="text-xl font-bold">{t("shipping", lang)} / {t("shipmentDetail", lang)}</h1>
      {shipment === null ? (
        <p role="alert" className="rounded border border-red-200 bg-red-50 p-4 text-sm text-red-700">{t("backendDown", lang)}</p>
      ) : shipment === "not_found" ? (
        <div className="space-y-3 rounded border border-slate-200 bg-white p-5">
          <p className="text-sm text-slate-600">{t("shipmentNotFound", lang)}</p>
          <Button asChild variant="outline" size="sm"><Link href="/shipping/shipments">{t("backToList", lang)}</Link></Button>
        </div>
      ) : (
        <>
          <div className="space-y-4 rounded-lg border border-slate-200 bg-white p-5">
            <div className="flex flex-wrap items-center gap-3">
              <span className="font-mono text-lg font-semibold">{shipment.shipmentNo}</span>
              <ShipmentStatusBadge status={shipment.status} lang={lang} />
              <Link href="/shipping/shipments" className="ml-auto text-sm text-blue-700 hover:underline">{t("backToList", lang)}</Link>
            </div>
            <dl className="grid grid-cols-2 gap-x-6 gap-y-2 text-sm sm:grid-cols-4">
              <div><dt className="text-xs text-slate-500">{t("poNo", lang)}</dt>
                <dd className="font-mono"><Link href={`/purchasing/orders/${encodeURIComponent(shipment.poNo)}`} className="text-blue-700 hover:underline">{shipment.poNo}</Link></dd></div>
              <div><dt className="text-xs text-slate-500">{t("supplier", lang)}</dt><dd className="font-mono">{shipment.supplierCode}</dd></div>
              <div><dt className="text-xs text-slate-500">{t("shipToPlant", lang)}</dt><dd className="font-mono">{shipment.shipToPlantCode}</dd></div>
              <div><dt className="text-xs text-slate-500">{t("shipDate", lang)}</dt><dd>{shipment.shipDate}</dd></div>
              <div><dt className="text-xs text-slate-500">{t("eta", lang)}</dt><dd>{shipment.eta ?? "—"}</dd></div>
              <div><dt className="text-xs text-slate-500">{t("carrier", lang)}</dt><dd>{shipment.carrier ?? "—"}</dd></div>
              <div><dt className="text-xs text-slate-500">{t("trackingNo", lang)}</dt><dd className="font-mono">{shipment.trackingNo ?? "—"}</dd></div>
              <div><dt className="text-xs text-slate-500">{t("createdBy", lang)}</dt><dd className="font-mono text-xs">{shipment.createdBy}</dd></div>
              {shipment.confirmedBy && (
                <>
                  <div><dt className="text-xs text-slate-500">{t("confirmedBy", lang)}</dt><dd className="font-mono text-xs">{shipment.confirmedBy}</dd></div>
                  <div><dt className="text-xs text-slate-500">{t("confirmedAt", lang)}</dt>
                    <dd className="text-xs">{shipment.confirmedAt ? formatJstTimestamp(shipment.confirmedAt) : ""}</dd></div>
                </>
              )}
            </dl>
            <ShipmentActions
              shipmentId={shipment.id}
              status={shipment.status}
              version={shipment.version}
              demoUser={demoUser}
              labels={{
                confirmShipment: t("confirmShipment", lang),
                cancelShipment: t("cancelShipment", lang),
                shipmentConfirmedNotice: t("shipmentConfirmedNotice", lang),
                shipmentCancelledNotice: t("shipmentCancelledNotice", lang),
                expectedReceiptAsync: t("expectedReceiptAsync", lang),
                cancelShipmentHint: t("cancelShipmentHint", lang),
              }}
            />
          </div>

          <div className="space-y-3 rounded-lg border border-slate-200 bg-white p-5">
            <div className="flex flex-wrap items-center justify-between gap-3">
              <h2 className="text-base font-semibold text-slate-800">{t("packages", lang)}</h2>
              {shipment.status === "CONFIRMED" ? (
                <Button asChild size="sm" variant="outline">
                  <a href={`/shipping/shipments/${shipment.id}/labels`} target="_blank" rel="noopener noreferrer">
                    {t("printAllLabels", lang)}
                  </a>
                </Button>
              ) : (
                <span className="text-xs text-slate-500">{t("labelsAfterConfirm", lang)}</span>
              )}
            </div>
            {shipment.status === "CONFIRMED" && <p className="text-xs text-slate-500">{t("labelReissueHint", lang)}</p>}
            <div className="overflow-x-auto rounded border border-slate-200">
              <table className="w-full min-w-[40rem] text-sm">
                <thead className="bg-slate-100 text-left text-slate-600">
                  <tr>
                    <th className="px-4 py-2">{t("packageNo", lang)}</th>
                    <th className="px-4 py-2">{t("packageType", lang)}</th>
                    <th className="px-4 py-2">{t("contents", lang)}</th>
                    <th className="px-4 py-2 text-right">{t("labelPrintCount", lang)}</th>
                    <th className="px-4 py-2" />
                  </tr>
                </thead>
                <tbody>
                  {shipment.packages.filter((p) => p.parentPackageId === null).flatMap((p) => [
                    <PackageRow key={p.id} pkg={p} shipment={shipment} lang={lang} nested={false} />,
                    ...shipment.packages.filter((c) => c.parentPackageId === p.id).map((c) => (
                      <PackageRow key={c.id} pkg={c} shipment={shipment} lang={lang} nested />
                    )),
                  ])}
                </tbody>
              </table>
            </div>
            <div className="overflow-x-auto rounded border border-slate-200">
              <table className="w-full min-w-[24rem] text-sm">
                <thead className="bg-slate-100 text-left text-slate-600">
                  <tr>
                    <th className="px-4 py-2">{t("lineNo", lang)}</th>
                    <th className="px-4 py-2">{t("item", lang)}</th>
                    <th className="px-4 py-2 text-right">{t("packedTotal", lang)}</th>
                  </tr>
                </thead>
                <tbody>
                  {shipment.lineTotals.map((l) => (
                    <tr key={l.poLineNo} className="border-t border-slate-100">
                      <td className="px-4 py-2">{l.poLineNo}</td>
                      <td className="px-4 py-2 font-mono">{l.itemCode}</td>
                      <td className="px-4 py-2 text-right font-mono">{l.qty}</td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          </div>
          <AuditHistorySection logs={audit ? audit.content : null} lang={lang} />
        </>
      )}
    </section>
  );
}
